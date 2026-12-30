
package com.hiddenpath.guideservice.service;
import org.springframework.context.ApplicationEventPublisher;
import com.hiddenpath.guideservice.messaging.event.GuideAvailabilityUpdatedEvent;
import com.hiddenpath.guideservice.entity.AvailabilityCalendar;
import com.hiddenpath.guideservice.entity.AvailabilitySlot;
import com.hiddenpath.guideservice.entity.Guide;
import com.hiddenpath.guideservice.entity.UnavailabilityPeriod;
import com.hiddenpath.guideservice.enums.SlotStatus;
import com.hiddenpath.guideservice.messaging.event.GuideAvailabilityUpdatedEvent;
import com.hiddenpath.guideservice.repository.AvailabilityCalendarRepository;
import com.hiddenpath.guideservice.repository.AvailabilitySlotRepository;
import com.hiddenpath.guideservice.repository.GuideRepository;
import com.hiddenpath.guideservice.repository.UnavailabilityPeriodRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class AvailabilityManagementService {
    private final ApplicationEventPublisher eventPublisher;
    private final GuideRepository guideRepository;
    private final AvailabilityCalendarRepository calendarRepository;
    private final AvailabilitySlotRepository availabilitySlotRepository;
    private final UnavailabilityPeriodRepository unavailabilityPeriodRepository;

    public AvailabilityManagementService(
            GuideRepository guideRepository,
            AvailabilityCalendarRepository calendarRepository,
            AvailabilitySlotRepository availabilitySlotRepository,
            UnavailabilityPeriodRepository unavailabilityPeriodRepository,
            ApplicationEventPublisher eventPublisher) {

        this.guideRepository = guideRepository;
        this.calendarRepository = calendarRepository;
        this.availabilitySlotRepository = availabilitySlotRepository;
        this.unavailabilityPeriodRepository = unavailabilityPeriodRepository;
        this.eventPublisher = eventPublisher;
    }

    // 1. Add an availability slot to a guide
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

        guideRepository.findById(guideId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Guide not found with ID: " + guideId
                        )
                );

        AvailabilityCalendar calendar = calendarRepository.findByGuideId(guideId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Availability calendar not found for guide: " + guideId
                        )
                );

        slot.setCalendar(calendar);

        AvailabilitySlot savedSlot = availabilitySlotRepository.save(slot);

        eventPublisher.publishEvent(
                new GuideAvailabilityUpdatedEvent(
                        guideId,
                        savedSlot.getId(),
                        savedSlot.getStartDateTime(),
                        savedSlot.getEndDateTime(),
                        savedSlot.getStatus(),
                        java.time.Instant.now()
                )
        );

        return savedSlot;
    }

    // 2. Check whether a guide is available during a requested period
    @Transactional(readOnly = true)
    public boolean checkAvailability(
            Long guideId,
            LocalDateTime requestedStart,
            LocalDateTime requestedEnd) {

        validatePeriod(requestedStart, requestedEnd);

        guideRepository.findById(guideId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Guide not found with ID: " + guideId
                        )
                );

        AvailabilityCalendar calendar = calendarRepository.findByGuideId(guideId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Availability calendar not found for guide: " + guideId
                        )
                );

        // Find an AVAILABLE slot covering the requested period
        boolean hasAvailableSlot = calendar.getSlots().stream()
                .anyMatch(slot ->
                        slot.getStatus() == SlotStatus.AVAILABLE
                                && !slot.getStartDateTime().isAfter(requestedStart)
                                && !slot.getEndDateTime().isBefore(requestedEnd)
                );

        if (!hasAvailableSlot) {
            return false;
        }

        // Check whether the requested period overlaps an unavailability period
        List<UnavailabilityPeriod> unavailablePeriods =
                unavailabilityPeriodRepository.findByGuideId(guideId);

        boolean hasConflict = unavailablePeriods.stream()
                .anyMatch(period ->
                        period.getStartDateTime().isBefore(requestedEnd)
                                && period.getEndDateTime().isAfter(requestedStart)
                );

        return !hasConflict;
    }

    // 3. Validate date and time boundaries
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
