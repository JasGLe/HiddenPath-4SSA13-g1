package com.hiddenpath.guideservice.messaging;

import com.hiddenpath.guideservice.enums.SlotStatus;
import com.hiddenpath.guideservice.messaging.event.GuideAvailabilityUpdatedEvent;
import com.hiddenpath.guideservice.messaging.event.GuideUnavailabilityDeclaredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Sends the guide a notification once the change is saved. A broker failure is only logged. */
@Component
public class GuideEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(GuideEventPublisher.class);

    private static final String SOURCE = "guide-service";
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy 'at' HH:mm", Locale.ENGLISH);

    private final RabbitTemplate rabbitTemplate;

    public GuideEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onGuideAvailabilityUpdated(GuideAvailabilityUpdatedEvent event) {
        boolean available = event.status() == SlotStatus.AVAILABLE;
        publish(MessagingNames.GUIDE_AVAILABILITY_UPDATED, event.keycloakId(), event.occurredAt(),
                "GUIDE_AVAILABILITY_UPDATED",
                available ? "Availability added" : "Blocked time added",
                "You are " + (available ? "available" : "not available") + " "
                        + period(event.startDateTime(), event.endDateTime()) + ".",
                Map.of("guideId", event.guideId(),
                        "slotId", event.slotId(),
                        "status", event.status().name(),
                        "startDateTime", event.startDateTime().toString(),
                        "endDateTime", event.endDateTime().toString()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onGuideUnavailabilityDeclared(GuideUnavailabilityDeclaredEvent event) {
        publish(MessagingNames.GUIDE_UNAVAILABILITY_DECLARED, event.keycloakId(), event.occurredAt(),
                "GUIDE_UNAVAILABILITY_DECLARED", "Unavailability saved",
                "You are marked as unavailable " + period(event.startDateTime(), event.endDateTime()) + ".",
                Map.of("guideId", event.guideId(),
                        "periodId", event.periodId(),
                        "startDateTime", event.startDateTime().toString(),
                        "endDateTime", event.endDateTime().toString()));
    }

    private void publish(String routingKey, String keycloakId, Instant occurredAt,
                         String type, String title, String text, Map<String, Object> data) {
        try {
            rabbitTemplate.convertAndSend(MessagingNames.EXCHANGE, routingKey,
                    new NotificationMessage(UUID.randomUUID(), occurredAt, SOURCE,
                            keycloakId, type, title, text, data));
            log.info("Guide event published: {}", routingKey);
        } catch (AmqpException exception) {
            log.error("Could not publish Guide event: {}", routingKey, exception);
        }
    }

    private static String period(LocalDateTime start, LocalDateTime end) {
        return "from " + DATE.format(start) + " to " + DATE.format(end);
    }
}
