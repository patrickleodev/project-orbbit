package com.orbbit.room;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/rooms/{roomId}/tables/{tableId}/messages")
public class TableChatMessageController {
    private final RoomStateService roomStateService;

    public TableChatMessageController(RoomStateService roomStateService) {
        this.roomStateService = roomStateService;
    }

    @GetMapping
    public List<ChatMessage> getRecentMessages(@PathVariable String roomId, @PathVariable String tableId) {
        return roomStateService.getRecentMessages(roomId, tableId);
    }
}
