package com.orbbit.room;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "table_images")
public class TableImageEntity {
    @Id
    private UUID id;

    @Column(name = "room_id", nullable = false, length = 64)
    private String roomId;

    @Column(name = "table_id", nullable = false, length = 64)
    private String tableId;

    @Column(name = "file_name", nullable = false, length = 120)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 32)
    private String contentType;

    @Column(nullable = false, columnDefinition = "BYTEA")
    private byte[] content;

    @Column(name = "created_by", length = 24)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TableImageEntity() {
    }

    public TableImageEntity(String roomId, String tableId, String fileName, String contentType,
                            byte[] content, String createdBy) {
        this.id = UUID.randomUUID();
        this.roomId = roomId;
        this.tableId = tableId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.content = content;
        this.createdBy = createdBy;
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

    public String getRoomId() {
        return roomId;
    }

    public String getTableId() {
        return tableId;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public byte[] getContent() {
        return content;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
