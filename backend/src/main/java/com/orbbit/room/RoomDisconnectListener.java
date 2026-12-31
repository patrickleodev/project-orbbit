package com.orbbit.room;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class RoomDisconnectListener {
    private final RoomStateService roomStateService;

    public RoomDisconnectListener(RoomStateService roomStateService) {
        this.roomStateService = roomStateService;
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        String sessionId = event.getSessionId();
        if (sessionId != null) {
            roomStateService.disconnect(sessionId);
        }
    }
}
