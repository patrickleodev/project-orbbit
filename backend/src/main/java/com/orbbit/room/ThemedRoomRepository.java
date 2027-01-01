package com.orbbit.room;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ThemedRoomRepository extends JpaRepository<ThemedRoomEntity, String> {
    List<ThemedRoomEntity> findAllByOrderByNameAsc();
}
