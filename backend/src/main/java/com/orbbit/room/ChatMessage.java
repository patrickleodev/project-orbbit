package com.orbbit.room;

import java.time.Instant;

public record ChatMessage(String id, String clientId, String displayName, String profileUsername,
                          String content, Instant sentAt) {
}
