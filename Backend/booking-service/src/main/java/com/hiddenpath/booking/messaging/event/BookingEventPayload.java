package com.hiddenpath.booking.messaging.event;

import com.hiddenpath.booking.entity.BookingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record BookingEventPayload(
        UUID eventId,
        String eventType,
        String source,
        Instant occurredAt,
        UUID bookingId,
        UUID userId,
        UUID experienceId,
        LocalDate bookingDate,
        LocalTime startTime,
        int numberOfParticipants,
        BigDecimal totalPrice,
        BookingStatus status
) {
}
