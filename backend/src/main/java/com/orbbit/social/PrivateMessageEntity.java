package com.orbbit.social;

import com.orbbit.account.UserProfileEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "private_messages")
public class PrivateMessageEntity {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private UserProfileEntity sender;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private UserProfileEntity recipient;

    @Column(nullable = false, length = 500)
    private String content;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    protected PrivateMessageEntity() {
    }

    public PrivateMessageEntity(UserProfileEntity sender, UserProfileEntity recipient, String content) {
        this.id = UUID.randomUUID();
        this.sender = sender;
        this.recipient = recipient;
        this.content = content;
    }

    @PrePersist
    void setSentAt() {
        if (sentAt == null) {
            sentAt = Instant.now();
        }
    }

    public PrivateMessage toMessage() {
        return new PrivateMessage(
                id,
                sender.getUsername(),
                sender.getDisplayName(),
                recipient.getUsername(),
                content,
                sentAt
        );
    }
}
