package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.hiddenpath.userreputationservice.dto.UserCreateRequest;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.dto.UserUpdateRequest;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.messaging.event.UserCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;

    public UserResponse create(Jwt jwt, UserCreateRequest req) {
        String keycloakId = jwt.getSubject();
        String email = jwt.getClaimAsString("email");

        if (userRepository.existsByKeycloakId(keycloakId)) {
            throw new ConflictException("Profile already exists for this account");
        }
        if (email == null || userRepository.existsByEmail(email)) {
            throw new ConflictException("Email missing from token or already used");
        }

        User user = User.builder()
                .keycloakId(keycloakId)
                .email(email)
                .firstName(jwt.getClaimAsString("given_name"))
                .lastName(jwt.getClaimAsString("family_name"))
                .phone(req != null ? req.phone() : null)
                .country(req != null ? req.country() : null)
                .avatarUrl(req != null ? req.avatarUrl() : null)
                .bio(req != null ? req.bio() : null)
                .build();
        User saved = userRepository.save(user);
        events.publishEvent(new UserCreatedEvent(saved.getId()));   // welcome email after commit
        return UserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public UserResponse getByKeycloakId(String keycloakId) {
        return UserResponse.from(findByKeycloakId(keycloakId));
    }

    public UserResponse updateByKeycloakId(String keycloakId, UserUpdateRequest req) {
        return update(findByKeycloakId(keycloakId).getId(), req);
    }

    private User findByKeycloakId(String keycloakId) {
        return userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No profile for this account yet, call POST /api/users first"));
    }


    /** Admin list: optional status filter and case-insensitive search on email, first and last name. */
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(UserStatus status, String q, Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("email")), like),
                    cb.like(cb.lower(root.get("firstName")), like),
                    cb.like(cb.lower(root.get("lastName")), like)));
        }
        return PageResponse.from(userRepository.findAll(spec, pageable).map(UserResponse::from));
    }

    @Transactional(readOnly = true)
    public UserResponse getById(UUID id) {
        return UserResponse.from(find(id));
    }

    public UserResponse update(UUID id, UserUpdateRequest req) {
        User user = find(id);
        if (req.firstName() != null) user.setFirstName(req.firstName());
        if (req.lastName() != null)  user.setLastName(req.lastName());
        if (req.phone() != null)     user.setPhone(req.phone());
        if (req.country() != null)   user.setCountry(req.country());
        if (req.avatarUrl() != null) user.setAvatarUrl(req.avatarUrl());
        if (req.bio() != null)       user.setBio(req.bio());
        return UserResponse.from(user);   // dirty checking saves it
    }

    public UserResponse updateStatus(UUID id, UserStatus status) {
        User user = find(id);
        UserStatus previous = user.getStatus();
        user.setStatus(status);
        if (previous != status) {
            // F7: user notified after commit
            events.publishEvent(new UserStatusChangedEvent(id, previous, status, StatusChangeTrigger.ADMIN, null));
        }
        return UserResponse.from(user);
    }

    private User find(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    @Transactional(readOnly = true)
    public User requireCurrentUser(Jwt jwt) {
        return findByKeycloakId(jwt.getSubject());
    }
}