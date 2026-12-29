package com.sporty.ticketing.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class TicketSnapshotTest {

    @Test
    void createsOpenUnassignedTicket() {
        Instant before = Instant.now();
        TicketSnapshot created = TicketSnapshot.create("user-001", "Subject", "Description");
        Instant after = Instant.now();

        assertThat(created.ticketId()).isNotNull();
        assertThat(created.subject()).isEqualTo("Subject");
        assertThat(created.description()).isEqualTo("Description");
        assertThat(created.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(created.userId()).isEqualTo("user-001");
        assertThat(created.assigneeId()).isNull();
        assertThat(created.createdAt()).isEqualTo(created.updatedAt());
        assertThat(created.createdAt()).isBetween(before, after);
    }

    @Test
    void statusUpdatePreservesOtherFields() {
        TicketSnapshot initial = TicketSnapshot.create("user-001", "Subject", "Description")
                .withAssignee("agent-123");

        TicketSnapshot updated = initial.withStatus(TicketStatus.RESOLVED);

        assertThat(updated.status()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(updated.updatedAt()).isAfterOrEqualTo(initial.updatedAt());
        assertThat(updated).usingRecursiveComparison()
                .ignoringFields("status", "updatedAt")
                .isEqualTo(initial);
        assertThat(initial.status()).isEqualTo(TicketStatus.OPEN);
    }

    @Test
    void assignmentPreservesOtherFields() {
        TicketSnapshot initial = TicketSnapshot.create("user-001", "Subject", "Description")
                .withStatus(TicketStatus.IN_PROGRESS);

        TicketSnapshot updated = initial.withAssignee("agent-123");

        assertThat(updated.assigneeId()).isEqualTo("agent-123");
        assertThat(updated.updatedAt()).isAfterOrEqualTo(initial.updatedAt());
        assertThat(updated).usingRecursiveComparison()
                .ignoringFields("assigneeId", "updatedAt")
                .isEqualTo(initial);
        assertThat(initial.assigneeId()).isNull();
    }
}
