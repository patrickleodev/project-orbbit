CREATE TABLE friendships (
    id UUID PRIMARY KEY,
    first_profile_id UUID NOT NULL REFERENCES account_profiles (id) ON DELETE CASCADE,
    second_profile_id UUID NOT NULL REFERENCES account_profiles (id) ON DELETE CASCADE,
    requested_by_id UUID NOT NULL REFERENCES account_profiles (id) ON DELETE CASCADE,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT friendships_distinct_profiles CHECK (first_profile_id <> second_profile_id),
    CONSTRAINT friendships_requester_is_member CHECK (
        requested_by_id = first_profile_id OR requested_by_id = second_profile_id
    ),
    CONSTRAINT friendships_unique_pair UNIQUE (first_profile_id, second_profile_id)
);

CREATE INDEX friendships_requested_by_status_idx ON friendships (requested_by_id, status);

CREATE TABLE private_messages (
    id UUID PRIMARY KEY,
    sender_id UUID NOT NULL REFERENCES account_profiles (id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES account_profiles (id) ON DELETE CASCADE,
    content VARCHAR(500) NOT NULL CHECK (length(trim(content)) > 0),
    sent_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT private_messages_distinct_participants CHECK (sender_id <> recipient_id)
);

CREATE INDEX private_messages_conversation_idx
    ON private_messages (sender_id, recipient_id, sent_at DESC, id DESC);
