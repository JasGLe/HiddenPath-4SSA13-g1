package com.hiddenpath.booking.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.booking.entity.OutboxEvent;
import com.hiddenpath.booking.messaging.event.BookingEventPayload;
import com.hiddenpath.booking.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final int maxRetries;

    public OutboxPublisher(
            OutboxEventRepository outboxEventRepository,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            @Value("${outbox.max-retries:10}") int maxRetries
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.maxRetries = maxRetries;
    }

    @Scheduled(fixedDelayString = "${outbox.publish-interval-ms:5000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEvent> pending = outboxEventRepository
                .findTop50ByStatusOrderByCreatedAtAsc(OutboxEvent.OutboxStatus.PENDING);

        for (OutboxEvent event : pending) {
            try {
                BookingEventPayload payload = objectMapper.readValue(event.getPayload(), BookingEventPayload.class);
                rabbitTemplate.convertAndSend(event.getExchangeName(), event.getRoutingKey(), payload);
                event.setStatus(OutboxEvent.OutboxStatus.SENT);
                event.setSentAt(Instant.now());
                event.setLastError(null);
            } catch (Exception ex) {
                int attempts = event.getRetryCount() + 1;
                event.setRetryCount(attempts);
                String msg = ex.getMessage();
                event.setLastError(msg != null && msg.length() > 1000 ? msg.substring(0, 1000) : msg);
                if (attempts >= maxRetries) {
                    event.setStatus(OutboxEvent.OutboxStatus.FAILED);
                    log.error("Outbox event {} ({}) exceeded max retries ({}): {}",
                            event.getId(), event.getEventType(), maxRetries, msg);
                } else {
                    log.warn("Failed to publish outbox event {} ({}), attempt {}/{}: {}",
                            event.getId(), event.getEventType(), attempts, maxRetries, msg);
                }
            }
        }
    }
}
