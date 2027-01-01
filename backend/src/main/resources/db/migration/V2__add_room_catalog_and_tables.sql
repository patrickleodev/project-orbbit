CREATE TABLE themed_rooms (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    description VARCHAR(240) NOT NULL
);

INSERT INTO themed_rooms (id, name, description) VALUES
    ('study-lounge', 'Study Lounge', 'A quiet shared space for studying together.'),
    ('coffee-corner', 'Coffee Corner', 'Take a break and chat over a virtual coffee.'),
    ('creative-studio', 'Creative Studio', 'A relaxed room for sharing ideas and making things.');

CREATE TABLE topic_tables (
    id VARCHAR(64) PRIMARY KEY,
    room_id VARCHAR(64) NOT NULL REFERENCES themed_rooms (id),
    name VARCHAR(80) NOT NULL,
    description VARCHAR(240) NOT NULL,
    x DOUBLE PRECISION NOT NULL CHECK (x >= 0 AND x <= 100),
    y DOUBLE PRECISION NOT NULL CHECK (y >= 0 AND y <= 100),
    CONSTRAINT uq_topic_tables_room_id_id UNIQUE (room_id, id)
);

CREATE INDEX idx_topic_tables_room_id ON topic_tables (room_id);

INSERT INTO topic_tables (id, room_id, name, description, x, y) VALUES
    ('study-reading', 'study-lounge', 'Quiet reading', 'Bring a book or focus on a task.', 35, 38),
    ('study-planning', 'study-lounge', 'Study planning', 'Settle in and work alongside others.', 67, 62),
    ('coffee-weekend', 'coffee-corner', 'Weekend plans', 'Share what you are looking forward to.', 35, 38),
    ('coffee-small-talk', 'coffee-corner', 'Casual chat', 'Drop by for a relaxed conversation.', 67, 62),
    ('creative-ideas', 'creative-studio', 'Idea exchange', 'Talk through a new idea with the room.', 35, 38),
    ('creative-feedback', 'creative-studio', 'Feedback table', 'Share works in progress and get feedback.', 67, 62);

ALTER TABLE room_avatars
    ADD COLUMN seated_table_id VARCHAR(64);

ALTER TABLE room_avatars
    ADD CONSTRAINT fk_room_avatars_room
        FOREIGN KEY (room_id) REFERENCES themed_rooms (id),
    ADD CONSTRAINT fk_room_avatars_seated_table
        FOREIGN KEY (room_id, seated_table_id) REFERENCES topic_tables (room_id, id);
