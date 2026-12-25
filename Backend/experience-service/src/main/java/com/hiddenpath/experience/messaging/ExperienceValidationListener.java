package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ReliableEventProcessor.InvalidEventException;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Async feature 1 - automatic moderation: experience.submitted.v1 -> PUBLISHED or REJECTED (+ event).
 */
@Component
public class ExperienceValidationListener {

    private static final Logger log = LoggerFactory.getLogger(ExperienceValidationListener.class);

    private final ExperienceRepository experienceRepository;
    private final ExperienceEventPublisher publisher;
    private final ReliableEventProcessor processor;

    public ExperienceValidationListener(ExperienceRepository experienceRepository,
                                        ExperienceEventPublisher publisher,
                                        ReliableEventProcessor processor) {
        this.experienceRepository = experienceRepository;
        this.publisher = publisher;
        this.processor = processor;
    }

    @RabbitListener(queues = RabbitConfig.Q_VALIDATION)
    public void onSubmitted(Message message) {
        processor.process(message, RabbitConfig.Q_VALIDATION, this::handle);
    }

    /** Runs inside the processor's transaction. */
    void handle(EventEnvelope envelope) {
        UUID experienceId = uuid(envelope, "experienceId");
        Experience e = experienceRepository.findById(experienceId).orElse(null);
        if (e == null) {
            log.warn("Validation ignoree : experience {} introuvable", experienceId);
            return;
        }
        if (e.getStatus() != ExperienceStatus.PENDING_REVIEW) {
            log.info("Validation ignoree : experience {} au statut {}", e.getId(), e.getStatus());
            return;
        }
        List<String> problems = validate(e);
        String reason;
        if (problems.isEmpty()) {
            e.setStatus(ExperienceStatus.PUBLISHED);
            e.setRejectionReason(null);
            reason = "Validation automatique reussie";
        } else {
            e.setStatus(ExperienceStatus.REJECTED);
            reason = String.join("; ", problems);
            e.setRejectionReason(reason);
        }
        experienceRepository.save(e);
        // correlationId = submitted eventId: the whole submit -> validation -> notification chain is traceable
        publisher.publishStatusChanged(e, reason, envelope.correlationId() != null ? envelope.correlationId() : envelope.eventId());
    }

    static UUID uuid(EventEnvelope envelope, String field) {
        Object value = envelope.payload().get(field);
        if (value == null) {
            throw new InvalidEventException("missing " + field + " in payload");
        }
        try {
            return UUID.fromString(value.toString());
        } catch (IllegalArgumentException ex) {
            throw new InvalidEventException("invalid " + field + ": " + value);
        }
    }

    /** Same rules as ExperienceCreateRequest + at least one image. */
    public static List<String> validate(Experience e) {
        List<String> p = new ArrayList<>();
        if (e.getTitle() == null || e.getTitle().trim().length() < 5) p.add("titre trop court (5 caracteres minimum)");
        if (e.getDescription() == null || e.getDescription().trim().length() < 30) p.add("description trop courte (30 caracteres minimum)");
        if (e.getPrice() == null || e.getPrice().compareTo(BigDecimal.ZERO) <= 0) p.add("prix invalide");
        if (e.getDurationMinutes() <= 0) p.add("duree invalide");
        if (e.getMaxParticipants() <= 0) p.add("nombre de participants invalide");
        if (e.getCity() == null || e.getCity().isBlank()) p.add("ville manquante");
        if (e.getImages() == null || e.getImages().isEmpty()) p.add("au moins une image requise");
        return p;
    }
}
