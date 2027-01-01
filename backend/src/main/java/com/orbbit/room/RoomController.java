package com.orbbit.room;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class RoomController {
    private final RoomStateService roomStateService;

    public RoomController(RoomStateService roomStateService) {
        this.roomStateService = roomStateService;
    }

    @MessageMapping("/rooms/{roomId}/move")
    public void move(@DestinationVariable String roomId,
                     @Payload MovementCommand command,
                     @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId,
                     Principal principal) {
        roomStateService.move(sessionId, roomId, command, principal == null ? null : principal.getName());
    }

    @MessageMapping("/rooms/{roomId}/tables/{tableId}/sit")
    public void sit(@DestinationVariable String roomId,
                    @DestinationVariable String tableId,
                    @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        roomStateService.sit(sessionId, roomId, tableId);
    }

    @MessageMapping("/rooms/{roomId}/tables/{tableId}/messages")
    public void sendMessage(@DestinationVariable String roomId,
                            @DestinationVariable String tableId,
                            @Payload ChatCommand command,
                            @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        roomStateService.sendMessage(sessionId, roomId, tableId, command);
    }

    @MessageMapping("/rooms/{roomId}/leave")
    public void leave(@DestinationVariable String roomId,
                      @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        roomStateService.leave(sessionId, roomId);
    }
}
