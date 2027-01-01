package com.orbbit.room;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "table_chat_messages")
public class TableChatMessageEntity {
    @Id
    private UUID id;

    @Column(name = "room_id", nullable = false, length = 64)
    private String roomId;

    @Column(name = "table_id", nullable = false, length = 64)
    private String tableId;

    @Column(name = "client_id", nullable = false, length = 64)
    private String clientId;

    @Column(name = "profile_username", length = 24)
    private String profileUsername;

    @Column(name = "display_name", nullable = false, length = 32)
    private String displayName;

    @Column(nullable = false, length = 500)
    private String content;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    protected TableChatMessageEntity() {
    }

    public TableChatMessageEntity(String roomId, String tableId, String clientId, String profileUsername,
                                  String displayName, String content) {
        this.id = UUID.randomUUID();
        this.roomId = roomId;
        this.tableId = tableId;
        this.clientId = clientId;
        this.profileUsername = profileUsername;
        this.displayName = displayName;
        this.content = content;
    }

    @PrePersist
    void setSentAt() {
        if (sentAt == null) {
            sentAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getTableId() {
        return tableId;
    }

    public String getClientId() {
        return clientId;
    }

    public String getProfileUsername() {
        return profileUsername;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getContent() {
        return content;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public ChatMessage toMessage() {
        return new ChatMessage(
                id.toString(), clientId, displayName, profileUsername, content, sentAt
        );
    }
}
