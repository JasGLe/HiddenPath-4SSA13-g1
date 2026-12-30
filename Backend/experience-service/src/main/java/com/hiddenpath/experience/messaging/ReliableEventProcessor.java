package com.hiddenpath.experience.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.experience.entities.ProcessedEvent;
import com.hiddenpath.experience.repositories.ProcessedEventRepository;
import com.hiddenpath.experience.tracing.Correlation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Common delivery guarantees of the experience-service consumers:
 * <ol>
 *   <li>invalid message (bad JSON, missing field) -> sent once to the DLQ, never retried (no infinite loop);</li>
 *   <li>duplicate eventId -> ignored (idempotence, row of processed_events inserted first, in the transaction
 *       of the handler: safe even when two replicas receive the same delivery at the same time);</li>
 *   <li>technical failure -> bounded retry (max-attempts, exponential backoff) then DLQ.</li>
 * </ol>
 * The message is always acknowledged at the end (AUTO ack), so RabbitMQ never redelivers it forever.
 */
@Component
public class ReliableEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(ReliableEventProcessor.class);

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEvents;
    private final TransactionTemplate tx;
    private final RabbitTemplate rabbitTemplate;
    private final int maxAttempts;
    private final long backoffMs;

    public ReliableEventProcessor(ObjectMapper objectMapper,
                                  ProcessedEventRepository processedEvents,
                                  TransactionTemplate tx,
                                  RabbitTemplate rabbitTemplate,
                                  @Value("${messaging.retry.max-attempts:3}") int maxAttempts,
                                  @Value("${messaging.retry.backoff-ms:500}") long backoffMs) {
        this.objectMapper = objectMapper;
        this.processedEvents = processedEvents;
        this.tx = tx;
        this.rabbitTemplate = rabbitTemplate;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoffMs = Math.max(0, backoffMs);
    }

    /** @return the outcome, useful for tests and logs. */
    public Outcome process(Message message, String queue, Consumer<EventEnvelope> handler) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(message.getBody(), EventEnvelope.class);
        } catch (Exception ex) {
            deadLetter(message, queue, "invalid JSON: " + ex.getMessage());
            return Outcome.DEAD_LETTERED;
        }
        if (envelope.eventId() == null || envelope.payload() == null) {
            deadLetter(message, queue, "missing eventId or payload");
            return Outcome.DEAD_LETTERED;
        }
        String key = queue + ":" + envelope.eventId();
        for (int attempt = 1; ; attempt++) {
            try {
                Boolean done = tx.execute(status -> {
                    if (processedEvents.existsById(key) || claimedByAnotherInstance(key)) {
                        status.setRollbackOnly();
                        return Boolean.FALSE;
                    }
                    handleWithCorrelation(envelope, handler);
                    return Boolean.TRUE;
                });
                if (Boolean.FALSE.equals(done)) {
                    log.info("Duplicate event {} on {} ignored", envelope.eventId(), queue);
                    return Outcome.DUPLICATE;
                }
                return Outcome.PROCESSED;
            } catch (InvalidEventException ex) {
                deadLetter(message, queue, ex.getMessage());
                return Outcome.DEAD_LETTERED;
            } catch (RuntimeException ex) {
                if (attempt >= maxAttempts) {
                    deadLetter(message, queue, "failed after " + attempt + " attempts: " + ex.getMessage());
                    return Outcome.DEAD_LETTERED;
                }
                log.warn("Attempt {}/{} failed for event {} on {}: {}", attempt, maxAttempts,
                        envelope.eventId(), queue, ex.getMessage());
                sleep(backoffMs * (1L << (attempt - 1)));
            }
        }
    }

    /**
     * Claims the event BEFORE handling it: the INSERT of the idempotence row waits for a concurrent
     * transaction on the same key (another replica that received the same delivery) and fails on the
     * primary key once that transaction commits. The claim is rolled back with the handler when it fails,
     * so a retry is still possible.
     */
    private boolean claimedByAnotherInstance(String key) {
        try {
            processedEvents.saveAndFlush(new ProcessedEvent(key));
            return false;
        } catch (DataIntegrityViolationException ex) {
            log.info("Event {} is already handled by another instance", key);
            return true;
        }
    }

    /** The logs, the status history and the events produced by the handler carry the id of the chain. */
    private static void handleWithCorrelation(EventEnvelope envelope, Consumer<EventEnvelope> handler) {
        UUID id = envelope.correlationId() == null ? envelope.eventId() : envelope.correlationId();
        MDC.put(Correlation.KEY, id.toString());
        try {
            handler.accept(envelope);
        } finally {
            MDC.remove(Correlation.KEY);
        }
    }

    private void deadLetter(Message message, String queue, String reason) {
        log.warn("Message sent to {}.dlq: {}", queue, reason);
        try {
            MessageProperties props = message.getMessageProperties();
            props.setHeader("x-death-reason", reason);
            props.setHeader("x-original-queue", queue);
            rabbitTemplate.send(RabbitConfig.DLX, queue + ".dlq", message);
        } catch (RuntimeException ex) {
            log.error("Could not dead-letter message from {}: {}", queue, ex.getMessage());
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public enum Outcome { PROCESSED, DUPLICATE, DEAD_LETTERED }

    /** Business-invalid event: never retried, goes straight to the DLQ. */
    public static class InvalidEventException extends RuntimeException {
        public InvalidEventException(String message) {
            super(message);
        }
    }
}
