package com.hiddenpath.experience.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class ExperienceValidationListener {

    private static final Logger log = LoggerFactory.getLogger(ExperienceValidationListener.class);

    private final ExperienceRepository experienceRepository;
    private final ExperienceEventPublisher publisher;
    private final ObjectMapper objectMapper;

    public ExperienceValidationListener(ExperienceRepository experienceRepository,
                                        ExperienceEventPublisher publisher,
                                        ObjectMapper objectMapper) {
        this.experienceRepository = experienceRepository;
        this.publisher = publisher;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = RabbitConfig.Q_VALIDATION)
    @Transactional
    public void onSubmitted(Message message) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(message.getBody(), EventEnvelope.class);
        } catch (Exception ex) {
            log.warn("Invalid event JSON on validation queue: {}", ex.getMessage());
            return;
        }
        if (envelope.payload() == null || envelope.payload().get("experienceId") == null) {
            log.warn("Validation ignored: missing experienceId in payload");
            return;
        }
        UUID experienceId = UUID.fromString(envelope.payload().get("experienceId").toString());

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
            reason = "Validation automatique reussie";
        } else {
            e.setStatus(ExperienceStatus.REJECTED);
            reason = String.join("; ", problems);
        }
        experienceRepository.save(e);
        publisher.publishStatusChanged(e, reason, envelope.eventId());
    }

    private List<String> validate(Experience e) {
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
