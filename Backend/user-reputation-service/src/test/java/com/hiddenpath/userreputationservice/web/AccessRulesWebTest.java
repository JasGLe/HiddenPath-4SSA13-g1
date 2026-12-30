package com.hiddenpath.userreputationservice.web;

import com.hiddenpath.userreputationservice.config.SecurityConfig;
import com.hiddenpath.userreputationservice.controller.*;
import com.hiddenpath.userreputationservice.dto.AppealResponse;
import com.hiddenpath.userreputationservice.dto.PublicProfileResponse;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.AppealStatus;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import com.hiddenpath.userreputationservice.service.*;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** HTTP status codes of the access rules: account status on writes, admin-only calls, private data. */
@WebMvcTest(controllers = {UserController.class, TravelerController.class, TrustLevelController.class,
        ReviewController.class, ReportController.class, GuideApplicationController.class,
        SuspensionAppealController.class})
@Import(SecurityConfig.class)
class AccessRulesWebTest {

    @Autowired MockMvc mvc;

    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean UserRepository users;
    @MockitoBean UserService userService;
    @MockitoBean ReviewService reviewService;
    @MockitoBean ReportService reportService;
    @MockitoBean GuideApplicationService guideApplicationService;
    @MockitoBean SuspensionAppealService suspensionAppealService;
    @MockitoBean ReviewEligibilityService reviewEligibilityService;
    @MockitoBean TravelerProfileService travelerProfileService;
    @MockitoBean TravelerProfileAccess travelerProfileAccess;
    @MockitoBean TrustLevelService trustLevelService;

    UUID id = UUID.randomUUID();
    User user = User.builder().id(id).keycloakId("kc-u").email("u@h.p").phone("+21600000000")
            .firstName("U").lastName("S").build();

    private JwtRequestPostProcessor as(UserStatus status, String... roles) {
        User caller = User.builder().id(UUID.randomUUID()).keycloakId("kc-caller").status(status).build();
        when(users.findByKeycloakId("kc-caller")).thenReturn(Optional.of(caller));
        return jwt().jwt(j -> j.subject("kc-caller")).authorities(java.util.Arrays.stream(roles)
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toArray(SimpleGrantedAuthority[]::new));
    }

    @ParameterizedTest
    @EnumSource(value = UserStatus.class, names = {"SUSPENDED", "BANNED"})
    void blockedAccount_cannotWrite(UserStatus status) throws Exception {
        JwtRequestPostProcessor caller = as(status, "traveler", "admin");
        mvc.perform(patch("/api/users/me").with(caller).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/reports").with(caller).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/reviews").with(caller).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/reviews/" + id).with(caller)).andExpect(status().isForbidden());
        mvc.perform(post("/api/guide-applications").with(caller).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/users/" + id + "/trust-level").with(caller)).andExpect(status().isForbidden());

        verifyNoInteractions(userService, reportService, reviewService, guideApplicationService, trustLevelService);
    }

    @Test
    void blockedAccount_canStillRead_andActiveAccountCanWrite() throws Exception {
        mvc.perform(get("/api/users/me").with(as(UserStatus.BANNED))).andExpect(status().isOk());
        mvc.perform(patch("/api/users/me").with(as(UserStatus.ACTIVE))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
    }

    @Test
    void appeal_openToSuspendedUsersOnly_andDecidedByAdminsOnly() throws Exception {
        when(suspensionAppealService.submit(any(), any())).thenReturn(new AppealResponse(id, id, "U S", "u@h.p", "m",
                AppealStatus.PENDING, null, null, null));
        String body = "{\"message\":\"m\"}";
        mvc.perform(post("/api/suspension-appeals").with(as(UserStatus.SUSPENDED, "traveler"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mvc.perform(post("/api/suspension-appeals").with(as(UserStatus.BANNED, "traveler"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());

        String decision = "{\"status\":\"ACCEPTED\"}";
        mvc.perform(patch("/api/suspension-appeals/" + id).with(as(UserStatus.ACTIVE, "traveler"))
                .contentType(MediaType.APPLICATION_JSON).content(decision)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/suspension-appeals/" + id).with(as(UserStatus.SUSPENDED, "admin"))
                .contentType(MediaType.APPLICATION_JSON).content(decision)).andExpect(status().isForbidden());
        mvc.perform(get("/api/suspension-appeals").with(as(UserStatus.ACTIVE, "traveler"))).andExpect(status().isForbidden());
        verify(suspensionAppealService, never()).decide(any(), any());
    }

    @Test
    void callerWithoutProfile_canRegister() throws Exception {
        when(userService.create(any(), any())).thenReturn(UserResponse.from(user));

        mvc.perform(post("/api/users").with(jwt().jwt(j -> j.subject("kc-new")))).andExpect(status().isCreated());
    }

    @Test
    void publicProfile_hasNoPrivateData() throws Exception {
        when(userService.getProfile(id, "kc-caller", false)).thenReturn(PublicProfileResponse.from(user));

        mvc.perform(get("/api/users/" + id).with(as(UserStatus.ACTIVE, "traveler")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("U"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void admin_getsTheFullProfile() throws Exception {
        when(userService.getProfile(id, "kc-caller", true)).thenReturn(UserResponse.from(user));

        mvc.perform(get("/api/users/" + id).with(as(UserStatus.ACTIVE, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("u@h.p"));
    }

    @Test
    void trustLevel_adminOnly() throws Exception {
        mvc.perform(put("/api/users/" + id + "/trust-level").with(as(UserStatus.ACTIVE, "guide")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(trustLevelService);

        mvc.perform(put("/api/users/" + id + "/trust-level").with(as(UserStatus.ACTIVE, "admin")))
                .andExpect(status().isOk());
        verify(trustLevelService).recompute(id);
    }

    @Test
    void downstreamRefusal_is403_downstreamFailure_is503() throws Exception {
        JwtRequestPostProcessor caller = as(UserStatus.ACTIVE, "traveler");
        Request request = Request.create(Request.HttpMethod.GET, "http://booking-service/api/v1/bookings/user/" + id,
                Map.of(), null, StandardCharsets.UTF_8, null);

        when(travelerProfileService.profile(id)).thenThrow(new FeignException.Forbidden("no", request, null, null));
        mvc.perform(get("/api/users/" + id + "/traveler-profile").with(caller)).andExpect(status().isForbidden());

        reset(travelerProfileService);
        when(travelerProfileService.profile(id))
                .thenThrow(new FeignException.InternalServerError("down", request, null, null));
        mvc.perform(get("/api/users/" + id + "/traveler-profile").with(caller)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void travelerProfile_refusedByTheRule_is403() throws Exception {
        doThrow(new org.springframework.security.access.AccessDeniedException("no"))
                .when(travelerProfileAccess).check(any(), eq(id));

        mvc.perform(get("/api/users/" + id + "/traveler-profile").with(as(UserStatus.ACTIVE, "traveler")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(travelerProfileService);
    }
}
