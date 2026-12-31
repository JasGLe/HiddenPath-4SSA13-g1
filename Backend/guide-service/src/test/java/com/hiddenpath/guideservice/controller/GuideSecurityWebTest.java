package com.hiddenpath.guideservice.controller;

import com.hiddenpath.guideservice.config.SecurityConfig;
import com.hiddenpath.guideservice.entity.AvailabilitySlot;
import com.hiddenpath.guideservice.entity.Guide;
import com.hiddenpath.guideservice.entity.UnavailabilityPeriod;
import com.hiddenpath.guideservice.security.GuideAccess;
import com.hiddenpath.guideservice.service.AvailabilityManagementService;
import com.hiddenpath.guideservice.service.GuideManagementService;
import com.hiddenpath.guideservice.service.UnavailabilityManagementService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may call what: guide 1 belongs to OWNER. */
@WebMvcTest
@Import({SecurityConfig.class, GuideAccess.class})
class GuideSecurityWebTest {

    private static final String OWNER = "11111111-1111-1111-1111-111111111111";
    private static final String OTHER = "22222222-2222-2222-2222-222222222222";
    private static final String GUIDES = "/api/v1/guides";
    private static final String SLOT = """
            {"startDateTime": "2027-01-10T09:00", "endDateTime": "2027-01-10T12:00", "status": "AVAILABLE"}""";
    private static final String PERIOD = """
            {"startDateTime": "2027-01-10T09:00", "endDateTime": "2027-01-10T12:00"}""";

    @Autowired
    MockMvc mvc;
    @MockitoBean
    GuideManagementService guides;
    @MockitoBean
    AvailabilityManagementService availability;
    @MockitoBean
    UnavailabilityManagementService unavailability;
    @MockitoBean
    JwtDecoder jwtDecoder;

    @BeforeEach
    void guideOne() {
        Guide guide = mock(Guide.class);
        when(guide.getId()).thenReturn(1L);
        when(guide.getKeycloakId()).thenReturn(OWNER);
        when(guides.getGuide("1")).thenReturn(guide);
        when(guides.getGuide(OWNER)).thenReturn(guide);
        when(guides.getOrCreate(OWNER)).thenReturn(guide);
        when(guides.getGuide("9")).thenThrow(new EntityNotFoundException("Guide not found with ID: 9"));
        when(availability.addAvailabilitySlot(any(), any())).thenReturn(new AvailabilitySlot());
        when(unavailability.declareUnavailability(any(), any())).thenReturn(new UnavailabilityPeriod());
    }

    @Test
    void everyCallNeedsAToken() throws Exception {
        mvc.perform(get(GUIDES)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mvc.perform(post(GUIDES + "/1/availability/slots").contentType(MediaType.APPLICATION_JSON).content(SLOT))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(GUIDES + "/1/unavailability").contentType(MediaType.APPLICATION_JSON).content(PERIOD))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(availability, unavailability);
    }

    @Test
    void theGuideChangesTheirCalendar_byNumberOrKeycloakId() throws Exception {
        for (String id : new String[]{"1", OWNER}) {
            slot(id, OWNER, "guide").andExpect(status().isCreated());
            period(id, OWNER, "guide").andExpect(status().isCreated());
        }
        verify(availability, times(2)).addAvailabilitySlot(eq(1L), any());
        verify(unavailability, times(2)).declareUnavailability(eq(1L), any());
    }

    @Test
    void othersCannotChangeIt() throws Exception {
        slot("1", OTHER, "guide").andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        period("1", OTHER, "guide").andExpect(status().isForbidden());
        // the guide role was taken away
        slot("1", OWNER, "traveler").andExpect(status().isForbidden());
        verifyNoInteractions(availability, unavailability);
    }

    @Test
    void anAdminCanAndAMissingGuideIs404() throws Exception {
        slot("1", OTHER, "admin").andExpect(status().isCreated());
        slot("9", OTHER, "admin").andExpect(status().isNotFound());
    }

    @Test
    void onlyGuidesGetACalendarOnTheirFirstVisit() throws Exception {
        mvc.perform(get(GUIDES + "/me").with(user(OWNER, "guide"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1)).andExpect(jsonPath("$.guideId").value(OWNER));
        mvc.perform(get(GUIDES + "/me").with(user(OTHER, "traveler"))).andExpect(status().isForbidden());
        verify(guides, never()).getOrCreate(OTHER);
    }

    @Test
    void anyLoggedInUserReads() throws Exception {
        mvc.perform(get(GUIDES + "/1").with(user(OTHER, "traveler"))).andExpect(status().isOk());
        mvc.perform(get(GUIDES + "/" + OWNER + "/availability/check").with(user(OTHER, "traveler"))
                .param("requestedStart", "2027-01-10T09:00").param("requestedEnd", "2027-01-10T10:00"))
                .andExpect(status().isOk());
    }

    private ResultActions slot(String guideId, String caller, String role) throws Exception {
        return mvc.perform(post(GUIDES + "/" + guideId + "/availability/slots").with(user(caller, role))
                .contentType(MediaType.APPLICATION_JSON).content(SLOT));
    }

    private ResultActions period(String guideId, String caller, String role) throws Exception {
        return mvc.perform(post(GUIDES + "/" + guideId + "/unavailability").with(user(caller, role))
                .contentType(MediaType.APPLICATION_JSON).content(PERIOD));
    }

    private static RequestPostProcessor user(String sub, String role) {
        return jwt().jwt(j -> j.subject(sub)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
