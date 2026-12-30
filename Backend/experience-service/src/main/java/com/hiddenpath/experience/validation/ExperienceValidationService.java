package com.hiddenpath.experience.validation;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.services.ExperienceService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** Dry-run of the moderation rules and access to the last stored report (owner or admin only). */
@Service
public class ExperienceValidationService {

    private final ExperienceService experienceService;
    private final ExperienceValidationEngine engine;
    private final ValidationReportCodec codec;

    public ExperienceValidationService(ExperienceService experienceService,
                                       ExperienceValidationEngine engine,
                                       ValidationReportCodec codec) {
        this.experienceService = experienceService;
        this.engine = engine;
        this.codec = codec;
    }

    /** Runs every rule without changing the status: the guide fixes the problems before submitting. */
    @Transactional(readOnly = true)
    public ValidationReport preview(UUID id) {
        Experience e = experienceService.findManageable(id);
        return engine.evaluate(e);
    }

    /** Report produced by the last automatic moderation. */
    @Transactional(readOnly = true)
    public ValidationReport lastReport(UUID id) {
        Experience e = experienceService.findManageable(id);
        return codec.read(e.getValidationReport())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Aucun rapport : cette experience n'a pas encore ete moderee."));
    }
}
