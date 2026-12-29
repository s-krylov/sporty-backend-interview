package com.sporty.ticketing.api.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTicketRequest(
        @NotBlank @Size(max = 255) String userId,
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 4000) String description
) {
}
