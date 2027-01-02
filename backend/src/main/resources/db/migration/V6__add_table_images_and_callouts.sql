CREATE TABLE table_images (
    id UUID PRIMARY KEY,
    room_id VARCHAR(64) NOT NULL,
    table_id VARCHAR(64) NOT NULL,
    file_name VARCHAR(120) NOT NULL,
    content_type VARCHAR(32) NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png')),
    content BYTEA NOT NULL,
    created_by VARCHAR(24) REFERENCES account_profiles (username) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_table_images_table
        FOREIGN KEY (room_id, table_id) REFERENCES topic_tables (room_id, id) ON DELETE CASCADE
);

CREATE INDEX table_images_table_idx ON table_images (room_id, table_id, created_at, id);

CREATE TABLE image_topic_callouts (
    id UUID PRIMARY KEY,
    image_id UUID NOT NULL REFERENCES table_images (id) ON DELETE CASCADE,
    label VARCHAR(80) NOT NULL,
    description VARCHAR(400) NOT NULL,
    x DOUBLE PRECISION NOT NULL CHECK (x >= 0 AND x <= 100),
    y DOUBLE PRECISION NOT NULL CHECK (y >= 0 AND y <= 100),
    created_by VARCHAR(24) REFERENCES account_profiles (username) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX image_topic_callouts_image_idx ON image_topic_callouts (image_id, created_at, id);
