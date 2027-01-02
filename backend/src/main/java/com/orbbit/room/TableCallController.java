package com.orbbit.room;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

@Controller
public class TableCallController {
    private final TableCallService tableCallService;

    public TableCallController(TableCallService tableCallService) {
        this.tableCallService = tableCallService;
    }

    @MessageMapping("/rooms/{roomId}/tables/{tableId}/calls/join")
    public void join(@DestinationVariable String roomId,
                     @DestinationVariable String tableId,
                     @Payload TableCallService.CallJoinCommand command,
                     @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        tableCallService.join(sessionId, roomId, tableId, command == null ? null : command.participantId());
    }

    @MessageMapping("/rooms/{roomId}/tables/{tableId}/calls/state")
    public void state(@DestinationVariable String roomId,
                      @DestinationVariable String tableId,
                      @Payload TableCallService.CallStateCommand command,
                      @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        tableCallService.publishCurrentState(
                sessionId, roomId, tableId, command == null ? null : command.requestId());
    }

    @MessageMapping("/rooms/{roomId}/tables/{tableId}/calls/leave")
    public void leave(@DestinationVariable String roomId,
                      @DestinationVariable String tableId,
                      @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        tableCallService.leave(sessionId, roomId, tableId);
    }

    @MessageMapping("/rooms/{roomId}/tables/{tableId}/calls/signal")
    public void signal(@DestinationVariable String roomId,
                       @DestinationVariable String tableId,
                       @Payload TableCallService.CallSignalCommand command,
                       @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        tableCallService.signal(sessionId, roomId, tableId, command);
    }
}
