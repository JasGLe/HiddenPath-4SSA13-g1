package com.hiddenpath.booking.config;

import com.hiddenpath.booking.exception.ForbiddenOperationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Extracts the authenticated traveler/guide/admin identity and roles from the Keycloak JWT.
 */
@Component
public class CurrentUserService {

    public UUID getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ForbiddenOperationException("Authenticated user context is required");
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            String sub = jwt.getSubject();
            if (sub != null && !sub.isBlank()) {
                try {
                    return UUID.fromString(sub);
                } catch (IllegalArgumentException ex) {
                    throw new ForbiddenOperationException("JWT subject is not a valid UUID: " + sub);
                }
            }
        }

        String name = authentication.getName();
        if (name != null && !name.isBlank()) {
            try {
                return UUID.fromString(name);
            } catch (IllegalArgumentException ex) {
                throw new ForbiddenOperationException("Authenticated principal is not a valid UUID: " + name);
            }
        }

        throw new ForbiddenOperationException("Unable to determine authenticated user ID");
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
