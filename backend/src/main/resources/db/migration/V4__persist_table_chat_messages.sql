CREATE TABLE table_chat_messages (
    id UUID PRIMARY KEY,
    room_id VARCHAR(64) NOT NULL,
    table_id VARCHAR(64) NOT NULL,
    client_id VARCHAR(64) NOT NULL,
    profile_username VARCHAR(24)
        REFERENCES account_profiles (username)
        ON UPDATE CASCADE
        ON DELETE SET NULL,
    display_name VARCHAR(32) NOT NULL,
    content VARCHAR(500) NOT NULL,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_table_chat_messages_table
        FOREIGN KEY (room_id, table_id) REFERENCES topic_tables (room_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_table_chat_messages_history
    ON table_chat_messages (room_id, table_id, sent_at DESC, id DESC);
