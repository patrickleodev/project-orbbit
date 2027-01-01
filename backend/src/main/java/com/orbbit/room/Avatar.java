package com.orbbit.room;

import java.util.Objects;

public class Avatar {
    private final String id;
    private final String clientId;
    private final String displayName;
    private final String color;
    private final double x;
    private final double y;
    private final String seatedTableId;
    private final String profileUsername;

    public Avatar(String id, String clientId, String displayName, String color, double x, double y) {
        this(id, clientId, displayName, color, x, y, null);
    }

    public Avatar(String id, String clientId, String displayName, String color, double x, double y,
                  String seatedTableId) {
        this(id, clientId, displayName, color, x, y, seatedTableId, null);
    }

    public Avatar(String id, String clientId, String displayName, String color, double x, double y,
                  String seatedTableId, String profileUsername) {
        this.id = id;
        this.clientId = clientId;
        this.displayName = displayName;
        this.color = color;
        this.x = x;
        this.y = y;
        this.seatedTableId = seatedTableId;
        this.profileUsername = profileUsername;
    }

    public String getId() {
        return id;
    }

    public String getClientId() {
        return clientId;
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

    public String getSeatedTableId() {
        return seatedTableId;
    }

    public String getProfileUsername() {
        return profileUsername;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Avatar)) {
            return false;
        }
        Avatar avatar = (Avatar) other;
        return Double.compare(avatar.x, x) == 0
                && Double.compare(avatar.y, y) == 0
                && Objects.equals(id, avatar.id)
                && Objects.equals(clientId, avatar.clientId)
                && Objects.equals(displayName, avatar.displayName)
                && Objects.equals(color, avatar.color)
                && Objects.equals(seatedTableId, avatar.seatedTableId)
                && Objects.equals(profileUsername, avatar.profileUsername);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, clientId, displayName, color, x, y, seatedTableId, profileUsername);
    }
}
