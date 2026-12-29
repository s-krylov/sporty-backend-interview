package com.sporty.ticketing.service;

import java.util.UUID;
import java.util.function.UnaryOperator;

import org.springframework.stereotype.Service;

import com.sporty.ticketing.api.response.TicketResponse;
import com.sporty.ticketing.component.DistributedLockManager;
import com.sporty.ticketing.exception.TicketAlreadyAssignedException;
import com.sporty.ticketing.exception.TicketNotFoundException;
import com.sporty.ticketing.model.TicketSnapshot;
import com.sporty.ticketing.model.TicketStatus;

@Service
public class TicketServiceImpl implements TicketService {

    private final TicketCoordinationStore coordinationStore;
    private final DistributedLockManager lockManager;

    public TicketServiceImpl(
            TicketCoordinationStore coordinationStore,
            DistributedLockManager lockManager
    ) {
        this.coordinationStore = coordinationStore;
        this.lockManager = lockManager;
    }

    @Override
    public TicketResponse create(String userId, String subject, String description) {
        TicketSnapshot created = TicketSnapshot.create(userId, subject, description);
        coordinationStore.save(created);
        return TicketResponse.from(created);
    }

    @Override
    public TicketResponse get(UUID ticketId) {
        return TicketResponse.from(findCurrent(ticketId));
    }

    @Override
    public TicketResponse updateStatus(UUID ticketId, TicketStatus status) {
        return updateLocked(ticketId, current -> current.withStatus(status));
    }

    @Override
    public TicketResponse assign(UUID ticketId, String assigneeId) {
        return updateLocked(ticketId, current -> {
            if (current.assigneeId() != null) {
                throw new TicketAlreadyAssignedException(ticketId);
            }
            return current.withAssignee(assigneeId);
        });
    }

    private TicketResponse updateLocked(UUID ticketId, UnaryOperator<TicketSnapshot> update) {
        return lockManager.executeWithLock(ticketId.toString(), () -> {
            TicketSnapshot current = findCurrent(ticketId);
            TicketSnapshot updated = update.apply(current);
            coordinationStore.save(updated);
            return TicketResponse.from(updated);
        });
    }

    private TicketSnapshot findCurrent(UUID ticketId) {
        return coordinationStore.find(ticketId)
                .orElseThrow(() -> new TicketNotFoundException(ticketId));
    }
}
