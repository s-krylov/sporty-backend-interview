package com.sporty.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sporty.ticketing.model.TicketSnapshot;
import com.sporty.ticketing.model.TicketStatus;

@ExtendWith(MockitoExtension.class)
class TicketCoordinationStoreTest {

    private static final UUID TICKET_ID = UUID.randomUUID();
    private static final String KEY = TicketCoordinationStore.STATE_PREFIX + TICKET_ID;
    private static final String JSON = "{\"ticketId\":\"" + TICKET_ID + "\"}";

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private RBucket<String> bucket;

    private TicketCoordinationStore store;

    @BeforeEach
    void setUp() {
        when(redissonClient.<String>getBucket(KEY)).thenReturn(bucket);
        store = new TicketCoordinationStore(redissonClient, objectMapper);
    }

    @Test
    void returnsEmptyWhenTicketIsMissing() {
        when(bucket.get()).thenReturn(null);

        assertThat(store.find(TICKET_ID)).isEmpty();
        verifyNoInteractions(objectMapper);
    }

    @Test
    void decodesStoredSnapshot() throws Exception {
        TicketSnapshot snapshot = snapshot();
        when(bucket.get()).thenReturn(JSON);
        when(objectMapper.readValue(JSON, TicketSnapshot.class)).thenReturn(snapshot);

        assertThat(store.find(TICKET_ID)).contains(snapshot);
    }

    @Test
    void encodesAndStoresSnapshot() throws Exception {
        TicketSnapshot snapshot = snapshot();
        when(objectMapper.writeValueAsString(snapshot)).thenReturn(JSON);

        store.save(snapshot);

        verify(bucket).set(JSON);
    }

    @Test
    void wrapsDecodingFailureWithTicketId() throws Exception {
        JsonProcessingException failure = new JsonProcessingException("invalid JSON") {};
        when(bucket.get()).thenReturn(JSON);
        when(objectMapper.readValue(JSON, TicketSnapshot.class)).thenThrow(failure);

        assertThatThrownBy(() -> store.find(TICKET_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TICKET_ID.toString())
                .hasCause(failure);
    }

    @Test
    void wrapsEncodingFailureWithTicketId() throws Exception {
        TicketSnapshot snapshot = snapshot();
        JsonProcessingException failure = new JsonProcessingException("cannot encode") {};
        when(objectMapper.writeValueAsString(snapshot)).thenThrow(failure);

        assertThatThrownBy(() -> store.save(snapshot))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TICKET_ID.toString())
                .hasCause(failure);
    }

    private TicketSnapshot snapshot() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        return new TicketSnapshot(TICKET_ID, "Subject", "Description", TicketStatus.OPEN,
                "user-001", null, now, now, 1);
    }
}
