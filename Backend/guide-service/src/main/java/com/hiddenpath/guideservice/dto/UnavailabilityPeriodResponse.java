package com.hiddenpath.guideservice.dto;

import java.time.LocalDateTime;

public record UnavailabilityPeriodResponse(
        Long id,
        LocalDateTime startDateTime,
        LocalDateTime endDateTime
) {}