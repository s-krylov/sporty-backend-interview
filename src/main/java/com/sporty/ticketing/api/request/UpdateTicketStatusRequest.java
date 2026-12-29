package com.sporty.ticketing.api.request;

import com.sporty.ticketing.model.TicketStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateTicketStatusRequest(@NotNull TicketStatus status) {
}
