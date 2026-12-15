package com.hiddenpath.userreputationservice.controller;

import com.hiddenpath.userreputationservice.dto.GuideApplicationCreateRequest;
import com.hiddenpath.userreputationservice.dto.GuideApplicationDecisionRequest;
import com.hiddenpath.userreputationservice.dto.GuideApplicationResponse;
import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.entity.enums.GuideApplicationStatus;
import com.hiddenpath.userreputationservice.service.GuideApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/guide-applications")
@RequiredArgsConstructor
public class GuideApplicationController {

    private final GuideApplicationService service;

    /** The current user (a traveler) applies to become a guide. */
    @PostMapping
    public ResponseEntity<GuideApplicationResponse> apply(@AuthenticationPrincipal Jwt jwt,
                                                          @Valid @RequestBody GuideApplicationCreateRequest req) {
        GuideApplicationResponse created = service.apply(jwt, req);
        return ResponseEntity.created(URI.create("/api/guide-applications/" + created.id())).body(created);
    }

    /** Latest application of the current user; 204 when there is none. */
    @GetMapping("/me")
    public ResponseEntity<GuideApplicationResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PreAuthorize("hasRole('admin')")
    @GetMapping
    public PageResponse<GuideApplicationResponse> list(
            @RequestParam(required = false) GuideApplicationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.list(status, pageable);
    }

    /** APPROVED also gives the Keycloak "guide" role. */
    @PreAuthorize("hasRole('admin')")
    @PatchMapping("/{id}")
    public GuideApplicationResponse decide(@PathVariable UUID id, @Valid @RequestBody GuideApplicationDecisionRequest req) {
        return service.decide(id, req);
    }
}
