package com.sporty.ticketing.api.response;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.sporty.ticketing.model.TicketSnapshot;
import com.sporty.ticketing.model.TicketStatus;

class TicketResponseTest {

    @Test
    void mapsEverySnapshotField() {
        TicketSnapshot snapshot = TicketSnapshot.create("user-001", "Subject", "Description")
                .withAssignee("agent-123")
                .withStatus(TicketStatus.RESOLVED);

        TicketResponse response = TicketResponse.from(snapshot);

        assertThat(response.ticketId()).isEqualTo(snapshot.ticketId());
        assertThat(response.subject()).isEqualTo(snapshot.subject());
        assertThat(response.description()).isEqualTo(snapshot.description());
        assertThat(response.status()).isEqualTo(snapshot.status());
        assertThat(response.userId()).isEqualTo(snapshot.userId());
        assertThat(response.assigneeId()).isEqualTo(snapshot.assigneeId());
        assertThat(response.createdAt()).isEqualTo(snapshot.createdAt());
        assertThat(response.updatedAt()).isEqualTo(snapshot.updatedAt());
        assertThat(response.version()).isEqualTo(snapshot.version());
    }
}
