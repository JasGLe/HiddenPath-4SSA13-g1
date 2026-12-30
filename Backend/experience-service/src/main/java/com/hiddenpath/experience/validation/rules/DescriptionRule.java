package com.hiddenpath.experience.validation.rules;

import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationRule;
import com.hiddenpath.experience.entities.Experience;
import org.springframework.stereotype.Component;

import java.util.List;

/** Description long enough to inform the traveler. */
@Component
public class DescriptionRule implements ValidationRule {

    static final int MIN_LENGTH = 30;
    static final int RICH_LENGTH = 150;
    private static final String FIELD = "description";

    @Override
    public String code() {
        return "DESCRIPTION";
    }

    @Override
    public List<RuleViolation> check(Experience e, ValidationContext context) {
        int length = e.getDescription() == null ? 0 : e.getDescription().trim().length();
        if (length < MIN_LENGTH) {
            return List.of(new RuleViolation(code(), Severity.BLOCKING, FIELD,
                    "description trop courte (" + MIN_LENGTH + " caracteres minimum)",
                    "Expliquez le deroulement, ce qui est inclus et le niveau requis."));
        }
        if (length < RICH_LENGTH) {
            return List.of(new RuleViolation(code(), Severity.WARNING, FIELD,
                    "description courte (" + length + " caracteres sur " + RICH_LENGTH + " conseilles)",
                    "Ajoutez le programme heure par heure, le materiel a prevoir et le point de rendez-vous."));
        }
        return List.of();
    }
}
