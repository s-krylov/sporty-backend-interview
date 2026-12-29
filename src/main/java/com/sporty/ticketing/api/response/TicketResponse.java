package com.sporty.ticketing.api.response;

import java.time.Instant;
import java.util.UUID;

import com.sporty.ticketing.model.TicketSnapshot;
import com.sporty.ticketing.model.TicketStatus;

public record TicketResponse(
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
    public static TicketResponse from(TicketSnapshot ticket) {
        return new TicketResponse(
                ticket.ticketId(),
                ticket.subject(),
                ticket.description(),
                ticket.status(),
                ticket.userId(),
                ticket.assigneeId(),
                ticket.createdAt(),
                ticket.updatedAt(),
                ticket.version()
        );
    }
}
