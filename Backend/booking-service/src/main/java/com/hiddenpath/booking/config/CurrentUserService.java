package com.hiddenpath.booking.config;

import com.hiddenpath.booking.client.UserReputationClient;
import com.hiddenpath.booking.client.dto.UserMeResponse;
import com.hiddenpath.booking.exception.ForbiddenOperationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CurrentUserService {

    private final UserReputationClient userReputationClient;

    public CurrentUserService(UserReputationClient userReputationClient) {
        this.userReputationClient = userReputationClient;
    }

    public UUID getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ForbiddenOperationException("Authenticated user context is required");
        }

        UserMeResponse me = userReputationClient.getMe();
        if (me == null || me.id() == null) {
            throw new ForbiddenOperationException("Unable to resolve user-reputation user ID");
        }
        return me.id();
    }

    public boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        String expected = role.startsWith("ROLE_") ? role : "ROLE_" + role.toUpperCase();
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(expected::equalsIgnoreCase);
    }

    public boolean isAdminOrGuide() {
        return hasRole("ADMIN") || hasRole("GUIDE");
    }

    public boolean isAdmin() {
        return hasRole("ADMIN");
    }
}
