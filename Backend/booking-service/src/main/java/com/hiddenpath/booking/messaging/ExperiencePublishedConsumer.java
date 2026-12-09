package com.hiddenpath.booking.messaging;

import com.hiddenpath.booking.entity.ExperienceSnapshot;
import com.hiddenpath.booking.entity.ProcessedEvent;
import com.hiddenpath.booking.messaging.event.ExperiencePublishedEvent;
import com.hiddenpath.booking.repository.ExperienceSnapshotRepository;
import com.hiddenpath.booking.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

@Component
public class ExperiencePublishedConsumer {

    private static final Logger log = LoggerFactory.getLogger(ExperiencePublishedConsumer.class);

    private final ProcessedEventRepository processedEventRepository;
    private final ExperienceSnapshotRepository experienceSnapshotRepository;

    public ExperiencePublishedConsumer(
            ProcessedEventRepository processedEventRepository,
            ExperienceSnapshotRepository experienceSnapshotRepository
    ) {
        this.processedEventRepository = processedEventRepository;
        this.experienceSnapshotRepository = experienceSnapshotRepository;
    }

    @RabbitListener(queues = MessagingNames.BOOKING_EXPERIENCE_PUBLISHED_QUEUE)
    @Transactional
    public void handleExperiencePublished(ExperiencePublishedEvent event) {
        if (event == null || event.experienceId() == null) {
            log.warn("Ignoring invalid ExperiencePublishedEvent: {}", event);
            return;
        }

        String dedupKey = (event.eventId() != null && !event.eventId().isBlank())
                ? event.eventId()
                : "ExperiencePublished:" + event.experienceId();

        if (processedEventRepository.existsById(dedupKey)) {
            log.debug("Skipping duplicate ExperiencePublishedEvent {}", dedupKey);
            return;
        }

        ExperienceSnapshot snapshot = experienceSnapshotRepository.findById(event.experienceId())
                .orElseGet(ExperienceSnapshot::new);
        snapshot.setExperienceId(event.experienceId());
        snapshot.setGuideId(event.guideId());
        snapshot.setTitle(event.title());
        snapshot.setPrice(event.price() != null ? event.price() : BigDecimal.ZERO);
        snapshot.setMaxParticipants(event.maxParticipants());
        snapshot.setDurationMinutes(event.durationMinutes());
        snapshot.setStatus(event.status() != null ? event.status() : "PUBLISHED");
        snapshot.setUpdatedAt(Instant.now());

        experienceSnapshotRepository.save(snapshot);
        processedEventRepository.save(new ProcessedEvent(dedupKey, "ExperiencePublished", Instant.now()));
    }
}
