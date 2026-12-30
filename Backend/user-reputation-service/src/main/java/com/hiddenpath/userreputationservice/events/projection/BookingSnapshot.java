package com.hiddenpath.userreputationservice.events.projection;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Local copy of a booking, fed by booking.* events (no call to booking-service needed).
 * Only what user-reputation uses: who, which experience, when, status.
 */
@Entity
@Table(name = "booking_snapshot", indexes = @Index(name = "idx_booking_snapshot_user", columnList = "userId"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingSnapshot {

    static final Set<String> FINAL_STATUSES = Set.of(BookingDto.COMPLETED, BookingDto.CANCELLED);

    @Id
    private UUID bookingId;

    @Column(nullable = false)
    private UUID userId;

    private UUID experienceId;

    private LocalDate bookingDate;

    private int numberOfParticipants;

    /** CONFIRMED, COMPLETED or CANCELLED (same values as booking-service). */
    @Column(nullable = false, length = 20)
    private String status;

    /** occurredAt of the last applied event: older events arriving late are ignored. */
    @Column(nullable = false)
    private Instant lastEventAt;

    public boolean isFinal() {
        return FINAL_STATUSES.contains(status);
    }

    public BookingDto toDto() {
        return new BookingDto(bookingId, userId, experienceId, bookingDate, numberOfParticipants, null, status);
    }
}
