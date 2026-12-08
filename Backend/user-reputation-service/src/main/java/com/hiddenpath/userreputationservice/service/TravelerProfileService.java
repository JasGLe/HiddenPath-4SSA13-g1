package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.BookingClient;
import com.hiddenpath.userreputationservice.client.ExperienceClient;
import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.dto.TravelerProfileResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TravelerBadge;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Traveler-side reputation computed from booking-service (completed / cancelled
 * bookings), experience-service (cities of completed experiences) and local reviews.
 * Computed on demand, not persisted.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TravelerProfileService {

    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final BookingClient bookingClient;
    private final ExperienceClient experienceClient;

    public TravelerProfileResponse profile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (user.getStatus() == UserStatus.BANNED) {
            throw new ConflictException("Traveler profile unavailable for banned user");
        }

        List<BookingDto> bookings = bookingClient.getByUser(userId);
        long completed = bookings.stream().filter(BookingDto::isCompleted).count();
        long cancelled = bookings.stream().filter(BookingDto::isCancelled).count();
        Double reliability = (completed + cancelled) == 0 ? null
                : round((double) completed / (completed + cancelled));

        Set<UUID> completedExperienceIds = new LinkedHashSet<>();
        bookings.stream().filter(BookingDto::isCompleted)
                .map(BookingDto::experienceId).filter(Objects::nonNull)
                .forEach(completedExperienceIds::add);
        List<String> cities = citiesOf(completedExperienceIds);

        long reviews = reviewRepository.countByAuthorId(userId);
        Double reviewRate = completed == 0 ? null : round(Math.min(1.0, (double) reviews / completed));

        TravelerBadge badge = TravelerBadge.compute(completed, reliability, cities.size(), reviewRate);
        log.info("Traveler profile {}: {} (completed={}, cancelled={}, cities={}, reviews={})",
                userId, badge, completed, cancelled, cities.size(), reviews);

        return new TravelerProfileResponse(userId, completed, cancelled, reliability,
                cities, reviews, reviewRate, badge);
    }

    /** Distinct cities of the given experiences; removed experiences (404) are skipped. */
    private List<String> citiesOf(Set<UUID> experienceIds) {
        Set<String> cities = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (UUID id : experienceIds) {
            try {
                ExperienceDto experience = experienceClient.getById(id);
                if (experience != null && experience.city() != null && !experience.city().isBlank()) {
                    cities.add(experience.city().trim());
                }
            } catch (FeignException.NotFound e) {
                log.debug("Experience {} no longer exists, skipped", id);
            }
        }
        return new ArrayList<>(cities);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
