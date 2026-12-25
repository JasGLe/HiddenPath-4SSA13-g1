package com.hiddenpath.userreputationservice.security;

import org.springframework.security.core.Authentication;

/** Keycloak realm roles as mapped by SecurityConfig ("admin" -> ROLE_admin). */
public final class Roles {

    public static final String ADMIN = "admin";
    public static final String GUIDE = "guide";

    private Roles() {
    }

    public static boolean has(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> ("ROLE_" + role).equals(a.getAuthority()));
    }
}
