
package com.hiddenpath.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class BookingRequest {

    @NotNull(message = "Experience ID is required")
    private UUID experienceId;

    @NotNull(message = "Booking date is required")
    @FutureOrPresent(message = "Booking date cannot be in the past")
    private LocalDate bookingDate;

    @NotNull(message = "Start date and time are required")
    private LocalDateTime startDateTime;

    @NotNull(message = "End date and time are required")
    private LocalDateTime endDateTime;

    @NotEmpty(message = "At least one participant is required")
    @Size(max = 100, message = "Too many participants")
    @Valid
    private List<BookingParticipantRequest> participants;

    public BookingRequest() {
    }

    public UUID getExperienceId() { return experienceId; }
    public void setExperienceId(UUID experienceId) { this.experienceId = experienceId; }

    public LocalDate getBookingDate() { return bookingDate; }
    public void setBookingDate(LocalDate bookingDate) { this.bookingDate = bookingDate; }

    public LocalDateTime getStartDateTime() { return startDateTime; }
    public void setStartDateTime(LocalDateTime startDateTime) { this.startDateTime = startDateTime; }

    public LocalDateTime getEndDateTime() { return endDateTime; }
    public void setEndDateTime(LocalDateTime endDateTime) { this.endDateTime = endDateTime; }

    public List<BookingParticipantRequest> getParticipants() { return participants; }
    public void setParticipants(List<BookingParticipantRequest> participants) { this.participants = participants; }
}
