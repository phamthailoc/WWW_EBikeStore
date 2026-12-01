package com.ebike.controller.web;

import com.ebike.model.entity.user.UserPreference;
import com.ebike.repository.auth.UserRepository;
import com.ebike.repository.user.UserPreferenceRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Gives every page the signed-in customer's saved theme ("system", "light" or "dark") as {@code userTheme}, so the page
 * renders in that theme from the first paint. Null for visitors, whose choice lives in their browser (see theme.js).
 */
@ControllerAdvice(annotations = org.springframework.stereotype.Controller.class)
public class ThemeModelAdvice {
    private final UserRepository users;
    private final UserPreferenceRepository preferences;

    public ThemeModelAdvice(UserRepository users, UserPreferenceRepository preferences) {
        this.users = users;
        this.preferences = preferences;
    }

    @ModelAttribute("userTheme")
    public String userTheme() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return users.findByUsername(authentication.getName())
            .or(() -> users.findByEmail(authentication.getName()))
            .map(user -> preferences.findByUserId(user.getId()).map(UserPreference::getTheme).orElse("system"))
            .map(ThemeModelAdvice::normalize)
            .orElse(null);
    }

    /** Where the signed-in person's own workspace is ("/admin", "/manager" or "/customer"); null for visitors. The header shows it instead of the sign-in links. */
    @ModelAttribute("accountHome")
    public String accountHome() {
        return homeOf(SecurityContextHolder.getContext().getAuthentication());
    }

    @ModelAttribute("accountDisplayName")
    public String accountDisplayName() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (homeOf(authentication) == null) return null;
        return users.findByUsername(authentication.getName())
            .or(() -> users.findByEmail(authentication.getName()))
            .map(user -> java.util.stream.Stream.of(user.getFirstName(), user.getLastName())
                .filter(value -> value != null && !value.isBlank()).collect(java.util.stream.Collectors.joining(" ")))
            .filter(name -> !name.isBlank()).orElse(authentication.getName());
    }

    static String homeOf(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) return null;
        boolean admin = authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        boolean manager = authentication.getAuthorities().stream().anyMatch(a -> "ROLE_MANAGER".equals(a.getAuthority()));
        boolean customer = authentication.getAuthorities().stream().anyMatch(a -> "ROLE_CUSTOMER".equals(a.getAuthority()));
        // the same order as the sign-in page; a staff role without CUSTOMER would get 403 on /customer, so it goes to the home page
        return admin ? "/admin" : manager ? "/manager" : customer ? "/customer" : "/";
    }

    private static String normalize(String theme) {
        return "light".equals(theme) || "dark".equals(theme) ? theme : "system";
    }
}
