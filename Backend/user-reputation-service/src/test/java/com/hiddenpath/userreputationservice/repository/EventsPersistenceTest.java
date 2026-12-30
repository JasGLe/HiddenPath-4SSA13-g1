package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.events.inbox.ProcessedEventRepository;
import com.hiddenpath.userreputationservice.events.outbox.OutboxEvent;
import com.hiddenpath.userreputationservice.events.outbox.OutboxEventRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** PostgreSQL specifics of the events: ON CONFLICT claim (idempotency) and FOR UPDATE SKIP LOCKED (outbox). */
@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EventsPersistenceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired ProcessedEventRepository processed;
    @Autowired OutboxEventRepository outbox;
    @Autowired PlatformTransactionManager transactionManager;

    static OutboxEvent row(Instant createdAt, Instant sentAt) {
        return OutboxEvent.builder().eventId(UUID.randomUUID()).type("user.created").routingKey("user.created.v1")
                .envelope("{}").createdAt(createdAt).sentAt(sentAt).build();
    }

    @Test
    void claim_firstTimeOnly_perConsumer() {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.now();

        assertThat(processed.claim(eventId, "a", "booking.completed.v1", "booking-service", now)).isEqualTo(1);
        assertThat(processed.claim(eventId, "a", "booking.completed.v1", "booking-service", now)).isZero();
        assertThat(processed.claim(eventId, "b", "booking.completed.v1", "booking-service", now)).isEqualTo(1);
    }

    @Test
    void nextBatch_unsentOldestFirst() {
        Instant t = Instant.parse("2026-12-14T10:00:00Z");
        OutboxEvent newer = outbox.save(row(t.plusSeconds(10), null));
        OutboxEvent older = outbox.save(row(t, null));
        outbox.save(row(t.minusSeconds(10), t));
        outbox.flush();

        assertThat(outbox.lockNextBatch(10)).extracting(OutboxEvent::getEventId)
                .containsExactly(older.getEventId(), newer.getEventId());
        assertThat(outbox.lockNextBatch(1)).hasSize(1);
    }

    @AfterEach
    void cleanUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(s -> outbox.deleteAll());
    }

    /** Two relays (two instances) at the same time never get the same rows. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void skipLocked_twoRelaysGetDifferentRows() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            outbox.save(row(Instant.now(), null));
            outbox.save(row(Instant.now().plusMillis(1), null));
        });

        CountDownLatch firstLocked = new CountDownLatch(1);
        CountDownLatch secondDone = new CountDownLatch(1);
        CompletableFuture<List<OutboxEvent>> first = CompletableFuture.supplyAsync(() -> tx.execute(s -> {
            List<OutboxEvent> rows = outbox.lockNextBatch(1);
            firstLocked.countDown();
            await(secondDone); // keep the lock while the second relay runs
            return rows;
        }));
        firstLocked.await(10, TimeUnit.SECONDS);
        List<OutboxEvent> second = tx.execute(s -> outbox.lockNextBatch(10));
        secondDone.countDown();

        assertThat(second).hasSize(1);
        assertThat(first.get(10, TimeUnit.SECONDS)).hasSize(1);
        assertThat(second.get(0).getEventId()).isNotEqualTo(first.get().get(0).getEventId());
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
