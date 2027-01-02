package com.orbbit.room;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TableMediaSnapshot(List<TableImage> images) {
    public record TableImage(
            UUID id,
            String fileName,
            String contentType,
            String imageUrl,
            String createdBy,
            Instant createdAt,
            List<TopicCallout> callouts
    ) {
    }

    public record TopicCallout(
            UUID id,
            String label,
            String description,
            double x,
            double y,
            String createdBy,
            Instant createdAt
    ) {
    }

    public record ImageContent(String fileName, String contentType, byte[] content) {
    }

    public record CalloutRequest(String label, String description, double x, double y) {
    }
}
