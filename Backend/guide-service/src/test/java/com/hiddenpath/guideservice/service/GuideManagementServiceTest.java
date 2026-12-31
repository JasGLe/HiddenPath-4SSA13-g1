package com.hiddenpath.guideservice.service;

import com.hiddenpath.guideservice.entity.Guide;
import com.hiddenpath.guideservice.messaging.GuideApprovedListener;
import com.hiddenpath.guideservice.messaging.GuideApprovedListener.Decision;
import com.hiddenpath.guideservice.messaging.GuideApprovedListener.Envelope;
import com.hiddenpath.guideservice.repository.GuideRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GuideManagementServiceTest {

    private static final UUID GUIDE = UUID.fromString("aaaaaaaa-1111-1111-1111-111111111111");

    private final GuideRepository repository = mock(GuideRepository.class);
    private final GuideManagementService guides = new GuideManagementService(repository);
    private final GuideApprovedListener listener = new GuideApprovedListener(guides);
    private final Guide existing = new Guide();

    @Test
    void anApprovedGuideGetsACalendarOnce() {
        when(repository.findByKeycloakId(GUIDE.toString())).thenReturn(Optional.empty(), Optional.of(existing));
        when(repository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        listener.onApplicationDecided(decision(GUIDE, true));
        listener.onApplicationDecided(decision(GUIDE, true));

        verify(repository).saveAndFlush(argThat(g -> g.getKeycloakId().equals(GUIDE.toString())
                && g.getAvailabilityCalendar().getGuide() == g));
    }

    @Test
    void aRejectedApplicationOrAnOlderEventCreatesNothing() {
        listener.onApplicationDecided(decision(GUIDE, false));
        listener.onApplicationDecided(decision(null, true));
        verifyNoInteractions(repository);
    }

    @Test
    void createdByAnotherCallInTheMeantime() {
        when(repository.findByKeycloakId(GUIDE.toString())).thenReturn(Optional.empty(), Optional.of(existing));
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        assertThat(guides.getOrCreate(GUIDE.toString())).isSameAs(existing);
    }

    @Test
    void foundByNumberOrKeycloakId() {
        when(repository.findById(4L)).thenReturn(Optional.of(existing));
        when(repository.findByKeycloakId(GUIDE.toString())).thenReturn(Optional.of(existing));
        assertThat(guides.getGuide("4")).isSameAs(existing);
        assertThat(guides.getGuide(GUIDE.toString().toUpperCase())).isSameAs(existing);
        assertThatThrownBy(() -> guides.getGuide("abc")).isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    private static Envelope decision(UUID guideId, boolean approved) {
        return new Envelope(UUID.randomUUID(), new Decision(UUID.randomUUID(), guideId, approved));
    }
}
