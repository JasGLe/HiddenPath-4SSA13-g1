package com.hiddenpath.booking.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Lockable per-(experience, date) capacity row to prevent concurrent overbooking atomically.
 */
@Entity
@Table(
        name = "booking_capacity_slots",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_capacity_exp_date", columnNames = {"experience_id", "booking_date"})
        }
)
public class BookingCapacitySlot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "experience_id", nullable = false)
    private UUID experienceId;

    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    public BookingCapacitySlot() {
    }

    public BookingCapacitySlot(UUID experienceId, LocalDate bookingDate) {
        this.experienceId = experienceId;
        this.bookingDate = bookingDate;
    }

    public UUID getId() {
        return id;
    }

    public UUID getExperienceId() {
        return experienceId;
    }

    public LocalDate getBookingDate() {
        return bookingDate;
    }
}
