package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.integration.IntegrationDtos.AvailabilityDto;
import com.hiddenpath.experience.integration.IntegrationDtos.ReputationDto;
import com.hiddenpath.experience.services.ExperienceActivityService;
import com.hiddenpath.experience.services.ExperienceService;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * Synchronous feature (2 microservices in PARALLEL): one screen = experience + reputation of the guide
 * (user-reputation-service) + guide profile and availability (guide-service) + activity counters fed by
 * events. A dependency that is down never fails the page: its section says "unavailable" and the answer
 * carries degraded=true with the list of the services concerned.
 */
@Service
public class ExperienceOverviewService {

    private final ExperienceService experienceService;
    private final GuideClient guideClient;
    private final ReputationClient reputationClient;
    private final ResilientCaller caller;

    public ExperienceOverviewService(ExperienceService experienceService, GuideClient guideClient,
                                     ReputationClient reputationClient, ResilientCaller caller) {
        this.experienceService = experienceService;
        this.guideClient = guideClient;
        this.reputationClient = reputationClient;
        this.caller = caller;
    }

    @Schema(description = "Vue agregee d'une experience")
    public record Overview(ExperienceCard experience, ReputationSection guideReputation, GuideSection guide,
                           Activity activity,
                           @Schema(description = "true si au moins un service n'a pas repondu") boolean degraded,
                           List<String> unavailableServices, long elapsedMs) {
    }

    public record ExperienceCard(UUID id, UUID guideId, String title, String city, BigDecimal price,
                                 int durationMinutes, int maxParticipants, ExperienceStatus status) {
    }

    @Schema(description = "Reputation du guide lue dans user-reputation-service")
    public record ReputationSection(boolean available, Double averageRating, Long totalReviews, String message) {
    }

    @Schema(description = "Profil et disponibilite lus dans guide-service")
    public record GuideSection(boolean requested, boolean available, Map<String, Object> profile,
                               Boolean availableOnSlot, String message) {
    }

    @Schema(description = "Compteurs alimentes par les evenements review.created et booking.*")
    public record Activity(Double averageRating, int reviewCount, int confirmedBookings, int completedBookings) {
    }

    /** Result of one remote section: the value, or the reason why it is missing. */
    private record Section<T>(T value, String error) {
    }

    public Overview overview(UUID id, Long requestedProfileId, LocalDateTime start, LocalDateTime end) {
        if ((start == null) != (end == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indiquez start et end ensemble.");
        }
        long startedAt = System.nanoTime();
        Experience e = experienceService.findVisible(id);
        // the profile connected by the guide wins over the parameter
        Long guideProfileId = e.getGuideProfileId() != null ? e.getGuideProfileId() : requestedProfileId;
        if (start != null && guideProfileId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "guideProfileId est obligatoire tant que le guide n'a pas relie son calendrier.");
        }
        UUID guideId = e.getGuideId();

        // the three calls start at the same time: total time = slowest call, not the sum
        CompletableFuture<Section<ReputationDto>> reputation = section(
                ExperienceIntegrationService.REPUTATION_SERVICE, () -> reputationClient.getReputation(guideId));
        CompletableFuture<Section<Map<String, Object>>> profile = guideProfileId == null ? null : section(
                ExperienceIntegrationService.GUIDE_SERVICE, () -> guideClient.getGuide(guideProfileId));
        CompletableFuture<Section<AvailabilityDto>> slot = start == null ? null : section(
                ExperienceIntegrationService.GUIDE_SERVICE,
                () -> guideClient.checkAvailability(guideProfileId, start.toString(), end.toString()));

        List<String> unavailable = new ArrayList<>();
        ReputationSection reputationSection = reputationSection(reputation.join(), unavailable);
        GuideSection guideSection = guideSection(profile == null ? null : profile.join(),
                slot == null ? null : slot.join(), unavailable);
        Activity activity = new Activity(e.getAverageRating(), ExperienceActivityService.valueOf(e.getReviewCount()),
                ExperienceActivityService.valueOf(e.getConfirmedBookings()),
                ExperienceActivityService.valueOf(e.getCompletedBookings()));
        ExperienceCard card = new ExperienceCard(e.getId(), guideId, e.getTitle(), e.getCity(), e.getPrice(),
                e.getDurationMinutes(), e.getMaxParticipants(), e.getStatus());
        long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000;
        return new Overview(card, reputationSection, guideSection, activity, !unavailable.isEmpty(),
                List.copyOf(unavailable), elapsedMs);
    }

    private <T> CompletableFuture<Section<T>> section(String service, Supplier<T> action) {
        return caller.callAsync(service, action)
                .thenApply(value -> new Section<T>(value, null))
                .exceptionally(ex -> new Section<>(null, reason(ex)));
    }

    private static String reason(Throwable ex) {
        Throwable cause = ex instanceof CompletionException && ex.getCause() != null ? ex.getCause() : ex;
        if (cause instanceof ResponseStatusException rse && rse.getReason() != null) {
            return rse.getStatusCode().value() + " " + rse.getReason();
        }
        return String.valueOf(cause.getMessage());
    }

    private static ReputationSection reputationSection(Section<ReputationDto> section, List<String> unavailable) {
        if (section.value() != null) {
            return new ReputationSection(true, section.value().averageRating(), section.value().totalReviews(), null);
        }
        if (isNotFound(section.error())) {
            return new ReputationSection(true, null, 0L, "Nouveau guide : aucun avis pour l'instant.");
        }
        unavailable.add(ExperienceIntegrationService.REPUTATION_SERVICE);
        return new ReputationSection(false, null, null, section.error());
    }

    private static GuideSection guideSection(Section<Map<String, Object>> profile, Section<AvailabilityDto> slot,
                                             List<String> unavailable) {
        if (profile == null) {
            return new GuideSection(false, false, null, null,
                    "Ajoutez guideProfileId (et start, end) pour le profil et la disponibilite du guide.");
        }
        boolean profileDown = profile.value() == null && !isNotFound(profile.error());
        boolean slotDown = slot != null && slot.value() == null && !isNotFound(slot.error());
        if (profileDown || slotDown) {
            unavailable.add(ExperienceIntegrationService.GUIDE_SERVICE);
            return new GuideSection(true, false, profile.value(), null, profileDown ? profile.error() : slot.error());
        }
        if (profile.value() == null) {
            return new GuideSection(true, true, null, null, "Profil de guide introuvable dans guide-service.");
        }
        Boolean availableOnSlot = slot == null || slot.value() == null ? null : slot.value().available();
        return new GuideSection(true, true, profile.value(), availableOnSlot, null);
    }

    private static boolean isNotFound(String error) {
        return error != null && error.startsWith(String.valueOf(HttpStatus.NOT_FOUND.value()));
    }
}
