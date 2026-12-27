package com.helpdeskpro.web;

import com.helpdeskpro.security.AuthUser;
import com.helpdeskpro.service.UserService;
import com.helpdeskpro.web.dto.RoleChangeRequest;
import com.helpdeskpro.web.dto.UserDto;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** Agents and admins: who tickets can be assigned to. */
    @GetMapping("/staff")
    @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
    public List<UserDto> staff() {
        return userService.staff();
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserDto> all() {
        return userService.all();
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public UserDto changeRole(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                              @Valid @RequestBody RoleChangeRequest request) {
        return userService.changeRole(me, id, request.role());
    }
}
