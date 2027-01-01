package com.orbbit.room;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TopicTableRepository extends JpaRepository<TopicTableEntity, String> {
    List<TopicTableEntity> findAllByRoomIdOrderByNameAsc(String roomId);

    Optional<TopicTableEntity> findByIdAndRoomId(String id, String roomId);
}
