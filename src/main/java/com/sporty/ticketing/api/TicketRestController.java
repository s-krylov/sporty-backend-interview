package com.sporty.ticketing.api;

import com.sporty.ticketing.api.request.AssignTicketRequest;
import com.sporty.ticketing.api.request.CreateTicketRequest;
import com.sporty.ticketing.api.request.UpdateTicketStatusRequest;
import com.sporty.ticketing.api.response.TicketResponse;
import com.sporty.ticketing.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/tickets")
public class TicketRestController {

    private final TicketService ticketService;

    public TicketRestController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping
    public ResponseEntity<TicketResponse> create(@Valid @RequestBody CreateTicketRequest request) {
        TicketResponse response = ticketService.create(request.userId(), request.subject(), request.description());
        return ResponseEntity.created(URI.create("/tickets/" + response.ticketId())).body(response);
    }

    @GetMapping("/{ticketId}")
    public TicketResponse get(@PathVariable UUID ticketId) {
        return ticketService.get(ticketId);
    }

    @PatchMapping("/{ticketId}/status")
    public TicketResponse updateStatus(
            @PathVariable UUID ticketId,
            @Valid @RequestBody UpdateTicketStatusRequest request
    ) {
        return ticketService.updateStatus(ticketId, request.status());
    }

    @PatchMapping("/{ticketId}/assign")
    public TicketResponse assign(
            @PathVariable UUID ticketId,
            @Valid @RequestBody AssignTicketRequest request
    ) {
        return ticketService.assign(ticketId, request.assigneeId());
    }
}
