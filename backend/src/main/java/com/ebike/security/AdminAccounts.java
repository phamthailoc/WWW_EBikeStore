package com.ebike.security;

import com.ebike.model.entity.auth.Role;
import com.ebike.model.entity.auth.User;
import org.springframework.security.core.Authentication;

/** One place that says what an "administrator" is: the ADMIN and SUPER_ADMIN roles. */
public final class AdminAccounts {
    private AdminAccounts() {
    }

    /** The signed-in caller holds an administrator role. */
    public static boolean isAdministrator(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
            .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
    }

    /** The account holds an administrator role (even if it also holds CUSTOMER). */
    public static boolean hasAdminRole(User user) {
        return user != null && user.getRoles() != null && user.getRoles().stream()
            .map(Role::getName)
            .anyMatch(name -> "ADMIN".equals(name) || "SUPER_ADMIN".equals(name));
    }
}
