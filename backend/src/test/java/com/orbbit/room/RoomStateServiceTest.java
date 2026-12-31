package com.orbbit.room;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RoomStateServiceTest {
    private SimpMessagingTemplate messagingTemplate;
    private RoomStateService roomStateService;

    @BeforeEach
    void setUp() {
        messagingTemplate = mock(SimpMessagingTemplate.class);
        roomStateService = new RoomStateService(messagingTemplate);
    }

    @Test
    void publishesSessionIdentityAndPercentagePosition() {
        roomStateService.move("session-1", "study-lounge", movement("Guest 1", "#336699", 24.5, 80));

        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/study-lounge"),
                eq(Collections.singletonList(new Avatar("session-1", "client-1", "Guest 1", "#336699", 24.5, 80)))
        );
    }

    @Test
    void removesDisconnectedAvatarAndPublishesUpdatedRoom() {
        roomStateService.move("session-1", "study-lounge", movement("Guest 1", "#336699", 25, 50));
        roomStateService.move("session-2", "study-lounge", movement("Guest 2", "#663399", 75, 50));

        roomStateService.disconnect("session-1");

        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/study-lounge"),
                eq(Collections.singletonList(new Avatar("session-2", "client-2", "Guest 2", "#663399", 75, 50)))
        );
    }

    @Test
    void rejectsCoordinatesOutsideRoomBounds() {
        assertThrows(IllegalArgumentException.class, () ->
                roomStateService.move("session-1", "study-lounge", movement("Guest 1", "#336699", 101, 50))
        );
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
