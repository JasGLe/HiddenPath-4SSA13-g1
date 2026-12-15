package com.hiddenpath.userreputationservice.events.outbox;

import com.hiddenpath.userreputationservice.events.DomainEvents;
import com.hiddenpath.userreputationservice.security.BearerTokens;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * Sends unsent outbox rows to hiddenpath.events every second and waits for the broker's
 * publisher confirm before marking a row as sent. If RabbitMQ is down the batch stops at the
 * first failure and the rows are retried at the next run: late, never lost.
 * Delivery is at-least-once, consumers deduplicate on eventId.
 */
@Slf4j
@Component
public class OutboxRelay {

    static final long CONFIRM_TIMEOUT_MS = 5000;

    private final OutboxEventRepository outbox;
    private final RabbitTemplate rabbitTemplate;
    private final int batchSize;
    private final Duration keepSent;

    public OutboxRelay(OutboxEventRepository outbox,
                       RabbitTemplate rabbitTemplate,
                       @Value("${events.outbox.batch-size:50}") int batchSize,
                       @Value("${events.outbox.keep-sent-days:7}") int keepSentDays) {
        this.outbox = outbox;
        this.rabbitTemplate = rabbitTemplate;
        this.batchSize = batchSize;
        this.keepSent = Duration.ofDays(keepSentDays);
    }

    /** @return number of events sent */
    @Scheduled(fixedDelayString = "${events.outbox.relay-interval-ms:1000}")
    @Transactional
    public int relay() {
        List<OutboxEvent> batch = outbox.lockNextBatch(batchSize);
        int sent = 0;
        for (OutboxEvent event : batch) {
            try {
                publish(event);
                event.setSentAt(Instant.now());
                event.setLastError(null);
                event.setAuthToken(null); // not needed any more, don't keep tokens in the database
                sent++;
            } catch (RuntimeException e) { // AmqpException (broker down, no confirm) or anything unexpected
                event.setAttempts(event.getAttempts() + 1);
                event.setLastError(truncate(e.getMessage()));
                if (event.getAttempts() == 1 || event.getAttempts() % 30 == 0) { // no log flood while RabbitMQ is down
                    log.warn("Outbox: {} not sent yet (attempt {}): {}", event.getEventId(), event.getAttempts(),
                            e.getMessage());
                }
                break; // broker unreachable: keep the order, retry the rest at the next run
            }
        }
        if (sent > 0) {
            log.info("Outbox: {} event(s) sent to {}", sent, DomainEvents.EXCHANGE);
        }
        return sent;
    }

    /** Removes sent rows older than events.outbox.keep-sent-days (hourly). */
    @Scheduled(cron = "${events.outbox.cleanup-cron:0 0 * * * *}")
    @Transactional
    public void cleanup() {
        int deleted = outbox.deleteSentBefore(Instant.now().minus(keepSent));
        if (deleted > 0) {
            log.info("Outbox: {} old sent event(s) removed", deleted);
        }
    }

    private void publish(OutboxEvent event) {
        MessageProperties props = new MessageProperties();
        props.setMessageId(event.getEventId().toString());
        props.setType(event.getRoutingKey());
        props.setAppId(DomainEvents.SOURCE);
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        props.setTimestamp(Date.from(event.getCreatedAt()));
        if (event.getAuthToken() != null) {
            // token propagation: the consumer runs as the user who caused the event (if still valid)
            props.setHeader(BearerTokens.HEADER, BearerTokens.PREFIX + event.getAuthToken());
        }
        Message message = new Message(event.getEnvelope().getBytes(StandardCharsets.UTF_8), props);

        // publisher confirm (spring.rabbitmq.publisher-confirm-type=simple): the broker has the message
        rabbitTemplate.invoke(ops -> {
            ops.send(DomainEvents.EXCHANGE, event.getRoutingKey(), message);
            ops.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
            return null;
        });
    }

    private static String truncate(String s) {
        return s == null || s.length() <= 500 ? s : s.substring(0, 500);
    }
}
