package com.hiddenpath.experience.validation;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/** Structured, explainable result of the validation engine. */
@Schema(description = "Rapport de validation explicable")
public record ValidationReport(
        @Schema(description = "true si aucune regle bloquante n'est violee") boolean accepted,
        int blockingCount,
        int warningCount,
        @Schema(description = "Nombre de regles evaluees") int rulesEvaluated,
        List<RuleViolation> violations,
        Instant evaluatedAt) {

    public static ValidationReport of(List<RuleViolation> violations, int rulesEvaluated) {
        int blocking = (int) violations.stream().filter(RuleViolation::blocking).count();
        return new ValidationReport(blocking == 0, blocking, violations.size() - blocking,
                rulesEvaluated, List.copyOf(violations), Instant.now());
    }

    /** Short human summary of the blocking violations (stored as rejectionReason, existing contract). */
    public String blockingSummary() {
        return violations.stream().filter(RuleViolation::blocking)
                .map(RuleViolation::message)
                .collect(Collectors.joining("; "));
    }
}
