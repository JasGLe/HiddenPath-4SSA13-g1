package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.enums.GuideBadge;

import java.util.List;
import java.util.UUID;

/** completedBookings = bookings travelers completed on this guide's experiences. */
public record GuideBadgesResponse(UUID guideId, long completedBookings, List<GuideBadge> badges) {}
