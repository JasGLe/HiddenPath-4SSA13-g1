package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.events.projection.BookingReadModel;
import com.hiddenpath.userreputationservice.events.projection.ExperienceReadModel;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import com.hiddenpath.userreputationservice.security.Roles;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;

/**
 * Who may open a traveler profile: the traveler, an admin, or a guide who has a booking
 * (not cancelled) from that traveler on one of their experiences.
 */
@Service
@RequiredArgsConstructor
public class TravelerProfileAccess {

    private final UserRepository users;
    private final BookingReadModel bookings;
    private final ExperienceReadModel experiences;

    /** @throws AccessDeniedException (403) when the caller may not see this traveler's profile */
    public void check(Authentication caller, UUID travelerId) {
        if (Roles.has(caller, Roles.ADMIN)) {
            return;
        }
        UUID callerId = users.findByKeycloakId(caller.getName()).map(User::getId).orElse(null);
        if (callerId != null && (callerId.equals(travelerId)
                || Roles.has(caller, Roles.GUIDE) && hasBookingWith(callerId, travelerId))) {
            return;
        }
        throw new AccessDeniedException("You cannot see this traveler's profile");
    }

    private boolean hasBookingWith(UUID guideId, UUID travelerId) {
        return bookings.bookingsOf(travelerId).stream()
                .filter(b -> !b.isCancelled())
                .map(BookingDto::experienceId)
                .filter(Objects::nonNull)
                .distinct()
                .anyMatch(id -> experiences.find(id).map(e -> guideId.equals(e.guideId())).orElse(false));
    }
}
