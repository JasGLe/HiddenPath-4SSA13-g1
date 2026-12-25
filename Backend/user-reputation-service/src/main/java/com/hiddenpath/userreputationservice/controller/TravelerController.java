package com.hiddenpath.userreputationservice.controller;

import com.hiddenpath.userreputationservice.dto.ReviewableExperienceResponse;
import com.hiddenpath.userreputationservice.dto.TravelerProfileResponse;
import com.hiddenpath.userreputationservice.service.ReviewEligibilityService;
import com.hiddenpath.userreputationservice.service.TravelerProfileAccess;
import com.hiddenpath.userreputationservice.service.TravelerProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Traveler-side features that call booking-service and experience-service. */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class TravelerController {

    private final ReviewEligibilityService reviewEligibilityService;
    private final TravelerProfileService travelerProfileService;
    private final TravelerProfileAccess travelerProfileAccess;

    /** Experiences the current user completed, still published, and not reviewed yet. */
    @GetMapping("/me/reviewable-experiences")
    public List<ReviewableExperienceResponse> reviewableExperiences(@AuthenticationPrincipal Jwt jwt) {
        return reviewEligibilityService.reviewableFor(jwt);
    }

    /**
     * Reliability, exploration and contribution of a traveler, with a badge.
     * Visible to the traveler, admins and guides who have a booking with them.
     */
    @GetMapping("/{userId}/traveler-profile")
    public TravelerProfileResponse travelerProfile(@PathVariable UUID userId, Authentication authentication) {
        travelerProfileAccess.check(authentication, userId);
        return travelerProfileService.profile(userId);
    }
}
