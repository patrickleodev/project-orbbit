package com.orbbit.account;

import java.time.Instant;

public record PublicProfile(String username, String displayName, String bio, String avatarColor, Instant createdAt) {
    public static PublicProfile from(UserProfileEntity profile) {
        return new PublicProfile(
                profile.getUsername(),
                profile.getDisplayName(),
                profile.getBio(),
                profile.getAvatarColor(),
                profile.getCreatedAt()
        );
    }
}
