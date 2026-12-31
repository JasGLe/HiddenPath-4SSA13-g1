package com.hiddenpath.itinerary.service;

import com.hiddenpath.itinerary.client.ExperienceClient;
import com.hiddenpath.itinerary.client.GuideClient;
import com.hiddenpath.itinerary.dto.AddItineraryItemRequest;
import com.hiddenpath.itinerary.dto.GenerateItineraryRequest;
import com.hiddenpath.itinerary.dto.ItineraryItemResponse;
import com.hiddenpath.itinerary.dto.ItineraryResponse;
import com.hiddenpath.itinerary.dto.external.ExperienceDto;
import com.hiddenpath.itinerary.entity.Itinerary;
import com.hiddenpath.itinerary.entity.ItineraryItem;
import com.hiddenpath.itinerary.entity.ItineraryStatus;
import com.hiddenpath.itinerary.exception.BadRequestException;
import com.hiddenpath.itinerary.exception.BusinessConflictException;
import com.hiddenpath.itinerary.exception.GlobalExceptionHandler;
import com.hiddenpath.itinerary.exception.ResourceNotFoundException;
import com.hiddenpath.itinerary.producer.ItineraryProducer;
import com.hiddenpath.itinerary.repository.ItineraryItemRepository;
import com.hiddenpath.itinerary.repository.ItineraryRepository;
import feign.FeignException;
import feign.Request;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ItineraryServiceImplTest {

    @Mock
    private ItineraryRepository itineraryRepository;

    @Mock
    private ItineraryItemRepository itineraryItemRepository;

    @Mock
    private ExperienceClient experienceClient;

    @Mock
    private GuideClient guideClient;

    @Mock
    private ItineraryProducer itineraryProducer;

    private ItineraryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ItineraryServiceImpl(
                itineraryRepository,
                itineraryItemRepository,
                experienceClient,
                guideClient,
                itineraryProducer
        );
    }

    @Test
    void generateItinerary_selectsPublishedMatchingExperiencesWithinBudgetAndPublishesEvent() {
        UUID userId = UUID.randomUUID();
        UUID exp1Id = UUID.randomUUID();
        UUID exp2Id = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();
        UUID otherCityId = UUID.randomUUID();

        ExperienceDto expCulture = new ExperienceDto(
                exp1Id, UUID.randomUUID(), "Visite médina culturelle", "Histoire locale",
                new BigDecimal("40.00"), 120, 10, "Tunis", "PUBLISHED", UUID.randomUUID());
        ExperienceDto expExpensive = new ExperienceDto(
                exp2Id, UUID.randomUUID(), "Dîner gastronomique", "Luxe",
                new BigDecimal("200.00"), 120, 6, "Tunis", "PUBLISHED", UUID.randomUUID());
        ExperienceDto expDraft = new ExperienceDto(
                draftId, UUID.randomUUID(), "Balade brouillon", "Culture",
                new BigDecimal("10.00"), 60, 5, "Tunis", "DRAFT", UUID.randomUUID());
        ExperienceDto expOtherCity = new ExperienceDto(
                otherCityId, UUID.randomUUID(), "Rando Sousse", "Nature",
                new BigDecimal("20.00"), 90, 8, "Sousse", "PUBLISHED", UUID.randomUUID());

        when(experienceClient.findAll()).thenReturn(List.of(expExpensive, expDraft, expOtherCity, expCulture));
        when(itineraryRepository.save(any(Itinerary.class))).thenAnswer(inv -> {
            Itinerary it = inv.getArgument(0);
            ReflectionTestUtils.setField(it, "id", UUID.randomUUID());
            return it;
        });

        GenerateItineraryRequest request = new GenerateItineraryRequest();
        request.setUserId(userId);
        request.setDestination("Tunis");
        request.setStartDate(LocalDate.now().plusDays(2));
        request.setEndDate(LocalDate.now().plusDays(3));
        request.setBudget(new BigDecimal("100.00"));
        request.setInterests(List.of("culture"));

        ItineraryResponse response = service.generateItinerary(request);

        assertEquals(ItineraryStatus.GENERATED, response.getStatus());
        assertEquals(1, response.getItems().size());
        assertEquals(exp1Id, response.getItems().get(0).experienceId());
        assertEquals(new BigDecimal("40.00"), response.getEstimatedCost());
        assertEquals(List.of("culture"), response.getInterests());
        verify(itineraryProducer).sendItineraryCreated(response.getId(), userId, "Tunis");
    }

    @Test
    void generateItinerary_rejectsPastStartDateAndInvalidEndDateAndNegativeBudget() {
        GenerateItineraryRequest pastDate = baseRequest();
        pastDate.setStartDate(LocalDate.now().minusDays(1));
        assertThrows(BadRequestException.class, () -> service.generateItinerary(pastDate));

        GenerateItineraryRequest reversedDates = baseRequest();
        reversedDates.setStartDate(LocalDate.now().plusDays(5));
        reversedDates.setEndDate(LocalDate.now().plusDays(3));
        assertThrows(BadRequestException.class, () -> service.generateItinerary(reversedDates));

        GenerateItineraryRequest badBudget = baseRequest();
        badBudget.setBudget(BigDecimal.ZERO);
        assertThrows(BadRequestException.class, () -> service.generateItinerary(badBudget));
    }

    @Test
    void addItemToItinerary_throwsConflictWhenExperienceNotPublished() {
        UUID itineraryId = UUID.randomUUID();
        UUID expId = UUID.randomUUID();
        Itinerary itinerary = createItinerary(itineraryId);

        when(itineraryRepository.findById(itineraryId)).thenReturn(Optional.of(itinerary));
        when(experienceClient.findById(expId)).thenReturn(new ExperienceDto(
                expId, UUID.randomUUID(), "Test", "Desc", BigDecimal.TEN, 60, 5, "Tunis", "DRAFT", UUID.randomUUID()));

        AddItineraryItemRequest request = new AddItineraryItemRequest(expId, 1, LocalTime.of(10, 0), LocalTime.of(11, 0));

        assertThrows(BusinessConflictException.class, () -> service.addItemToItinerary(itineraryId, request));
        verify(itineraryItemRepository, never()).save(any());
    }

    @Test
    void addItemToItinerary_throwsConflictWhenDuplicateExperience() {
        UUID itineraryId = UUID.randomUUID();
        UUID expId = UUID.randomUUID();
        Itinerary itinerary = createItinerary(itineraryId);

        when(itineraryRepository.findById(itineraryId)).thenReturn(Optional.of(itinerary));
        when(experienceClient.findById(expId)).thenReturn(new ExperienceDto(
                expId, UUID.randomUUID(), "Test", "Desc", BigDecimal.TEN, 60, 5, "Tunis", "PUBLISHED", UUID.randomUUID()));
        when(itineraryItemRepository.existsByItineraryIdAndExperienceId(itineraryId, expId)).thenReturn(true);

        AddItineraryItemRequest request = new AddItineraryItemRequest(expId, 1, LocalTime.of(10, 0), LocalTime.of(11, 0));

        assertThrows(BusinessConflictException.class, () -> service.addItemToItinerary(itineraryId, request));
    }

    @Test
    void addItemToItinerary_savesAndPublishesUpdate() {
        UUID itineraryId = UUID.randomUUID();
        UUID expId = UUID.randomUUID();
        Itinerary itinerary = createItinerary(itineraryId);
        ExperienceDto exp = new ExperienceDto(
                expId, UUID.randomUUID(), "Atelier poterie", "Artisanat", new BigDecimal("30.00"),
                90, 8, "Tunis", "PUBLISHED", UUID.randomUUID());

        when(itineraryRepository.findById(itineraryId)).thenReturn(Optional.of(itinerary));
        when(experienceClient.findById(expId)).thenReturn(exp);
        when(itineraryItemRepository.existsByItineraryIdAndExperienceId(itineraryId, expId)).thenReturn(false);
        when(itineraryItemRepository.save(any(ItineraryItem.class))).thenAnswer(inv -> {
            ItineraryItem item = inv.getArgument(0);
            ReflectionTestUtils.setField(item, "id", UUID.randomUUID());
            return item;
        });

        AddItineraryItemRequest request = new AddItineraryItemRequest(expId, 1, LocalTime.of(10, 0), LocalTime.of(11, 30));
        ItineraryItemResponse response = service.addItemToItinerary(itineraryId, request);

        assertEquals(expId, response.experienceId());
        assertEquals(exp, response.experience());
        verify(itineraryProducer).sendItineraryUpdated(itineraryId, itinerary.getUserId(), itinerary.getDestination());
    }

    @Test
    void getItineraryById_throwsNotFoundWhenMissing() {
        UUID id = UUID.randomUUID();
        when(itineraryRepository.findById(id)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getItineraryById(id));
    }

    @Test
    void getItineraryById_degradesGracefullyWhenExperienceServiceDown() {
        UUID itineraryId = UUID.randomUUID();
        UUID expId = UUID.randomUUID();
        Itinerary itinerary = createItinerary(itineraryId);
        ItineraryItem item = new ItineraryItem();
        item.setItinerary(itinerary);
        item.setExperienceId(expId);
        item.setDayNumber(1);
        itinerary.getItems().add(item);

        Request feignReq = Request.create(Request.HttpMethod.GET, "/api/experiences/" + expId, Map.of(), null, StandardCharsets.UTF_8, null);
        when(itineraryRepository.findById(itineraryId)).thenReturn(Optional.of(itinerary));
        when(experienceClient.findById(expId)).thenThrow(new RetryableException(503, "down", Request.HttpMethod.GET, (Long) null, feignReq));

        ItineraryResponse response = service.getItineraryById(itineraryId);

        assertEquals(itineraryId, response.getId());
        assertEquals(1, response.getItems().size());
        assertNull(response.getItems().get(0).experience());
    }

    @Test
    void globalExceptionHandler_mapsFeignErrorsToExpectedHttpStatuses() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        Request req = Request.create(Request.HttpMethod.GET, "/api/experiences/1", Map.of(), null, StandardCharsets.UTF_8, null);

        var notFound = handler.handleFeignNotFound(new FeignException.NotFound("404", req, null, Map.of()));
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatusCode());

        var badGateway = handler.handleDecodeException(new DecodeException(200, "bad json", req));
        assertEquals(HttpStatus.BAD_GATEWAY, badGateway.getStatusCode());

        var unavailable = handler.handleRetryableException(new RetryableException(503, "down", Request.HttpMethod.GET, (Long) null, req));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unavailable.getStatusCode());
    }

    private GenerateItineraryRequest baseRequest() {
        GenerateItineraryRequest request = new GenerateItineraryRequest();
        request.setUserId(UUID.randomUUID());
        request.setDestination("Tunis");
        request.setStartDate(LocalDate.now().plusDays(1));
        request.setEndDate(LocalDate.now().plusDays(2));
        request.setBudget(new BigDecimal("100.00"));
        return request;
    }

    private Itinerary createItinerary(UUID id) {
        Itinerary itinerary = new Itinerary();
        ReflectionTestUtils.setField(itinerary, "id", id);
        itinerary.setUserId(UUID.randomUUID());
        itinerary.setDestination("Tunis");
        itinerary.setStartDate(LocalDate.now().plusDays(1));
        itinerary.setEndDate(LocalDate.now().plusDays(2));
        itinerary.setBudget(new BigDecimal("200.00"));
        itinerary.setStatus(ItineraryStatus.GENERATED);
        return itinerary;
    }
}
