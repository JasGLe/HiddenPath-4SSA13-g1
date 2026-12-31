package com.hiddenpath.itinerary.repository;

import com.hiddenpath.itinerary.entity.Itinerary;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ItineraryRepository extends JpaRepository<Itinerary, UUID> {

    List<Itinerary> findByUserId(UUID userId);

    List<Itinerary> findByDestinationContainingIgnoreCase(String destination);

    List<Itinerary> findByUserIdAndDestinationContainingIgnoreCase(UUID userId, String destination);
}
