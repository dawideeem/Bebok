package com.socialapp.auth;

import com.socialapp.notifications.UserNotificationService;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService {
    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final UserNotificationService notifications;
    private final RefreshSessionService refreshSessions;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, UserNotificationService notifications,
                       RefreshSessionService refreshSessions) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.notifications = notifications;
        this.refreshSessions = refreshSessions;
    }

    @Transactional
    public UserAccount register(RegisterRequest request) {
        validateBcryptPasswordLength(request.password());
        if (users.existsByUsernameIgnoreCase(request.username())) {
            throw new IllegalArgumentException(
                    "Nazwa użytkownika \"" + request.username() + "\" jest już zajęta");
        }
        if (users.existsByEmailIgnoreCase(request.email())) {
            throw new IllegalArgumentException("Adres e-mail jest już używany");
        }
        var newUser = users.save(new UserAccount(
                request.username().toLowerCase(Locale.ROOT),
                request.email().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(request.password()),
                request.displayName() == null || request.displayName().isBlank()
                        ? request.username() : request.displayName().trim()));
        notifications.notifyNewUser(newUser);
        return newUser;
    }

    public UserAccount login(LoginRequest request) {
        validateBcryptPasswordLength(request.password());
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username().toLowerCase(Locale.ROOT), request.password()));
        var identifier = request.username().toLowerCase(Locale.ROOT);
        return users.findByUsernameIgnoreCase(identifier)
                .or(() -> users.findByEmailIgnoreCase(identifier))
                .orElseThrow(() -> new IllegalArgumentException("Nieprawidłowy e-mail lub hasło"));
    }

    @Transactional
    public UserAccount updateAccount(UserAccount user, UpdateAccountRequest request) {
        validateCurrentPassword(user, request.currentPassword());
        var username = request.username().trim().toLowerCase(Locale.ROOT);
        var email = request.email().trim().toLowerCase(Locale.ROOT);

        if (!username.equals(user.getUsername()) && users.existsByUsernameIgnoreCase(username)) {
            throw new IllegalArgumentException("Ta nazwa użytkownika jest już zajęta");
        }
        if (!email.equals(user.getEmail()) && users.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Ten adres e-mail jest już używany");
        }

        user.setUsername(username);
        user.setEmail(email);
        return users.save(user);
    }

    @Transactional
    public UserAccount changePassword(UserAccount user, ChangePasswordRequest request) {
        validateCurrentPassword(user, request.currentPassword());
        validateBcryptPasswordLength(request.newPassword());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        return users.save(user);
    }

    @Transactional
    public void resetPasswordByAdmin(
            UserAccount administrator, Long userId, String currentPassword, String newPassword) {
        if (!administrator.isAdmin()) {
            throw new IllegalArgumentException("Ta operacja jest dostępna tylko dla administratora");
        }
        validateCurrentPassword(administrator, currentPassword);
        var target = users.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
        if (target.isAdmin()) {
            throw new IllegalArgumentException("Nie można zmienić hasła administratora w tym panelu");
        }
        validateBcryptPasswordLength(newPassword);
        target.setPasswordHash(passwordEncoder.encode(newPassword));
        users.save(target);
        refreshSessions.revokeAll(target);
        logger.info("Administrator {} reset password for user {}", administrator.getId(), target.getId());
    }

    private void validateCurrentPassword(UserAccount user, String currentPassword) {
        validateBcryptPasswordLength(currentPassword);
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("Bieżące hasło jest nieprawidłowe");
        }
    }

    private void validateBcryptPasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Hasło może zawierać maksymalnie 72 bajty UTF-8");
        }
    }
}
