package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.dto.ReviewableExperienceResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.events.projection.BookingReadModel;
import com.hiddenpath.userreputationservice.events.projection.ExperienceReadModel;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lists the experiences the current traveler is allowed to review, by combining
 * COMPLETED bookings, experiences still PUBLISHED and local reviews (not reviewed yet).
 * Bookings and experiences come from the local snapshots fed by booking.* / experience.*
 * events, with OpenFeign to booking-service / experience-service as fallback.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReviewEligibilityService {

    private final UserService userService;
    private final ReviewRepository reviewRepository;
    private final BookingReadModel bookings;
    private final ExperienceReadModel experiences;

    public List<ReviewableExperienceResponse> reviewableFor(Jwt jwt) {
        User me = userService.requireCurrentUser(jwt);
        if (me.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("Your account cannot publish reviews");
        }

        // Most recent COMPLETED booking per experience
        Map<UUID, BookingDto> latestByExperience = new LinkedHashMap<>();
        bookings.bookingsOf(me.getId()).stream()
                .filter(BookingDto::isCompleted)
                .filter(b -> b.experienceId() != null)
                .sorted(Comparator.comparing(BookingDto::bookingDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .forEach(b -> latestByExperience.putIfAbsent(b.experienceId(), b));

        List<ReviewableExperienceResponse> result = new ArrayList<>();
        for (BookingDto booking : latestByExperience.values()) {
            if (reviewRepository.existsByAuthorIdAndExperienceId(me.getId(), booking.experienceId())) {
                continue;
            }
            ExperienceDto experience = experiences.find(booking.experienceId()).orElse(null);
            if (experience == null || !experience.isPublished()) {
                continue;
            }
            result.add(new ReviewableExperienceResponse(booking.id(), experience.id(),
                    experience.title(), experience.city(), experience.guideId(), booking.bookingDate()));
        }
        return result;
    }
}
