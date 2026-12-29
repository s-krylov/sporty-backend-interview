package com.sporty.ticketing.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.sporty.ticketing.api.request.AssignTicketRequest;
import com.sporty.ticketing.api.request.CreateTicketRequest;
import com.sporty.ticketing.api.request.UpdateTicketStatusRequest;
import com.sporty.ticketing.api.response.TicketResponse;
import com.sporty.ticketing.model.TicketStatus;
import com.sporty.ticketing.service.TicketCoordinationStore;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "app.lock.wait-time=1s")
class TicketRestApiE2EIT {

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", REDIS::getFirstMappedPort);
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private RedissonClient redissonClient;

    private UUID ticketId;

    @AfterEach
    void cleanUp() {
        if (ticketId != null) {
            redissonClient.getKeys().delete(TicketCoordinationStore.STATE_PREFIX + ticketId);
        }
    }

    @Test
    void createAssignUpdateStatusAndReadTicket() {
        ResponseEntity<TicketResponse> createResponse = restTemplate.postForEntity(
                url("/tickets"),
                new CreateTicketRequest("user-001", "Login not working", "Cannot sign in"),
                TicketResponse.class);
        TicketResponse created = createResponse.getBody();
        assertThat(created).isNotNull();
        ticketId = created.ticketId();

        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createResponse.getHeaders().getLocation())
                .isEqualTo(URI.create("/tickets/" + ticketId));
        assertThat(created.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(created.assigneeId()).isNull();

        ResponseEntity<TicketResponse> assignResponse = restTemplate.exchange(
                url("/tickets/" + ticketId + "/assign"),
                HttpMethod.PATCH,
                new HttpEntity<>(new AssignTicketRequest("agent-123")),
                TicketResponse.class);
        assertThat(assignResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        TicketResponse assigned = assignResponse.getBody();
        assertThat(assigned).isNotNull();
        assertThat(assigned.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(assigned.assigneeId()).isEqualTo("agent-123");

        ResponseEntity<TicketResponse> statusResponse = restTemplate.exchange(
                url("/tickets/" + ticketId + "/status"),
                HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTicketStatusRequest(TicketStatus.RESOLVED)),
                TicketResponse.class);
        assertThat(statusResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        TicketResponse updated = statusResponse.getBody();
        assertThat(updated).isNotNull();
        assertThat(updated.status()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(updated.assigneeId()).isEqualTo("agent-123");

        ResponseEntity<TicketResponse> getResponse = restTemplate.getForEntity(
                url("/tickets/" + ticketId),
                TicketResponse.class);
        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getResponse.getBody()).isEqualTo(updated);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
