# Ticketing System — Distributed Locking

Spring Boot backend for creating support tickets, changing their status, and assigning an agent safely under concurrent access. Redis is the sole ticket store, and Redisson serializes updates across application instances.

## Stack

- Java 21+, Spring Boot 3.5
- Spring Web and Validation
- Redis + Redisson `RLock` and `RBucket`
- JUnit 5, Mockito, MockMvc, Testcontainers
- Docker Compose

## Run with Docker Compose

```bash
docker compose up --build
```

Compose starts Redis and two independent application processes:

- first API: `http://localhost:8080`;
- second API: `http://localhost:8081`;
- Redis: `localhost:6379`.

Stop the services with:

```bash
docker compose down
```

## Run locally

Prerequisites: Java 21+ and Redis on `localhost:6379`. Maven is not required; the Maven Wrapper is included.

```bash
./mvnw spring-boot:run
```

Start a second JVM against the same Redis with another HTTP port:

```bash
SERVER_PORT=8081 ./mvnw spring-boot:run
```

Optional environment variables:

| Variable | Default | Purpose |
|---|---|---|
| `REDIS_HOST` | `localhost` | Redis host |
| `REDIS_PORT` | `6379` | Redis port |
| `REDIS_PASSWORD` | empty | Redis password |
| `LOCK_PREFIX` | `ticket:lock:` | Prefix used to build distributed lock keys |
| `LOCK_WAIT_TIME` | `3s` | Maximum time to wait for a ticket lock |
| `SERVER_PORT` | `8080` | HTTP port |

## API

### Create a ticket

```bash
curl -i -X POST http://localhost:8080/tickets \
  -H 'Content-Type: application/json' \
  -d '{
    "userId": "user-001",
    "subject": "Login not working",
    "description": "I cannot sign in to my account."
  }'
```

Returns `201 Created`. A new ticket has status `open` and no assignee. Creation uses a new UUID, so there are no pre-existing concurrent writers and no update lock is needed.

### Get a ticket

```bash
curl http://localhost:8080/tickets/$TICKET_ID
```

The same ticket can be read through either application instance. A missing ticket returns `404 Not Found`.

### Update status

Allowed values: `open`, `in_progress`, `resolved`, `closed`.

```bash
curl -i -X PATCH http://localhost:8080/tickets/$TICKET_ID/status \
  -H 'Content-Type: application/json' \
  -d '{"status":"resolved"}'
```

### Assign an agent

```bash
curl -i -X PATCH http://localhost:8080/tickets/$TICKET_ID/assign \
  -H 'Content-Type: application/json' \
  -d '{"assigneeId":"agent-123"}'
```

The first assignment returns `200 OK`. Once assigned, any further assignment attempt returns `409 Conflict`. Invalid input returns `400 Bad Request`; lock wait timeout also returns `409 Conflict`.

## Storage and coordination model

Redis is the sole, authoritative in-memory ticket store. It satisfies the assignment's in-memory/mock-store requirement without a second local database.

Redis contains two logical records per ticket:

```text
ticket:lock:{ticketId}   Redisson RLock
ticket:state:{ticketId}  Authoritative JSON TicketSnapshot
```

Every status update or assignment executes in this order:

1. Acquire `ticket:lock:{ticketId}` with `tryLock`, waiting up to `LOCK_WAIT_TIME`.
2. Read the latest snapshot from `ticket:state:{ticketId}` **after acquiring the lock**.
3. Check business rules against that snapshot. Assignment is rejected if `assigneeId` is already present.
4. Create a new immutable snapshot with a new `updatedAt`.
5. Save the new snapshot to Redis.
6. Release the lock in `finally`, only if it is still owned by the current thread.

Because both update types use the same lock and read fresh state after acquiring it, a concurrent status change and assignment cannot overwrite each other with stale snapshots.

## Watchdog and failure handling

Updates call `tryLock(waitTime, unit)` without an explicit lease time. Redisson's watchdog therefore renews the lock while its owner is alive. If the process crashes, renewal stops and Redis expires the lock automatically.

| Failure point | Result |
|---|---|
| Before the Redis snapshot write | No new state is committed; the lock is released or expires |
| After the Redis write, before unlock | The update remains committed; the lock expires if the process crashed |
| Lock wait timeout | No state is changed; the request receives `409 Conflict` |

If the current thread no longer owns an acquired lock during cleanup, the manager skips `unlock()` and logs a warning. Ownership can disappear after a watchdog renewal failure and lease expiry, an explicit release, or loss of the Redis key. Calling `unlock()` in that state would fail and could mask the action's original result. Another process may already have acquired the lock, so this situation also means mutual exclusion is no longer guaranteed.

## Concurrent update test case

`TicketConcurrencyIT` runs eight concurrent assignments through two Spring contexts sharing Redis: exactly one succeeds and seven return `409 Conflict`. It also verifies that a concurrent status update and assignment are both preserved. Integration tests use Testcontainers to start disposable Redis instances automatically; only Docker is required.

Run only the concurrency scenarios:

```bash
./mvnw clean verify -Pintegration -Dit.test=TicketConcurrencyIT
```

Run the complete integration suite, including `TicketRestApiE2EIT`:

```bash
./mvnw clean verify -Pintegration
```

## AI usage and validation

Kimi K3.1 was used to generate production code and tests. Validation on Java 21: 39 unit/API tests and 3 integration/E2E tests passed using the command above. A manual Docker Compose test with two application instances also produced one successful assignment and seven conflicts.
