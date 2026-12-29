package com.sporty.ticketing.model;

import java.time.Instant;
import java.util.UUID;

public record TicketSnapshot(
        UUID ticketId,
        String subject,
        String description,
        TicketStatus status,
        String userId,
        String assigneeId,
        Instant createdAt,
        Instant updatedAt,
        long version
) {
    public static TicketSnapshot create(String userId, String subject, String description) {
        Instant now = Instant.now();
        return new TicketSnapshot(
            UUID.randomUUID(),
            subject,
            description,
            TicketStatus.OPEN,
            userId,
            null,
            now,
            now,
            1
        );
    }

    public TicketSnapshot withStatus(TicketStatus newStatus) {
        return new TicketSnapshot(
            ticketId, subject, description, newStatus, userId, assigneeId, createdAt, Instant.now(), version + 1
        );
    }

    public TicketSnapshot withAssignee(String newAssigneeId) {
        return new TicketSnapshot(
            ticketId, subject, description, status, userId, newAssigneeId, createdAt, Instant.now(), version + 1
        );
    }
}
