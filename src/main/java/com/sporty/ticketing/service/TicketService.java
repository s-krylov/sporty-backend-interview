package com.sporty.ticketing.service;

import java.util.UUID;

import com.sporty.ticketing.api.response.TicketResponse;
import com.sporty.ticketing.model.TicketStatus;

public interface TicketService {

    TicketResponse create(String userId, String subject, String description);

    TicketResponse get(UUID ticketId);

    TicketResponse updateStatus(UUID ticketId, TicketStatus status);

    TicketResponse assign(UUID ticketId, String assigneeId);
}
