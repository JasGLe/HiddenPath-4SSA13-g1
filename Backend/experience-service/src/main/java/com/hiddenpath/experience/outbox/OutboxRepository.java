package com.hiddenpath.experience.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Next batch to send. FOR UPDATE SKIP LOCKED: with 2 replicas, each relay locks different rows,
     * so an event is never sent twice by two instances at the same time.
     */
    @Query(value = "select * from outbox_events where status = 'PENDING' and next_attempt_at <= :now"
            + " order by created_at limit :batch for update skip locked", nativeQuery = true)
    List<OutboxEvent> lockNextBatch(@Param("now") Instant now, @Param("batch") int batch);

    long countByStatus(OutboxStatus status);

    Optional<OutboxEvent> findFirstByStatusOrderByCreatedAtAsc(OutboxStatus status);

    List<OutboxEvent> findByCorrelationIdOrderByCreatedAtAsc(UUID correlationId);

    List<OutboxEvent> findTop20ByAggregateIdOrderByCreatedAtDesc(UUID aggregateId);

    @Modifying
    @Query("update OutboxEvent o set o.status = com.hiddenpath.experience.outbox.OutboxStatus.PENDING,"
            + " o.attempts = 0, o.nextAttemptAt = :now, o.lastError = null"
            + " where o.status = com.hiddenpath.experience.outbox.OutboxStatus.FAILED")
    int resetFailed(@Param("now") Instant now);

    @Modifying
    @Query("delete from OutboxEvent o where o.status = com.hiddenpath.experience.outbox.OutboxStatus.SENT"
            + " and o.sentAt < :before")
    int purgeSentBefore(@Param("before") Instant before);
}
