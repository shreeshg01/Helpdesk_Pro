package com.helpdeskpro.service;

import com.helpdeskpro.domain.Role;
import com.helpdeskpro.domain.User;
import com.helpdeskpro.exception.ConflictException;
import com.helpdeskpro.exception.NotFoundException;
import com.helpdeskpro.repository.UserRepository;
import com.helpdeskpro.security.AuthUser;
import com.helpdeskpro.web.dto.UserDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;

@Service
@Transactional
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<UserDto> staff() {
        return users.findByRoleInOrderByFullNameAsc(EnumSet.of(Role.AGENT, Role.ADMIN))
                .stream().map(UserDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<UserDto> all() {
        return users.findAllByOrderByCreatedAtAsc().stream().map(UserDto::from).toList();
    }

    public UserDto changeRole(AuthUser admin, Long userId, Role newRole) {
        if (admin.id().equals(userId)) {
            throw new ConflictException("You can't change your own role. Ask another admin.");
        }
        User user = users.findById(userId).orElseThrow(() -> new NotFoundException("User #" + userId + " not found"));
        log.info("Admin {} changed role of user {} from {} to {}", admin.email(), user.getEmail(), user.getRole(), newRole);
        user.setRole(newRole);
        return UserDto.from(user);
    }
}
