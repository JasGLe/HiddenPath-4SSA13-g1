package com.hiddenpath.experience.services;

import com.hiddenpath.experience.dto.ExperienceCreateRequest;
import com.hiddenpath.experience.dto.ExperienceResponse;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ExperienceEventPublisher;
import com.hiddenpath.experience.repositories.CategoryRepository;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.hiddenpath.experience.support.TestUsers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExperienceServiceTest {

    private ExperienceRepository experiences;
    private CategoryRepository categories;
    private ExperienceEventPublisher publisher;
    private ExperienceTimelineService timeline;
    private ExperienceService service;

    @BeforeEach
    void setUp() {
        experiences = mock(ExperienceRepository.class);
        categories = mock(CategoryRepository.class);
        publisher = mock(ExperienceEventPublisher.class);
        timeline = mock(ExperienceTimelineService.class);
        service = new ExperienceService(experiences, categories, publisher, timeline);
        when(experiences.save(any(Experience.class))).thenAnswer(i -> i.getArgument(0));
        when(experiences.findForUpdate(any())).thenAnswer(i -> experiences.findById(i.getArgument(0)));
    }

    @AfterEach
    void tearDown() {
        logout();
    }

    private ExperienceCreateRequest request(UUID bodyGuideId, UUID categoryId) {
        return new ExperienceCreateRequest(bodyGuideId, "Randonnee a Ain Draham",
                "Une belle randonnee dans la foret de chenes-lieges du nord-ouest.",
                new BigDecimal("80"), 180, 10, "Ain Draham", categoryId);
    }

    @Test
    void createTakesGuideIdFromJwtAndIgnoresBody() {
        login(GUIDE_A, "guide");
        Experience template = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(categories.findById(template.getCategory().getId())).thenReturn(Optional.of(template.getCategory()));

        ExperienceResponse r = service.create(request(GUIDE_B, template.getCategory().getId()));

        assertThat(r.guideId()).isEqualTo(GUIDE_A);
        assertThat(r.status()).isEqualTo(ExperienceStatus.DRAFT);
    }

    @Test
    void createWithoutSubIsUnauthorized() {
        assertThatThrownBy(() -> service.create(request(null, UUID.randomUUID())))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @SuppressWarnings("unchecked")
    void travelerSearchIsForcedToPublished() {
        login(TRAVELER, "traveler");
        when(experiences.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        service.search(null, ExperienceStatus.DRAFT, GUIDE_A, null, null, null, null, PageRequest.of(0, 5));
        verify(experiences).findAll(any(Specification.class), any(Pageable.class));
        var traveler = com.hiddenpath.experience.security.CurrentUser.get();
        assertThat(ExperienceService.effectiveStatus(traveler, GUIDE_A, ExperienceStatus.DRAFT))
                .isEqualTo(ExperienceStatus.PUBLISHED);
        assertThat(ExperienceService.effectiveStatus(traveler, null, null)).isEqualTo(ExperienceStatus.PUBLISHED);
        login(GUIDE_A, "guide");
        assertThat(ExperienceService.effectiveStatus(com.hiddenpath.experience.security.CurrentUser.get(),
                GUIDE_A, ExperienceStatus.DRAFT)).isEqualTo(ExperienceStatus.DRAFT);
        login(GUIDE_B, "guide");
        assertThat(ExperienceService.effectiveStatus(com.hiddenpath.experience.security.CurrentUser.get(),
                GUIDE_A, ExperienceStatus.DRAFT)).isEqualTo(ExperienceStatus.PUBLISHED);
        login(ADMIN, "admin");
        assertThat(ExperienceService.effectiveStatus(com.hiddenpath.experience.security.CurrentUser.get(),
                null, ExperienceStatus.REJECTED)).isEqualTo(ExperienceStatus.REJECTED);
    }

    @Test
    void travelerCannotSeeDraftById() {
        login(TRAVELER, "traveler");
        Experience draft = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(experiences.findById(draft.getId())).thenReturn(Optional.of(draft));
        assertThatThrownBy(() -> service.findById(draft.getId()))
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void ownerAndAdminSeeDraftById() {
        Experience draft = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(experiences.findById(draft.getId())).thenReturn(Optional.of(draft));
        login(GUIDE_A, "guide");
        assertThat(service.findById(draft.getId()).id()).isEqualTo(draft.getId());
        login(ADMIN, "admin");
        assertThat(service.findById(draft.getId()).id()).isEqualTo(draft.getId());
    }

    @Test
    void travelerSeesPublishedById() {
        login(TRAVELER, "traveler");
        Experience pub = experience(GUIDE_A, ExperienceStatus.PUBLISHED);
        when(experiences.findById(pub.getId())).thenReturn(Optional.of(pub));
        assertThat(service.findById(pub.getId()).status()).isEqualTo(ExperienceStatus.PUBLISHED);
    }

    @Test
    void otherGuideCannotUpdate() {
        login(GUIDE_B, "guide");
        Experience e = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.update(e.getId(), request(GUIDE_B, e.getCategory().getId())))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(experiences, never()).save(any());
    }

    @Test
    void otherGuideCannotDelete() {
        login(GUIDE_B, "guide");
        Experience e = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.delete(e.getId()))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(experiences, never()).delete(any(Experience.class));
    }

    @Test
    void ownerUpdateOfRejectedGoesBackToDraft() {
        login(GUIDE_A, "guide");
        Experience e = experience(GUIDE_A, ExperienceStatus.REJECTED);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        when(categories.findById(e.getCategory().getId())).thenReturn(Optional.of(e.getCategory()));
        ExperienceResponse r = service.update(e.getId(), request(null, e.getCategory().getId()));
        assertThat(r.status()).isEqualTo(ExperienceStatus.DRAFT);
        assertThat(r.guideId()).isEqualTo(GUIDE_A);
    }

    @Test
    void adminDeletesPublishedByArchivingIt() {
        login(ADMIN, "admin");
        Experience e = experience(GUIDE_A, ExperienceStatus.PUBLISHED);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        service.delete(e.getId());
        ArgumentCaptor<Experience> saved = ArgumentCaptor.forClass(Experience.class);
        verify(experiences).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(ExperienceStatus.ARCHIVED);
        verify(publisher).publishUnpublished(e);
    }

    @Test
    void ownerDeletesDraft() {
        login(GUIDE_A, "guide");
        Experience e = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        service.delete(e.getId());
        verify(experiences).delete(e);
        verify(publisher).publishDeleted(e);
    }

    @Test
    void pendingReviewCannotBeDeleted() {
        login(GUIDE_A, "guide");
        Experience e = experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.delete(e.getId()))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @SuppressWarnings("unchecked")
    void mineReturnsExperiencesOfConnectedGuide() {
        login(GUIDE_A, "guide");
        Experience e = experience(GUIDE_A, ExperienceStatus.DRAFT);
        when(experiences.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(e)));
        Page<ExperienceResponse> page = service.mine(null, PageRequest.of(0, 5));
        assertThat(page.getContent()).extracting(ExperienceResponse::guideId).containsExactly(GUIDE_A);
    }

    @Test
    void invalidSortFieldIsBadRequest() {
        login(GUIDE_A, "guide");
        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null,
                PageRequest.of(0, 5, org.springframework.data.domain.Sort.by("password"))))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
