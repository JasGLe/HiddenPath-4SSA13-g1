package com.hiddenpath.experience.validation;

import com.hiddenpath.experience.entities.Experience;

import java.util.List;

/** Strategy: one business rule of the automatic moderation. New rule = new Spring bean, no other change. */
public interface ValidationRule {

    /** Stable identifier shown in the report (e.g. TITLE_LENGTH). */
    String code();

    /** @return the violations found, empty when the rule is satisfied. */
    List<RuleViolation> check(Experience experience, ValidationContext context);
}
