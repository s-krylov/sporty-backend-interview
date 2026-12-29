package com.sporty.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.sporty.ticketing.TicketingApplication;
import com.sporty.ticketing.api.response.TicketResponse;
import com.sporty.ticketing.exception.TicketAlreadyAssignedException;
import com.sporty.ticketing.model.TicketStatus;

@Testcontainers
class TicketConcurrencyIT {

    private static final int CONTENDERS = 8;

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379);

    private final List<UUID> createdTicketIds = new ArrayList<>();

    private ConfigurableApplicationContext firstContext;
    private ConfigurableApplicationContext secondContext;
    private TicketService firstInstance;
    private TicketService secondInstance;

    @BeforeEach
    void setUp() {
        createdTicketIds.clear();
        firstContext = startInstance("first");
        secondContext = startInstance("second");
        firstInstance = firstContext.getBean(TicketService.class);
        secondInstance = secondContext.getBean(TicketService.class);
    }

    @AfterEach
    void tearDown() {
        if (firstContext != null) {
            RedissonClient redissonClient = firstContext.getBean(RedissonClient.class);
            for (UUID ticketId : createdTicketIds) {
                redissonClient.getKeys().delete(
                        TicketCoordinationStore.STATE_PREFIX + ticketId,
                        "ticket:lock:" + ticketId
                );
            }
        }
        if (secondContext != null) {
            secondContext.close();
        }
        if (firstContext != null) {
            firstContext.close();
        }
    }

    @Test
    void onlyOneOfManyConcurrentAssignmentsCanSucceed() throws Exception {
        UUID ticketId = createTicket().ticketId();
        ExecutorService executor = Executors.newFixedThreadPool(CONTENDERS);
        CountDownLatch ready = new CountDownLatch(CONTENDERS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();

        try {
            for (int index = 0; index < CONTENDERS; index++) {
                TicketService instance = index % 2 == 0 ? firstInstance : secondInstance;
                String agent = "agent-" + index;
                results.add(executor.submit(() -> assign(instance, ticketId, agent, ready, start)));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            int successes = 0;
            int conflicts = 0;
            String winningAgent = null;
            for (Future<String> result : results) {
                try {
                    winningAgent = result.get(20, TimeUnit.SECONDS);
                    successes++;
                } catch (ExecutionException exception) {
                    assertThat(exception.getCause()).isInstanceOf(TicketAlreadyAssignedException.class);
                    conflicts++;
                }
            }

            assertThat(successes).isEqualTo(1);
            assertThat(conflicts).isEqualTo(CONTENDERS - 1);

            TicketResponse firstView = firstInstance.get(ticketId);
            TicketResponse secondView = secondInstance.get(ticketId);
            assertThat(firstView.assigneeId()).isEqualTo(winningAgent);
            assertThat(secondView.assigneeId()).isEqualTo(winningAgent);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentStatusAndAssignmentDoNotLoseEitherUpdate() throws Exception {
        UUID ticketId = createTicket().ticketId();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<TicketResponse> statusUpdate = executor.submit(() -> {
                ready.countDown();
                start.await();
                return firstInstance.updateStatus(ticketId, TicketStatus.RESOLVED);
            });
            Future<TicketResponse> assignment = executor.submit(() -> {
                ready.countDown();
                start.await();
                return secondInstance.assign(ticketId, "agent-123");
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            statusUpdate.get(20, TimeUnit.SECONDS);
            assignment.get(20, TimeUnit.SECONDS);

            TicketResponse firstView = firstInstance.get(ticketId);
            TicketResponse secondView = secondInstance.get(ticketId);
            assertThat(firstView.status()).isEqualTo(TicketStatus.RESOLVED);
            assertThat(secondView.status()).isEqualTo(TicketStatus.RESOLVED);
            assertThat(firstView.assigneeId()).isEqualTo("agent-123");
            assertThat(secondView.assigneeId()).isEqualTo("agent-123");
        } finally {
            executor.shutdownNow();
        }
    }

    private TicketResponse createTicket() {
        TicketResponse created = firstInstance.create("user-001", "Subject", "Description");
        createdTicketIds.add(created.ticketId());
        return created;
    }

    private ConfigurableApplicationContext startInstance(String name) {
        return new SpringApplicationBuilder(TicketingApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.application.name=ticketing-" + name,
                        "--spring.data.redis.host=" + REDIS.getHost(),
                        "--spring.data.redis.port=" + REDIS.getFirstMappedPort(),
                        "--app.lock.wait-time=5s"
                );
    }

    private String assign(
            TicketService service,
            UUID ticketId,
            String agent,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        start.await();
        return service.assign(ticketId, agent).assigneeId();
    }
}
