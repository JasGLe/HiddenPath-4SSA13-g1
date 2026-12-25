package com.hiddenpath.userreputationservice.controller;

import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.RequestParam;

import com.hiddenpath.userreputationservice.dto.ProfileView;
import com.hiddenpath.userreputationservice.dto.UserCreateRequest;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.dto.UserStatusRequest;
import com.hiddenpath.userreputationservice.dto.UserUpdateRequest;
import com.hiddenpath.userreputationservice.security.Roles;
import com.hiddenpath.userreputationservice.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping
    public ResponseEntity<UserResponse> create(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody(required = false) UserCreateRequest req) {
        UserResponse created = userService.create(jwt, req);
        return ResponseEntity.created(URI.create("/api/users/" + created.id())).body(created);
    }

    /** Admin back office: paginated user list, optional status filter and text search. */
    @PreAuthorize("hasRole('admin')")
    @GetMapping
    public PageResponse<UserResponse> list(
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return userService.search(status, q, pageable);
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getByKeycloakId(jwt.getSubject());
    }

    @PatchMapping("/me")
    public UserResponse updateMe(@AuthenticationPrincipal Jwt jwt,
                                 @Valid @RequestBody UserUpdateRequest req) {
        return userService.updateByKeycloakId(jwt.getSubject(), req);
    }

    /** Public profile; the user themselves and admins also get email, phone and status. */
    @GetMapping("/{userId}")
    public ProfileView getProfile(@PathVariable UUID userId, Authentication authentication) {
        return userService.getProfile(userId, authentication.getName(), Roles.has(authentication, Roles.ADMIN));
    }

    @PreAuthorize("hasRole('admin')")
    @PatchMapping("/{userId}")
    public UserResponse updateStatus(@PathVariable UUID userId,
                                     @Valid @RequestBody UserStatusRequest req) {
        return userService.updateStatus(userId, req.status());
    }
    @Value("${server.port}")
    private String port;

    @Value("${eureka.instance.instance-id:${spring.application.name}:${server.port}}")
    private String instanceId;

    /** Load-balancing demo: says which instance (port locally, container in Docker) answered. */
    @GetMapping("/instance")
    public String getInstance() {
        return "Request handled by instance: " + instanceId + " (port " + port + ")";
    }
}