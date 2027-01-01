package com.orbbit.room;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class RoomAvatarRepositoryTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private RoomAvatarRepository avatarRepository;

    @Autowired
    private ThemedRoomRepository themedRoomRepository;

    @Autowired
    private TopicTableRepository topicTableRepository;

    @Autowired
    private TableChatMessageRepository tableChatMessageRepository;

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void persistsAndFindsAvatarsByRoom() {
        avatarRepository.save(new RoomAvatarEntity(
                "session-1", "client-1", "study-lounge", "Guest 1", "#336699", 24.5, 80
        ));

        List<RoomAvatarEntity> avatars = avatarRepository.findAllByRoomIdOrderByDisplayNameAsc("study-lounge");

        assertEquals(1, avatars.size());
        assertEquals("session-1", avatars.get(0).getSessionId());
        assertEquals("Guest 1", avatars.get(0).getDisplayName());
        assertEquals(24.5, avatars.get(0).getX());
    }

    @Test
    void flywaySeedsThemedRoomsAndTheirTables() {
        assertEquals(3, themedRoomRepository.count());
        List<TopicTableEntity> tables = topicTableRepository.findAllByRoomIdOrderByNameAsc("study-lounge");

        assertEquals(2, tables.size());
        assertEquals("study-reading", tables.get(0).getId());
        assertEquals(35, tables.get(0).getX());
    }

    @Test
    void persistsTableChatMessagesForLaterHistoryReads() {
        tableChatMessageRepository.saveAndFlush(new TableChatMessageEntity(
                "study-lounge", "study-reading", "client-1", null, "Guest 1", "Saved message"
        ));

        List<TableChatMessageEntity> messages =
                tableChatMessageRepository.findTop100ByRoomIdAndTableIdOrderBySentAtDescIdDesc(
                        "study-lounge", "study-reading"
                );

        assertEquals(1, messages.size());
        assertEquals("Saved message", messages.get(0).getContent());
        assertEquals("Guest 1", messages.get(0).getDisplayName());
        assertEquals("study-reading", messages.get(0).getTableId());
    }
}
