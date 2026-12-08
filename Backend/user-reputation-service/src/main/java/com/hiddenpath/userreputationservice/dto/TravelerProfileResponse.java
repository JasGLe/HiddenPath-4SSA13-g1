package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.enums.TravelerBadge;

import java.util.List;
import java.util.UUID;

public record TravelerProfileResponse(
        UUID userId,
        long completedBookings,
        long cancelledBookings,
        Double reliabilityRate,
        List<String> citiesVisited,
        long reviewsWritten,
        Double reviewRate,
        TravelerBadge badge) {}
