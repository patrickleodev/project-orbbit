package com.orbbit.room;

import java.util.Objects;

public class Avatar {
    private final String id;
    private final String clientId;
    private final String displayName;
    private final String color;
    private final double x;
    private final double y;

    public Avatar(String id, String clientId, String displayName, String color, double x, double y) {
        this.id = id;
        this.clientId = clientId;
        this.displayName = displayName;
        this.color = color;
        this.x = x;
        this.y = y;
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
                && Objects.equals(color, avatar.color);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, clientId, displayName, color, x, y);
    }
}
