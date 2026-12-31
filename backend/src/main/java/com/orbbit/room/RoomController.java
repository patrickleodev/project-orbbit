package com.orbbit.room;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

@Controller
public class RoomController {
    private final RoomStateService roomStateService;

    public RoomController(RoomStateService roomStateService) {
        this.roomStateService = roomStateService;
    }

    @MessageMapping("/rooms/{roomId}/move")
    public void move(@DestinationVariable String roomId,
                     @Payload MovementCommand command,
                     @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        roomStateService.move(sessionId, roomId, command);
    }
}
