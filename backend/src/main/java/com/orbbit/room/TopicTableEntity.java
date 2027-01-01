package com.orbbit.room;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "topic_tables")
public class TopicTableEntity {
    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "room_id", nullable = false, length = 64)
    private String roomId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 240)
    private String description;

    @Column(nullable = false)
    private double x;

    @Column(nullable = false)
    private double y;

    protected TopicTableEntity() {
    }

    public TopicTableEntity(String id, String roomId, String name, String description, double x, double y) {
        this.id = id;
        this.roomId = roomId;
        this.name = name;
        this.description = description;
        this.x = x;
        this.y = y;
    }

    public String getId() {
        return id;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }
}
