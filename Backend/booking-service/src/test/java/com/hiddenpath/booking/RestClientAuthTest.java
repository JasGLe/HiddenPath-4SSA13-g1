package com.hiddenpath.booking;

import com.hiddenpath.booking.client.ExperienceClient;
import com.hiddenpath.booking.client.GuideClient;
import com.hiddenpath.booking.config.RestClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** The calls to experience-service and guide-service carry the JWT of the current user. */
class RestClientAuthTest {

    private RestClient.Builder builder;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        builder = new RestClientConfig().loadBalancedRestClientBuilder(3000, 5000);
        server = MockRestServiceServer.bindTo(builder).build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void experienceCall_forwardsTheUserToken() {
        signIn("user-token");
        UUID id = UUID.randomUUID();
        server.expect(requestTo("http://experience-service/api/experiences/" + id))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andRespond(withSuccess("{\"id\":\"" + id + "\"}", MediaType.APPLICATION_JSON));

        ExperienceClient client =
                new ExperienceClient(builder, "http://experience-service", "/api/experiences/{id}");

        assertThat(client.getExperienceById(id).id()).isEqualTo(id);
        server.verify();
    }

    @Test
    void guideCall_forwardsTheUserToken() {
        signIn("user-token");
        UUID id = UUID.randomUUID();
        server.expect(requestTo(startsWith("http://guide-service/api/v1/guides/" + id + "/availability/check")))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andRespond(withSuccess("{\"available\":true}", MediaType.APPLICATION_JSON));

        GuideClient client =
                new GuideClient(builder, "http://guide-service", "/api/v1/guides/{id}/availability/check");
        LocalDateTime start = LocalDateTime.of(2030, 1, 1, 9, 0);

        assertThat(client.isGuideAvailable(id, start, start.plusHours(1))).isTrue();
        server.verify();
    }

    @Test
    void withoutASignedInUser_noTokenIsSent() {
        UUID id = UUID.randomUUID();
        server.expect(requestTo("http://experience-service/api/experiences/" + id))
                .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andRespond(withSuccess("{\"id\":\"" + id + "\"}", MediaType.APPLICATION_JSON));

        new ExperienceClient(builder, "http://experience-service", "/api/experiences/{id}").getExperienceById(id);
        server.verify();
    }

    private static void signIn(String token) {
        Jwt jwt = Jwt.withTokenValue(token).header("alg", "none").subject("traveler").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
