package com.socialapp.user;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class InitialAdminBootstrap implements ApplicationRunner {
    private final UserRepository users;

    public InitialAdminBootstrap(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        users.findByUsernameIgnoreCase("munio").ifPresent(munio -> {
            if (users.countByRole(UserRole.ADMIN) == 0) {
                munio.setRole(UserRole.ADMIN);
            }
        });
    }
}
