package com.hiddenpath.experience.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/**
 * Identity of the caller, read from the Keycloak JWT validated by Spring Security.
 * The guide id of an experience is ALWAYS the "sub" claim of the token: a guideId sent in a
 * request body is never trusted.
 */
public record CurrentUser(UUID id, String username, boolean admin, boolean guide) {

    public static final CurrentUser ANONYMOUS = new CurrentUser(null, "anonymous", false, false);
    public static final CurrentUser SYSTEM = new CurrentUser(null, "system", true, false);

    public static CurrentUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return ANONYMOUS;
        }
        boolean admin = hasRole(auth, "admin");
        boolean guide = hasRole(auth, "guide");
        String username = jwt.getClaimAsString("preferred_username");
        return new CurrentUser(parse(jwt.getSubject()), username != null ? username : jwt.getSubject(), admin, guide);
    }

    public boolean owns(UUID guideId) {
        return id != null && id.equals(guideId);
    }

    public boolean canManage(UUID guideId) {
        return admin || owns(guideId);
    }

    private static boolean hasRole(Authentication auth, String role) {
        for (GrantedAuthority a : auth.getAuthorities()) {
            if (("ROLE_" + role).equals(a.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private static UUID parse(String sub) {
        try {
            return sub == null ? null : UUID.fromString(sub);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
