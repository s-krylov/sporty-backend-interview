package com.sporty.ticketing.api;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.sporty.ticketing.api.response.TicketResponse;
import com.sporty.ticketing.exception.TicketAlreadyAssignedException;
import com.sporty.ticketing.exception.TicketNotFoundException;
import com.sporty.ticketing.model.TicketStatus;
import com.sporty.ticketing.service.TicketService;

@WebMvcTest(TicketRestController.class)
class TicketRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketService ticketService;

    @Test
    void createsTicket() throws Exception {
        UUID ticketId = UUID.randomUUID();
        TicketResponse response = response(ticketId);
        when(ticketService.create("user-001", "Login not working", "Cannot sign in")).thenReturn(response);

        mockMvc.perform(post("/tickets")
                        .contentType("application/json")
                        .content("""
                                {
                                  "userId": "user-001",
                                  "subject": "Login not working",
                                  "description": "Cannot sign in"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/tickets/" + ticketId))
                .andExpect(jsonPath("$.ticketId").value(ticketId.toString()))
                .andExpect(jsonPath("$.status").value("open"))
                .andExpect(jsonPath("$.assigneeId").doesNotExist());
    }

    @Test
    void getsTicket() throws Exception {
        UUID ticketId = UUID.randomUUID();
        when(ticketService.get(ticketId)).thenReturn(response(ticketId));

        mockMvc.perform(get("/tickets/{ticketId}", ticketId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").value(ticketId.toString()))
                .andExpect(jsonPath("$.subject").value("Login not working"));
    }

    @Test
    void updatesTicketStatus() throws Exception {
        UUID ticketId = UUID.randomUUID();
        TicketResponse response = response(ticketId, TicketStatus.RESOLVED, null, 2);
        when(ticketService.updateStatus(ticketId, TicketStatus.RESOLVED)).thenReturn(response);

        mockMvc.perform(patch("/tickets/{ticketId}/status", ticketId)
                        .contentType("application/json")
                        .content("{\"status\":\"resolved\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("resolved"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void assignsTicket() throws Exception {
        UUID ticketId = UUID.randomUUID();
        TicketResponse response = response(ticketId, TicketStatus.OPEN, "agent-123", 2);
        when(ticketService.assign(ticketId, "agent-123")).thenReturn(response);

        mockMvc.perform(patch("/tickets/{ticketId}/assign", ticketId)
                        .contentType("application/json")
                        .content("{\"assigneeId\":\"agent-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeId").value("agent-123"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void returnsConflictForSecondAssignment() throws Exception {
        UUID ticketId = UUID.randomUUID();
        when(ticketService.assign(eq(ticketId), anyString()))
                .thenThrow(new TicketAlreadyAssignedException(ticketId));

        mockMvc.perform(patch("/tickets/{ticketId}/assign", ticketId)
                        .contentType("application/json")
                        .content("{\"assigneeId\":\"agent-456\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Ticket is already assigned: " + ticketId));
    }

    @Test
    void returnsNotFoundForMissingTicket() throws Exception {
        UUID ticketId = UUID.randomUUID();
        when(ticketService.get(ticketId)).thenThrow(new TicketNotFoundException(ticketId));

        mockMvc.perform(get("/tickets/{ticketId}", ticketId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ticket not found: " + ticketId));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mockMvc.perform(post("/tickets")
                        .contentType("application/json")
                        .content("{\"userId\":\"\",\"subject\":\"\",\"description\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("userId")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("subject")))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());

        verifyNoInteractions(ticketService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"status\":\"deleted\"}",
            "{\"status\":null}"
    })
    void rejectsInvalidStatus(String content) throws Exception {
        mockMvc.perform(patch("/tickets/{ticketId}/status", UUID.randomUUID())
                        .contentType("application/json")
                        .content(content))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(ticketService);
    }

    @Test
    void rejectsMalformedTicketId() throws Exception {
        mockMvc.perform(patch("/tickets/not-a-uuid/status")
                        .contentType("application/json")
                        .content("{\"status\":\"resolved\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ticketService);
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("tooLongIdentifierRequests")
    void rejectsTooLongIdentifier(MockHttpServletRequestBuilder request, String field) throws Exception {
        mockMvc.perform(request.contentType("application/json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(field)));

        verifyNoInteractions(ticketService);
    }

    private static Stream<Arguments> tooLongIdentifierRequests() {
        return Stream.of(
                Arguments.of(
                        post("/tickets").content("{\"userId\":\"" + "u".repeat(256)
                                + "\",\"subject\":\"Subject\",\"description\":\"Description\"}"),
                        "userId"
                ),
                Arguments.of(
                        patch("/tickets/{ticketId}/assign", UUID.randomUUID())
                                .content("{\"assigneeId\":\"" + "a".repeat(256) + "\"}"),
                        "assigneeId"
                )
        );
    }

    private TicketResponse response(UUID ticketId) {
        return response(ticketId, TicketStatus.OPEN, null, 1);
    }

    private TicketResponse response(UUID ticketId, TicketStatus status, String assigneeId, long version) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        return new TicketResponse(ticketId, "Login not working", "Cannot sign in", status,
                "user-001", assigneeId, now, now, version);
    }
}
