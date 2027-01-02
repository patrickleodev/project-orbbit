package com.orbbit.config;

import com.orbbit.room.RoomAvatarEntity;
import com.orbbit.room.RoomAvatarRepository;
import com.orbbit.room.TableCallService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TableCallSubscriptionInterceptor implements ChannelInterceptor {
    private static final Pattern CALL_TOPIC =
            Pattern.compile("^/topic/rooms/([A-Za-z0-9_-]{1,64})/tables/([A-Za-z0-9_-]{1,64})/calls$");
    private static final Pattern CALL_STATE_TOPIC =
            Pattern.compile("^/topic/rooms/([A-Za-z0-9_-]{1,64})/tables/([A-Za-z0-9_-]{1,64})/calls/state/([A-Fa-f0-9-]{36})$");
    private static final Pattern CALL_SIGNAL_TOPIC =
            Pattern.compile("^/topic/rooms/([A-Za-z0-9_-]{1,64})/tables/([A-Za-z0-9_-]{1,64})/calls/([A-Fa-f0-9-]{36})$");

    private final RoomAvatarRepository avatarRepository;
    private final ObjectProvider<TableCallService> tableCallServiceProvider;

    public TableCallSubscriptionInterceptor(RoomAvatarRepository avatarRepository,
                                            ObjectProvider<TableCallService> tableCallServiceProvider) {
        this.avatarRepository = avatarRepository;
        this.tableCallServiceProvider = tableCallServiceProvider;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() != StompCommand.SUBSCRIBE) {
            return message;
        }

        String path = accessor.getDestination() == null ? "" : accessor.getDestination();
        Matcher stateTopic = CALL_TOPIC.matcher(path);
        Matcher privateStateTopic = CALL_STATE_TOPIC.matcher(path);
        Matcher signalTopic = CALL_SIGNAL_TOPIC.matcher(path);
        boolean isStateTopic = stateTopic.matches();
        boolean isPrivateStateTopic = privateStateTopic.matches();
        boolean isSignalTopic = signalTopic.matches();
        if (!isStateTopic && !isPrivateStateTopic && !isSignalTopic) {
            return message;
        }
        String sessionId = accessor.getSessionId();
        Matcher matchedTopic = isStateTopic ? stateTopic : isPrivateStateTopic ? privateStateTopic : signalTopic;
        String roomId = matchedTopic.group(1);
        String tableId = matchedTopic.group(2);
        Optional<RoomAvatarEntity> avatar = sessionId == null
                ? Optional.empty()
                : avatarRepository.findBySessionIdAndRoomId(sessionId, roomId);
        boolean roomMember = avatar.isPresent();
        boolean seatedAtTable = roomMember && avatar
                .filter(value -> tableId.equals(value.getSeatedTableId()))
                .isPresent();
        boolean canViewRoster = isSignalTopic ? seatedAtTable : roomMember;
        boolean ownsSignalTopic = !isSignalTopic || (sessionId != null
                && tableCallServiceProvider.getObject()
                        .isParticipant(sessionId, roomId, tableId, signalTopic.group(3)));
        if (!canViewRoster) {
            throw new AccessDeniedException("Enter this room before subscribing to its call roster.");
        }
        if (!ownsSignalTopic) {
            throw new AccessDeniedException("Join this table call before subscribing to its signal stream.");
        }
        return message;
    }
}
