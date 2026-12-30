package com.hiddenpath.experience.validation;

import io.swagger.v3.oas.annotations.media.Schema;

/** One explained finding of the validation engine. */
@Schema(description = "Regle non respectee, avec une suggestion de correction")
public record RuleViolation(
        @Schema(example = "PRICE_OUTLIER") String rule,
        Severity severity,
        @Schema(example = "price") String field,
        @Schema(example = "Prix 3,2 fois superieur a la mediane de la categorie (40.00).") String message,
        @Schema(example = "Un prix entre 20.00 et 80.00 est coherent avec la categorie.") String suggestion) {

    public boolean blocking() {
        return severity == Severity.BLOCKING;
    }
}
