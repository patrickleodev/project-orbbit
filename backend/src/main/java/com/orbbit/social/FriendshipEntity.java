package com.orbbit.social;

import com.orbbit.account.UserProfileEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "friendships")
public class FriendshipEntity {
    public enum Status {
        PENDING,
        ACCEPTED
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "first_profile_id", nullable = false)
    private UserProfileEntity firstProfile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "second_profile_id", nullable = false)
    private UserProfileEntity secondProfile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by_id", nullable = false)
    private UserProfileEntity requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FriendshipEntity() {
    }

    public FriendshipEntity(UserProfileEntity firstProfile, UserProfileEntity secondProfile,
                            UserProfileEntity requestedBy) {
        this.id = UUID.randomUUID();
        this.firstProfile = firstProfile;
        this.secondProfile = secondProfile;
        this.requestedBy = requestedBy;
        this.status = Status.PENDING;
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

    public UserProfileEntity getFirstProfile() {
        return firstProfile;
    }

    public UserProfileEntity getSecondProfile() {
        return secondProfile;
    }

    public UserProfileEntity getRequestedBy() {
        return requestedBy;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UserProfileEntity getOtherProfile(UUID profileId) {
        return firstProfile.getId().equals(profileId) ? secondProfile : firstProfile;
    }

    public void accept() {
        status = Status.ACCEPTED;
    }
}
