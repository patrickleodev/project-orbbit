package com.orbbit.room;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ImageTopicCalloutRepository extends JpaRepository<ImageTopicCalloutEntity, UUID> {
    List<ImageTopicCalloutEntity> findAllByImageIdOrderByCreatedAtAscIdAsc(UUID imageId);

    Optional<ImageTopicCalloutEntity> findByIdAndImageId(UUID id, UUID imageId);
}
