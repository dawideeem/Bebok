package com.socialapp.user;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InitialAdminBootstrapTest {
    private final UserRepository users = mock(UserRepository.class);
    private final InitialAdminBootstrap bootstrap = new InitialAdminBootstrap(users);

    @Test
    void promotesMunioWhenNoAdministratorExists() {
        var munio = new UserAccount("munio", "munio@example.test", "hash", "Munio");
        when(users.findByUsernameIgnoreCase("munio")).thenReturn(Optional.of(munio));
        when(users.countByRole(UserRole.ADMIN)).thenReturn(0L);

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        assertEquals(UserRole.ADMIN, munio.getRole());
    }

    @Test
    void doesNotPromoteMunioWhenAnAdministratorAlreadyExists() {
        var munio = new UserAccount("munio", "munio@example.test", "hash", "Munio");
        when(users.findByUsernameIgnoreCase("munio")).thenReturn(Optional.of(munio));
        when(users.countByRole(UserRole.ADMIN)).thenReturn(1L);

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        assertEquals(UserRole.USER, munio.getRole());
    }
}
