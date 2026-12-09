package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.messaging.GuideEvents.GuideSuspendedEvent;
import com.hiddenpath.experience.services.ExperienceArchivalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class GuideSuspendedListener {

    private static final Logger log = LoggerFactory.getLogger(GuideSuspendedListener.class);

    private final ExperienceArchivalService archivalService;
    private final ExperienceEventPublisher publisher;

    public GuideSuspendedListener(ExperienceArchivalService archivalService,
                                  ExperienceEventPublisher publisher) {
        this.archivalService = archivalService;
        this.publisher = publisher;
    }

    @RabbitListener(queues = GuideEventsConfig.Q_GUIDE_SUSPENDED)
    public void onGuideSuspended(GuideSuspendedEvent event) {
        if (event == null || event.guideId() == null) {
            log.warn("GuideSuspended ignore : guideId manquant");
            return;
        }
        List<Experience> archived = archivalService.archivePublishedByGuide(event.guideId());
        archived.forEach(publisher::publishArchived);
        log.info("Guide {} suspendu : {} experience(s) archivee(s)", event.guideId(), archived.size());
    }
}