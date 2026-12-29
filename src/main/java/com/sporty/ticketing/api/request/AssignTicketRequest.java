package com.sporty.ticketing.api.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssignTicketRequest(@NotBlank @Size(max = 255) String assigneeId) {
}
