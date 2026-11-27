package com.socialapp.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByUsernameIgnoreCase(String username);
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    long countByRole(UserRole role);
    List<UserAccount> findAllByOrderByUsernameAsc();
    List<UserAccount> findAllByIdNot(Long id);
    List<UserAccount> findTop100ByOrderByCreatedAtDesc();
    List<UserAccount> findTop20ByUsernameContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(
            String username, String displayName);
}
