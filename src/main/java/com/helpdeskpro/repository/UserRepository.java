package com.helpdeskpro.repository;

import com.helpdeskpro.domain.Role;
import com.helpdeskpro.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByRoleInOrderByFullNameAsc(Collection<Role> roles);

    List<User> findAllByOrderByCreatedAtAsc();

    long countByRole(Role role);
}
