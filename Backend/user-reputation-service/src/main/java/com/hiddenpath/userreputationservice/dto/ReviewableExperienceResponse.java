package com.hiddenpath.userreputationservice.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ReviewableExperienceResponse(
        UUID bookingId,
        UUID experienceId,
        String title,
        String city,
        UUID guideId,
        LocalDate bookingDate) {}
