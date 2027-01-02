package com.orbbit.social;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FriendshipRepository extends JpaRepository<FriendshipEntity, UUID> {
    @Query("""
            select friendship
            from FriendshipEntity friendship
            where friendship.firstProfile.id = :profileId
               or friendship.secondProfile.id = :profileId
            """)
    List<FriendshipEntity> findAllInvolving(@Param("profileId") UUID profileId);

    @Query("""
            select friendship
            from FriendshipEntity friendship
            where (friendship.firstProfile.id = :firstId and friendship.secondProfile.id = :secondId)
               or (friendship.firstProfile.id = :secondId and friendship.secondProfile.id = :firstId)
            """)
    Optional<FriendshipEntity> findBetweenProfiles(
            @Param("firstId") UUID firstId,
            @Param("secondId") UUID secondId
    );
}
