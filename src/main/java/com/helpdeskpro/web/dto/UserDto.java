package com.helpdeskpro.web.dto;

import com.helpdeskpro.domain.Role;
import com.helpdeskpro.domain.User;

import java.time.Instant;

public record UserDto(Long id, String email, String fullName, Role role, Instant createdAt) {

    public static UserDto from(User u) {
        return u == null ? null : new UserDto(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getCreatedAt());
    }
}
