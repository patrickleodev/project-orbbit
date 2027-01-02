package com.orbbit.room;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class RoomDisconnectListener {
    private final RoomStateService roomStateService;
    private final TableCallService tableCallService;

    public RoomDisconnectListener(RoomStateService roomStateService, TableCallService tableCallService) {
        this.roomStateService = roomStateService;
        this.tableCallService = tableCallService;
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        String sessionId = event.getSessionId();
        if (sessionId != null) {
            tableCallService.leaveAll(sessionId);
            roomStateService.disconnect(sessionId);
        }
    }
}
