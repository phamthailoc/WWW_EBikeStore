package com.ebike.config;

import com.ebike.security.filter.JwtAuthenticationFilter;
import com.ebike.common.constants.PermissionConstants;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

    // only ADMIN opens the admin console: OPERATOR, SUPPORT and MAINTENANCE have no permissions, and the console shows every account, the audit log and the prices
    private static final String[] ADMIN_CONSOLE_ROLES = {"ADMIN"};

    private final JwtAuthenticationFilter jwtAuthenticationFilter;


    public SecurityConfiguration(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            // The session only holds the cart and the sign-in is the JWT cookie. Without .none() Spring Security changes the session id on every
            // signed-in request, so two requests sent together with the old id find an empty session and the cart seems to vanish
            // (signing in changes the id once, in AuthController.login).
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .sessionFixation(fixation -> fixation.none()))
            .anonymous(anonymous -> anonymous.authorities(
                PermissionConstants.Guest.PRODUCT_VIEW,
                PermissionConstants.Guest.PRODUCT_SEARCH,
                PermissionConstants.Guest.CATEGORY_VIEW,
                PermissionConstants.Guest.REVIEW_VIEW,
                PermissionConstants.ChatbotManagement.CHATBOT_USE
            ))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/checkout", "/checkout/success").authenticated()
                .requestMatchers("/", "/shop", "/products", "/models", "/bike/**", "/product/**", "/models/**", "/login", "/auth", "/signup", "/lang/*", "/payment/return", "/support", "/warranty", "/compare", "/chatbot", "/sitemap.xml", "/robots.txt", "/css/**", "/js/**", "/images/**", "/favicon.ico").permitAll()
                .requestMatchers("/cart", "/data/**", "/api/v1/cart").permitAll()
                .requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()
                .requestMatchers("/favorites").authenticated()
                .requestMatchers("/customer/**").hasAnyAuthority(PermissionConstants.Customer.PROFILE_VIEW, PermissionConstants.OrderManagement.ORDER_VIEW_ALL)
                .requestMatchers("/manager/**").hasAuthority(PermissionConstants.OrderManagement.ORDER_VIEW_ALL)
                // the staff queues under /admin/... are the /manager/... pages with the Admin menu: same permission as theirs
                .requestMatchers("/admin/warranty", "/admin/test-rides", "/admin/installments", "/admin/stock-receipts").hasAuthority(PermissionConstants.OrderManagement.ORDER_VIEW_ALL)
                .requestMatchers("/admin/**").hasAnyRole(ADMIN_CONSOLE_ROLES)
                .requestMatchers(HttpMethod.POST, "/api/v1/orders/quote").permitAll()
                // V24: the calculator is open to visitors; the answer is only arithmetic on public rates.
                .requestMatchers(HttpMethod.GET, "/api/v1/installments/config", "/api/v1/installments/quote").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/faq").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/support-requests").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/orders/email-verification/send", "/api/v1/orders/email-verification/verify").permitAll()
                .requestMatchers("/api/v1/payments/vnpay/ipn", "/api/v1/payments/vnpay/return").permitAll()
                .requestMatchers(
                    "/api/v1/auth/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/logout",
                    "/api/v1/health/**",
                    "/error"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/products/**").hasAuthority(PermissionConstants.Guest.PRODUCT_VIEW)
                .requestMatchers(HttpMethod.POST, "/api/v1/products/*/reviews").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/v1/reviews/*").hasAnyAuthority(
                    PermissionConstants.Customer.REVIEW_CREATE,
                    PermissionConstants.ProductManagement.REVIEW_MODERATE
                )
                .requestMatchers(HttpMethod.DELETE, "/api/v1/reviews/*").hasAnyAuthority(
                    PermissionConstants.Customer.REVIEW_CREATE,
                    PermissionConstants.ProductManagement.REVIEW_MODERATE
                )
                .requestMatchers(HttpMethod.GET, "/api/v1/showrooms").hasAuthority(PermissionConstants.Guest.PRODUCT_VIEW)
                .requestMatchers(HttpMethod.POST, "/api/v1/chatbot/ask").hasAuthority(PermissionConstants.ChatbotManagement.CHATBOT_USE)
                .requestMatchers(HttpMethod.POST, "/api/v1/chatbot/debug").hasAuthority(PermissionConstants.ChatbotManagement.CHATBOT_CONFIGURE)
                .requestMatchers("/api/v1/auth/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/orders", "/api/v1/orders/*").hasAnyAuthority(
                    PermissionConstants.Customer.ORDER_VIEW_OWN,
                    PermissionConstants.OrderManagement.ORDER_VIEW_ALL
                )
                // V27: the receipt and the warranty card are read by the order's own customer or by the staff (the service checks which); a visitor gets 401.
                .requestMatchers(HttpMethod.GET, "/api/v1/orders/*/receipt", "/api/v1/orders/*/warranty-card").hasAnyAuthority(
                    PermissionConstants.Customer.ORDER_VIEW_OWN,
                    PermissionConstants.OrderManagement.ORDER_VIEW_ALL
                )
                .requestMatchers(HttpMethod.POST, "/api/v1/orders").access(AuthorizationManagers.allOf(
                    AuthenticatedAuthorizationManager.authenticated(),
                    AuthorityAuthorizationManager.hasAuthority(PermissionConstants.Guest.ORDER_CREATE)))
                .requestMatchers(HttpMethod.POST, "/api/v1/orders/guest-orders/link").hasAuthority(PermissionConstants.Customer.ORDER_VIEW_OWN)
                .requestMatchers(HttpMethod.POST, "/api/v1/orders/*/cancellation-request").hasAuthority(PermissionConstants.Customer.ORDER_CANCEL_OWN)
                .requestMatchers(HttpMethod.PATCH, "/api/v1/orders/*/status").hasAuthority(PermissionConstants.OrderManagement.ORDER_UPDATE_STATUS)
                .requestMatchers(HttpMethod.PATCH, "/api/v1/orders/*/items/*").hasAuthority(PermissionConstants.OrderManagement.ORDER_UPDATE_STATUS)
                // V27: sending the hand-over email again messages a customer, so it needs the write permission
                .requestMatchers(HttpMethod.POST, "/api/v1/orders/*/documents/email").hasAuthority(PermissionConstants.OrderManagement.ORDER_UPDATE_STATUS)
                // V24: an application is read by its own customer or by the staff (the service checks which); only the staff decide.
                .requestMatchers(HttpMethod.GET, "/api/v1/installments/orders/*").hasAnyAuthority(
                    PermissionConstants.Customer.ORDER_VIEW_OWN,
                    PermissionConstants.OrderManagement.ORDER_VIEW_ALL
                )
                .requestMatchers(HttpMethod.GET, "/api/v1/installments/mine").hasAuthority(PermissionConstants.Customer.ORDER_VIEW_OWN)
                .requestMatchers(HttpMethod.GET, "/api/v1/favorites").hasAuthority(PermissionConstants.Customer.FAVORITE_VIEW)
                .requestMatchers(HttpMethod.POST, "/api/v1/favorites").hasAuthority(PermissionConstants.Customer.FAVORITE_UPDATE)
                .requestMatchers(HttpMethod.DELETE, "/api/v1/favorites/*").hasAuthority(PermissionConstants.Customer.FAVORITE_UPDATE)
                .requestMatchers(HttpMethod.GET, "/api/v1/warranty/lookup").permitAll()
                .requestMatchers("/api/v1/warranty/**").hasAuthority(PermissionConstants.Customer.PROFILE_VIEW)
                // V22: back-in-stock requests belong to customers; Manager and Admin hold the favourites permission too, so the role decides.
                .requestMatchers(HttpMethod.GET, "/api/v1/stock-alerts").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.POST, "/api/v1/stock-alerts").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/stock-alerts/*").hasRole("CUSTOMER")
                // V23: booking a test ride is for customers; Manager and Admin hold the same permissions, so the role decides (like stock alerts).
                .requestMatchers("/api/v1/test-rides", "/api/v1/test-rides/**").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.GET, "/api/v1/notifications", "/api/v1/notifications/unread-count", "/api/v1/notifications/stream").authenticated()
                .requestMatchers(HttpMethod.PATCH, "/api/v1/notifications/*/read", "/api/v1/notifications/read-all").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/payments/history").hasAnyAuthority(
                    PermissionConstants.Customer.PAYMENT_VIEW_OWN,
                    PermissionConstants.Customer.ORDER_VIEW_OWN,
                    PermissionConstants.OrderManagement.ORDER_VIEW_ALL
                )
                .requestMatchers(HttpMethod.POST, "/api/v1/payments/vnpay/create").access(AuthorizationManagers.allOf(
                    AuthenticatedAuthorizationManager.authenticated(),
                    AuthorityAuthorizationManager.hasAuthority(PermissionConstants.Guest.PAYMENT_CREATE)))
                .requestMatchers(HttpMethod.GET, "/api/v1/users/**").hasAnyAuthority(
                    PermissionConstants.Customer.PROFILE_VIEW,
                    PermissionConstants.UserManagement.USER_VIEW
                )
                // Theme and other display preferences belong to every account, staff included (V4); the service checks ownership.
                .requestMatchers(HttpMethod.PUT, "/api/v1/users/*/preferences").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/users/**").hasAuthority(PermissionConstants.Customer.PROFILE_UPDATE)
                .requestMatchers(HttpMethod.PUT, "/api/v1/users/**").hasAuthority(PermissionConstants.Customer.PROFILE_UPDATE)
                .requestMatchers(HttpMethod.DELETE, "/api/v1/users/**").hasAuthority(PermissionConstants.Customer.PROFILE_UPDATE)
                .requestMatchers(HttpMethod.GET,
                    "/api/v1/admin/overview",
                    "/api/v1/admin/pricing-rules",
                    "/api/v1/admin/promotions",
                    "/api/v1/admin/accounts",
                    "/api/v1/admin/roles",
                    "/api/v1/admin/audit-logs"
                ).hasAnyRole(ADMIN_CONSOLE_ROLES)
                .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/pricing-rules/*").hasAnyRole(ADMIN_CONSOLE_ROLES)
                .requestMatchers(HttpMethod.POST, "/api/v1/admin/promotions").hasAnyRole(ADMIN_CONSOLE_ROLES)
                .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/promotions/*").hasAnyRole(ADMIN_CONSOLE_ROLES)
                // Creating, re-roling, locking and erasing accounts is for ADMIN only; the other console roles may view.
                .requestMatchers(HttpMethod.GET, "/api/v1/admin/accounts/*").hasAnyRole(ADMIN_CONSOLE_ROLES)
                .requestMatchers(HttpMethod.PUT, "/api/v1/admin/accounts/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/admin/accounts").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/accounts/*/role").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/accounts/*/status").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/admin/accounts/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/admin/product-images").hasAuthority(PermissionConstants.ProductManagement.PRODUCT_CREATE)
                .requestMatchers(HttpMethod.GET, "/api/v1/admin/product-images/**").hasAuthority(PermissionConstants.ProductManagement.PRODUCT_UPDATE)
                .requestMatchers(HttpMethod.PUT, "/api/v1/admin/product-images/**").hasAuthority(PermissionConstants.ProductManagement.PRODUCT_UPDATE)
                .requestMatchers(HttpMethod.DELETE, "/api/v1/admin/product-images/**").hasAuthority(PermissionConstants.ProductManagement.PRODUCT_DELETE)
                .requestMatchers("/api/v1/customer/**").hasAnyAuthority(
                    PermissionConstants.Customer.PROFILE_VIEW,
                    PermissionConstants.OrderManagement.ORDER_VIEW_ALL
                )
                // V20: moving a warranty request changes its status and messages the customer, so it needs the write permission, not only the view one.
                .requestMatchers(HttpMethod.PATCH, "/api/v1/manager/warranty-claims/*").hasAuthority(PermissionConstants.OrderManagement.ORDER_UPDATE_STATUS)
                // V23: confirming, closing or cancelling a test ride messages the customer, so it needs the write permission, not only the view one.
                .requestMatchers(HttpMethod.PATCH, "/api/v1/manager/test-rides/*").hasAuthority(PermissionConstants.OrderManagement.ORDER_UPDATE_STATUS)
                // V24: approving or rejecting an instalment application changes the order and messages the customer, so it needs the write permission.
                .requestMatchers(HttpMethod.PATCH, "/api/v1/manager/installments/*").hasAuthority(PermissionConstants.OrderManagement.ORDER_UPDATE_STATUS)
                // V26: stock receipts name the suppliers and add stock, so they need the stock permission (viewing the stock history of a bike only needs the view permission).
                .requestMatchers("/api/v1/manager/stock-receipts", "/api/v1/manager/stock-receipts/**").hasAuthority(PermissionConstants.ProductManagement.PRODUCT_MANAGE_STOCK)
                .requestMatchers("/api/v1/manager/**").hasAuthority(PermissionConstants.OrderManagement.ORDER_VIEW_ALL)
                .requestMatchers("/api/v1/admin/**").hasAuthority(PermissionConstants.AccessControl.PERMISSION_MANAGE)
                .anyRequest().denyAll()
            )
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, exception) -> {
                    if (request.getRequestURI().startsWith("/api/v1/")) {
                        writeJson(request, response, HttpServletResponse.SC_UNAUTHORIZED, "Bạn cần đăng nhập.");
                    } else {
                        String returnTo = request.getRequestURI();
                        if (request.getQueryString() != null) returnTo += "?" + request.getQueryString();
                        response.sendRedirect("/login?returnTo=" + java.net.URLEncoder.encode(returnTo, java.nio.charset.StandardCharsets.UTF_8));
                    }
                })
                .accessDeniedHandler((request, response, exception) -> {
                    if (request.getRequestURI().startsWith("/api/v1/")) {
                        writeJson(request, response, HttpServletResponse.SC_FORBIDDEN,
                            "Bạn không có quyền thực hiện thao tác này.");
                    } else {
                        response.sendError(HttpServletResponse.SC_FORBIDDEN);
                    }
                })
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /** An API error in the language of the request: the device's choice, else the account's language, else Vietnamese (as the pages). */
    private void writeJson(jakarta.servlet.http.HttpServletRequest request, HttpServletResponse response, int status, String vietnamese) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"" + vietnamese + "\"}");
    }
}
