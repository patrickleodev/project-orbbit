package com.orbbit.room;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RoomCatalogService {
    private final ThemedRoomRepository roomRepository;
    private final TopicTableRepository tableRepository;

    public RoomCatalogService(ThemedRoomRepository roomRepository, TopicTableRepository tableRepository) {
        this.roomRepository = roomRepository;
        this.tableRepository = tableRepository;
    }

    public List<RoomSummary> getRooms() {
        return roomRepository.findAllByOrderByNameAsc().stream()
                .map(room -> new RoomSummary(
                        room.getId(),
                        room.getName(),
                        room.getDescription(),
                        tableRepository.findAllByRoomIdOrderByNameAsc(room.getId()).stream()
                                .map(table -> new RoomSummary.TableSummary(
                                        table.getId(),
                                        table.getName(),
                                        table.getDescription(),
                                        table.getX(),
                                        table.getY()
                                ))
                                .toList()
                ))
                .toList();
    }

    public record RoomSummary(String id, String name, String description, List<TableSummary> tables) {
        public record TableSummary(String id, String name, String description, double x, double y) {
        }
    }
}
