CREATE TABLE account_profiles (
    id UUID PRIMARY KEY,
    username VARCHAR(24) NOT NULL UNIQUE CHECK (username ~ '^[a-z0-9_]{3,24}$'),
    display_name VARCHAR(32) NOT NULL,
    bio VARCHAR(240) NOT NULL DEFAULT '',
    password_hash VARCHAR(100) NOT NULL,
    avatar_color VARCHAR(7) NOT NULL CHECK (avatar_color ~ '^#[a-fA-F0-9]{6}$'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE room_avatars
    ADD COLUMN profile_username VARCHAR(24)
        REFERENCES account_profiles (username)
        ON UPDATE CASCADE
        ON DELETE SET NULL;
