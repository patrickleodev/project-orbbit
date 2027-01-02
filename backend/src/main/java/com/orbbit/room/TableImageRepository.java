package com.orbbit.room;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TableImageRepository extends JpaRepository<TableImageEntity, UUID> {
    List<TableImageEntity> findAllByRoomIdAndTableIdOrderByCreatedAtAscIdAsc(String roomId, String tableId);

    Optional<TableImageEntity> findByIdAndRoomIdAndTableId(UUID id, String roomId, String tableId);
}
