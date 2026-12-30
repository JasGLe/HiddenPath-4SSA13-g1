package com.hiddenpath.experience.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.experience.messaging.EventEnvelope;
import com.hiddenpath.experience.messaging.RabbitConfig;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * Sends the PENDING outbox rows to RabbitMQ (at-least-once). Failure -> exponential backoff
 * (1 s, 2 s, 4 s ... capped), FAILED after max-attempts. Consumers are idempotent on eventId, so a resend
 * after a crash between "sent" and "commit" is harmless.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final String CORRELATION_KEY = "correlationId";

    private final OutboxRepository outbox;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tx;
    private final int batchSize;
    private final int maxAttempts;
    private final Duration maxBackoff;
    private final Duration retention;
    private final MeterRegistry meters;

    public OutboxRelay(OutboxRepository outbox, RabbitTemplate rabbitTemplate, ObjectMapper objectMapper,
                       TransactionTemplate tx,
                       @Value("${outbox.batch-size:50}") int batchSize,
                       @Value("${outbox.max-attempts:10}") int maxAttempts,
                       @Value("${outbox.max-backoff-seconds:60}") long maxBackoffSeconds,
                       @Value("${outbox.retention-hours:72}") long retentionHours,
                       ObjectProvider<MeterRegistry> meterRegistry) {
        this.outbox = outbox;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.tx = tx;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.maxBackoff = Duration.ofSeconds(maxBackoffSeconds);
        this.retention = Duration.ofHours(retentionHours);
        this.meters = meterRegistry.getIfAvailable();
    }

    @Scheduled(fixedDelayString = "${outbox.poll-ms:1000}", initialDelayString = "${outbox.initial-delay-ms:5000}")
    public void relay() {
        Integer sent = tx.execute(status -> sendBatch(Instant.now()));
        if (sent != null && sent > 0) {
            log.debug("Outbox : {} evenement(s) envoye(s)", sent);
        }
    }

    /** One batch inside the caller's transaction (rows stay locked until commit). */
    int sendBatch(Instant now) {
        List<OutboxEvent> batch = outbox.lockNextBatch(now, batchSize);
        int sent = 0;
        for (OutboxEvent event : batch) {
            if (sendOne(event, now)) {
                sent++;
            }
        }
        return sent;
    }

    boolean sendOne(OutboxEvent event, Instant now) {
        MDC.put(CORRELATION_KEY, String.valueOf(event.getCorrelationId()));
        try {
            rabbitTemplate.send(RabbitConfig.EXCHANGE, event.getRoutingKey(), toMessage(event));
            event.setStatus(OutboxStatus.SENT);
            event.setSentAt(now);
            event.setLastError(null);
            count("sent");
            log.info("Outbox -> RabbitMQ : {} (event {}, correlation {})", event.getRoutingKey(), event.getId(),
                    event.getCorrelationId());
            return true;
        } catch (RuntimeException | IOException ex) {
            scheduleRetry(event, now, ex.getMessage());
            return false;
        } finally {
            MDC.remove(CORRELATION_KEY);
        }
    }

    void scheduleRetry(OutboxEvent event, Instant now, String error) {
        int attempts = event.getAttempts() + 1;
        event.setAttempts(attempts);
        event.setLastError(error == null ? "unknown error" : truncate(error));
        if (attempts >= maxAttempts) {
            event.setStatus(OutboxStatus.FAILED);
            count("failed");
            log.error("Outbox : {} abandonne apres {} tentatives : {}", event.getId(), attempts, error);
            return;
        }
        event.setNextAttemptAt(now.plus(backoff(attempts)));
        count("retried");
        log.warn("Outbox : envoi de {} reporte (tentative {}/{}) : {}", event.getId(), attempts, maxAttempts, error);
    }

    Duration backoff(int attempts) {
        long seconds = 1L << Math.min(attempts - 1, 20);
        Duration d = Duration.ofSeconds(seconds);
        return d.compareTo(maxBackoff) > 0 ? maxBackoff : d;
    }

    Message toMessage(OutboxEvent event) throws IOException {
        EventEnvelope envelope = objectMapper.readValue(event.getPayload(), EventEnvelope.class);
        MessageProperties props = new MessageProperties();
        props.setMessageId(event.getId().toString());
        props.setCorrelationId(String.valueOf(event.getCorrelationId()));
        props.setType(event.getRoutingKey());
        props.setAppId(RabbitConfig.SOURCE);
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        props.setTimestamp(Date.from(envelope.occurredAt()));
        props.setHeader("X-Correlation-Id", String.valueOf(event.getCorrelationId()));
        return new Message(event.getPayload().getBytes(StandardCharsets.UTF_8), props);
    }

    /** Housekeeping: SENT rows are kept retention-hours for the trace endpoint, then deleted. */
    @Scheduled(cron = "${outbox.purge-cron:0 15 3 * * *}")
    public void purge() {
        Integer deleted = tx.execute(status -> outbox.purgeSentBefore(Instant.now().minus(retention)));
        log.info("Outbox : {} evenement(s) envoye(s) purge(s)", deleted);
    }

    private void count(String outcome) {
        if (meters != null) {
            meters.counter("experience.outbox.events", "outcome", outcome).increment();
        }
    }

    private static String truncate(String s) {
        return s.length() > 990 ? s.substring(0, 990) : s;
    }
}
