package com.hiddenpath.userreputationservice.controller;

import com.hiddenpath.userreputationservice.dto.AppealCreateRequest;
import com.hiddenpath.userreputationservice.dto.AppealDecisionRequest;
import com.hiddenpath.userreputationservice.dto.AppealResponse;
import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.entity.enums.AppealStatus;
import com.hiddenpath.userreputationservice.security.AllowedWhenSuspended;
import com.hiddenpath.userreputationservice.service.SuspensionAppealService;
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
@RequestMapping("/api/suspension-appeals")
@RequiredArgsConstructor
public class SuspensionAppealController {

    private final SuspensionAppealService service;

    /** The current user, suspended, asks for the suspension to be lifted. */
    @AllowedWhenSuspended
    @PostMapping
    public ResponseEntity<AppealResponse> submit(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody AppealCreateRequest req) {
        AppealResponse created = service.submit(jwt, req);
        return ResponseEntity.created(URI.create("/api/suspension-appeals/" + created.id())).body(created);
    }

    /** Latest appeal of the current user; 204 when there is none. */
    @GetMapping("/me")
    public ResponseEntity<AppealResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PreAuthorize("hasRole('admin')")
    @GetMapping
    public PageResponse<AppealResponse> list(
            @RequestParam(required = false) AppealStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.list(status, pageable);
    }

    /** ACCEPTED also reactivates the account. */
    @PreAuthorize("hasRole('admin')")
    @PatchMapping("/{id}")
    public AppealResponse decide(@PathVariable UUID id, @Valid @RequestBody AppealDecisionRequest req) {
        return service.decide(id, req);
    }
}
