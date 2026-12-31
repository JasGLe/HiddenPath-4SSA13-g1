
package com.hiddenpath.guideservice.service;

import com.hiddenpath.guideservice.entity.AvailabilityCalendar;
import com.hiddenpath.guideservice.entity.AvailabilitySlot;
import com.hiddenpath.guideservice.entity.Guide;
import com.hiddenpath.guideservice.entity.UnavailabilityPeriod;
import com.hiddenpath.guideservice.enums.SlotStatus;
import com.hiddenpath.guideservice.messaging.event.GuideAvailabilityUpdatedEvent;
import com.hiddenpath.guideservice.repository.AvailabilitySlotRepository;
import com.hiddenpath.guideservice.repository.GuideRepository;
import com.hiddenpath.guideservice.repository.UnavailabilityPeriodRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class AvailabilityManagementService {

    private final ApplicationEventPublisher eventPublisher;
    private final GuideRepository guideRepository;
    private final AvailabilitySlotRepository availabilitySlotRepository;
    private final UnavailabilityPeriodRepository unavailabilityPeriodRepository;

    public AvailabilityManagementService(
            GuideRepository guideRepository,
            AvailabilitySlotRepository availabilitySlotRepository,
            UnavailabilityPeriodRepository unavailabilityPeriodRepository,
            ApplicationEventPublisher eventPublisher) {

        this.guideRepository = guideRepository;
        this.availabilitySlotRepository = availabilitySlotRepository;
        this.unavailabilityPeriodRepository = unavailabilityPeriodRepository;
        this.eventPublisher = eventPublisher;
    }

    public AvailabilitySlot addAvailabilitySlot(
            Long guideId,
            AvailabilitySlot slot) {

        if (slot == null
                || slot.getStartDateTime() == null
                || slot.getEndDateTime() == null
                || slot.getStatus() == null) {
            throw new IllegalArgumentException(
                    "Slot start, end and status are required"
            );
        }

        validatePeriod(slot.getStartDateTime(), slot.getEndDateTime());

        Guide guide = guideRepository.findById(guideId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Guide not found with ID: " + guideId
                        )
                );

        AvailabilityCalendar calendar = guide.getAvailabilityCalendar();

        if (calendar == null) {
            throw new IllegalStateException(
                    "This guide does not have an availability calendar"
            );
        }

        slot.setCalendar(calendar);

        AvailabilitySlot savedSlot = availabilitySlotRepository.save(slot);

        eventPublisher.publishEvent(
                new GuideAvailabilityUpdatedEvent(
                        guideId,
                        guide.getKeycloakId(),
                        savedSlot.getId(),
                        savedSlot.getStartDateTime(),
                        savedSlot.getEndDateTime(),
                        savedSlot.getStatus(),
                        Instant.now()
                )
        );

        return savedSlot;
    }

    @Transactional(readOnly = true)
    public boolean checkAvailability(
            Long guideId,
            LocalDateTime requestedStart,
            LocalDateTime requestedEnd) {

        validatePeriod(requestedStart, requestedEnd);

        Guide guide = guideRepository.findById(guideId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Guide not found with ID: " + guideId
                        )
                );

        AvailabilityCalendar calendar = guide.getAvailabilityCalendar();

        if (calendar == null) {
            return false;
        }

        boolean hasAvailableSlot = calendar.getSlots().stream()
                .anyMatch(slot ->
                        slot.getStatus() == SlotStatus.AVAILABLE
                                && !slot.getStartDateTime().isAfter(requestedStart)
                                && !slot.getEndDateTime().isBefore(requestedEnd)
                );

        if (!hasAvailableSlot) {
            return false;
        }

        List<UnavailabilityPeriod> unavailablePeriods =
                unavailabilityPeriodRepository.findByGuideId(guideId);

        boolean hasConflict = unavailablePeriods.stream()
                .anyMatch(period ->
                        period.getStartDateTime().isBefore(requestedEnd)
                                && period.getEndDateTime().isAfter(requestedStart)
                );

        return !hasConflict;
    }

    private void validatePeriod(
            LocalDateTime start,
            LocalDateTime end) {

        if (start == null || end == null) {
            throw new IllegalArgumentException(
                    "Start and end date/time are required"
            );
        }

        if (!end.isAfter(start)) {
            throw new IllegalArgumentException(
                    "End date/time must be after start date/time"
            );
        }
    }
}
