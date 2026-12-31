package com.orbbit.room;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class RoomStateService {
    private static final Pattern ROOM_ID = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    private static final Pattern AVATAR_COLOR = Pattern.compile("#[a-fA-F0-9]{6}");

    private final SimpMessagingTemplate messagingTemplate;
    private final Map<String, Map<String, Avatar>> rooms = new HashMap<>();
    private final Map<String, String> sessionRooms = new HashMap<>();

    public RoomStateService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public synchronized void move(String sessionId, String roomId, MovementCommand command) {
        validate(sessionId, roomId, command);

        String previousRoomId = sessionRooms.get(sessionId);
        if (previousRoomId != null && !previousRoomId.equals(roomId)) {
            Map<String, Avatar> previousRoom = rooms.get(previousRoomId);
            if (previousRoom != null) {
                previousRoom.remove(sessionId);
                publishRoom(previousRoomId, previousRoom);
                if (previousRoom.isEmpty()) {
                    rooms.remove(previousRoomId);
                }
            }
        }

        Map<String, Avatar> room = rooms.computeIfAbsent(roomId, ignored -> new HashMap<>());
        Avatar avatar = new Avatar(
                sessionId,
                command.getClientId(),
                command.getDisplayName().trim(),
                command.getColor(),
                command.getX(),
                command.getY()
        );
        room.put(sessionId, avatar);
        sessionRooms.put(sessionId, roomId);
        publishRoom(roomId, room);
    }

    public synchronized void disconnect(String sessionId) {
        String roomId = sessionRooms.remove(sessionId);
        if (roomId == null) {
            return;
        }

        Map<String, Avatar> room = rooms.get(roomId);
        if (room == null || room.remove(sessionId) == null) {
            return;
        }

        publishRoom(roomId, room);
        if (room.isEmpty()) {
            rooms.remove(roomId);
        }
    }

    private void validate(String sessionId, String roomId, MovementCommand command) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            throw new IllegalArgumentException("A WebSocket session is required.");
        }
        if (roomId == null || !ROOM_ID.matcher(roomId).matches()) {
            throw new IllegalArgumentException("Room IDs must contain 1-64 letters, numbers, underscores, or hyphens.");
        }
        if (command == null || command.getDisplayName() == null
                || command.getDisplayName().trim().isEmpty()
                || command.getDisplayName().trim().length() > 32) {
            throw new IllegalArgumentException("Display names must contain 1-32 characters.");
        }
        if (command.getClientId() == null || !command.getClientId().matches("[a-zA-Z0-9-]{1,64}")) {
            throw new IllegalArgumentException("A valid client ID is required.");
        }
        if (command.getColor() == null || !AVATAR_COLOR.matcher(command.getColor()).matches()) {
            throw new IllegalArgumentException("Avatar color must be a six-digit hex color.");
        }
        if (!isPercentage(command.getX()) || !isPercentage(command.getY())) {
            throw new IllegalArgumentException("Avatar coordinates must be percentages between 0 and 100.");
        }
    }

    private boolean isPercentage(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 100.0;
    }

    private void publishRoom(String roomId, Map<String, Avatar> room) {
        List<Avatar> snapshot = new ArrayList<>(room.values());
        messagingTemplate.convertAndSend("/topic/rooms/" + roomId, snapshot);
    }
}
