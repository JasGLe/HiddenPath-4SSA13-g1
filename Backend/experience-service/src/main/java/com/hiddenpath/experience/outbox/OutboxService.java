package com.hiddenpath.experience.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Monitoring and administration of the outbox (admin endpoints, Prometheus gauge). */
@Service
public class OutboxService {

    private final OutboxRepository outbox;

    public OutboxService(OutboxRepository outbox, ObjectProvider<MeterRegistry> meterRegistry) {
        this.outbox = outbox;
        MeterRegistry registry = meterRegistry.getIfAvailable();
        if (registry != null) {
            Gauge.builder("experience.outbox.pending", outbox, r -> r.countByStatus(OutboxStatus.PENDING))
                    .description("Evenements en attente dans l'outbox").register(registry);
        }
    }

    @Transactional(readOnly = true)
    public OutboxStats stats() {
        Instant oldest = outbox.findFirstByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING)
                .map(OutboxEvent::getCreatedAt).orElse(null);
        long age = oldest == null ? 0 : Math.max(0, Duration.between(oldest, Instant.now()).toSeconds());
        return new OutboxStats(outbox.countByStatus(OutboxStatus.PENDING), outbox.countByStatus(OutboxStatus.SENT),
                outbox.countByStatus(OutboxStatus.FAILED), oldest, age);
    }

    /** FAILED -> PENDING with a fresh attempt counter (after the cause was fixed). */
    @Transactional
    public int retryFailed() {
        return outbox.resetFailed(Instant.now());
    }
}
