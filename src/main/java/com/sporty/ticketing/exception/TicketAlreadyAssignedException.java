package com.sporty.ticketing.exception;

import java.util.UUID;

public class TicketAlreadyAssignedException extends RuntimeException {
    public TicketAlreadyAssignedException(UUID ticketId) {
        super("Ticket is already assigned: " + ticketId);
    }
}
