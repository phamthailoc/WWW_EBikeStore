package com.ebike.service.order;

import com.ebike.model.entity.order.Order;
import com.ebike.model.entity.order.OrderBulkVerification;
import com.ebike.model.entity.order.OrderStatus;
import com.ebike.model.entity.product.VehicleType;
import com.ebike.repository.order.OrderBulkVerificationRepository;
import com.ebike.repository.order.OrderRepository;
import com.ebike.service.admin.AuditLogService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Advisory only: never changes an order, payment, stock or the right to buy. */
@Service
@Transactional(readOnly = true)
public class BulkOrderReviewService {
    public static final int THRESHOLD = 5;
    private static final Set<VehicleType> VEHICLES = Set.of(VehicleType.E_BIKE, VehicleType.E_SCOOTER, VehicleType.E_MOTORBIKE);
    private final OrderRepository orders;
    private final OrderBulkVerificationRepository verifications;
    private final AuditLogService audit;
    private Clock clock;

    public BulkOrderReviewService(OrderRepository orders, OrderBulkVerificationRepository verifications,
                                  AuditLogService audit, @Value("${app.time-zone:Asia/Ho_Chi_Minh}") String timeZone) {
        this.orders = orders; this.verifications = verifications; this.audit = audit;
        this.clock = Clock.system(ZoneId.of(timeZone));
    }

    public record Review(Long orderId, int vehiclesIn24Hours, boolean requiresVerification,
                         boolean verified, String verifiedBy, LocalDateTime verifiedAt) {}

    public Map<Long, Review> currentReviews() {
        List<Order> recent = recentOrders();
        Map<Long, OrderBulkVerification> saved = verifications.findAllById(recent.stream().map(Order::getId).toList())
            .stream().collect(Collectors.toMap(OrderBulkVerification::getOrderId, value -> value));
        Map<Long, Review> result = new LinkedHashMap<>();
        for (Order order : recent) {
            List<Order> group = matching(order, recent);
            int count = group.stream().mapToInt(BulkOrderReviewService::vehicles).sum();
            if (count >= THRESHOLD) result.put(order.getId(), review(order, group, saved.get(order.getId())));
        }
        return result;
    }

    @Transactional
    public Review verify(Long orderId, String staff) {
        Order order = orders.findLockedById(orderId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng."));
        List<Order> recent = recentOrders();
        if (recent.stream().noneMatch(value -> Objects.equals(value.getId(), orderId))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Đơn không còn thuộc cảnh báo mua từ 5 xe trong 24 giờ.");
        }
        List<Order> group = matching(order, recent);
        if (group.stream().mapToInt(BulkOrderReviewService::vehicles).sum() < THRESHOLD) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số xe hiện tại chưa đạt ngưỡng cần xác minh.");
        }
        String batch = fingerprint(group);
        OrderBulkVerification saved = verifications.findById(orderId).orElseGet(OrderBulkVerification::new);
        if (!batch.equals(saved.getBatchKey())) {
            saved.setOrderId(orderId); saved.setBatchKey(batch); saved.setVerifiedBy(staff);
            saved.setVerifiedAt(LocalDateTime.now(clock));
            verifications.save(saved);
            audit.record("xác minh mua nhiều xe", order.getOrderNumber() + ": " + group.stream().mapToInt(BulkOrderReviewService::vehicles).sum() + " xe/24 giờ");
        }
        return review(order, group, saved);
    }

    private List<Order> recentOrders() {
        LocalDateTime now = LocalDateTime.now(clock), from = now.minusHours(24);
        // The explicit checks also protect the rule when a repository mock or legacy fixture contains out-of-window rows.
        return orders.findForBulkReview(from, now).stream()
            .filter(order -> order.getStatus() != OrderStatus.CANCELLED && order.getCreatedAt() != null
                && !order.getCreatedAt().isBefore(from) && !order.getCreatedAt().isAfter(now) && vehicles(order) > 0).toList();
    }

    private static List<Order> matching(Order target, List<Order> recent) {
        Long userId = target.getUser() == null ? null : target.getUser().getId();
        String phone = phone(target);
        return recent.stream().filter(order -> Objects.equals(order.getId(), target.getId())
            || (userId != null && order.getUser() != null && userId.equals(order.getUser().getId()))
            || (!phone.isBlank() && phone.equals(phone(order)))).toList();
    }

    static int vehicles(Order order) {
        return order.getItems().stream().filter(item -> item.getProduct() != null
            && item.getProduct().getSpecification() != null
            && item.getProduct().getSpecification().getVehicleType() != null
            && VEHICLES.contains(item.getProduct().getSpecification().getVehicleType()))
            .mapToInt(item -> Math.max(0, item.getQuantity() == null ? 0 : item.getQuantity())).sum();
    }

    private static String phone(Order order) {
        if (order.getShipment() == null || order.getShipment().getPhoneNumber() == null) return "";
        String digits = order.getShipment().getPhoneNumber().replaceAll("[^0-9]", "");
        return digits.startsWith("84") && digits.length() == 11 ? "0" + digits.substring(2) : digits;
    }

    private static Review review(Order order, List<Order> group, OrderBulkVerification saved) {
        boolean verified = saved != null && fingerprint(group).equals(saved.getBatchKey());
        return new Review(order.getId(), group.stream().mapToInt(BulkOrderReviewService::vehicles).sum(), !verified,
            verified, verified ? saved.getVerifiedBy() : null, verified ? saved.getVerifiedAt() : null);
    }

    private static String fingerprint(List<Order> group) {
        String content = group.stream().sorted(Comparator.comparing(Order::getId))
            .map(order -> order.getId() + ":" + vehicles(order)).collect(Collectors.joining(","));
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
