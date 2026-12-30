package com.hiddenpath.experience.validation;

import java.math.BigDecimal;

/**
 * Facts about the rest of the catalogue needed by the rules (computed once per evaluation).
 *
 * @param categoryMedianPrice median price of the other PUBLISHED experiences of the category, null if too few
 * @param sameTitleCount      other experiences of the same guide with the same title
 */
public record ValidationContext(BigDecimal categoryMedianPrice, long sameTitleCount) {

    public static ValidationContext empty() {
        return new ValidationContext(null, 0);
    }
}
