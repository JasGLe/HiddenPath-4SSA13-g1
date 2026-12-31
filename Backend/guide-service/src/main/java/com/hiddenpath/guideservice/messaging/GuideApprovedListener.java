package com.hiddenpath.guideservice.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.hiddenpath.guideservice.service.GuideManagementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** An admin approved a guide application: the guide gets a calendar. Receiving it twice changes nothing. */
@Component
public class GuideApprovedListener {

    private static final Logger log = LoggerFactory.getLogger(GuideApprovedListener.class);

    private final GuideManagementService guides;

    public GuideApprovedListener(GuideManagementService guides) {
        this.guides = guides;
    }

    @RabbitListener(queues = MessagingNames.GUIDE_EVENTS_QUEUE)
    public void onApplicationDecided(Envelope event) {
        Decision decision = event.payload();
        if (decision == null || !decision.approved()) {
            return;
        }
        if (decision.guideId() == null) {
            // older user-reputation-service: the calendar is created on the guide's first visit instead
            log.warn("Approved application {} without guideId", decision.applicationId());
            return;
        }
        log.info("Guide {} approved: calendar {}", decision.guideId(),
                guides.getOrCreate(decision.guideId().toString()).getId());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Envelope(UUID eventId, Decision payload) {}

    /** @param guideId Keycloak id of the approved user */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Decision(UUID applicationId, UUID guideId, boolean approved) {}
}
