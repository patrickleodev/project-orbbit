package com.orbbit.room;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TableChatMessageRepository extends JpaRepository<TableChatMessageEntity, UUID> {
    List<TableChatMessageEntity> findTop100ByRoomIdAndTableIdOrderBySentAtDescIdDesc(
            String roomId,
            String tableId
    );
}
