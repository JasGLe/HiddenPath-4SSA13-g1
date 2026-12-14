package com.hiddenpath.userreputationservice.events.inbox;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEvent.Key> {

    /**
     * Claims an event for a consumer. 1 = first time (process it), 0 = already processed (skip).
     * The primary key makes a concurrent duplicate wait for the first transaction, then get 0.
     */
    @Modifying
    @Query(value = """
            INSERT INTO processed_event (event_id, consumer, event_type, source, processed_at)
            VALUES (:eventId, :consumer, :eventType, :source, :processedAt)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int claim(@Param("eventId") UUID eventId,
              @Param("consumer") String consumer,
              @Param("eventType") String eventType,
              @Param("source") String source,
              @Param("processedAt") Instant processedAt);

    Page<ProcessedEvent> findByConsumer(String consumer, Pageable pageable);

    @Modifying
    @Query("DELETE FROM ProcessedEvent p WHERE p.processedAt < :before")
    int deleteProcessedBefore(@Param("before") Instant before);
}
