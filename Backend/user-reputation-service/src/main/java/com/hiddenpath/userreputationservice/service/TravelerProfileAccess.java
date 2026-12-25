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
        User user = users.findByKeycloakId(caller.getName()).orElse(null);
        if (user != null && (user.getId().equals(travelerId)
                || Roles.has(caller, Roles.GUIDE) && hasBookingWith(user, travelerId))) {
            return;
        }
        throw new AccessDeniedException("You cannot see this traveler's profile");
    }

    private boolean hasBookingWith(User guide, UUID travelerId) {
        return bookings.bookingsOf(travelerId).stream()
                .filter(b -> !b.isCancelled())
                .map(BookingDto::experienceId)
                .filter(Objects::nonNull)
                .distinct()
                .anyMatch(id -> experiences.find(id).map(e -> isGuide(guide, e.guideId())).orElse(false));
    }

    /** New experiences hold the guide's Keycloak id, older ones our user id. */
    private static boolean isGuide(User user, UUID guideId) {
        return guideId != null
                && (guideId.equals(user.getId()) || guideId.toString().equals(user.getKeycloakId()));
    }
}
