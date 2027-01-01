package com.orbbit.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "account_profiles")
public class UserProfileEntity {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 24)
    private String username;

    @Column(name = "display_name", nullable = false, length = 32)
    private String displayName;

    @Column(nullable = false, length = 240)
    private String bio;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "avatar_color", nullable = false, length = 7)
    private String avatarColor;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected UserProfileEntity() {
    }

    public UserProfileEntity(String username, String displayName, String bio, String passwordHash,
                             String avatarColor) {
        this.id = UUID.randomUUID();
        this.username = username;
        this.displayName = displayName;
        this.bio = bio;
        this.passwordHash = passwordHash;
        this.avatarColor = avatarColor;
    }

    @PrePersist
    void setCreatedAt() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getBio() {
        return bio;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getAvatarColor() {
        return avatarColor;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void updateProfile(String displayName, String bio) {
        this.displayName = displayName;
        this.bio = bio;
    }
}
