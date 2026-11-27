package com.socialapp.user;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class UserService implements UserDetailsService {
    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserAccount loadUserByUsername(String username) throws UsernameNotFoundException {
        var normalized = username.toLowerCase(Locale.ROOT);
        return users.findByUsernameIgnoreCase(normalized)
                .or(() -> users.findByEmailIgnoreCase(normalized))
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }

    public UserAccount requireByUsername(String username) {
        return loadUserByUsername(username);
    }
}
