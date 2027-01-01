package com.orbbit.room;

import com.orbbit.account.UserProfileEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import com.orbbit.account.UserProfileRepository;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoomStateServiceTest {
    private SimpMessagingTemplate messagingTemplate;
    private RoomAvatarRepository avatarRepository;
    private ThemedRoomRepository roomRepository;
    private TopicTableRepository tableRepository;
    private UserProfileRepository profileRepository;
    private TableChatMessageRepository tableChatMessageRepository;
    private RoomStateService roomStateService;

    @BeforeEach
    void setUp() {
        messagingTemplate = mock(SimpMessagingTemplate.class);
        avatarRepository = mock(RoomAvatarRepository.class);
        roomRepository = mock(ThemedRoomRepository.class);
        tableRepository = mock(TopicTableRepository.class);
        profileRepository = mock(UserProfileRepository.class);
        tableChatMessageRepository = mock(TableChatMessageRepository.class);
        when(roomRepository.existsById("study-lounge")).thenReturn(true);
        when(avatarRepository.findAllByRoomIdOrderByDisplayNameAsc("study-lounge"))
                .thenReturn(Collections.emptyList());
        roomStateService = new RoomStateService(
                messagingTemplate, avatarRepository, roomRepository, tableRepository, profileRepository,
                tableChatMessageRepository
        );
    }

    @Test
    void publishesSessionIdentityAndPercentagePosition() {
        when(avatarRepository.findById("session-1")).thenReturn(Optional.empty());
        when(avatarRepository.findAllByRoomIdOrderByDisplayNameAsc("study-lounge"))
                .thenReturn(Collections.singletonList(
                        new RoomAvatarEntity("session-1", "client-1", "study-lounge",
                                "Guest 1", "#336699", 24.5, 80)
                ));

        roomStateService.move("session-1", "study-lounge", movement("Guest 1", "#336699", 24.5, 80));

        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/study-lounge"),
                eq(Collections.singletonList(new Avatar("session-1", "client-1", "Guest 1", "#336699", 24.5, 80)))
        );
    }

    @Test
    void removesDisconnectedAvatarAndPublishesUpdatedRoom() {
        when(avatarRepository.findById("session-1")).thenReturn(Optional.of(
                new RoomAvatarEntity("session-1", "client-1", "study-lounge",
                        "Guest 1", "#336699", 25, 50)
        ));
        when(avatarRepository.findById("session-2")).thenReturn(Optional.empty());
        when(avatarRepository.findAllByRoomIdOrderByDisplayNameAsc("study-lounge"))
                .thenReturn(Collections.singletonList(
                        new RoomAvatarEntity("session-2", "client-2", "study-lounge",
                                "Guest 2", "#663399", 75, 50)
                ));

        roomStateService.move("session-1", "study-lounge", movement("Guest 1", "#336699", 25, 50));
        roomStateService.move("session-2", "study-lounge", movement("Guest 2", "#663399", 75, 50));

        clearInvocations(messagingTemplate);
        roomStateService.disconnect("session-1");

        verify(avatarRepository).delete(any(RoomAvatarEntity.class));
        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/study-lounge"),
                eq(Collections.singletonList(new Avatar("session-2", "client-2", "Guest 2", "#663399", 75, 50)))
        );
    }

    @Test
    void movingSessionToAnotherRoomPublishesBothRoomSnapshots() {
        when(avatarRepository.findById("session-1")).thenReturn(Optional.of(
                new RoomAvatarEntity("session-1", "client-1", "quiet-room",
                        "Guest 1", "#336699", 25, 50)
        ));
        when(avatarRepository.findAllByRoomIdOrderByDisplayNameAsc("quiet-room"))
                .thenReturn(Collections.emptyList());
        when(avatarRepository.findAllByRoomIdOrderByDisplayNameAsc("study-lounge"))
                .thenReturn(Collections.singletonList(
                        new RoomAvatarEntity("session-1", "client-1", "study-lounge",
                                "Guest 1", "#336699", 75, 50)
                ));

        roomStateService.move("session-1", "study-lounge", movement("Guest 1", "#336699", 75, 50));

        verify(avatarRepository).save(any(RoomAvatarEntity.class));
        verify(messagingTemplate).convertAndSend("/topic/rooms/quiet-room", Collections.emptyList());
        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/study-lounge"),
                eq(Collections.singletonList(new Avatar("session-1", "client-1", "Guest 1", "#336699", 75, 50)))
        );
    }

    @Test
    void rejectsCoordinatesOutsideRoomBounds() {
        assertThrows(IllegalArgumentException.class, () ->
                roomStateService.move("session-1", "study-lounge", movement("Guest 1", "#336699", 101, 50))
        );
    }

    @Test
    void authenticatedMovementUsesServerProfileIdentityInsteadOfClientIdentity() {
        UserProfileEntity profile = new UserProfileEntity(
                "alice", "Alice", "", "password-hash", "#d87c54"
        );
        when(profileRepository.findByUsername("alice")).thenReturn(Optional.of(profile));
        when(avatarRepository.findById("session-1")).thenReturn(Optional.empty());

        roomStateService.move("session-1", "study-lounge",
                movement("Spoofed name", "#336699", 24.5, 80), "alice");

        ArgumentCaptor<RoomAvatarEntity> avatarCaptor = ArgumentCaptor.forClass(RoomAvatarEntity.class);
        verify(avatarRepository).save(avatarCaptor.capture());
        RoomAvatarEntity savedAvatar = avatarCaptor.getValue();
        assertEquals(profile.getId().toString(), savedAvatar.getClientId());
        assertEquals("alice", savedAvatar.getProfileUsername());
        assertEquals("Alice", savedAvatar.getDisplayName());
        assertEquals("#d87c54", savedAvatar.getColor());
    }

    @Test
    void seatingMovesAvatarToTableAndPublishesRoomState() {
        when(avatarRepository.findBySessionIdAndRoomId("session-1", "study-lounge"))
                .thenReturn(Optional.of(new RoomAvatarEntity(
                        "session-1", "client-1", "study-lounge", "Guest 1", "#336699", 20, 20
                )));
        when(tableRepository.findByIdAndRoomId("study-reading", "study-lounge"))
                .thenReturn(Optional.of(table("study-reading", "study-lounge", 35, 38)));
        when(avatarRepository.findAllByRoomIdOrderByDisplayNameAsc("study-lounge"))
                .thenReturn(Collections.singletonList(new RoomAvatarEntity(
                        "session-1", "client-1", "study-lounge", "study-reading",
                        "Guest 1", "#336699", 35, 38
                )));

        roomStateService.sit("session-1", "study-lounge", "study-reading");

        verify(avatarRepository).save(any(RoomAvatarEntity.class));
        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/study-lounge"),
                eq(Collections.singletonList(new Avatar(
                        "session-1", "client-1", "Guest 1", "#336699", 35, 38, "study-reading"
                )))
        );
    }

    @Test
    void onlySeatedAvatarCanSendTableChatAndSenderComesFromSession() {
        when(avatarRepository.findBySessionIdAndRoomId("session-1", "study-lounge"))
                .thenReturn(Optional.of(new RoomAvatarEntity(
                        "session-1", "client-1", "study-lounge", "study-reading",
                        "Guest 1", "#336699", 35, 38
                )));
        when(tableRepository.findByIdAndRoomId("study-reading", "study-lounge"))
                .thenReturn(Optional.of(table("study-reading", "study-lounge", 35, 38)));
        when(tableChatMessageRepository.saveAndFlush(any(TableChatMessageEntity.class)))
                .thenAnswer(invocation -> {
                    TableChatMessageEntity message = invocation.getArgument(0);
                    message.setSentAt();
                    return message;
                });

        ChatCommand command = new ChatCommand();
        command.setContent("  Hello table!  ");

        roomStateService.sendMessage("session-1", "study-lounge", "study-reading", command);

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/study-lounge/tables/study-reading/messages"),
                messageCaptor.capture()
        );
        assertEquals("client-1", messageCaptor.getValue().clientId());
        assertEquals("Guest 1", messageCaptor.getValue().displayName());
        assertEquals("Hello table!", messageCaptor.getValue().content());
        assertNotNull(messageCaptor.getValue().id());
        assertNotNull(messageCaptor.getValue().sentAt());
        verify(tableChatMessageRepository).saveAndFlush(any(TableChatMessageEntity.class));
    }

    @Test
    void rejectsChatFromAvatarSeatedAtAnotherTable() {
        when(avatarRepository.findBySessionIdAndRoomId("session-1", "study-lounge"))
                .thenReturn(Optional.of(new RoomAvatarEntity(
                        "session-1", "client-1", "study-lounge", "study-planning",
                        "Guest 1", "#336699", 67, 62
                )));
        ChatCommand command = new ChatCommand();
        command.setContent("Hello");

        assertThrows(IllegalArgumentException.class, () ->
                roomStateService.sendMessage("session-1", "study-lounge", "study-reading", command)
        );
    }

    private TopicTableEntity table(String id, String roomId, double x, double y) {
        return new TopicTableEntity(id, roomId, "Reading", "Read together", x, y);
    }

    private MovementCommand movement(String name, String color, double x, double y) {
        MovementCommand command = new MovementCommand();
        command.setClientId("client-" + name.substring(name.length() - 1));
        command.setDisplayName(name);
        command.setColor(color);
        command.setX(x);
        command.setY(y);
        return command;
    }
}
