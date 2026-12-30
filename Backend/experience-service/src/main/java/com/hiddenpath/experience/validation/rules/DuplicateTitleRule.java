package com.hiddenpath.experience.validation.rules;

import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationRule;
import com.hiddenpath.experience.entities.Experience;
import org.springframework.stereotype.Component;

import java.util.List;

/** The same guide cannot publish two experiences with the same title (copy detection). */
@Component
public class DuplicateTitleRule implements ValidationRule {

    @Override
    public String code() {
        return "DUPLICATE_TITLE";
    }

    @Override
    public List<RuleViolation> check(Experience e, ValidationContext context) {
        if (context.sameTitleCount() > 0) {
            return List.of(new RuleViolation(code(), Severity.BLOCKING, "title",
                    "vous avez deja une experience avec ce titre",
                    "Modifiez l'experience existante ou precisez ce qui differe dans le titre."));
        }
        return List.of();
    }
}
