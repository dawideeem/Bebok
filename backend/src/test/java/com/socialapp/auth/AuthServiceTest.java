package com.socialapp.auth;

import com.socialapp.notifications.UserNotificationService;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final UserNotificationService notifications = mock(UserNotificationService.class);
    private final RefreshSessionService refreshSessions = mock(RefreshSessionService.class);
    private final AuthService service = new AuthService(users, passwordEncoder, authenticationManager, notifications, refreshSessions);

    @Test
    void normalizesAccountIdentifiersWhenRegistering() {
        var savedUser = mock(UserAccount.class);
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        when(users.save(any(UserAccount.class))).thenReturn(savedUser);

        assertEquals(savedUser, service.register(
                new RegisterRequest("Ada_User", "ADA@example.com", "password123", "Ada")));
        verify(users).existsByUsernameIgnoreCase("Ada_User");
        verify(users).existsByEmailIgnoreCase("ADA@example.com");
        verify(notifications).notifyNewUser(savedUser);
    }

    @Test
    void acceptsEmailAsLoginIdentifier() {
        var user = mock(UserAccount.class);
        when(users.findByUsernameIgnoreCase("ada@example.com")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));

        assertEquals(user, service.login(new LoginRequest("ADA@example.com", "password123")));
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void rejectsBcryptPasswordsLongerThan72Utf8Bytes() {
        var password = "😀".repeat(19);

        assertThrows(IllegalArgumentException.class,
                () -> service.register(new RegisterRequest("ada_user", "ada@example.com", password, "Ada")));
    }

    @Test
    void administratorPasswordResetRevokesRefreshSessions() {
        var administrator = mock(UserAccount.class);
        var target = mock(UserAccount.class);
        when(administrator.isAdmin()).thenReturn(true);
        when(administrator.getPassword()).thenReturn("old-hash");
        when(passwordEncoder.matches("adminpass", "old-hash")).thenReturn(true);
        when(users.findById(7L)).thenReturn(Optional.of(target));

        service.resetPasswordByAdmin(administrator, 7L, "adminpass", "newpassword");

        verify(refreshSessions).revokeAll(target);
    }
}
