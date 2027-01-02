package com.orbbit.social;

import java.time.Instant;
import java.util.UUID;

public record PrivateMessage(
        UUID id,
        String senderUsername,
        String senderDisplayName,
        String recipientUsername,
        String content,
        Instant sentAt
) {
}
