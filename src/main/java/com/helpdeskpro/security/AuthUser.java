package com.helpdeskpro.security;

import com.helpdeskpro.domain.Role;
import com.helpdeskpro.domain.User;

/**
 * The logged-in user, as seen by controllers via {@code @AuthenticationPrincipal}.
 * A small immutable snapshot, so controllers never hold JPA entities.
 */
public record AuthUser(Long id, String email, String fullName, Role role) {

    public static AuthUser from(User user) {
        return new AuthUser(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    public boolean isStaff() { return role.isStaff(); }

    public boolean isAdmin() { return role == Role.ADMIN; }
}
