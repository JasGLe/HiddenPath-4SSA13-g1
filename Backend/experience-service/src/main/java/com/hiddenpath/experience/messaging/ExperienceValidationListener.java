package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ExperienceEvents.ExperienceSubmittedEvent;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Component
public class ExperienceValidationListener {

    private static final Logger log = LoggerFactory.getLogger(ExperienceValidationListener.class);

    private final ExperienceRepository experienceRepository;
    private final ExperienceEventPublisher publisher;

    public ExperienceValidationListener(ExperienceRepository experienceRepository,
                                        ExperienceEventPublisher publisher) {
        this.experienceRepository = experienceRepository;
        this.publisher = publisher;
    }

    @RabbitListener(queues = RabbitConfig.Q_VALIDATION)
    @Transactional
    public void onSubmitted(ExperienceSubmittedEvent event) {
        Experience e = experienceRepository.findById(event.experienceId()).orElse(null);
        if (e == null) {
            log.warn("Validation ignoree : experience {} introuvable", event.experienceId());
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
        publisher.publishStatusChanged(e, reason);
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