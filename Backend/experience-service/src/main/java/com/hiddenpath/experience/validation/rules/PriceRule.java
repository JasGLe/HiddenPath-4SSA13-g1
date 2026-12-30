package com.hiddenpath.experience.validation.rules;

import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationRule;
import com.hiddenpath.experience.entities.Experience;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Positive price, and coherent with the median price of the category (outlier detection). */
@Component
public class PriceRule implements ValidationRule {

    /** Price more than OUTLIER_FACTOR times above (or below) the median is reported. */
    static final BigDecimal OUTLIER_FACTOR = BigDecimal.valueOf(3);
    private static final String FIELD = "price";

    @Override
    public String code() {
        return "PRICE";
    }

    @Override
    public List<RuleViolation> check(Experience e, ValidationContext context) {
        BigDecimal price = e.getPrice();
        if (price == null || price.signum() <= 0) {
            return List.of(new RuleViolation(code(), Severity.BLOCKING, FIELD,
                    "prix invalide", "Indiquez un prix strictement positif en TND."));
        }
        BigDecimal median = context.categoryMedianPrice();
        if (median == null || median.signum() <= 0) {
            return List.of();
        }
        BigDecimal low = median.divide(OUTLIER_FACTOR, 2, RoundingMode.HALF_UP);
        BigDecimal high = median.multiply(OUTLIER_FACTOR);
        String range = "Un prix entre " + low + " et " + high + " TND est coherent avec la categorie (mediane "
                + median + " TND).";
        if (price.compareTo(high) > 0) {
            return List.of(new RuleViolation(code(), Severity.WARNING, FIELD,
                    "prix " + ratio(price, median) + " fois superieur a la mediane de la categorie", range));
        }
        if (price.compareTo(low) < 0) {
            return List.of(new RuleViolation(code(), Severity.WARNING, FIELD,
                    "prix " + ratio(median, price) + " fois inferieur a la mediane de la categorie", range));
        }
        return List.of();
    }

    private static BigDecimal ratio(BigDecimal a, BigDecimal b) {
        return a.divide(b, 1, RoundingMode.HALF_UP);
    }
}
