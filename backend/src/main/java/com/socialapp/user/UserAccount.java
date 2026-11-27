package com.socialapp.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Entity
@Table(name = "users")
public class UserAccount implements UserDetails {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String username;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 60)
    private String displayName;

    @Column(length = 500)
    private String bio = "";

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private PresenceStatus availability = PresenceStatus.AVAILABLE;

    @Enumerated(EnumType.STRING)
    @Column(name = "user_role", length = 16)
    private UserRole role = UserRole.USER;

    @Column(length = 30)
    private String customStatus = "";

    private String photoPath;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected UserAccount() {
    }

    public UserAccount(String username, String email, String passwordHash, String displayName) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public String getBio() { return bio; }
    public PresenceStatus getAvailability() {
        return availability == null ? PresenceStatus.AVAILABLE : availability;
    }
    public UserRole getRole() { return role == null ? UserRole.USER : role; }
    public boolean isAdmin() { return getRole() == UserRole.ADMIN; }
    public String getCustomStatus() { return customStatus == null ? "" : customStatus; }
    public String getPhotoPath() { return photoPath; }
    public Instant getCreatedAt() { return createdAt; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setUsername(String username) { this.username = username; }
    public void setEmail(String email) { this.email = email; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setBio(String bio) { this.bio = bio; }
    public void setAvailability(PresenceStatus availability) { this.availability = availability; }
    public void setRole(UserRole role) { this.role = role; }
    public void setCustomStatus(String customStatus) { this.customStatus = customStatus; }
    public void setPhotoPath(String photoPath) { this.photoPath = photoPath; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + getRole().name()));
    }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return true; }
}
