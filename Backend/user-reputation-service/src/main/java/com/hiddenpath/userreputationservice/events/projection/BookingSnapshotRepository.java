package com.hiddenpath.userreputationservice.events.projection;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingSnapshotRepository extends JpaRepository<BookingSnapshot, UUID> {

    List<BookingSnapshot> findByUserId(UUID userId);
}
