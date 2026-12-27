package com.helpdeskpro.web.dto;

import com.helpdeskpro.domain.Role;
import jakarta.validation.constraints.NotNull;

public record RoleChangeRequest(@NotNull Role role) { }
