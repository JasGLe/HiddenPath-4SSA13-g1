package com.hiddenpath.booking.repository;

import com.hiddenpath.booking.entity.Booking;
import com.hiddenpath.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    List<Booking> findByUserId(UUID userId);

    List<Booking> findByUserIdOrderByBookingDateDesc(UUID userId);

    @Query("""
            SELECT COALESCE(SUM(b.numberOfParticipants), 0)
            FROM Booking b
            WHERE b.experienceId = :experienceId
              AND b.bookingDate = :bookingDate
              AND b.status IN :statuses
            """)
    int sumParticipantsByExperienceAndDateAndStatusIn(
            @Param("experienceId") UUID experienceId,
            @Param("bookingDate") LocalDate bookingDate,
            @Param("statuses") Collection<BookingStatus> statuses
    );

    List<Booking> findByBookingDateAndStatusAndReminderSentFalse(
            LocalDate bookingDate,
            BookingStatus status
    );
}
