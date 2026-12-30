package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.config.SecurityConfig;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.insights.PriceSuggestionService;
import com.hiddenpath.experience.insights.QualityScoreService;
import com.hiddenpath.experience.integration.ChaosService;
import com.hiddenpath.experience.integration.ChaosService.Fault;
import com.hiddenpath.experience.integration.ChaosService.Mode;
import com.hiddenpath.experience.integration.ExperienceIntegrationService;
import com.hiddenpath.experience.integration.ExperienceOverviewService;
import com.hiddenpath.experience.integration.ResilientCaller;
import com.hiddenpath.experience.outbox.OutboxService;
import com.hiddenpath.experience.outbox.OutboxStats;
import com.hiddenpath.experience.services.CategoryService;
import com.hiddenpath.experience.services.ExperienceImageService;
import com.hiddenpath.experience.services.ExperienceService;
import com.hiddenpath.experience.services.ExperienceTimelineService;
import com.hiddenpath.experience.tracing.Correlation;
import com.hiddenpath.experience.tracing.TraceService;
import com.hiddenpath.experience.validation.ExperienceValidationService;
import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.hiddenpath.experience.support.TestUsers.ADMIN;
import static com.hiddenpath.experience.support.TestUsers.GUIDE_A;
import static com.hiddenpath.experience.support.TestUsers.TRAVELER;
import static com.hiddenpath.experience.support.TestUsers.experience;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every controller is loaded together (an ambiguous mapping would fail the context), with the real
 * security configuration: 401 without token, 403 with the wrong role, ApiError bodies, correlation header.
 */
@WebMvcTest
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"server.port=8085", "HOSTNAME="})
class ExcellenceEndpointsWebTest {

    private static final String ID = "/api/experiences/" + UUID.randomUUID();
    private static final String CHAOS = "/api/experiences/chaos";
    private static final String CHAOS_BODY = """
            {"service":"user-reputation-service","mode":"FAILURE","durationSeconds":60}""";

    @Autowired
    MockMvc mvc;
    @MockitoBean
    ExperienceService experienceService;
    @MockitoBean
    ExperienceIntegrationService integrationService;
    @MockitoBean
    CategoryService categoryService;
    @MockitoBean
    ExperienceImageService imageService;
    @MockitoBean
    ExperienceValidationService validationService;
    @MockitoBean
    OutboxService outboxService;
    @MockitoBean
    ExperienceTimelineService timelineService;
    @MockitoBean
    TraceService traceService;
    @MockitoBean
    QualityScoreService qualityScoreService;
    @MockitoBean
    PriceSuggestionService priceSuggestionService;
    @MockitoBean
    ExperienceOverviewService overviewService;
    @MockitoBean
    ChaosService chaosService;
    @MockitoBean
    ResilientCaller resilientCaller;
    @MockitoBean
    DiscoveryClient discoveryClient;
    @MockitoBean
    JwtDecoder jwtDecoder;

    private static RequestPostProcessor as(UUID sub, String... roles) {
        List<GrantedAuthority> authorities = Arrays.stream(roles)
                .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r)).toList();
        return jwt().jwt(j -> j.subject(sub.toString()).claim("realm_access", Map.of("roles", List.of(roles))))
                .authorities(authorities);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/overview", "/quality-score", "/price-suggestion", "/timeline", "/validation-report"})
    void experienceEndpointsNeedAToken(String path) throws Exception {
        mvc.perform(get(ID + path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/quality-score", "/price-suggestion", "/timeline", "/validation-report"})
    void travelerCannotReadTheGuideTools(String path) throws Exception {
        mvc.perform(get(ID + path).with(as(TRAVELER, "traveler")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(qualityScoreService, priceSuggestionService, timelineService, validationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/experiences/outbox/stats", "/api/experiences/resilience/state",
            "/api/experiences/trace/11111111-1111-1111-1111-111111111111"})
    void adminEndpointsAreForbiddenToAGuide(String path) throws Exception {
        mvc.perform(get(path).with(as(GUIDE_A, "guide"))).andExpect(status().isForbidden());
        verifyNoInteractions(outboxService, traceService, resilientCaller);
    }

    @Test
    void travelerReadsTheOverview() throws Exception {
        mvc.perform(get(ID + "/overview").with(as(TRAVELER, "traveler"))).andExpect(status().isOk());
    }

    @Test
    void guidePreviewsTheModerationWithExplainedViolations() throws Exception {
        when(validationService.preview(any())).thenReturn(ValidationReport.of(List.of(new RuleViolation(
                "COVER_IMAGE", Severity.BLOCKING, "images", "au moins une image requise", "Ajoutez une photo")), 7));

        mvc.perform(post(ID + "/validate-preview").with(as(GUIDE_A, "guide")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(false))
                .andExpect(jsonPath("$.rulesEvaluated").value(7))
                .andExpect(jsonPath("$.violations[0].rule").value("COVER_IMAGE"))
                .andExpect(jsonPath("$.violations[0].suggestion").value("Ajoutez une photo"));
    }

    @Test
    void timelineIsReadThroughTheOwnershipCheck() throws Exception {
        Experience e = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(experienceService.findManageable(any())).thenReturn(e);

        mvc.perform(get(ID + "/timeline").with(as(GUIDE_A, "guide"))).andExpect(status().isOk());

        verify(timelineService).timeline(e.getId());
    }

    @Test
    void timelineOfAnotherGuideIs403() throws Exception {
        when(experienceService.findManageable(any())).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Vous n'etes pas le proprietaire de cette experience."));

        mvc.perform(get(ID + "/timeline").with(as(GUIDE_A, "guide")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Vous n'etes pas le proprietaire de cette experience."));
        verify(timelineService, never()).timeline(any());
    }

    @Test
    void adminReadsTheOutboxCounters() throws Exception {
        when(outboxService.stats()).thenReturn(new OutboxStats(2, 40, 0, Instant.now(), 12));

        mvc.perform(get("/api/experiences/outbox/stats").with(as(ADMIN, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(2))
                .andExpect(jsonPath("$.oldestPendingAgeSeconds").value(12));
    }

    @Test
    void adminSeesThatAServiceIsNotRunning() throws Exception {
        when(discoveryClient.getInstances("user-reputation-service"))
                .thenReturn(List.of(mock(ServiceInstance.class), mock(ServiceInstance.class)));
        when(discoveryClient.getInstances("guide-service")).thenReturn(List.of());

        mvc.perform(get("/api/experiences/resilience/state").with(as(ADMIN, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableInstances['user-reputation-service']").value(2))
                .andExpect(jsonPath("$.availableInstances['guide-service']").value(0));
    }

    @Test
    void unknownTraceIs404WithApiError() throws Exception {
        when(traceService.trace(any())).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune trace."));

        mvc.perform(get("/api/experiences/trace/" + UUID.randomUUID()).with(as(ADMIN, "admin")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void chaosIsAdminOnly() throws Exception {
        mvc.perform(post(CHAOS).with(as(GUIDE_A, "guide")).contentType(MediaType.APPLICATION_JSON).content(CHAOS_BODY))
                .andExpect(status().isForbidden());
        mvc.perform(post(CHAOS).contentType(MediaType.APPLICATION_JSON).content(CHAOS_BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(chaosService);
    }

    @Test
    void adminInjectsAFault() throws Exception {
        when(chaosService.inject(any())).thenReturn(new Fault("user-reputation-service", Mode.FAILURE, 0,
                Instant.now().plusSeconds(60)));

        mvc.perform(post(CHAOS).with(as(ADMIN, "admin")).contentType(MediaType.APPLICATION_JSON).content(CHAOS_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("FAILURE"));
    }

    @Test
    void chaosDisabledIs409AndInvalidBodyIs400() throws Exception {
        when(chaosService.inject(any())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                "Mode chaos desactive"));

        mvc.perform(post(CHAOS).with(as(ADMIN, "admin")).contentType(MediaType.APPLICATION_JSON).content(CHAOS_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
        mvc.perform(post(CHAOS).with(as(ADMIN, "admin")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"service\":\"\",\"latencyMs\":99999}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteChaosDoesNotDeleteAnExperience() throws Exception {
        mvc.perform(delete(CHAOS).with(as(ADMIN, "admin"))).andExpect(status().isNoContent());

        verify(chaosService).reset();
        verifyNoInteractions(experienceService);
    }

    @Test
    void correlationIdIsEchoedOrCreated() throws Exception {
        String id = UUID.randomUUID().toString();

        mvc.perform(get("/api/experiences/instance").header(Correlation.HEADER, id))
                .andExpect(header().string(Correlation.HEADER, id));
        mvc.perform(get("/api/experiences/instance"))
                .andExpect(header().exists(Correlation.HEADER));
    }
}
