package com.orbbit.room;

import com.orbbit.account.UserProfileEntity;
import com.orbbit.account.UserProfileRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class RoomStateService {
    private static final Pattern ROOM_ID = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    private static final Pattern AVATAR_COLOR = Pattern.compile("#[a-fA-F0-9]{6}");

    private final SimpMessagingTemplate messagingTemplate;
    private final RoomAvatarRepository avatarRepository;
    private final ThemedRoomRepository roomRepository;
    private final TopicTableRepository tableRepository;
    private final UserProfileRepository userProfileRepository;
    private final TableChatMessageRepository tableChatMessageRepository;

    public RoomStateService(SimpMessagingTemplate messagingTemplate, RoomAvatarRepository avatarRepository,
                            ThemedRoomRepository roomRepository, TopicTableRepository tableRepository,
                            UserProfileRepository userProfileRepository,
                            TableChatMessageRepository tableChatMessageRepository) {
        this.messagingTemplate = messagingTemplate;
        this.avatarRepository = avatarRepository;
        this.roomRepository = roomRepository;
        this.tableRepository = tableRepository;
        this.userProfileRepository = userProfileRepository;
        this.tableChatMessageRepository = tableChatMessageRepository;
    }

    @PostConstruct
    void clearStalePresence() {
        avatarRepository.deleteAllInBatch();
    }

    public synchronized void move(String sessionId, String roomId, MovementCommand command) {
        move(sessionId, roomId, command, null);
    }

    public synchronized void move(String sessionId, String roomId, MovementCommand command, String username) {
        UserProfileEntity profile = username == null
                ? null
                : userProfileRepository.findByUsername(username)
                        .orElseThrow(() -> new IllegalStateException("Authenticated account could not be found."));
        validate(sessionId, roomId, command, profile != null);
        requireRoom(roomId);

        RoomAvatarEntity previousAvatar = avatarRepository.findById(sessionId).orElse(null);
        avatarRepository.save(new RoomAvatarEntity(
                sessionId,
                profile == null ? command.getClientId() : profile.getId().toString(),
                roomId,
                null,
                profile == null ? null : profile.getUsername(),
                profile == null ? command.getDisplayName().trim() : profile.getDisplayName(),
                profile == null ? command.getColor() : profile.getAvatarColor(),
                command.getX(),
                command.getY()
        ));

        if (previousAvatar != null && !previousAvatar.getRoomId().equals(roomId)) {
            publishRoom(previousAvatar.getRoomId());
        }
        publishRoom(roomId);
    }

    @Transactional
    public synchronized void sit(String sessionId, String roomId, String tableId) {
        RoomAvatarEntity avatar = avatarRepository.findBySessionIdAndRoomId(sessionId, roomId)
                .orElseThrow(() -> new IllegalArgumentException("Join the room before sitting at a table."));
        TopicTableEntity table = tableRepository.findByIdAndRoomId(tableId, roomId)
                .orElseThrow(() -> new IllegalArgumentException("That table is not in this room."));

        avatarRepository.save(new RoomAvatarEntity(
                avatar.getSessionId(),
                avatar.getClientId(),
                roomId,
                table.getId(),
                avatar.getProfileUsername(),
                avatar.getDisplayName(),
                avatar.getColor(),
                table.getX(),
                table.getY()
        ));
        publishRoom(roomId);
    }

    @Transactional
    public void sendMessage(String sessionId, String roomId, String tableId, ChatCommand command) {
        if (command == null || command.getContent() == null
                || command.getContent().trim().isEmpty() || command.getContent().trim().length() > 500) {
            throw new IllegalArgumentException("Messages must contain 1-500 characters.");
        }

        RoomAvatarEntity avatar = avatarRepository.findBySessionIdAndRoomId(sessionId, roomId)
                .orElseThrow(() -> new IllegalArgumentException("Join the room before sending a message."));
        if (!tableId.equals(avatar.getSeatedTableId())) {
            throw new IllegalArgumentException("Sit at this table before sending a message.");
        }
        tableRepository.findByIdAndRoomId(tableId, roomId)
                .orElseThrow(() -> new IllegalArgumentException("That table is not in this room."));

        TableChatMessageEntity savedMessage = tableChatMessageRepository.saveAndFlush(new TableChatMessageEntity(
                roomId,
                tableId,
                avatar.getClientId(),
                avatar.getProfileUsername(),
                avatar.getDisplayName(),
                command.getContent().trim()
        ));
        messagingTemplate.convertAndSend(
                "/topic/rooms/" + roomId + "/tables/" + tableId + "/messages",
                savedMessage.toMessage()
        );
    }

    @Transactional(readOnly = true)
    public List<ChatMessage> getRecentMessages(String roomId, String tableId) {
        if (tableRepository.findByIdAndRoomId(tableId, roomId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "That table was not found in this room.");
        }
        List<TableChatMessageEntity> newestFirst = new ArrayList<>(
                tableChatMessageRepository.findTop100ByRoomIdAndTableIdOrderBySentAtDescIdDesc(roomId, tableId)
        );
        Collections.reverse(newestFirst);
        return newestFirst.stream().map(TableChatMessageEntity::toMessage).toList();
    }

    public synchronized void disconnect(String sessionId) {
        RoomAvatarEntity avatar = avatarRepository.findById(sessionId).orElse(null);
        if (avatar == null) {
            return;
        }

        avatarRepository.delete(avatar);
        publishRoom(avatar.getRoomId());
    }

    public synchronized void leave(String sessionId, String roomId) {
        RoomAvatarEntity avatar = avatarRepository.findBySessionIdAndRoomId(sessionId, roomId).orElse(null);
        if (avatar == null) {
            return;
        }

        avatarRepository.delete(avatar);
        publishRoom(roomId);
    }

    private void validate(String sessionId, String roomId, MovementCommand command, boolean authenticated) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            throw new IllegalArgumentException("A WebSocket session is required.");
        }
        if (roomId == null || !ROOM_ID.matcher(roomId).matches()) {
            throw new IllegalArgumentException("Room IDs must contain 1-64 letters, numbers, underscores, or hyphens.");
        }
        if (command == null) {
            throw new IllegalArgumentException("A movement command is required.");
        }
        if (!authenticated) {
            if (command.getDisplayName() == null || command.getDisplayName().trim().isEmpty()
                    || command.getDisplayName().trim().length() > 32) {
                throw new IllegalArgumentException("Display names must contain 1-32 characters.");
            }
            if (command.getClientId() == null || !command.getClientId().matches("[a-zA-Z0-9-]{1,64}")) {
                throw new IllegalArgumentException("A valid client ID is required.");
            }
            if (command.getColor() == null || !AVATAR_COLOR.matcher(command.getColor()).matches()) {
                throw new IllegalArgumentException("Avatar color must be a six-digit hex color.");
            }
        }
        if (!isPercentage(command.getX()) || !isPercentage(command.getY())) {
            throw new IllegalArgumentException("Avatar coordinates must be percentages between 0 and 100.");
        }
    }

    private boolean isPercentage(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 100.0;
    }

    private void requireRoom(String roomId) {
        if (!roomRepository.existsById(roomId)) {
            throw new IllegalArgumentException("That room does not exist.");
        }
    }

    private void publishRoom(String roomId) {
        List<Avatar> snapshot = avatarRepository.findAllByRoomIdOrderByDisplayNameAsc(roomId).stream()
                .map(avatar -> new Avatar(
                        avatar.getSessionId(),
                        avatar.getClientId(),
                        avatar.getDisplayName(),
                        avatar.getColor(),
                        avatar.getX(),
                        avatar.getY(),
                        avatar.getSeatedTableId(),
                        avatar.getProfileUsername()
                ))
                .toList();
        messagingTemplate.convertAndSend("/topic/rooms/" + roomId, snapshot);
    }
}
