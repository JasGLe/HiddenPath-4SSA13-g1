package com.hiddenpath.userreputationservice.controller;

import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.service.TrustLevelService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class TrustLevelController {

    private final TrustLevelService trustLevelService;

    /** Admin only: recomputes and stores the guide's trust level (done automatically after each review). */
    @PreAuthorize("hasRole('admin')")
    @PutMapping("/{guideId}/trust-level")
    public UserResponse recompute(@PathVariable UUID guideId) {
        return trustLevelService.recompute(guideId);
    }
}
