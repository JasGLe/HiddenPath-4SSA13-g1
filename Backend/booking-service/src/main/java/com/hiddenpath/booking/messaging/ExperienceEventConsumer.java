package com.hiddenpath.booking.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.booking.entity.ExperienceSnapshot;
import com.hiddenpath.booking.entity.ProcessedEvent;
import com.hiddenpath.booking.messaging.event.EventEnvelope;
import com.hiddenpath.booking.repository.ExperienceSnapshotRepository;
import com.hiddenpath.booking.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Component
public class ExperienceEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(ExperienceEventConsumer.class);

    private final ProcessedEventRepository processedEventRepository;
    private final ExperienceSnapshotRepository experienceSnapshotRepository;
    private final ObjectMapper objectMapper;

    public ExperienceEventConsumer(
            ProcessedEventRepository processedEventRepository,
            ExperienceSnapshotRepository experienceSnapshotRepository,
            ObjectMapper objectMapper
    ) {
        this.processedEventRepository = processedEventRepository;
        this.experienceSnapshotRepository = experienceSnapshotRepository;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = MessagingNames.BOOKING_EXPERIENCE_QUEUE)
    @Transactional
    public void handleExperienceEvent(Message message) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(message.getBody(), EventEnvelope.class);
        } catch (Exception ex) {
            log.error("Failed to parse experience event envelope: {}", ex.getMessage());
            throw new IllegalArgumentException("Invalid envelope", ex);
        }

        if (envelope.eventId() == null || envelope.type() == null || envelope.payload() == null) {
            log.warn("Ignoring malformed experience event (missing eventId/type/payload)");
            return;
        }

        String dedupKey = envelope.eventId().toString();
        if (processedEventRepository.existsById(dedupKey)) {
            log.debug("Skipping duplicate experience event {}", dedupKey);
            return;
        }

        Map<String, Object> p = envelope.payload();
        UUID experienceId = uuidField(p, "experienceId");
        if (experienceId == null) {
            log.warn("Ignoring experience event without experienceId: {}", dedupKey);
            return;
        }

        switch (envelope.type()) {
            case "experience.published" -> handlePublished(experienceId, p);
            case "experience.unpublished" -> handleStatusChange(experienceId, "UNPUBLISHED");
            case "experience.deleted" -> handleDeleted(experienceId);
            default -> log.debug("Ignoring unknown experience event type: {}", envelope.type());
        }

        processedEventRepository.save(new ProcessedEvent(dedupKey, envelope.type(), Instant.now()));
    }

    private void handlePublished(UUID experienceId, Map<String, Object> p) {
        ExperienceSnapshot snapshot = experienceSnapshotRepository.findById(experienceId)
                .orElseGet(ExperienceSnapshot::new);
        snapshot.setExperienceId(experienceId);
        snapshot.setGuideId(uuidField(p, "guideId"));
        snapshot.setTitle(stringField(p, "title"));
        snapshot.setPrice(decimalField(p, "price"));
        snapshot.setMaxParticipants(intField(p, "maxParticipants", 0));
        snapshot.setDurationMinutes(intField(p, "durationMinutes", 0));
        snapshot.setStatus("PUBLISHED");
        snapshot.setUpdatedAt(Instant.now());
        experienceSnapshotRepository.save(snapshot);
    }

    private void handleStatusChange(UUID experienceId, String newStatus) {
        experienceSnapshotRepository.findById(experienceId).ifPresent(snapshot -> {
            snapshot.setStatus(newStatus);
            snapshot.setUpdatedAt(Instant.now());
            experienceSnapshotRepository.save(snapshot);
        });
    }

    private void handleDeleted(UUID experienceId) {
        experienceSnapshotRepository.findById(experienceId).ifPresent(snapshot -> {
            snapshot.setStatus("DELETED");
            snapshot.setUpdatedAt(Instant.now());
            experienceSnapshotRepository.save(snapshot);
        });
    }

    private static UUID uuidField(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return null;
        try {
            return UUID.fromString(v.toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String stringField(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v != null ? v.toString() : null;
    }

    private static BigDecimal decimalField(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(v.toString());
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private static int intField(Map<String, Object> map, String key, int defaultValue) {
        Object v = map.get(key);
        if (v == null) return defaultValue;
        try {
            return Integer.parseInt(v.toString());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }
}
