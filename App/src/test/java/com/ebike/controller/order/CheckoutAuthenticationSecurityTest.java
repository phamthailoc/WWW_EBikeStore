package com.ebike.controller.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.ebike.config.SecurityConfiguration;
import com.ebike.security.filter.JwtAuthenticationFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** Real security chain; only authentication input and endpoint implementations are replaced. */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = CheckoutAuthenticationSecurityTest.TestConfiguration.class)
class CheckoutAuthenticationSecurityTest {
    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import(SecurityConfiguration.class)
    static class TestConfiguration {
        @Bean JwtAuthenticationFilter jwtAuthenticationFilter() { return new HeaderAuthenticationFilter(); }
        @Bean Endpoints endpoints() { return new Endpoints(); }
    }

    static class HeaderAuthenticationFilter extends JwtAuthenticationFilter {
        HeaderAuthenticationFilter() { super(null, null, null); }
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
            String header = request.getHeader("X-Test-Authorities");
            if (header != null) {
                var authorities = Arrays.stream(header.split(",")).map(SimpleGrantedAuthority::new).toList();
                Authentication auth = "true".equals(request.getHeader("X-Test-Anonymous"))
                    ? new AnonymousAuthenticationToken("test", "anonymousUser", authorities)
                    : new UsernamePasswordAuthenticationToken("alice", "unused", authorities);
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
            chain.doFilter(request, response);
        }
    }

    @RestController
    static class Endpoints {
        @GetMapping({"/products", "/product/bike", "/cart", "/checkout", "/checkout/success", "/payment/return",
            "/api/v1/payments/vnpay/ipn", "/api/v1/payments/vnpay/return"})
        Map<String, String> page() { return Map.of("status", "ok"); }
        @PostMapping({"/api/v1/orders", "/api/v1/payments/vnpay/create"})
        Map<String, String> create(Authentication auth) { return Map.of("owner", auth.getName()); }
        @PostMapping("/api/v1/orders/quote")
        Map<String, String> quote() { return Map.of("status", "ok"); }
    }

    @Autowired WebApplicationContext context;
    MockMvc mvc;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(context.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/products", "/product/bike", "/cart"})
    void visitorsCanBrowseAndUseTheCart(String path) throws Exception {
        assertEquals(200, mvc.perform(get(path)).andReturn().getResponse().getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/checkout", "/checkout/success"})
    void checkoutPagesRequireSignIn(String path) throws Exception {
        var response = mvc.perform(get(path)).andReturn().getResponse();
        assertEquals(302, response.getStatus());
        assertEquals("/login?returnTo=" + java.net.URLEncoder.encode(path, java.nio.charset.StandardCharsets.UTF_8), response.getRedirectedUrl());
    }

    @Test void buyNowKeepsItsQueryAfterLoginRedirect() throws Exception {
        var response = mvc.perform(get("/checkout?buyNow=1")).andReturn().getResponse();
        assertEquals(302, response.getStatus());
        assertEquals("/login?returnTo=%2Fcheckout%3FbuyNow%3D1", response.getRedirectedUrl());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/orders", "/api/v1/payments/vnpay/create"})
    void guestCannotBypassCheckoutThroughTheApi(String path) throws Exception {
        assertEquals(401, mvc.perform(post(path)).andReturn().getResponse().getStatus());
    }

    @Test void anonymousOrderAuthorityStillCannotCreateAnOrder() throws Exception {
        assertEquals(401, mvc.perform(post("/api/v1/orders").header("X-Test-Authorities", "order:create")
            .header("X-Test-Anonymous", "true")).andReturn().getResponse().getStatus());
    }

    @Test void signedInOrderAuthorityReachesTheEndpointAsTheOwner() throws Exception {
        var response = mvc.perform(post("/api/v1/orders").header("X-Test-Authorities", "order:create")).andReturn().getResponse();
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("alice"));
    }

    @Test void authenticatedUsersStillNeedTheOrderPermission() throws Exception {
        assertEquals(403, mvc.perform(post("/api/v1/orders").header("X-Test-Authorities", "profile:view")).andReturn().getResponse().getStatus());
    }

    @Test void signedInCustomersCanOpenCheckout() throws Exception {
        assertEquals(200, mvc.perform(get("/checkout").header("X-Test-Authorities", "order:create")).andReturn().getResponse().getStatus());
    }

    @Test void quotesRemainPublic() throws Exception {
        assertEquals(200, mvc.perform(post("/api/v1/orders/quote")).andReturn().getResponse().getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/payment/return", "/api/v1/payments/vnpay/ipn", "/api/v1/payments/vnpay/return"})
    void paymentCallbacksRemainPublic(String path) throws Exception {
        assertEquals(200, mvc.perform(get(path)).andReturn().getResponse().getStatus());
    }

    @Test void signedInPaymentAuthorityCanCreatePayment() throws Exception {
        assertEquals(200, mvc.perform(post("/api/v1/payments/vnpay/create").header("X-Test-Authorities", "payment:create"))
            .andReturn().getResponse().getStatus());
    }
}
