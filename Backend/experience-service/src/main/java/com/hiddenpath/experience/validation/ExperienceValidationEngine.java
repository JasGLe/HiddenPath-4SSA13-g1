package com.hiddenpath.experience.validation;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Runs every {@link ValidationRule} bean (pattern Strategy) and builds an explainable report.
 * Used by the asynchronous moderation (experience.submitted.v1) and by POST /{id}/validate-preview.
 */
@Component
public class ExperienceValidationEngine {

    /** Below this number of comparable experiences the median is not meaningful. */
    public static final int MIN_SAMPLES_FOR_MEDIAN = 3;
    /** Used instead of the id of a not yet saved experience (JPQL "e.id <> :id" needs a value). */
    private static final UUID UNSAVED_ID = new UUID(0L, 0L);

    private final List<ValidationRule> rules;
    private final ExperienceRepository experiences;

    public ExperienceValidationEngine(List<ValidationRule> rules, ExperienceRepository experiences) {
        this.rules = rules.stream().sorted(Comparator.comparing(ValidationRule::code)).toList();
        this.experiences = experiences;
    }

    public ValidationReport evaluate(Experience experience) {
        return evaluate(experience, context(experience));
    }

    public ValidationReport evaluate(Experience experience, ValidationContext context) {
        List<RuleViolation> violations = new ArrayList<>();
        for (ValidationRule rule : rules) {
            violations.addAll(rule.check(experience, context));
        }
        violations.sort(Comparator.comparing(RuleViolation::severity).thenComparing(RuleViolation::rule));
        return ValidationReport.of(violations, rules.size());
    }

    public List<String> ruleCodes() {
        return rules.stream().map(ValidationRule::code).toList();
    }

    public ValidationContext context(Experience e) {
        UUID selfId = e.getId() == null ? UNSAVED_ID : e.getId();
        BigDecimal median = null;
        if (e.getCategory() != null && e.getCategory().getId() != null) {
            List<BigDecimal> prices = experiences.findComparablePrices(
                    e.getCategory().getId(), ExperienceStatus.PUBLISHED, selfId);
            median = median(prices);
        }
        long sameTitle = 0;
        if (e.getGuideId() != null && e.getTitle() != null) {
            sameTitle = experiences.countSameTitleForGuide(e.getGuideId(), e.getTitle().trim(), selfId);
        }
        return new ValidationContext(median, sameTitle);
    }

    /** Median of at least MIN_SAMPLES_FOR_MEDIAN values, null with fewer (not meaningful). */
    public static BigDecimal median(List<BigDecimal> values) {
        List<BigDecimal> sorted = values.stream().filter(java.util.Objects::nonNull).sorted().toList();
        if (sorted.size() < MIN_SAMPLES_FOR_MEDIAN) {
            return null;
        }
        int middle = sorted.size() / 2;
        if (sorted.size() % 2 == 1) {
            return sorted.get(middle);
        }
        return sorted.get(middle - 1).add(sorted.get(middle)).divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }
}
