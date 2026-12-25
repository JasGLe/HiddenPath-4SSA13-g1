package com.hiddenpath.experience.services;

import com.hiddenpath.experience.dto.ExperienceImageCreateRequest;
import com.hiddenpath.experience.dto.ExperienceImageResponse;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceImage;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.repositories.ExperienceImageRepository;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.hiddenpath.experience.support.TestUsers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExperienceImageServiceTest {

    private static final String JPEG = "data:image/jpeg;base64,AAAA";

    private ExperienceRepository experiences;
    private ExperienceImageRepository images;
    private ExperienceImageService service;

    @BeforeEach
    void setUp() {
        experiences = mock(ExperienceRepository.class);
        images = mock(ExperienceImageRepository.class);
        service = new ExperienceImageService(experiences, images);
        when(images.save(any(ExperienceImage.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        logout();
    }

    private Experience stored(ExperienceStatus status) {
        Experience e = experience(GUIDE_A, status);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        when(images.findAllByExperience_Id(e.getId())).thenReturn(new ArrayList<>(e.getImages()));
        return e;
    }

    private static HttpStatus status(Throwable t) {
        return HttpStatus.valueOf(((ResponseStatusException) t).getStatusCode().value());
    }

    @Test
    void uploadedPhotoIsStoredInContentAndReturnedAsUrl() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);

        ExperienceImageResponse r = service.create(e.getId(), new ExperienceImageCreateRequest(JPEG, false));

        assertThat(r.url()).isEqualTo(JPEG);
        assertThat(r.cover()).isTrue(); // first photo becomes the cover
    }

    @Test
    void rejectsAnUnsupportedImageFormat() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);

        assertThatThrownBy(() -> service.create(e.getId(), new ExperienceImageCreateRequest("data:image/gif;base64,AAAA", false)))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void rejectsAnUrlLongerThanTheColumn() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        String longUrl = "https://example.org/" + "a".repeat(300) + ".jpg";

        assertThatThrownBy(() -> service.create(e.getId(), new ExperienceImageCreateRequest(longUrl, false)))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(images, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = ExperienceStatus.class, names = {"PENDING_REVIEW", "ARCHIVED"})
    void photosAreFrozenDuringReviewAndOnceArchived(ExperienceStatus st) {
        login(GUIDE_A, "guide");
        Experience e = withImage(stored(st));
        ExperienceImage img = e.getImages().get(0);
        when(images.findById(img.getId())).thenReturn(Optional.of(img));

        assertThatThrownBy(() -> service.create(e.getId(), new ExperienceImageCreateRequest(JPEG, false)))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> service.update(e.getId(), img.getId(), new ExperienceImageCreateRequest(JPEG, true)))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> service.delete(e.getId(), img.getId()))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.CONFLICT));
        verify(images, never()).delete(any());
    }

    @Test
    void thePublishedExperienceKeepsItsLastPhoto() {
        login(GUIDE_A, "guide");
        Experience e = withImage(experience(GUIDE_A, ExperienceStatus.PUBLISHED));
        ExperienceImage img = e.getImages().get(0);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        when(images.findAllByExperience_Id(e.getId())).thenReturn(List.of(img));
        when(images.findById(img.getId())).thenReturn(Optional.of(img));

        assertThatThrownBy(() -> service.delete(e.getId(), img.getId()))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.CONFLICT))
                .hasMessageContaining("au moins une photo");
        verify(images, never()).delete(any());
    }

    @Test
    void aDraftCanLoseItsLastPhoto() {
        login(GUIDE_A, "guide");
        Experience e = withImage(experience(GUIDE_A, ExperienceStatus.DRAFT));
        ExperienceImage img = e.getImages().get(0);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        when(images.findAllByExperience_Id(e.getId())).thenReturn(List.of(img));
        when(images.findById(img.getId())).thenReturn(Optional.of(img));

        service.delete(e.getId(), img.getId());

        verify(images).delete(img);
    }

    @Test
    void anotherGuideGets403() {
        login(GUIDE_B, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);

        assertThatThrownBy(() -> service.create(e.getId(), new ExperienceImageCreateRequest(JPEG, false)))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
