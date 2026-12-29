package com.sporty.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sporty.ticketing.api.response.TicketResponse;
import com.sporty.ticketing.component.DistributedLockManager;
import com.sporty.ticketing.exception.LockAcquisitionException;
import com.sporty.ticketing.exception.TicketAlreadyAssignedException;
import com.sporty.ticketing.exception.TicketNotFoundException;
import com.sporty.ticketing.model.TicketSnapshot;
import com.sporty.ticketing.model.TicketStatus;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {

    @Mock
    private TicketCoordinationStore coordinationStore;
    @Mock
    private DistributedLockManager lockManager;

    private TicketService ticketService;

    @BeforeEach
    void setUp() {
        ticketService = new TicketServiceImpl(coordinationStore, lockManager);
    }

    @Test
    void createsAndStoresSnapshot() {
        TicketResponse response = ticketService.create("user-001", "Login not working", "Cannot sign in");

        assertThat(response.ticketId()).isNotNull();
        assertThat(response.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(response.assigneeId()).isNull();
        assertThat(response.version()).isEqualTo(1);

        ArgumentCaptor<TicketSnapshot> snapshot = ArgumentCaptor.forClass(TicketSnapshot.class);
        verify(coordinationStore).save(snapshot.capture());
        assertThat(snapshot.getValue().ticketId()).isEqualTo(response.ticketId());
    }

    @Test
    void updatesStatusFromLatestStoredSnapshot() {
        executeLockDirectly();
        TicketSnapshot current = snapshot();
        when(coordinationStore.find(current.ticketId())).thenReturn(Optional.of(current));

        TicketResponse response = ticketService.updateStatus(current.ticketId(), TicketStatus.RESOLVED);

        assertThat(response.status()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(response.version()).isEqualTo(2);
        verify(lockManager).executeWithLock(eq(current.ticketId().toString()), any());
        verify(coordinationStore).save(responseSnapshot(response));
    }

    @Test
    void assignsUnassignedTicketAndIncrementsVersion() {
        executeLockDirectly();
        TicketSnapshot current = snapshot();
        when(coordinationStore.find(current.ticketId())).thenReturn(Optional.of(current));

        TicketResponse response = ticketService.assign(current.ticketId(), "agent-123");

        assertThat(response.assigneeId()).isEqualTo("agent-123");
        assertThat(response.version()).isEqualTo(2);
        verify(coordinationStore).save(responseSnapshot(response));
    }

    @Test
    void rejectsSecondAssignmentWithoutOverwritingState() {
        executeLockDirectly();
        TicketSnapshot assigned = snapshot().withAssignee("agent-123");
        when(coordinationStore.find(assigned.ticketId())).thenReturn(Optional.of(assigned));

        assertThatThrownBy(() -> ticketService.assign(assigned.ticketId(), "agent-456"))
                .isInstanceOf(TicketAlreadyAssignedException.class);

        verify(coordinationStore, never()).save(any());
    }

    @Test
    void readsLatestStoredSnapshot() {
        TicketSnapshot current = snapshot();
        when(coordinationStore.find(current.ticketId())).thenReturn(Optional.of(current));

        TicketResponse response = ticketService.get(current.ticketId());

        assertThat(response.ticketId()).isEqualTo(current.ticketId());
        verify(coordinationStore).find(current.ticketId());
    }

    @Test
    void doesNotTouchStateWhenLockIsNotAcquired() {
        UUID ticketId = UUID.randomUUID();
        when(lockManager.<TicketResponse>executeWithLock(eq(ticketId.toString()), any()))
                .thenThrow(new LockAcquisitionException("ticket:lock:" + ticketId, "timeout"));

        assertThatThrownBy(() -> ticketService.assign(ticketId, "agent-123"))
                .isInstanceOf(LockAcquisitionException.class);

        verifyNoInteractions(coordinationStore);
    }

    @Test
    void doesNotCreateMissingTicketDuringUpdate() {
        executeLockDirectly();
        UUID ticketId = UUID.randomUUID();
        when(coordinationStore.find(ticketId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ticketService.assign(ticketId, "agent-123"))
                .isInstanceOf(TicketNotFoundException.class);

        verify(coordinationStore, never()).save(any());
    }

    private TicketSnapshot snapshot() {
        return TicketSnapshot.create("user-001", "Subject", "Description");
    }

    private TicketSnapshot responseSnapshot(TicketResponse response) {
        return new TicketSnapshot(response.ticketId(), response.subject(), response.description(), response.status(),
                response.userId(), response.assigneeId(), response.createdAt(), response.updatedAt(), response.version());
    }

    private void executeLockDirectly() {
        when(lockManager.<TicketResponse>executeWithLock(anyString(), any())).thenAnswer(invocation -> {
            Supplier<TicketResponse> action = invocation.getArgument(1);
            return action.get();
        });
    }
}
