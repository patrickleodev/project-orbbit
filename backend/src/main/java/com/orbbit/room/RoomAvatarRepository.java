package com.orbbit.room;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RoomAvatarRepository extends JpaRepository<RoomAvatarEntity, String> {
    List<RoomAvatarEntity> findAllByRoomIdOrderByDisplayNameAsc(String roomId);

    Optional<RoomAvatarEntity> findBySessionIdAndRoomId(String sessionId, String roomId);

    Optional<RoomAvatarEntity> findByRoomIdAndSeatedTableIdAndProfileUsername(
            String roomId,
            String seatedTableId,
            String profileUsername
    );
}
