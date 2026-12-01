package com.ebike.service.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ebike.dto.cart.CartLine;
import com.ebike.dto.order.request.OrderCreateItemRequest;
import com.ebike.model.entity.auth.User;
import com.ebike.model.entity.product.Product;
import com.ebike.model.entity.product.ProductVariant;
import com.ebike.model.entity.user.UserCart;
import com.ebike.repository.auth.UserRepository;
import com.ebike.repository.product.ProductRepository;
import com.ebike.repository.user.UserCartRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

class CartServiceTest {
    ProductRepository products = mock(ProductRepository.class);
    UserRepository users = mock(UserRepository.class);
    UserCartRepository carts = mock(UserCartRepository.class);
    Map<Long, UserCart> database = new HashMap<>();
    Map<Long, Product> catalog = new HashMap<>();
    SessionCartService sessions = new SessionCartService(products);
    CartService service = new CartService(sessions, carts, users, new ObjectMapper());
    Authentication alice = new TestingAuthenticationToken("alice", null, "ROLE_CUSTOMER");
    Authentication bob = new TestingAuthenticationToken("bob", null, "ROLE_CUSTOMER");
    MockHttpSession session = new MockHttpSession();

    @BeforeEach
    void fixtures() {
        for (long id = 1; id <= 25; id++) {
            Product product = new Product(); product.setId(id); product.setSlug("bike-" + id);
            for (long variantId : new long[]{id * 10, id * 10 + 1}) {
                ProductVariant variant = new ProductVariant(); variant.setId(variantId); product.getVariants().add(variant);
            }
            catalog.put(id, product);
        }
        when(products.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(catalog.get(call.getArgument(0))));
        when(carts.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(database.get(call.getArgument(0))));
        when(carts.save(any())).thenAnswer(call -> {
            UserCart cart = call.getArgument(0); database.put(cart.getUserId(), cart); return cart;
        });
        when(users.findByUsername(anyString())).thenAnswer(call -> user(call.getArgument(0)));
        when(users.findLockedByUsername(anyString())).thenAnswer(call -> user(call.getArgument(0)));
    }

    private Optional<User> user(String name) {
        if (!List.of("alice", "bob").contains(name)) return Optional.empty();
        User user = new User(); user.setId(name.equals("alice") ? 1L : 2L); user.setUsername(name); return Optional.of(user);
    }

    private CartLine line(long product, Long variant, int quantity) { return new CartLine(product, variant, quantity, "untrusted-slug"); }

    @Test
    void guestCartStaysInSessionAndDoesNotWriteTheDatabase() {
        Authentication anonymous = new AnonymousAuthenticationToken("key", "anonymousUser", List.of(new SimpleGrantedAuthority("product:view")));
        service.replace(session, List.of(line(1, null, 2)), anonymous);
        assertThat(service.read(session, null)).containsExactly(new CartLine(1L, null, 2, "bike-1"));
        assertThat(database).isEmpty();
        assertThat(service.read(new MockHttpSession(), null)).isEmpty();
    }

    @Test
    void signedInCartSurvivesNewSessionsAndIsIsolatedFromOtherAccounts() {
        service.replace(session, List.of(line(1, 10L, 3)), alice);
        session.invalidate();
        assertThat(service.read(null, alice)).containsExactly(new CartLine(1L, 10L, 3, "bike-1"));
        assertThat(service.read(null, bob)).isEmpty();
        service.replace(null, List.of(line(2, null, 1)), bob);
        assertThat(service.read(null, alice)).extracting(CartLine::id).containsExactly(1L);
        service.clear(null, bob);
        assertThat(service.read(null, alice)).hasSize(1);
        assertThat(service.read(null, bob)).isEmpty();
    }

    @Test
    void loginAddsMatchingVariantsAndKeepsOtherLinesThenConsumesGuestCartOnce() {
        service.replace(null, List.of(line(1, 10L, 2), line(2, null, 1)), alice);
        service.replace(session, List.of(line(1, 10L, 3), line(1, 11L, 1)), null);
        assertThat(service.mergeGuestOnLogin(session, "alice")).isNotBlank();
        assertThat(service.read(null, alice)).containsExactly(new CartLine(1L, 10L, 5, "bike-1"), new CartLine(2L, null, 1, "bike-2"), new CartLine(1L, 11L, 1, "bike-1"));
        assertThat(sessions.read(session)).isEmpty();
        assertThat(service.mergeGuestOnLogin(session, "alice")).isNull();
        assertThat(service.read(null, alice).get(0).quantity()).isEqualTo(5);
    }

    @Test
    void mergeLimitsQuantityAcrossColoursAndTellsTheBuyer() {
        service.replace(null, List.of(line(1, 10L, 8)), alice);
        service.replace(session, List.of(line(1, 11L, 7)), null);
        assertThat(service.mergeGuestOnLogin(session, "alice")).contains("10");
        assertThat(service.read(null, alice)).extracting(CartLine::quantity).containsExactly(8, 2);
    }

    @Test
    void mergeKeepsTheExistingTwentyLinesButCanIncreaseAnExistingLine() {
        service.replace(null, IntStream.rangeClosed(1, 20).mapToObj(id -> line(id, null, 1)).toList(), alice);
        service.replace(session, List.of(line(21, null, 1), line(1, null, 1)), null);
        assertThat(service.mergeGuestOnLogin(session, "alice")).contains("20");
        assertThat(service.read(null, alice)).hasSize(20);
        assertThat(service.read(null, alice).get(0).quantity()).isEqualTo(2);
    }

    @Test
    void invalidPutDoesNotReplaceTheStoredCartAndMissingProductsAreDropped() {
        service.replace(null, List.of(line(1, null, 2)), alice);
        assertThatThrownBy(() -> service.replace(null, List.of(line(2, null, 0)), alice)).isInstanceOf(ResponseStatusException.class);
        assertThat(service.read(null, alice)).extracting(CartLine::id).containsExactly(1L);
        catalog.remove(1L);
        assertThat(service.read(null, alice)).isEmpty();
    }

    @Test
    void checkoutRemovesOnlyPurchasedQuantitiesAndColours() {
        service.replace(null, List.of(line(1, 10L, 4), line(1, 11L, 2), line(2, null, 1)), alice);
        service.removePurchased(null, List.of(new OrderCreateItemRequest(1L, 2, 10L)), alice);
        assertThat(service.read(null, alice)).extracting(CartLine::quantity).containsExactly(2, 2, 1);
        service.removePurchased(null, List.of(new OrderCreateItemRequest(1L, 2, 10L)), alice);
        assertThat(service.read(null, alice)).extracting(CartLine::variantId).containsExactly(11L, null);
    }

    @Test
    void guestSessionIsNotClearedUntilTheMergeTransactionCommits() {
        service.replace(session, List.of(line(1, null, 1)), null);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.mergeGuestOnLogin(session, "alice");
            assertThat(sessions.read(session)).hasSize(1);
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            assertThat(sessions.read(session)).isEmpty();
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test
    void guestCheckoutWaitsForCommitAndRollbackKeepsTheCart() {
        service.replace(session, List.of(line(1, null, 2)), null);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.removePurchased(session, List.of(new OrderCreateItemRequest(1L, 1, null)), null);
            assertThat(sessions.read(session).get(0).quantity()).isEqualTo(2);
            // A rollback never invokes afterCommit.
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
        assertThat(sessions.read(session).get(0).quantity()).isEqualTo(2);
    }

    @Test
    void concurrentLoginDoesNotMergeTheSameGuestSnapshotTwice() {
        service.replace(session, List.of(line(1, null, 2)), null);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.mergeGuestOnLogin(session, "alice");
            assertThat(service.mergeGuestOnLogin(session, "alice")).isNull();
            assertThat(service.read(null, alice).get(0).quantity()).isEqualTo(2);
            // An item added by a guest request already in flight must survive the committed merge.
            service.replace(session, List.of(line(1, null, 3)), null);
            var synchronizations = TransactionSynchronizationManager.getSynchronizations();
            synchronizations.forEach(TransactionSynchronization::afterCommit);
            synchronizations.forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
            assertThat(sessions.read(session).get(0).quantity()).isEqualTo(1);
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test
    void failedMergeReleasesTheClaimAndPreservesTheGuestCart() {
        service.replace(session, List.of(line(1, null, 1)), null);
        assertThatThrownBy(() -> service.mergeGuestOnLogin(session, "unknown")).isInstanceOf(ResponseStatusException.class);
        assertThat(sessions.read(session)).hasSize(1);
        assertThat(service.mergeGuestOnLogin(session, "alice")).isNotBlank();
    }
}
