package com.hiddenpath.experience.insights;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.insights.PriceSuggestion.Line;
import com.hiddenpath.experience.integration.ReputationGateway;
import com.hiddenpath.experience.integration.ReputationGateway.GuideReputation;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.services.ExperienceService;
import com.hiddenpath.experience.validation.ExperienceValidationEngine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Synchronous feature (1 microservice: user-reputation-service). Suggested price = median hourly rate of
 * the comparable PUBLISHED experiences (same city if enough, else whole category) x duration, adjusted by
 * the reputation of the guide, rounded. Every number of the answer can be explained.
 */
@Service
public class PriceSuggestionService {

    static final String SCOPE_CITY = "CITY";
    static final String SCOPE_CATEGORY = "CATEGORY";
    private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final ExperienceService experienceService;
    private final ExperienceRepository experiences;
    private final ReputationGateway reputationGateway;
    private final int minSamples;
    private final int minReviews;
    private final double highRating;
    private final double lowRating;
    private final BigDecimal adjustmentPercent;
    private final BigDecimal rangePercent;
    private final BigDecimal roundingStep;

    public PriceSuggestionService(ExperienceService experienceService, ExperienceRepository experiences,
                                  ReputationGateway reputationGateway,
                                  @Value("${pricing.suggestion.min-samples:3}") int minSamples,
                                  @Value("${pricing.suggestion.min-reviews:3}") int minReviews,
                                  @Value("${pricing.suggestion.high-rating:4.5}") double highRating,
                                  @Value("${pricing.suggestion.low-rating:3.5}") double lowRating,
                                  @Value("${pricing.suggestion.reputation-adjustment-percent:10}") int adjustmentPercent,
                                  @Value("${pricing.suggestion.range-percent:15}") int rangePercent,
                                  @Value("${pricing.suggestion.rounding-step:5}") int roundingStep) {
        this.experienceService = experienceService;
        this.experiences = experiences;
        this.reputationGateway = reputationGateway;
        this.minSamples = Math.max(ExperienceValidationEngine.MIN_SAMPLES_FOR_MEDIAN, minSamples);
        this.minReviews = minReviews;
        this.highRating = highRating;
        this.lowRating = lowRating;
        this.adjustmentPercent = BigDecimal.valueOf(adjustmentPercent);
        this.rangePercent = BigDecimal.valueOf(rangePercent);
        this.roundingStep = BigDecimal.valueOf(Math.max(1, roundingStep));
    }

    @Transactional(readOnly = true)
    public PriceSuggestion suggest(UUID id) {
        Experience e = experienceService.findManageable(id);
        List<Experience> category = experiences.findPublishedPeers(e.getCategory().getId(), e.getId());
        List<Experience> city = category.stream().filter(p -> sameCity(p, e)).toList();
        if (city.size() >= minSamples) {
            return compute(e, city, SCOPE_CITY, reputationGateway.find(e.getGuideId()));
        }
        if (category.size() >= minSamples) {
            return compute(e, category, SCOPE_CATEGORY, reputationGateway.find(e.getGuideId()));
        }
        return new PriceSuggestion(e.getId(), false, null, category.size(), e.getPrice(), null, null, null, false,
                List.of(), "Pas assez d'annonces publiees comparables dans la categorie (" + category.size()
                + " sur " + minSamples + " necessaires) pour conseiller un prix.");
    }

    PriceSuggestion compute(Experience e, List<Experience> peers, String scope, GuideReputation reputation) {
        BigDecimal hours = BigDecimal.valueOf(e.getDurationMinutes()).divide(MINUTES_PER_HOUR, 4, RoundingMode.HALF_UP);
        BigDecimal hourly = ExperienceValidationEngine.median(peers.stream().map(PriceSuggestionService::hourlyRate)
                .toList()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal base = hourly.multiply(hours).setScale(2, RoundingMode.HALF_UP);
        BigDecimal percent = reputationPercent(reputation);
        BigDecimal adjustment = base.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal suggested = round(base.add(adjustment));
        BigDecimal margin = suggested.multiply(rangePercent).divide(HUNDRED, 2, RoundingMode.HALF_UP);

        String where = SCOPE_CITY.equals(scope) ? "a " + e.getCity() : "dans toute la categorie";
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("Tarif horaire median de " + peers.size() + " annonces " + where, hourly));
        lines.add(new Line("Base pour " + e.getDurationMinutes() + " minutes", base));
        lines.add(new Line(reputationLabel(reputation, percent), adjustment));
        lines.add(new Line("Prix conseille (arrondi a " + roundingStep + " TND)", suggested));
        String explanation = suggested + " TND : mediane de " + hourly + " TND/heure sur " + peers.size()
                + " annonces " + where + ", pour " + e.getDurationMinutes() + " minutes. "
                + reputationLabel(reputation, percent) + ".";
        return new PriceSuggestion(e.getId(), true, scope, peers.size(), e.getPrice(), suggested,
                suggested.subtract(margin), suggested.add(margin), !reputation.available(), lines, explanation);
    }

    private BigDecimal reputationPercent(GuideReputation reputation) {
        if (!reputation.available() || reputation.reputation().totalReviews() < minReviews) {
            return BigDecimal.ZERO;
        }
        double average = reputation.reputation().averageRating();
        if (average >= highRating) {
            return adjustmentPercent;
        }
        return average < lowRating ? adjustmentPercent.negate() : BigDecimal.ZERO;
    }

    private String reputationLabel(GuideReputation reputation, BigDecimal percent) {
        if (!reputation.available()) {
            return "Reputation du guide indisponible : aucun ajustement";
        }
        if (percent.signum() == 0) {
            return "Reputation du guide : aucun ajustement (moins de " + minReviews
                    + " avis ou note entre " + lowRating + " et " + highRating + ")";
        }
        String sign = percent.signum() > 0 ? "+" : "-";
        return "Reputation du guide (" + reputation.reputation().averageRating() + "/5) : " + sign
                + percent.abs() + " %";
    }

    private BigDecimal round(BigDecimal value) {
        BigDecimal steps = value.divide(roundingStep, 0, RoundingMode.HALF_UP).max(BigDecimal.ONE);
        return steps.multiply(roundingStep).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal hourlyRate(Experience e) {
        return e.getPrice().multiply(MINUTES_PER_HOUR)
                .divide(BigDecimal.valueOf(e.getDurationMinutes()), 4, RoundingMode.HALF_UP);
    }

    private static boolean sameCity(Experience a, Experience b) {
        return a.getCity() != null && b.getCity() != null && a.getCity().trim().equalsIgnoreCase(b.getCity().trim());
    }
}
