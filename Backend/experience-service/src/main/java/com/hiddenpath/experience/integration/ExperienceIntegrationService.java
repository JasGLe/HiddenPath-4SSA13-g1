package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.integration.IntegrationDtos.*;
import com.hiddenpath.experience.messaging.ExperienceEventPublisher;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class ExperienceIntegrationService {

    private static final double MIN_RATING = 3.0;

    private final ExperienceRepository experienceRepository;
    private final GuideClient guideClient;
    private final ReputationClient reputationClient;
    private final ExperienceEventPublisher publisher;

    public ExperienceIntegrationService(ExperienceRepository experienceRepository,
                                        GuideClient guideClient,
                                        ReputationClient reputationClient,
                                        ExperienceEventPublisher publisher) {
        this.experienceRepository = experienceRepository;
        this.guideClient = guideClient;
        this.reputationClient = reputationClient;
        this.publisher = publisher;
    }

    private <T> T call(String service, Supplier<T> action) {
        try {
            return action.get();
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Ressource introuvable dans " + service + ".");
        } catch (FeignException.Unauthorized | FeignException.Forbidden e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Jeton Bearer requis pour appeler " + service + ".");
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Service " + service + " indisponible, reessayez plus tard.");
        }
    }

    private Experience load(UUID id) {
        return experienceRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Experience introuvable."));
    }

    private ExperienceSummary summary(Experience e) {
        return new ExperienceSummary(e.getId(), e.getGuideId(), e.getTitle(),
                e.getCity(), e.getStatus());
    }

    private boolean reputationOk(ReputationDto r) {
        return r.totalReviews() == 0 || r.averageRating() >= MIN_RATING;
    }

    public GuideReputationView guideReputation(UUID id) {
        Experience e = load(id);
        ReputationDto rep = call("user-reputation-service",
                () -> reputationClient.getReputation(e.getGuideId()));
        return new GuideReputationView(summary(e), rep);
    }

    public GuideAvailabilityView guideAvailability(UUID id, Long guideProfileId,
                                                   LocalDateTime start, LocalDateTime end) {
        Experience e = load(id);
        AvailabilityDto dto = call("guide-service",
                () -> guideClient.checkAvailability(guideProfileId, start.toString(), end.toString()));
        return new GuideAvailabilityView(summary(e), guideProfileId, start, end, dto.available());
    }

    public SubmissionResult submit(UUID id, Long guideProfileId) {
        Experience e = load(id);
        if (e.getStatus() != ExperienceStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seule une experience en brouillon peut etre soumise.");
        }
        if (guideProfileId != null) {
            call("guide-service", () -> guideClient.getGuide(guideProfileId));
        }
        ReputationDto rep = call("user-reputation-service",
                () -> reputationClient.getReputation(e.getGuideId()));
        if (!reputationOk(rep)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Reputation du guide insuffisante (note moyenne " + rep.averageRating() + ").");
        }
        e.setStatus(ExperienceStatus.PENDING_REVIEW);
        experienceRepository.save(e);
        publisher.publishSubmitted(e, guideProfileId);
        return new SubmissionResult(e.getId(), e.getStatus(),
                "Experience soumise a la moderation.");
    }

    public BookingReadiness bookingReadiness(UUID id, Long guideProfileId,
                                             LocalDateTime start, LocalDateTime end) {
        Experience e = load(id);
        AvailabilityDto availability = call("guide-service",
                () -> guideClient.checkAvailability(guideProfileId, start.toString(), end.toString()));
        ReputationDto rep = call("user-reputation-service",
                () -> reputationClient.getReputation(e.getGuideId()));
        boolean repOk = reputationOk(rep);
        boolean published = e.getStatus() == ExperienceStatus.PUBLISHED;
        boolean bookable = availability.available() && repOk && published;
        String reason = bookable ? "Reservable"
                : !published ? "Experience non publiee"
                : !availability.available() ? "Guide indisponible sur ce creneau"
                : "Reputation du guide insuffisante";
        return new BookingReadiness(summary(e), availability.available(),
                rep.averageRating(), rep.totalReviews(), bookable, reason);
    }
}