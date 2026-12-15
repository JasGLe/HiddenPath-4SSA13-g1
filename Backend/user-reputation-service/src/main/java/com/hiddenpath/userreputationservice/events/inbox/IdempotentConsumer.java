package com.hiddenpath.userreputationservice.events.inbox;

import com.hiddenpath.userreputationservice.events.EventEnvelope;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Must be called inside the listener's transaction: if the side effect fails, the claim is
 * rolled back too and the retried message is processed again.
 */
@Slf4j
@Component
public class IdempotentConsumer {

    private final ProcessedEventRepository processed;
    private final Duration keep;

    public IdempotentConsumer(ProcessedEventRepository processed,
                              @Value("${events.inbox.keep-days:30}") int keepDays) {
        this.processed = processed;
        this.keep = Duration.ofDays(keepDays);
    }

    /** @return true the first time this consumer sees the event, false for a duplicate */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(String consumer, EventEnvelope event) {
        boolean first = processed.claim(event.eventId(), consumer, event.routingKey(), event.source(),
                Instant.now()) == 1;
        if (!first) {
            log.info("Duplicate event {} ({}) ignored by {}", event.eventId(), event.routingKey(), consumer);
        }
        return first;
    }

    /** Old rows are useless: RabbitMQ does not redeliver after days. Hourly. */
    @Scheduled(cron = "${events.inbox.cleanup-cron:0 30 * * * *}")
    @Transactional
    public void cleanup() {
        int deleted = processed.deleteProcessedBefore(Instant.now().minus(keep));
        if (deleted > 0) {
            log.info("Inbox: {} old processed event(s) removed", deleted);
        }
    }
}
