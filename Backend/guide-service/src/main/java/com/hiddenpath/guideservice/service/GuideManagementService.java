package com.hiddenpath.guideservice.service;

import com.hiddenpath.guideservice.entity.AvailabilityCalendar;
import com.hiddenpath.guideservice.entity.Guide;
import com.hiddenpath.guideservice.repository.GuideRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Guides known by this service: a Keycloak id and a calendar. Their profile is in user-reputation-service. */
@Service
public class GuideManagementService {

    private final GuideRepository guideRepository;

    public GuideManagementService(GuideRepository guideRepository) {
        this.guideRepository = guideRepository;
    }

    /**
     * The guide with their calendar, created if missing: when an admin approves the guide, or on the
     * first visit of a guide approved before that. Not transactional: when two calls create it at the
     * same time, the second insert fails alone and the guide is read again.
     */
    public Guide getOrCreate(String keycloakId) {
        return guideRepository.findByKeycloakId(keycloakId).orElseGet(() -> {
            Guide guide = new Guide();
            guide.setKeycloakId(keycloakId);
            AvailabilityCalendar calendar = new AvailabilityCalendar();
            calendar.setGuide(guide);
            guide.setAvailabilityCalendar(calendar); // saved with the guide (cascade)
            try {
                return guideRepository.saveAndFlush(guide);
            } catch (DataIntegrityViolationException alreadyCreated) {
                return guideRepository.findByKeycloakId(keycloakId).orElseThrow(() -> alreadyCreated);
            }
        });
    }

    /** @param id the calendar number or the Keycloak id of the guide */
    public Guide getGuide(String id) {
        return findGuide(id).orElseThrow(() ->
                new EntityNotFoundException("Guide not found with ID: " + id));
    }

    public Optional<Guide> findGuide(String id) {
        if (id.matches("\\d{1,18}")) {
            return guideRepository.findById(Long.valueOf(id));
        }
        try {
            return guideRepository.findByKeycloakId(UUID.fromString(id).toString());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid guide ID: " + id);
        }
    }

    public List<Guide> getAllGuides() {
        return guideRepository.findAll();
    }
}
