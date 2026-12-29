package com.sporty.ticketing.service;

import java.util.Optional;
import java.util.UUID;

import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sporty.ticketing.model.TicketSnapshot;

@Component
public class TicketCoordinationStore {

    public static final String STATE_PREFIX = "ticket:state:";

    private final RedissonClient redissonClient;
    private final ObjectMapper objectMapper;

    public TicketCoordinationStore(RedissonClient redissonClient, ObjectMapper objectMapper) {
        this.redissonClient = redissonClient;
        this.objectMapper = objectMapper;
    }

    public Optional<TicketSnapshot> find(UUID ticketId) {
        String json = bucket(ticketId).get();
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, TicketSnapshot.class));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not decode ticket snapshot: " + ticketId, exception);
        }
    }

    public void save(TicketSnapshot snapshot) {
        try {
            bucket(snapshot.ticketId()).set(objectMapper.writeValueAsString(snapshot));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not encode ticket snapshot: " + snapshot.ticketId(), exception);
        }
    }

    private RBucket<String> bucket(UUID ticketId) {
        return redissonClient.getBucket(STATE_PREFIX + ticketId);
    }
}
