package com.hiddenpath.experience.support;

import com.hiddenpath.experience.entities.Category;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceImage;
import com.hiddenpath.experience.enums.ExperienceStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TestUsers {

    public static final UUID GUIDE_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    public static final UUID GUIDE_B = UUID.fromString("22222222-2222-2222-2222-222222222222");
    public static final UUID ADMIN = UUID.fromString("33333333-3333-3333-3333-333333333333");
    public static final UUID TRAVELER = UUID.fromString("44444444-4444-4444-4444-444444444444");

    private TestUsers() {
    }

    public static void login(UUID sub, String... roles) {
        Jwt jwt = jwt(sub, roles);
        List<SimpleGrantedAuthority> authorities = java.util.Arrays.stream(roles)
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, authorities));
    }

    public static Jwt jwt(UUID sub, String... roles) {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(sub.toString())
                .claim("preferred_username", "user-" + sub.toString().substring(0, 4))
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuer("http://localhost:8180/realms/hiddenpath")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }

    public static void logout() {
        SecurityContextHolder.clearContext();
    }

    public static Experience experience(UUID guideId, ExperienceStatus status) {
        Category c = new Category();
        c.setId(UUID.randomUUID());
        c.setName("Nature");
        Experience e = new Experience();
        e.setId(UUID.randomUUID());
        e.setGuideId(guideId);
        e.setTitle("Randonnee a Ain Draham");
        e.setDescription("Une belle randonnee dans la foret de chenes-lieges du nord-ouest.");
        e.setPrice(new BigDecimal("80.00"));
        e.setDurationMinutes(180);
        e.setMaxParticipants(10);
        e.setCity("Ain Draham");
        e.setStatus(status);
        e.setCategory(c);
        return e;
    }

    public static Experience withImage(Experience e) {
        ExperienceImage img = new ExperienceImage();
        img.setId(UUID.randomUUID());
        img.setUrl("https://example.org/a.jpg");
        img.setCover(true);
        e.addImage(img);
        return e;
    }
}
