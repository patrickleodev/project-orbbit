package com.orbbit.social;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PrivateMessageRepository extends JpaRepository<PrivateMessageEntity, UUID> {
    @Query("""
            select message
            from PrivateMessageEntity message
            where (message.sender.id = :firstId and message.recipient.id = :secondId)
               or (message.sender.id = :secondId and message.recipient.id = :firstId)
            order by message.sentAt desc, message.id desc
            """)
    List<PrivateMessageEntity> findRecentConversation(
            @Param("firstId") UUID firstId,
            @Param("secondId") UUID secondId,
            Pageable pageable
    );
}
