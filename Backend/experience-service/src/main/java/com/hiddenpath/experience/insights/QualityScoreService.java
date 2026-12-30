package com.hiddenpath.experience.insights;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceImage;
import com.hiddenpath.experience.insights.QualityScore.Criterion;
import com.hiddenpath.experience.integration.ReputationGateway;
import com.hiddenpath.experience.integration.ReputationGateway.GuideReputation;
import com.hiddenpath.experience.services.ExperienceService;
import com.hiddenpath.experience.validation.ExperienceValidationEngine;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationReport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Synchronous feature (1 microservice: user-reputation-service). Score = description (25) + title (10)
 * + photos (20) + price coherence (15) + moderation rules (10) + guide reputation (20).
 */
@Service
public class QualityScoreService {

    static final int DESCRIPTION_MAX = 25;
    static final int DESCRIPTION_TARGET = 400;
    static final int TITLE_MAX = 10;
    static final int IMAGES_MAX = 20;
    static final int PRICE_MAX = 15;
    static final int RULES_MAX = 10;
    static final int REPUTATION_MAX = 20;
    static final int NEUTRAL_REPUTATION = 10;

    private final ExperienceService experienceService;
    private final ExperienceValidationEngine engine;
    private final ReputationGateway reputationGateway;

    public QualityScoreService(ExperienceService experienceService, ExperienceValidationEngine engine,
                               ReputationGateway reputationGateway) {
        this.experienceService = experienceService;
        this.engine = engine;
        this.reputationGateway = reputationGateway;
    }

    @Transactional(readOnly = true)
    public QualityScore score(UUID id) {
        Experience e = experienceService.findManageable(id);
        return compute(e, engine.context(e), reputationGateway.find(e.getGuideId()));
    }

    QualityScore compute(Experience e, ValidationContext context, GuideReputation reputation) {
        ValidationReport report = engine.evaluate(e, context);
        List<Criterion> criteria = List.of(description(e), title(e), images(e),
                price(e, context.categoryMedianPrice()), rules(report), reputation(reputation));
        int score = criteria.stream().mapToInt(Criterion::points).sum();
        List<String> tips = criteria.stream()
                .filter(c -> c.advice() != null && c.lost() > 0)
                .sorted(Comparator.comparingInt(Criterion::lost).reversed())
                .map(c -> c.advice() + " (+" + c.lost() + " points)")
                .toList();
        return new QualityScore(e.getId(), score, grade(score), !reputation.available(), criteria, tips);
    }

    static String grade(int score) {
        if (score >= 85) {
            return "A";
        }
        if (score >= 70) {
            return "B";
        }
        return score >= 50 ? "C" : "D";
    }

    private static Criterion description(Experience e) {
        int length = e.getDescription() == null ? 0 : e.getDescription().trim().length();
        int points = Math.min(DESCRIPTION_MAX, length * DESCRIPTION_MAX / DESCRIPTION_TARGET);
        String advice = points == DESCRIPTION_MAX ? null
                : "Description de " + length + " caracteres : detaillez le programme, le materiel et le point de "
                + "rendez-vous jusqu'a " + DESCRIPTION_TARGET + " caracteres";
        return new Criterion("DESCRIPTION", "Richesse de la description", points, DESCRIPTION_MAX, advice);
    }

    private static Criterion title(Experience e) {
        int length = e.getTitle() == null ? 0 : e.getTitle().trim().length();
        int points;
        if (length >= 15 && length <= 80) {
            points = TITLE_MAX;
        } else {
            points = length >= 5 ? TITLE_MAX / 2 : 0;
        }
        String advice = points == TITLE_MAX ? null : "Titre de " + length
                + " caracteres : visez 15 a 80 caracteres avec l'activite et le lieu";
        return new Criterion("TITLE", "Titre descriptif", points, TITLE_MAX, advice);
    }

    private static Criterion images(Experience e) {
        List<ExperienceImage> images = e.getImages() == null ? List.of() : e.getImages();
        boolean cover = images.stream().anyMatch(ExperienceImage::isCover);
        int points = Math.min(15, images.size() * 5) + (cover ? 5 : 0);
        String advice = null;
        if (images.size() < 3) {
            advice = images.size() + " photo(s) : ajoutez-en jusqu'a 3 pour montrer le lieu et l'activite";
        } else if (!cover) {
            advice = "Choisissez une photo de couverture";
        }
        return new Criterion("IMAGES", "Photos", points, IMAGES_MAX, advice);
    }

    private static Criterion price(Experience e, BigDecimal median) {
        String label = "Coherence du prix avec la categorie";
        if (median == null || median.signum() <= 0 || e.getPrice() == null || e.getPrice().signum() <= 0) {
            return new Criterion("PRICE", label, PRICE_MAX, PRICE_MAX, null);
        }
        double ratio = e.getPrice().divide(median, 4, RoundingMode.HALF_UP).doubleValue();
        int points;
        if (ratio >= 0.5 && ratio <= 2) {
            points = PRICE_MAX;
        } else {
            points = ratio >= 1 / 3d && ratio <= 3 ? 8 : 0;
        }
        String advice = points == PRICE_MAX ? null : "Prix de " + e.getPrice() + " TND pour une mediane de "
                + median + " TND dans la categorie : rapprochez-vous de la mediane ou justifiez l'ecart";
        return new Criterion("PRICE", label, points, PRICE_MAX, advice);
    }

    private static Criterion rules(ValidationReport report) {
        boolean ok = report.blockingCount() == 0;
        return new Criterion("RULES", "Regles de moderation", ok ? RULES_MAX : 0, RULES_MAX,
                ok ? null : "Corrigez les points bloquants : " + report.blockingSummary());
    }

    private static Criterion reputation(GuideReputation reputation) {
        String label = "Reputation du guide";
        if (!reputation.available()) {
            return new Criterion("GUIDE_REPUTATION", label, NEUTRAL_REPUTATION, REPUTATION_MAX,
                    "Service de reputation indisponible : note neutre appliquee, reessayez plus tard");
        }
        if (!reputation.hasReviews()) {
            return new Criterion("GUIDE_REPUTATION", label, NEUTRAL_REPUTATION, REPUTATION_MAX,
                    "Aucun avis pour l'instant : vos premiers avis feront monter le score");
        }
        double average = Objects.requireNonNull(reputation.reputation()).averageRating();
        int points = (int) Math.round(Math.max(0, Math.min(5, average)) / 5 * REPUTATION_MAX);
        String advice = points == REPUTATION_MAX ? null
                : "Note moyenne de " + average + "/5 : la qualite de l'accueil ameliore ce critere";
        return new Criterion("GUIDE_REPUTATION", label, points, REPUTATION_MAX, advice);
    }
}
