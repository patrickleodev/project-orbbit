package com.orbbit.room;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "room_avatars")
public class RoomAvatarEntity {
    @Id
    @Column(name = "session_id", length = 64)
    private String sessionId;

    @Column(name = "client_id", nullable = false, length = 64)
    private String clientId;

    @Column(name = "room_id", nullable = false, length = 64)
    private String roomId;

    @Column(name = "seated_table_id", length = 64)
    private String seatedTableId;

    @Column(name = "profile_username", length = 24)
    private String profileUsername;

    @Column(name = "display_name", nullable = false, length = 32)
    private String displayName;

    @Column(nullable = false, length = 7)
    private String color;

    @Column(nullable = false)
    private double x;

    @Column(nullable = false)
    private double y;

    protected RoomAvatarEntity() {
    }

    public RoomAvatarEntity(String sessionId, String clientId, String roomId, String displayName,
                            String color, double x, double y) {
        this(sessionId, clientId, roomId, null, displayName, color, x, y);
    }

    public RoomAvatarEntity(String sessionId, String clientId, String roomId, String seatedTableId,
                            String displayName, String color, double x, double y) {
        this(sessionId, clientId, roomId, seatedTableId, null, displayName, color, x, y);
    }

    public RoomAvatarEntity(String sessionId, String clientId, String roomId, String seatedTableId,
                            String profileUsername, String displayName, String color, double x, double y) {
        this.sessionId = sessionId;
        this.clientId = clientId;
        this.roomId = roomId;
        this.seatedTableId = seatedTableId;
        this.profileUsername = profileUsername;
        this.displayName = displayName;
        this.color = color;
        this.x = x;
        this.y = y;
    }

    public String getSessionId() {
        return sessionId;
    }

    public String getClientId() {
        return clientId;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getSeatedTableId() {
        return seatedTableId;
    }

    public String getProfileUsername() {
        return profileUsername;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getColor() {
        return color;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }
}
