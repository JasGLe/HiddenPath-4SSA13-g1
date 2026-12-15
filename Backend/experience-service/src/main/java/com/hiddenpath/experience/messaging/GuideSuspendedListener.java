package com.hiddenpath.experience.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.services.ExperienceArchivalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class GuideSuspendedListener {

    private static final Logger log = LoggerFactory.getLogger(GuideSuspendedListener.class);

    private final ExperienceArchivalService archivalService;
    private final ExperienceEventPublisher publisher;
    private final ObjectMapper objectMapper;

    public GuideSuspendedListener(ExperienceArchivalService archivalService,
                                  ExperienceEventPublisher publisher,
                                  ObjectMapper objectMapper) {
        this.archivalService = archivalService;
        this.publisher = publisher;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = GuideEventsConfig.Q_GUIDE_SUSPENDED)
    public void onGuideSuspended(Message message) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(message.getBody(), EventEnvelope.class);
        } catch (Exception ex) {
            log.warn("Invalid event JSON on guide-suspended queue: {}", ex.getMessage());
            return;
        }
        if (envelope.payload() == null || envelope.payload().get("guideId") == null) {
            log.warn("GuideSuspended ignored: missing guideId in payload");
            return;
        }
        UUID guideId = UUID.fromString(envelope.payload().get("guideId").toString());

        List<Experience> archived = archivalService.archivePublishedByGuide(guideId);
        archived.forEach(publisher::publishUnpublished);
        log.info("Guide {} suspended: {} experience(s) unpublished", guideId, archived.size());
    }
}
