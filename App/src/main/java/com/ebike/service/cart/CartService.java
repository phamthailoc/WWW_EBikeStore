package com.ebike.service.cart;

import com.ebike.dto.cart.CartLine;
import com.ebike.dto.order.request.OrderCreateItemRequest;
import com.ebike.model.entity.auth.User;
import com.ebike.model.entity.user.UserCart;
import com.ebike.repository.auth.UserRepository;
import com.ebike.repository.user.UserCartRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** Guests use a session; signed-in accounts use their own database cart. */
@Service
@Transactional
public class CartService {
    private static final String MERGE_PENDING = "kinetic.cart.merge-pending";
    private final SessionCartService sessions;
    private final UserCartRepository carts;
    private final UserRepository users;
    private final ObjectMapper mapper;

    public CartService(SessionCartService sessions, UserCartRepository carts, UserRepository users, ObjectMapper mapper) {
        this.sessions = sessions;
        this.carts = carts;
        this.users = users;
        this.mapper = mapper;
    }

    public static boolean isSignedIn(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
            && !(authentication instanceof AnonymousAuthenticationToken);
    }

    /** A cache identity, not an authentication token; prevents an old tab writing its cart into a different account. */
    public static String ownerKey(Authentication authentication) {
        return isSignedIn(authentication) ? "user:" + java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(authentication.getName().getBytes(java.nio.charset.StandardCharsets.UTF_8)) : "guest";
    }

    @Transactional(readOnly = true)
    public List<CartLine> read(HttpSession session, Authentication authentication) {
        if (!isSignedIn(authentication)) return sessions.read(session);
        User user = users.findByUsername(authentication.getName()).orElseThrow(CartService::signedOut);
        return checked(readStored(user.getId()));
    }

    public List<CartLine> replace(HttpSession session, List<CartLine> requested, Authentication authentication) {
        if (!isSignedIn(authentication)) return sessions.replace(session, requested);
        User user = lockUser(authentication.getName());
        List<CartLine> lines = checked(requested);
        save(user.getId(), lines);
        return lines;
    }

    public void clear(HttpSession session, Authentication authentication) {
        if (!isSignedIn(authentication)) {
            sessions.clear(session);
            return;
        }
        save(lockUser(authentication.getName()).getId(), List.of());
    }

    /** The account row is locked before product rows during a cart checkout, including the first cart write. */
    public void lockForCheckout(Authentication authentication) {
        if (isSignedIn(authentication)) lockUser(authentication.getName());
    }

    /** Merges only the guest session, once; a signed-in account's cart never lives in that session. */
    public String mergeGuestOnLogin(HttpSession session, String username) {
        if (session == null) return null;
        List<CartLine> guest;
        synchronized (session) {
            if (session.getAttribute(MERGE_PENDING) != null) return null;
            guest = sessions.read(session);
            if (guest.isEmpty()) return null;
            session.setAttribute(MERGE_PENDING, true);
        }
        boolean transactional = TransactionSynchronizationManager.isSynchronizationActive();
        if (transactional) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { consumeGuest(session, guest); }
                @Override public void afterCompletion(int status) { releaseMerge(session); }
            });
        }
        try {
            String notice = mergeGuest(username, guest);
            if (!transactional) consumeGuest(session, guest);
            return notice;
        } finally {
            if (!transactional) releaseMerge(session);
        }
    }

    private String mergeGuest(String username, List<CartLine> guest) {
        User user = lockUser(username);
        List<CartLine> stored = checked(readStored(user.getId()));
        List<CartLine> incoming = checked(guest);
        Map<String, CartLine> combined = new LinkedHashMap<>();
        Map<Long, Integer> quantities = new HashMap<>();
        stored.forEach(line -> {
            combined.put(key(line), line);
            quantities.merge(line.id(), line.quantity(), Integer::sum);
        });
        boolean adjusted = false;
        for (CartLine line : incoming) {
            String key = key(line);
            CartLine existing = combined.get(key);
            int room = SessionCartService.MAX_QUANTITY - quantities.getOrDefault(line.id(), 0);
            int add = Math.min(line.quantity(), Math.max(0, room));
            if (existing == null && combined.size() >= SessionCartService.MAX_LINES) add = 0;
            if (add < line.quantity()) adjusted = true;
            if (add == 0) continue;
            combined.put(key, new CartLine(line.id(), line.variantId(), (existing == null ? 0 : existing.quantity()) + add, line.slug()));
            quantities.merge(line.id(), add, Integer::sum);
        }
        save(user.getId(), new ArrayList<>(combined.values()));
        return adjusted
            ? "Đã gộp giỏ hàng. Giỏ đã lưu được ưu tiên; tối đa 20 mẫu/màu và 10 xe mỗi sản phẩm, tính cả các màu."
            : "Đã gộp giỏ trước khi đăng nhập vào giỏ tài khoản của bạn.";
    }

    private void consumeGuest(HttpSession session, List<CartLine> guest) {
        try {
            sessions.removePurchased(session, guest.stream()
                .map(line -> new OrderCreateItemRequest(line.id(), line.quantity(), line.variantId())).toList());
        } catch (IllegalStateException ignored) { /* a concurrent logout may have closed this session */ }
    }

    private void releaseMerge(HttpSession session) {
        try { session.removeAttribute(MERGE_PENDING); }
        catch (IllegalStateException ignored) { /* session already closed */ }
    }

    /** Called inside the same transaction as order creation; a failed order keeps the cart intact. */
    public void removePurchased(HttpSession session, List<OrderCreateItemRequest> bought, Authentication authentication) {
        if (bought == null || bought.isEmpty()) return;
        if (!isSignedIn(authentication)) {
            afterCommit(() -> sessions.removePurchased(session, bought));
            return;
        }
        User user = lockUser(authentication.getName());
        List<CartLine> remaining = new ArrayList<>();
        for (CartLine line : readStored(user.getId())) {
            int purchased = bought.stream()
                .filter(item -> item != null && Objects.equals(item.productId(), line.id())
                    && Objects.equals(item.productVariantId(), line.variantId()))
                .mapToInt(item -> item.quantity() == null ? 0 : item.quantity()).sum();
            if (line.quantity() > purchased) {
                remaining.add(new CartLine(line.id(), line.variantId(), line.quantity() - purchased, line.slug()));
            }
        }
        save(user.getId(), remaining);
    }

    private User lockUser(String username) {
        return users.findLockedByUsername(username).orElseThrow(CartService::signedOut);
    }

    private static ResponseStatusException signedOut() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
    }

    private static String key(CartLine line) { return line.id() + ":" + line.variantId(); }

    private List<CartLine> checked(List<CartLine> lines) { return sessions.replace(null, lines); }

    private List<CartLine> readStored(Long userId) {
        return carts.findById(userId).map(cart -> {
            try {
                return mapper.readValue(cart.getItemsJson(), new TypeReference<List<CartLine>>() {});
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Không đọc được giỏ hàng đã lưu.", exception);
            }
        }).orElseGet(List::of);
    }

    private void save(Long userId, List<CartLine> lines) {
        UserCart cart = carts.findById(userId).orElseGet(UserCart::new);
        cart.setUserId(userId);
        try {
            cart.setItemsJson(mapper.writeValueAsString(lines));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Không lưu được giỏ hàng.", exception);
        }
        carts.save(cart);
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try { action.run(); }
                catch (RuntimeException exception) {
                    org.slf4j.LoggerFactory.getLogger(CartService.class).warn("Session cart no longer available after transaction commit.");
                }
            }
        });
    }
}
