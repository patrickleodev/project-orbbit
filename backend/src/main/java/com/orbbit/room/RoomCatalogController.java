package com.orbbit.room;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/rooms")
public class RoomCatalogController {
    private final RoomCatalogService roomCatalogService;

    public RoomCatalogController(RoomCatalogService roomCatalogService) {
        this.roomCatalogService = roomCatalogService;
    }

    @GetMapping
    public List<RoomCatalogService.RoomSummary> getRooms() {
        return roomCatalogService.getRooms();
    }
}
