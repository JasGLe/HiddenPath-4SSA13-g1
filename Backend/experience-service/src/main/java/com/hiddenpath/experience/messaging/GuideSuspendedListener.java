package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.services.ExperienceArchivalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Async feature 2 - guide.suspended.v1: every PUBLISHED experience of the guide is ARCHIVED.
 * Publishes experience.unpublished.v1 (existing contract, consumed by user-reputation/booking)
 * and experience.archived.v1 (bound to booking.experience-status.queue, consumed by notification).
 */
@Component
public class GuideSuspendedListener {

    private static final Logger log = LoggerFactory.getLogger(GuideSuspendedListener.class);

    private final ExperienceArchivalService archivalService;
    private final ExperienceEventPublisher publisher;
    private final ReliableEventProcessor processor;

    public GuideSuspendedListener(ExperienceArchivalService archivalService,
                                  ExperienceEventPublisher publisher,
                                  ReliableEventProcessor processor) {
        this.archivalService = archivalService;
        this.publisher = publisher;
        this.processor = processor;
    }

    @RabbitListener(queues = GuideEventsConfig.Q_GUIDE_SUSPENDED)
    public void onGuideSuspended(Message message) {
        processor.process(message, GuideEventsConfig.Q_GUIDE_SUSPENDED, this::handle);
    }

    void handle(EventEnvelope envelope) {
        UUID guideId = ExperienceValidationListener.uuid(envelope, "guideId");
        Object reason = envelope.payload().get("reason");
        List<Experience> archived = archivalService.archivePublishedByGuide(guideId);
        UUID correlationId = envelope.correlationId() != null ? envelope.correlationId() : envelope.eventId();
        for (Experience e : archived) {
            publisher.publishUnpublished(e, ExperienceEventPublisher.CAUSE_GUIDE_SUSPENDED, correlationId);
            publisher.publishArchived(e, reason != null ? reason.toString() : "Guide suspendu", correlationId);
        }
        log.info("Guide {} suspended: {} experience(s) archived", guideId, archived.size());
    }
}
