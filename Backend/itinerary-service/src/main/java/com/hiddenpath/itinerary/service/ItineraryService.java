package com.hiddenpath.itinerary.service;

import com.hiddenpath.itinerary.dto.AddItineraryItemRequest;
import com.hiddenpath.itinerary.dto.GenerateItineraryRequest;
import com.hiddenpath.itinerary.dto.ItineraryItemResponse;
import com.hiddenpath.itinerary.dto.ItineraryResponse;
import com.hiddenpath.itinerary.dto.external.AvailabilityCheckDto;
import com.hiddenpath.itinerary.dto.external.ExperienceDto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ItineraryService {

    ItineraryResponse generateItinerary(GenerateItineraryRequest request);

    ItineraryResponse getItineraryById(UUID id);

    List<ItineraryResponse> getAllItineraries(UUID userId, String destination);

    List<ItineraryResponse> getItinerariesByUserId(UUID userId);

    ItineraryResponse updateItinerary(UUID id, GenerateItineraryRequest request);

    void deleteItinerary(UUID id);

    ItineraryItemResponse addItemToItinerary(UUID itineraryId, AddItineraryItemRequest request);

    ExperienceDto getExperienceById(UUID experienceId);

    AvailabilityCheckDto checkGuideAvailability(Long guideId, LocalDateTime requestedStart, LocalDateTime requestedEnd);
}
