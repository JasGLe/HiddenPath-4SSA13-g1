package com.hiddenpath.booking.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "bookings",
        indexes = {
                @Index(name = "idx_bookings_user_id", columnList = "user_id"),
                @Index(name = "idx_bookings_exp_date_status", columnList = "experience_id, booking_date, status")
        }
)
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** External reference to User & Reputation / Keycloak subject ID. */
    @NotNull
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** External reference to Experience service. */
    @NotNull
    @Column(name = "experience_id", nullable = false)
    private UUID experienceId;

    @NotNull
    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Min(1)
    @Column(name = "number_of_participants", nullable = false)
    private int numberOfParticipants;

    @NotNull
    @DecimalMin("0.00")
    @Column(
            name = "total_price",
            nullable = false,
            precision = 10,
            scale = 2
    )
    private BigDecimal totalPrice;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status;

    @Column(name = "reminder_sent", nullable = false)
    private boolean reminderSent = false;

    @Version
    private Long version;

    @NotEmpty
    @OneToMany(
            mappedBy = "booking",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<BookingParticipant> participants = new ArrayList<>();

    public Booking() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public UUID getExperienceId() {
        return experienceId;
    }

    public void setExperienceId(UUID experienceId) {
        this.experienceId = experienceId;
    }

    public LocalDate getBookingDate() {
        return bookingDate;
    }

    public void setBookingDate(LocalDate bookingDate) {
        this.bookingDate = bookingDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public int getNumberOfParticipants() {
        return numberOfParticipants;
    }

    public void setNumberOfParticipants(int numberOfParticipants) {
        this.numberOfParticipants = numberOfParticipants;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(BigDecimal totalPrice) {
        this.totalPrice = totalPrice;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public boolean isReminderSent() {
        return reminderSent;
    }

    public void setReminderSent(boolean reminderSent) {
        this.reminderSent = reminderSent;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public List<BookingParticipant> getParticipants() {
        return Collections.unmodifiableList(participants);
    }

    public void setParticipants(List<BookingParticipant> participants) {
        for (BookingParticipant participant : new ArrayList<>(this.participants)) {
            removeParticipant(participant);
        }
        if (participants != null) {
            participants.forEach(this::addParticipant);
        }
    }

    public void addParticipant(BookingParticipant participant) {
        if (participant != null && !participants.contains(participant)) {
            participants.add(participant);
            participant.setBooking(this);
        }
    }

    public void removeParticipant(BookingParticipant participant) {
        if (participant != null && participants.remove(participant)) {
            participant.setBooking(null);
        }
    }
}
