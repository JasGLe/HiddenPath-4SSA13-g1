package com.hiddenpath.userreputationservice.controller;

import com.hiddenpath.userreputationservice.dto.GuideBadgesResponse;
import com.hiddenpath.userreputationservice.dto.ReputationPointResponse;
import com.hiddenpath.userreputationservice.dto.ReputationResponse;
import com.hiddenpath.userreputationservice.security.Roles;
import com.hiddenpath.userreputationservice.service.GuideBadgeService;
import com.hiddenpath.userreputationservice.service.ReputationHistoryService;
import com.hiddenpath.userreputationservice.service.ReviewService;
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

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class ReputationController {

    private final ReviewService reviewService;
    private final GuideBadgeService guideBadgeService;
    private final ReputationHistoryService historyService;

    @GetMapping("/{userId}/reputation")
    public ReputationResponse reputation(@PathVariable UUID userId) {
        return reviewService.reputation(userId);
    }

    /** The guide's rating and trust level over time, oldest first; for the guide and admins. */
    @GetMapping("/{userId}/reputation/history")
    public List<ReputationPointResponse> history(@PathVariable UUID userId, @AuthenticationPrincipal Jwt jwt,
                                                 Authentication authentication) {
        return historyService.history(userId, jwt, Roles.has(authentication, Roles.ADMIN));
    }

    /** Badges the guide has right now, and how many bookings were completed with them. */
    @GetMapping("/{userId}/badges")
    public GuideBadgesResponse badges(@PathVariable UUID userId) {
        return guideBadgeService.badges(userId);
    }
}