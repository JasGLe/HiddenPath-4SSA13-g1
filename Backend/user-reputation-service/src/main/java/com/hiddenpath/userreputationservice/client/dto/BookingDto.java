package com.hiddenpath.userreputationservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Local copy of booking-service's BookingResponse (participants are not needed here).
 * status is kept as a String so a new status on the provider side does not break decoding.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingDto(
        UUID id,
        UUID userId,
        UUID experienceId,
        LocalDate bookingDate,
        int numberOfParticipants,
        BigDecimal totalPrice,
        String status) {

    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";

    public boolean isCompleted() {
        return COMPLETED.equals(status);
    }

    public boolean isCancelled() {
        return CANCELLED.equals(status);
    }
}
