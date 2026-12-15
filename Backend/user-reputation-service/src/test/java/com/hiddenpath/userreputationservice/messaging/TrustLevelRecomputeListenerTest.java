package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.events.EventEnvelopeReader;
import com.hiddenpath.userreputationservice.events.EventTestSupport;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.service.TrustLevelService;
import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TrustLevelRecomputeListenerTest {

    TrustLevelService trustLevelService = mock(TrustLevelService.class);
    TrustLevelRecomputeListener listener =
            new TrustLevelRecomputeListener(trustLevelService, new EventEnvelopeReader(EventTestSupport.JSON));

    UUID guideId = UUID.randomUUID();
    Message message = EventTestSupport.message("review.created", Map.of(
            "reviewId", UUID.randomUUID(), "experienceId", UUID.randomUUID(),
            "guideId", guideId, "authorId", UUID.randomUUID(), "rating", 5));

    @Test
    void recomputes() {
        listener.onReviewCreated(message);
        verify(trustLevelService).recompute(guideId);
    }

    @Test
    void businessRejection_acknowledged() {
        when(trustLevelService.recompute(guideId))
                .thenThrow(new BadRequestException("Need at least 3 reviews"))
                .thenThrow(new ConflictException("inactive"))
                .thenThrow(new ResourceNotFoundException("unknown"));

        for (int i = 0; i < 3; i++) {
            assertThatCode(() -> listener.onReviewCreated(message)).doesNotThrowAnyException();
        }
    }

    @Test
    void technicalFailure_rethrown() {
        Request request = Request.create(Request.HttpMethod.GET, "http://experience-service/api/experiences/x",
                Map.of(), null, StandardCharsets.UTF_8, null);
        when(trustLevelService.recompute(guideId))
                .thenThrow(new RetryableException(-1, "Connection refused", Request.HttpMethod.GET, (Long) null, request));

        assertThatThrownBy(() -> listener.onReviewCreated(message)).isInstanceOf(RetryableException.class);
    }

    @Test
    void withoutGuideId_rejectedToDlq() {
        Message bad = EventTestSupport.message("review.created", Map.of("reviewId", UUID.randomUUID()));

        assertThatThrownBy(() -> listener.onReviewCreated(bad)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(trustLevelService);
    }
}
