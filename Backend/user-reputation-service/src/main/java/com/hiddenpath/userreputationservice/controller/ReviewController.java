package com.hiddenpath.userreputationservice.controller;

import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.dto.ReviewCreateRequest;
import com.hiddenpath.userreputationservice.dto.ReviewReplyRequest;
import com.hiddenpath.userreputationservice.dto.ReviewResponse;
import com.hiddenpath.userreputationservice.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @PostMapping
    public ResponseEntity<ReviewResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody ReviewCreateRequest req) {
        ReviewResponse created = reviewService.create(jwt, req);
        return ResponseEntity.created(URI.create("/api/reviews/" + created.id())).body(created);
    }

    @GetMapping
    public PageResponse<ReviewResponse> list(
            @RequestParam(required = false) UUID experienceId,
            @RequestParam(required = false) UUID guideId,
            @RequestParam(required = false) UUID authorId,
            @RequestParam(defaultValue = "false") boolean includeHidden,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return reviewService.search(experienceId, guideId, authorId, includeHidden, jwt,
                isAdmin(authentication), pageable);
    }

    /** Reviewed guide only: writes or replaces the public reply. */
    @PutMapping("/{id}/reply")
    public ReviewResponse reply(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
                                @Valid @RequestBody ReviewReplyRequest req) {
        return reviewService.reply(id, jwt, req.text());
    }

    @DeleteMapping("/{id}/reply")
    public ResponseEntity<Void> deleteReply(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
                                            Authentication authentication) {
        reviewService.deleteReply(id, jwt, isAdmin(authentication));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id,
                                       @AuthenticationPrincipal Jwt jwt,
                                       Authentication authentication) {
        reviewService.delete(id, jwt, isAdmin(authentication));
        return ResponseEntity.noContent().build();
    }

    private static boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_admin"));
    }
}