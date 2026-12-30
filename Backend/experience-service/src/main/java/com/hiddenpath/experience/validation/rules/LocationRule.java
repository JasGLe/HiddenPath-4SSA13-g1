package com.hiddenpath.experience.validation.rules;

import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationRule;
import com.hiddenpath.experience.entities.Experience;
import org.springframework.stereotype.Component;

import java.util.List;

/** The meeting city is mandatory. */
@Component
public class LocationRule implements ValidationRule {

    @Override
    public String code() {
        return "LOCATION";
    }

    @Override
    public List<RuleViolation> check(Experience e, ValidationContext context) {
        if (e.getCity() == null || e.getCity().isBlank()) {
            return List.of(new RuleViolation(code(), Severity.BLOCKING, "city",
                    "ville manquante", "Indiquez la ville du point de rendez-vous."));
        }
        return List.of();
    }
}
