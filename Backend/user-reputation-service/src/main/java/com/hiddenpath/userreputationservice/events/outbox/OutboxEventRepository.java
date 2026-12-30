package com.hiddenpath.userreputationservice.events.outbox;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Oldest unsent events, row-locked. SKIP LOCKED: when several instances run the relay at the
     * same time, each one takes different rows, so an event is never sent twice by two relays.
     */
    @Query(value = """
            SELECT * FROM outbox_event
            WHERE sent_at IS NULL
            ORDER BY created_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> lockNextBatch(@Param("limit") int limit);

    Page<OutboxEvent> findBySentAtIsNull(Pageable pageable);

    long countBySentAtIsNull();

    @Modifying
    @Query("DELETE FROM OutboxEvent o WHERE o.sentAt IS NOT NULL AND o.sentAt < :before")
    int deleteSentBefore(@Param("before") Instant before);
}
