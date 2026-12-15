package com.hiddenpath.userreputationservice.events.consumer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;
import java.util.UUID;

/** Payload of booking.confirmed/completed/cancelled.v1 (contract: Documentation/events/README.md). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingEventPayload(
        UUID bookingId,
        UUID userId,          // == user-reputation User.id
        UUID experienceId,
        LocalDate bookingDate,
        Integer numberOfParticipants,
        String previousStatus) {
}
