package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.AppealCreateRequest;
import com.hiddenpath.userreputationservice.dto.AppealDecisionRequest;
import com.hiddenpath.userreputationservice.dto.AppealResponse;
import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.entity.SuspensionAppeal;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.AppealStatus;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.messaging.event.SuspensionAppealDecidedEvent;
import com.hiddenpath.userreputationservice.repository.SuspensionAppealRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Suspended users (not banned ones) appeal, one open appeal at a time; accepting reactivates the account. */
@Service
@RequiredArgsConstructor
@Transactional
public class SuspensionAppealService {

    private final SuspensionAppealRepository appeals;
    private final UserRepository users;
    private final UserService userService;
    private final ApplicationEventPublisher events;

    public AppealResponse submit(Jwt jwt, AppealCreateRequest req) {
        User user = userService.requireCurrentUser(jwt);
        if (user.getStatus() == UserStatus.BANNED) {
            throw new AccessDeniedException("A banned account cannot appeal");
        }
        if (user.getStatus() != UserStatus.SUSPENDED) {
            throw new ConflictException("Your account is not suspended");
        }
        if (appeals.existsByUserIdAndStatus(user.getId(), AppealStatus.PENDING)) {
            throw new ConflictException("You already have an open appeal");
        }
        return AppealResponse.from(appeals.save(SuspensionAppeal.builder()
                .user(user)
                .message(req.message().strip())
                .build()));
    }

    /** Latest appeal of the current user, if any. */
    @Transactional(readOnly = true)
    public Optional<AppealResponse> mine(Jwt jwt) {
        return users.findByKeycloakId(jwt.getSubject())
                .flatMap(u -> appeals.findFirstByUserIdOrderByCreatedAtDesc(u.getId()))
                .map(AppealResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<AppealResponse> list(AppealStatus status, Pageable pageable) {
        var page = status == null ? appeals.findAll(pageable) : appeals.findByStatus(status, pageable);
        return PageResponse.from(page.map(AppealResponse::from));
    }

    /**
     * The user is notified of the decision. ACCEPTED also reactivates the account, which notifies and
     * emails them like any status change (notification-service then shows only the decision as unread).
     */
    public AppealResponse decide(UUID id, AppealDecisionRequest req) {
        if (req.status() == AppealStatus.PENDING) {
            throw new BadRequestException("Decision must be ACCEPTED or REJECTED");
        }
        SuspensionAppeal appeal = appeals.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appeal not found: " + id));
        if (appeal.getStatus() != AppealStatus.PENDING) {
            throw new ConflictException("This appeal was already " + appeal.getStatus());
        }
        if (req.status() == AppealStatus.ACCEPTED) {
            // banned after appealing: accepting must not lift the ban
            if (appeal.getUser().getStatus() == UserStatus.BANNED) {
                throw new ConflictException("This user was banned since, the appeal can only be rejected");
            }
            userService.updateStatus(appeal.getUser().getId(), UserStatus.ACTIVE);
        }
        appeal.setStatus(req.status());
        appeal.setAdminNote(req.adminNote());
        appeal.setDecidedAt(Instant.now());
        SuspensionAppeal saved = appeals.save(appeal);
        events.publishEvent(new SuspensionAppealDecidedEvent(saved.getId(), saved.getUser().getId(),
                req.status() == AppealStatus.ACCEPTED, req.adminNote()));
        return AppealResponse.from(saved);
    }
}
