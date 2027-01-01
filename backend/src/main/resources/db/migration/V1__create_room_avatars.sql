CREATE TABLE room_avatars (
    session_id VARCHAR(64) PRIMARY KEY,
    client_id VARCHAR(64) NOT NULL,
    room_id VARCHAR(64) NOT NULL,
    display_name VARCHAR(32) NOT NULL,
    color VARCHAR(7) NOT NULL,
    x DOUBLE PRECISION NOT NULL CHECK (x >= 0 AND x <= 100),
    y DOUBLE PRECISION NOT NULL CHECK (y >= 0 AND y <= 100)
);

CREATE INDEX idx_room_avatars_room_id ON room_avatars (room_id);
