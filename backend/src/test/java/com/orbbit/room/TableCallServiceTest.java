package com.orbbit.room;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;

class TableCallServiceTest {
    private RoomAvatarRepository avatarRepository;
    private TopicTableRepository tableRepository;
    private SimpMessagingTemplate messagingTemplate;
    private TableCallService tableCallService;

    @BeforeEach
    void setUp() {
        avatarRepository = mock(RoomAvatarRepository.class);
        tableRepository = mock(TopicTableRepository.class);
        messagingTemplate = mock(SimpMessagingTemplate.class);
        tableCallService = new TableCallService(avatarRepository, tableRepository, messagingTemplate);

        when(tableRepository.findByIdAndRoomId("coffee-small-talk", "coffee-corner"))
                .thenReturn(Optional.of(new TopicTableEntity(
                        "coffee-small-talk", "coffee-corner", "Casual chat", "Relaxed conversation", 50, 50
                )));
        when(avatarRepository.findBySessionIdAndRoomId("session-1", "coffee-corner"))
                .thenReturn(Optional.of(new RoomAvatarEntity(
                        "session-1", "client-1", "coffee-corner", "coffee-small-talk",
                        "devilsouls16", "Devil Souls 16", "#538d78", 50, 50
                )));
    }

    @Test
    void publishesRealAvatarIdentityAndReturnsSnapshotsOnlyToTheRequester() {
        String participantId = UUID.randomUUID().toString();
        String requestId = UUID.randomUUID().toString();
        String callTopic = "/topic/rooms/coffee-corner/tables/coffee-small-talk/calls";

        tableCallService.join("session-1", "coffee-corner", "coffee-small-talk", participantId);

        ArgumentCaptor<TableCallEvent> joinEvent = ArgumentCaptor.forClass(TableCallEvent.class);
        verify(messagingTemplate).convertAndSend(eq(callTopic), joinEvent.capture());
        assertEquals("Devil Souls 16", joinEvent.getValue().participants().get(0).displayName());
        assertEquals("#538d78", joinEvent.getValue().participants().get(0).color());

        clearInvocations(messagingTemplate);
        tableCallService.publishCurrentState(
                "session-1", "coffee-corner", "coffee-small-talk", requestId
        );

        ArgumentCaptor<TableCallEvent> snapshot = ArgumentCaptor.forClass(TableCallEvent.class);
        verify(messagingTemplate).convertAndSend(eq(callTopic + "/state/" + requestId), snapshot.capture());
        assertEquals(java.util.List.of(participantId), snapshot.getValue().participantIds());
        assertEquals("Devil Souls 16", snapshot.getValue().participants().get(0).displayName());
    }

    @Test
    void roomMemberCanReadCallRosterWithoutBeingSeatedAtThatTable() {
        String participantId = UUID.randomUUID().toString();
        String requestId = UUID.randomUUID().toString();
        when(avatarRepository.findBySessionIdAndRoomId("viewer", "coffee-corner"))
                .thenReturn(Optional.of(new RoomAvatarEntity(
                        "viewer", "viewer-client", "coffee-corner",
                        "Room visitor", "#6278b9", 65, 40
                )));
        tableCallService.join("session-1", "coffee-corner", "coffee-small-talk", participantId);
        clearInvocations(messagingTemplate);

        tableCallService.publishCurrentState(
                "viewer", "coffee-corner", "coffee-small-talk", requestId
        );

        ArgumentCaptor<TableCallEvent> snapshot = ArgumentCaptor.forClass(TableCallEvent.class);
        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/coffee-corner/tables/coffee-small-talk/calls/state/" + requestId),
                snapshot.capture()
        );
        assertEquals(java.util.List.of(participantId), snapshot.getValue().participantIds());
        assertEquals("Devil Souls 16", snapshot.getValue().participants().get(0).displayName());
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
                tableCallService.join("viewer", "coffee-corner", "coffee-small-talk", UUID.randomUUID().toString())
        ).getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
                tableCallService.signal("viewer", "coffee-corner", "coffee-small-talk", null)
        ).getStatusCode().value());
    }

    @Test
    void relaysRenegotiationRequestsOnlyToTheTargetParticipant() {
        String firstParticipantId = UUID.randomUUID().toString();
        String secondParticipantId = UUID.randomUUID().toString();
        when(avatarRepository.findBySessionIdAndRoomId("session-2", "coffee-corner"))
                .thenReturn(Optional.of(new RoomAvatarEntity(
                        "session-2", "client-2", "coffee-corner", "coffee-small-talk",
                        "other-user", "Other User", "#6278b9", 55, 50
                )));

        tableCallService.join("session-1", "coffee-corner", "coffee-small-talk", firstParticipantId);
        tableCallService.join("session-2", "coffee-corner", "coffee-small-talk", secondParticipantId);
        clearInvocations(messagingTemplate);

        tableCallService.signal(
                "session-2",
                "coffee-corner",
                "coffee-small-talk",
                new TableCallService.CallSignalCommand(
                        "renegotiate", firstParticipantId, "renegotiate", null, null, null, null
                )
        );

        ArgumentCaptor<TableCallEvent> signal = ArgumentCaptor.forClass(TableCallEvent.class);
        verify(messagingTemplate).convertAndSend(
                eq("/topic/rooms/coffee-corner/tables/coffee-small-talk/calls/" + firstParticipantId),
                signal.capture()
        );
        assertEquals("signal", signal.getValue().kind());
        assertEquals(secondParticipantId, signal.getValue().fromParticipantId());
        assertEquals(firstParticipantId, signal.getValue().toParticipantId());
        assertEquals("renegotiate", signal.getValue().descriptionType());
        assertNull(signal.getValue().sdp());
        assertNull(signal.getValue().candidate());
    }

    @Test
    void rejectsRenegotiationRequestsWithUnexpectedMediaPayload() {
        String participantId = UUID.randomUUID().toString();
        tableCallService.join("session-1", "coffee-corner", "coffee-small-talk", participantId);
        clearInvocations(messagingTemplate);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () ->
                tableCallService.signal(
                        "session-1",
                        "coffee-corner",
                        "coffee-small-talk",
                        new TableCallService.CallSignalCommand(
                                "renegotiate", UUID.randomUUID().toString(), "renegotiate",
                                "unexpected SDP", null, null, null
                        )
                )
        );

        assertEquals(400, exception.getStatusCode().value());
        verify(messagingTemplate, never()).convertAndSend(anyString(), any(TableCallEvent.class));
    }
}
