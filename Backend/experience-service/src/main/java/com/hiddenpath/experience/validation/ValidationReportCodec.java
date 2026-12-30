package com.hiddenpath.experience.validation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** JSON (de)serialization of the report stored in experiences.validation_report. */
@Component
public class ValidationReportCodec {

    private final ObjectMapper objectMapper;

    public ValidationReportCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String write(ValidationReport report) {
        try {
            return objectMapper.writeValueAsString(report);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Rapport de validation non serialisable", ex);
        }
    }

    public Optional<ValidationReport> read(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, ValidationReport.class));
        } catch (JsonProcessingException ex) {
            return Optional.empty();
        }
    }
}
