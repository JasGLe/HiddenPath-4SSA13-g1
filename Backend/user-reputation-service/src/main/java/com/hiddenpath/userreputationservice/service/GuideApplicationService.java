package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.GuideApplicationCreateRequest;
import com.hiddenpath.userreputationservice.dto.GuideApplicationDecisionRequest;
import com.hiddenpath.userreputationservice.dto.GuideApplicationResponse;
import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.entity.GuideApplication;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.GuideApplicationStatus;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.keycloak.KeycloakAdminClient;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationSubmittedEvent;
import com.hiddenpath.userreputationservice.repository.GuideApplicationRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Travelers apply to become guides; an admin decides; approval adds the Keycloak "guide" role. */
@Service
@RequiredArgsConstructor
@Transactional
public class GuideApplicationService {

    static final String GUIDE_ROLE = "guide";

    private final GuideApplicationRepository applications;
    private final UserRepository users;
    private final KeycloakAdminClient keycloak;
    private final ApplicationEventPublisher events;

    public GuideApplicationResponse apply(Jwt jwt, GuideApplicationCreateRequest req) {
        User user = users.findByKeycloakId(jwt.getSubject())
                .orElseThrow(() -> new ResourceNotFoundException("No profile for this account yet, call POST /api/users first"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("Your account cannot apply to become a guide");
        }
        if (hasRealmRole(jwt, GUIDE_ROLE)) {
            throw new ConflictException("You are already a guide");
        }
        if (applications.existsByApplicantIdAndStatus(user.getId(), GuideApplicationStatus.PENDING)) {
            throw new ConflictException("You already have a pending guide application");
        }
        GuideApplication saved = applications.save(GuideApplication.builder()
                .applicant(user)
                .city(req.city().strip())
                .languages(req.languages().strip())
                .motivation(req.motivation().strip())
                .build());
        events.publishEvent(new GuideApplicationSubmittedEvent(saved.getId(), user.getId(), saved.getCity()));
        return GuideApplicationResponse.from(saved);
    }

    /** Latest application of the current user, if any. */
    @Transactional(readOnly = true)
    public Optional<GuideApplicationResponse> mine(Jwt jwt) {
        return users.findByKeycloakId(jwt.getSubject())
                .flatMap(u -> applications.findFirstByApplicantIdOrderByCreatedAtDesc(u.getId()))
                .map(GuideApplicationResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<GuideApplicationResponse> list(GuideApplicationStatus status, Pageable pageable) {
        var page = status == null ? applications.findAll(pageable) : applications.findByStatus(status, pageable);
        return PageResponse.from(page.map(GuideApplicationResponse::from));
    }

    /**
     * APPROVED adds the guide role in Keycloak inside the transaction: if Keycloak fails, the
     * exception rolls the decision back and the admin can retry.
     */
    public GuideApplicationResponse decide(UUID id, GuideApplicationDecisionRequest req) {
        if (req.status() == GuideApplicationStatus.PENDING) {
            throw new BadRequestException("Decision must be APPROVED or REJECTED");
        }
        GuideApplication app = applications.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Guide application not found: " + id));
        if (app.getStatus() != GuideApplicationStatus.PENDING) {
            throw new ConflictException("This application was already " + app.getStatus());
        }
        app.setStatus(req.status());
        app.setAdminNote(req.adminNote());
        app.setDecidedAt(Instant.now());

        User applicant = app.getApplicant();
        boolean approved = req.status() == GuideApplicationStatus.APPROVED;
        if (approved) {
            if (applicant.getKeycloakId() == null) {
                throw new BadRequestException("This user has no Keycloak account linked");
            }
            keycloak.addRealmRole(applicant.getKeycloakId(), GUIDE_ROLE);
        }
        applications.save(app);
        events.publishEvent(new GuideApplicationDecidedEvent(app.getId(), applicant.getId(), approved, req.adminNote()));
        return GuideApplicationResponse.from(app);
    }

    @SuppressWarnings("unchecked")
    static boolean hasRealmRole(Jwt jwt, String role) {
        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return false;
        }
        return ((Collection<Object>) roles).contains(role);
    }
}
