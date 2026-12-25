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

    private static org.springframework.mock.web.MockMultipartFile file(String contentType, byte... bytes) {
        return new org.springframework.mock.web.MockMultipartFile("file", "photo", contentType, bytes);
    }

    @Test
    void multipartPhotoTypeIsReadFromTheBytes() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);

        // announced as PNG by the browser, but the bytes are a JPEG: stored as JPEG
        ExperienceImageResponse r = service.upload(e.getId(),
                file("image/png", (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0), false);
        assertThat(r.url()).startsWith("data:image/jpeg;base64,");

        ExperienceImageResponse webp = service.upload(e.getId(),
                file("image/webp", (byte) 'R', (byte) 'I', (byte) 'F', (byte) 'F', (byte) 0, (byte) 0, (byte) 0, (byte) 0,
                        (byte) 'W', (byte) 'E', (byte) 'B', (byte) 'P'), false);
        assertThat(webp.url()).startsWith("data:image/webp;base64,");
    }

    @Test
    void multipartRejectsAGifRenamedAsPngAndAnEmptyFile() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);

        assertThatThrownBy(() -> service.upload(e.getId(), file("image/png", (byte) 'G', (byte) 'I', (byte) 'F', (byte) '8'), false))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> service.upload(e.getId(), file("image/png"), false))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(images, never()).save(any());
    }

    @Test
    void multipartRejectsAPhotoAbove5MbWith413() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        byte[] big = new byte[(int) ExperienceImageService.MAX_UPLOAD_BYTES + 1];
        big[0] = (byte) 0xFF; big[1] = (byte) 0xD8; big[2] = (byte) 0xFF;

        assertThatThrownBy(() -> service.upload(e.getId(), file("image/jpeg", big), false))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.CONTENT_TOO_LARGE));
    }

    @Test
    void multipartFollowsTheSameLockAsTheJsonUpload() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.PENDING_REVIEW);

        assertThatThrownBy(() -> service.upload(e.getId(), file("image/jpeg", (byte) 0xFF, (byte) 0xD8, (byte) 0xFF), false))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void anotherGuideGets403() {
        login(GUIDE_B, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);

        assertThatThrownBy(() -> service.create(e.getId(), new ExperienceImageCreateRequest(JPEG, false)))
                .satisfies(t -> assertThat(status(t)).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
