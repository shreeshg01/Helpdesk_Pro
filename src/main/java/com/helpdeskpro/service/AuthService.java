package com.helpdeskpro.service;

import com.helpdeskpro.domain.Role;
import com.helpdeskpro.domain.User;
import com.helpdeskpro.exception.ConflictException;
import com.helpdeskpro.exception.NotFoundException;
import com.helpdeskpro.repository.UserRepository;
import com.helpdeskpro.security.JwtService;
import com.helpdeskpro.web.dto.AuthDtos.AuthResponse;
import com.helpdeskpro.web.dto.AuthDtos.LoginRequest;
import com.helpdeskpro.web.dto.AuthDtos.RegisterRequest;
import com.helpdeskpro.web.dto.UserDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /** Self-registration always creates a plain USER; only an admin can promote someone. */
    public AuthResponse register(RegisterRequest req) {
        String email = normalise(req.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists.");
        }
        User user = users.save(new User(email, req.fullName().trim(), passwordEncoder.encode(req.password()), Role.USER));
        log.info("New user registered: id={} email={}", user.getId(), email);
        return tokenFor(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmailIgnoreCase(normalise(req.email()))
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> {
                    log.warn("Failed login for {}", req.email());
                    return new BadCredentialsException("Wrong email or password");
                });
        return tokenFor(user);
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return users.findById(userId).map(UserDto::from)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private AuthResponse tokenFor(User user) {
        return new AuthResponse(jwtService.issue(user), jwtService.ttlSeconds(), UserDto.from(user));
    }

    private static String normalise(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
