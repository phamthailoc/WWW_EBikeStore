package com.ebike.controller.cart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ebike.service.cart.CartService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

/** The cart endpoint refuses a body that is too big or not a cart before anything is kept. */
class CartControllerTest {
    CartService service = mock(CartService.class);
    CartController controller = new CartController(service, new ObjectMapper());

    private MockHttpServletRequest put(String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/v1/cart");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    @Test void aSmallCartIsPassedOn() throws Exception {
        MockHttpServletRequest request = put("[{\"id\":1,\"variantId\":null,\"quantity\":2}]");
        controller.replace(request, null);
        verify(service).replace(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test void anOldTabCannotWriteIntoAnotherSignedInAccountsCart() {
        var authentication = new org.springframework.security.authentication.TestingAuthenticationToken("bob", null, "ROLE_CUSTOMER");
        MockHttpServletRequest request = put("[]");
        request.addHeader("X-Cart-Owner", "user:alice");
        var error = assertThrows(ResponseStatusException.class, () -> controller.replace(request, authentication));
        assertEquals(409, error.getStatusCode().value());
        verify(service, never()).replace(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test void accountPutDoesNotCreateAnHttpSession() throws Exception {
        var authentication = new org.springframework.security.authentication.TestingAuthenticationToken("alice", null, "ROLE_CUSTOMER");
        MockHttpServletRequest request = put("[]");
        controller.replace(request, authentication);
        assertEquals(null, request.getSession(false));
    }

    @Test void aBodyOverEightKilobytesIsRefusedWithoutParsing() {
        String big = "[" + "{\"id\":1,\"quantity\":1,\"slug\":\"" + "x".repeat(9000) + "\"}" + "]";
        var ex = assertThrows(ResponseStatusException.class, () -> controller.replace(put(big), null));
        assertEquals(413, ex.getStatusCode().value());
        verify(service, never()).replace(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test void somethingThatIsNotACartIsABadRequest() {
        var ex = assertThrows(ResponseStatusException.class, () -> controller.replace(put("{\"not\":\"a list\"}"), null));
        assertEquals(400, ex.getStatusCode().value());
    }

    @Test void anEmptyBodyOrJsonNullIsABadRequest() {
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> controller.replace(put(""), null)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> controller.replace(put("null"), null)).getStatusCode().value());
    }

    @Test void exactlyEightKilobytesIsAcceptedAndOneMoreByteIsNot() throws Exception {
        String head = "[{\"id\":1,\"quantity\":1,\"slug\":\"";
        String tail = "\"}]";
        String exact = head + "x".repeat(8192 - head.length() - tail.length()) + tail;
        assertEquals(8192, exact.getBytes(StandardCharsets.UTF_8).length);
        controller.replace(put(exact), null);
        var ex = assertThrows(ResponseStatusException.class, () -> controller.replace(put(exact + " "), null));
        assertEquals(413, ex.getStatusCode().value());
    }
}
