package com.hiddenpath.guideservice.security;

import com.hiddenpath.guideservice.entity.Guide;
import com.hiddenpath.guideservice.service.GuideManagementService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** The slots and unavailability of a guide are changed by that guide or by an admin only. */
@Component
public class GuideAccess {

    private final GuideManagementService guides;

    public GuideAccess(GuideManagementService guides) {
        this.guides = guides;
    }

    /** The guide to change: 404 when it does not exist, 403 when the caller is neither that guide nor an admin. */
    public Guide manageable(String guideId, Authentication caller) {
        Guide guide = guides.getGuide(guideId);
        // getName() is the "sub" claim of the Keycloak token
        boolean owner = caller.getName().equals(guide.getKeycloakId()) && hasRole(caller, "guide");
        if (!owner && !hasRole(caller, "admin")) {
            throw new AccessDeniedException("Not the owner of guide " + guideId);
        }
        return guide;
    }

    private static boolean hasRole(Authentication caller, String role) {
        return caller.getAuthorities().stream().anyMatch(a -> ("ROLE_" + role).equals(a.getAuthority()));
    }
}
