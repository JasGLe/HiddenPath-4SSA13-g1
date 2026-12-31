package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.config.SecurityConfig;
import com.hiddenpath.experience.dto.ExperienceResponse;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.integration.ExperienceIntegrationController;
import com.hiddenpath.experience.integration.ExperienceIntegrationService;
import com.hiddenpath.experience.integration.IntegrationDtos.SubmissionResult;
import com.hiddenpath.experience.services.CategoryService;
import com.hiddenpath.experience.services.ExperienceImageService;
import com.hiddenpath.experience.services.ExperienceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.hiddenpath.experience.support.TestUsers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {ExperienceController.class, ExperienceIntegrationController.class,
        CategoryController.class, ExperienceImageController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"server.port=8085", "HOSTNAME="})
class ExperienceSecurityWebTest {

    private static final String BODY = """
            {"title":"Randonnee a Ain Draham",
             "description":"Une belle randonnee dans la foret de chenes-lieges du nord-ouest.",
             "price":80,"durationMinutes":180,"maxParticipants":10,"city":"Ain Draham",
             "categoryId":"%s"}""".formatted(UUID.randomUUID());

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
    JwtDecoder jwtDecoder;

    private static RequestPostProcessor as(UUID sub, String... roles) {
        return jwt().jwt(j -> j.subject(sub.toString()).claim("realm_access", Map.of("roles", List.of(roles))))
                .authorities(java.util.Arrays.stream(roles).map(r -> (org.springframework.security.core.GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r)).toList());
    }

    private static ExperienceResponse response(UUID guide) {
        return new ExperienceResponse(UUID.randomUUID(), guide, "Randonnee a Ain Draham", "d",
                BigDecimal.TEN, 60, 5, "Tunis", ExperienceStatus.DRAFT, UUID.randomUUID());
    }

    @Test
    void noTokenIs401WithApiError() throws Exception {
        mvc.perform(get("/api/experiences"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void instanceEndpointIsPublic() throws Exception {
        mvc.perform(get("/api/experiences/instance"))
                .andExpect(status().isOk())
                .andExpect(content().string("Request handled by port: 8085"));
    }

    @Test
    void travelerCannotCreate403() throws Exception {
        mvc.perform(post("/api/experiences").with(as(TRAVELER, "traveler"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(experienceService);
    }

    @Test
    void travelerCannotListNorConnectGuideProfiles403() throws Exception {
        mvc.perform(get("/api/experiences/guide-profiles").with(as(TRAVELER, "traveler")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/experiences/" + UUID.randomUUID() + "/guide-profile").with(as(TRAVELER, "traveler"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"guideProfileId\":7}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(integrationService);
    }

    @Test
    void guideProfileRoutesAndOptionalProfileParameter() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/api/experiences/guide-profiles").with(as(GUIDE_A, "guide"))).andExpect(status().isOk());
        mvc.perform(put("/api/experiences/" + id + "/guide-profile").with(as(GUIDE_A, "guide"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"guideProfileId\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/experiences/" + id + "/booking-readiness").with(as(TRAVELER, "traveler"))
                        .param("start", "2027-01-01T10:00:00").param("end", "2027-01-01T12:00:00"))
                .andExpect(status().isOk());
        verify(integrationService).bookingReadiness(eq(id), eq(null), any(), any());
    }

    @Test
    void guideCreates201() throws Exception {
        when(experienceService.create(any())).thenReturn(response(GUIDE_A));
        mvc.perform(post("/api/experiences").with(as(GUIDE_A, "guide"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guideId").value(GUIDE_A.toString()));
    }

    @Test
    void invalidBodyIs400WithFieldDetails() throws Exception {
        mvc.perform(post("/api/experiences").with(as(GUIDE_A, "guide"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"abc\",\"description\":\"court\",\"price\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.title").exists())
                .andExpect(jsonPath("$.details.description").exists())
                .andExpect(jsonPath("$.details.price").exists())
                .andExpect(jsonPath("$.details.categoryId").exists());
    }

    @Test
    void nonOwnerGuideUpdateIs403() throws Exception {
        UUID id = UUID.randomUUID();
        when(experienceService.update(eq(id), any())).thenThrow(
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Vous n'etes pas le proprietaire de cette experience."));
        mvc.perform(put("/api/experiences/{id}", id).with(as(GUIDE_B, "guide"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Vous n'etes pas le proprietaire de cette experience."));
    }

    @Test
    void travelerCannotDelete403() throws Exception {
        mvc.perform(delete("/api/experiences/{id}", UUID.randomUUID()).with(as(TRAVELER, "traveler")))
                .andExpect(status().isForbidden());
    }

    @Test
    void guideCannotPublish403() throws Exception {
        mvc.perform(put("/api/experiences/{id}/publish", UUID.randomUUID()).with(as(GUIDE_A, "guide")))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerSubmits200() throws Exception {
        UUID id = UUID.randomUUID();
        when(integrationService.submit(id, null))
                .thenReturn(new SubmissionResult(id, ExperienceStatus.PENDING_REVIEW, "ok"));
        mvc.perform(post("/api/experiences/{id}/submit", id).with(as(GUIDE_A, "guide")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_REVIEW"));
    }

    @Test
    void travelerCannotSubmit403() throws Exception {
        mvc.perform(post("/api/experiences/{id}/submit", UUID.randomUUID()).with(as(TRAVELER, "traveler")))
                .andExpect(status().isForbidden());
    }

    @Test
    void remoteDown503() throws Exception {
        UUID id = UUID.randomUUID();
        when(integrationService.guideReputation(id)).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Service user-reputation-service indisponible (circuit ouvert)"));
        mvc.perform(get("/api/experiences/{id}/guide-reputation", id).with(as(TRAVELER, "traveler")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("user-reputation-service")));
    }

    @Test
    void guideCannotCreateCategory403() throws Exception {
        mvc.perform(post("/api/categories").with(as(GUIDE_A, "guide"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Mer\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void travelerCannotAddImage403() throws Exception {
        mvc.perform(post("/api/experiences/{id}/images", UUID.randomUUID()).with(as(TRAVELER, "traveler"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://x/y.jpg\",\"cover\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void mineRequiresGuideRole() throws Exception {
        mvc.perform(get("/api/experiences/mine").with(as(TRAVELER, "traveler")))
                .andExpect(status().isForbidden());
        when(experienceService.mine(any(), any())).thenReturn(org.springframework.data.domain.Page.empty());
        mvc.perform(get("/api/experiences/mine").with(as(GUIDE_A, "guide")))
                .andExpect(status().isOk());
    }

    /** Page<T> read by the web app (core/http/gateway.ts): content + totalElements + totalPages. */
    @Test
    void pageJsonKeepsTheFieldsReadByTheWebApp() throws Exception {
        org.springframework.data.domain.Page<ExperienceResponse> page = new org.springframework.data.domain.PageImpl<>(
                List.of(response(GUIDE_A)), org.springframework.data.domain.PageRequest.of(0, 20), 1);
        when(experienceService.mine(any(), any())).thenReturn(page);
        mvc.perform(get("/api/experiences/mine").param("size", "100").param("sort", "title,asc").with(as(GUIDE_A, "guide")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Randonnee a Ain Draham"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void lockedPhotoIs409WithApiErrorMessage() throws Exception {
        UUID id = UUID.randomUUID();
        when(imageService.create(eq(id), any())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                "Les photos d'une experience en cours de validation ou archivee ne peuvent pas etre modifiees."));
        mvc.perform(post("/api/experiences/{id}/images", id).with(as(GUIDE_A, "guide"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"data:image/jpeg;base64,AAAA\",\"cover\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("en cours de validation")));
    }

    @Test
    void missingPhotoIs400WithFieldDetail() throws Exception {
        mvc.perform(post("/api/experiences/{id}/images", UUID.randomUUID()).with(as(GUIDE_A, "guide"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"\",\"cover\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.url").value("La photo est obligatoire."));
    }

    private static org.springframework.mock.web.MockMultipartFile png() {
        return new org.springframework.mock.web.MockMultipartFile("file", "photo.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
    }

    @Test
    void multipartUploadByTheGuideIs201() throws Exception {
        UUID id = UUID.randomUUID();
        when(imageService.upload(eq(id), any(), eq(true))).thenReturn(
                new com.hiddenpath.experience.dto.ExperienceImageResponse(UUID.randomUUID(), "data:image/png;base64,iVBO", true, id));
        mvc.perform(multipart("/api/experiences/{id}/images/upload", id).file(png()).param("cover", "true")
                        .with(as(GUIDE_A, "guide")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cover").value(true));
    }

    @Test
    void multipartUploadWithoutTokenIs401AndByATravelerIs403() throws Exception {
        mvc.perform(multipart("/api/experiences/{id}/images/upload", UUID.randomUUID()).file(png()))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/experiences/{id}/images/upload", UUID.randomUUID()).file(png())
                        .with(as(TRAVELER, "traveler")))
                .andExpect(status().isForbidden());
        verify(imageService, never()).upload(any(), any(), anyBoolean());
    }

    @Test
    void multipartUploadWithoutFileIs400WithFieldDetail() throws Exception {
        mvc.perform(multipart("/api/experiences/{id}/images/upload", UUID.randomUUID()).with(as(GUIDE_A, "guide")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.file").value("La photo est obligatoire."));
    }
}
