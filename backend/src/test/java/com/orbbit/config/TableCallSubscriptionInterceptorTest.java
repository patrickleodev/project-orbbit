package com.orbbit.config;

import com.orbbit.room.RoomAvatarEntity;
import com.orbbit.room.RoomAvatarRepository;
import com.orbbit.room.TableCallService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TableCallSubscriptionInterceptorTest {
    private static final String ROOM_ID = "coffee-corner";
    private static final String TABLE_ID = "coffee-small-talk";
    private static final String PARTICIPANT_ID = "11111111-1111-1111-1111-111111111111";

    private RoomAvatarRepository avatarRepository;
    private TableCallService tableCallService;
    private TableCallSubscriptionInterceptor interceptor;

    @BeforeEach
    void setUp() {
        avatarRepository = mock(RoomAvatarRepository.class);
        tableCallService = mock(TableCallService.class);
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("tableCallService", tableCallService);
        ObjectProvider<TableCallService> tableCallServiceProvider =
                beanFactory.getBeanProvider(TableCallService.class);
        interceptor = new TableCallSubscriptionInterceptor(avatarRepository, tableCallServiceProvider);

        when(avatarRepository.findBySessionIdAndRoomId("viewer", ROOM_ID))
                .thenReturn(Optional.of(new RoomAvatarEntity(
                        "viewer", "viewer-client", ROOM_ID, "Room visitor", "#6278b9", 65, 40
                )));
        when(tableCallService.isParticipant("viewer", ROOM_ID, TABLE_ID, PARTICIPANT_ID)).thenReturn(false);
    }

    @Test
    void permitsRoomMemberToSubscribeToTheTableRoster() {
        Message<byte[]> message = subscribeTo(
                "/topic/rooms/" + ROOM_ID + "/tables/" + TABLE_ID + "/calls"
        );

        assertSame(message, interceptor.preSend(message, null));
    }

    @Test
    void deniesRoomMemberWithoutASeatFromSubscribingToCallSignals() {
        Message<byte[]> message = subscribeTo(
                "/topic/rooms/" + ROOM_ID + "/tables/" + TABLE_ID + "/calls/" + PARTICIPANT_ID
        );

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message, null));
        verify(tableCallService).isParticipant("viewer", ROOM_ID, TABLE_ID, PARTICIPANT_ID);
    }

    private Message<byte[]> subscribeTo(String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setSessionId("viewer");
        accessor.setDestination(destination);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
