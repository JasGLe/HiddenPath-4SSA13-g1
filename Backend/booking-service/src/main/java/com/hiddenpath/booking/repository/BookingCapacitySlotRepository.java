package com.hiddenpath.booking.repository;

import com.hiddenpath.booking.entity.BookingCapacitySlot;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingCapacitySlotRepository extends JpaRepository<BookingCapacitySlot, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM BookingCapacitySlot s WHERE s.experienceId = :experienceId AND s.bookingDate = :bookingDate")
    Optional<BookingCapacitySlot> findForUpdate(
            @Param("experienceId") UUID experienceId,
            @Param("bookingDate") LocalDate bookingDate
    );
}
