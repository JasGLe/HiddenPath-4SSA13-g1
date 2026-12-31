package com.hiddenpath.itinerary.service;

import com.hiddenpath.itinerary.client.ExperienceClient;
import com.hiddenpath.itinerary.client.GuideClient;
import com.hiddenpath.itinerary.dto.AddItineraryItemRequest;
import com.hiddenpath.itinerary.dto.GenerateItineraryRequest;
import com.hiddenpath.itinerary.dto.ItineraryItemResponse;
import com.hiddenpath.itinerary.dto.ItineraryResponse;
import com.hiddenpath.itinerary.dto.external.AvailabilityCheckDto;
import com.hiddenpath.itinerary.dto.external.ExperienceDto;
import com.hiddenpath.itinerary.entity.Itinerary;
import com.hiddenpath.itinerary.entity.ItineraryItem;
import com.hiddenpath.itinerary.entity.ItineraryPreference;
import com.hiddenpath.itinerary.entity.ItineraryStatus;
import com.hiddenpath.itinerary.exception.BadRequestException;
import com.hiddenpath.itinerary.exception.BusinessConflictException;
import com.hiddenpath.itinerary.exception.ResourceNotFoundException;
import com.hiddenpath.itinerary.producer.ItineraryProducer;
import com.hiddenpath.itinerary.repository.ItineraryItemRepository;
import com.hiddenpath.itinerary.repository.ItineraryRepository;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ItineraryServiceImpl implements ItineraryService {

    private static final Logger log = LoggerFactory.getLogger(ItineraryServiceImpl.class);
    private static final String PUBLISHED_STATUS = "PUBLISHED";
    private static final LocalTime DAY_START = LocalTime.of(9, 0);
    private static final LocalTime DAY_END = LocalTime.of(20, 0);
    private static final int DEFAULT_DURATION_MINUTES = 60;

    private final ItineraryRepository itineraryRepository;
    private final ItineraryItemRepository itineraryItemRepository;
    private final ExperienceClient experienceClient;
    private final GuideClient guideClient;
    private final ItineraryProducer itineraryProducer;

    public ItineraryServiceImpl(
            ItineraryRepository itineraryRepository,
            ItineraryItemRepository itineraryItemRepository,
            ExperienceClient experienceClient,
            GuideClient guideClient,
            ItineraryProducer itineraryProducer
    ) {
        this.itineraryRepository = itineraryRepository;
        this.itineraryItemRepository = itineraryItemRepository;
        this.experienceClient = experienceClient;
        this.guideClient = guideClient;
        this.itineraryProducer = itineraryProducer;
    }

    @Override
    @Transactional
    public ItineraryResponse generateItinerary(GenerateItineraryRequest request) {
        validateRequest(request);

        // Appel synchrone OpenFeign vers experience-service (lève RetryableException/FeignException -> 503 si indisponible)
        List<ExperienceDto> allExperiences = experienceClient.findAll();
        List<ExperienceDto> safeExperiences = allExperiences != null ? allExperiences : List.of();

        List<String> normalizedInterests = normalizeInterests(request.getInterests());
        List<ExperienceDto> compatible = filterAndRankExperiences(safeExperiences, request.getDestination(), normalizedInterests);

        Itinerary itinerary = new Itinerary();
        itinerary.setUserId(request.getUserId());
        itinerary.setDestination(request.getDestination().trim());
        itinerary.setStartDate(request.getStartDate());
        itinerary.setEndDate(request.getEndDate());
        itinerary.setBudget(request.getBudget());
        itinerary.setStatus(ItineraryStatus.GENERATED);

        for (String interest : normalizedInterests) {
            ItineraryPreference pref = new ItineraryPreference();
            pref.setInterest(interest);
            pref.setWeight(1);
            pref.setItinerary(itinerary);
            itinerary.getPreferences().add(pref);
        }

        Map<UUID, ExperienceDto> selectedExperienceMap = new HashMap<>();
        scheduleExperiences(itinerary, compatible, request.getBudget(), selectedExperienceMap);

        Itinerary savedItinerary = itineraryRepository.save(itinerary);

        // Publication asynchrone RabbitMQ (ItineraryCreated)
        itineraryProducer.sendItineraryCreated(
                savedItinerary.getId(),
                savedItinerary.getUserId(),
                savedItinerary.getDestination()
        );

        return mapToResponse(savedItinerary, selectedExperienceMap);
    }

    @Override
    @Transactional(readOnly = true)
    public ItineraryResponse getItineraryById(UUID id) {
        Itinerary itinerary = findItineraryOrThrow(id);

        // Enrichissement des items via OpenFeign avec dégradation gracieuse si experience-service est indisponible
        Map<UUID, ExperienceDto> experienceMap = new HashMap<>();
        for (ItineraryItem item : itinerary.getItems()) {
            UUID expId = item.getExperienceId();
            if (!experienceMap.containsKey(expId)) {
                try {
                    ExperienceDto dto = experienceClient.findById(expId);
                    if (dto != null) {
                        experienceMap.put(expId, dto);
                    }
                } catch (FeignException ex) {
                    log.warn("Impossible d'enrichir l'expérience {} depuis experience-service : {}", expId, ex.getMessage());
                }
            }
        }

        return mapToResponse(itinerary, experienceMap);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ItineraryResponse> getAllItineraries(UUID userId, String destination) {
        List<Itinerary> itineraries;
        boolean hasDestination = destination != null && !destination.isBlank();

        if (userId != null && hasDestination) {
            itineraries = itineraryRepository.findByUserIdAndDestinationContainingIgnoreCase(userId, destination.trim());
        } else if (userId != null) {
            itineraries = itineraryRepository.findByUserId(userId);
        } else if (hasDestination) {
            itineraries = itineraryRepository.findByDestinationContainingIgnoreCase(destination.trim());
        } else {
            itineraries = itineraryRepository.findAll();
        }

        return itineraries.stream()
                .map(it -> mapToResponse(it, Map.of()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ItineraryResponse> getItinerariesByUserId(UUID userId) {
        return itineraryRepository.findByUserId(userId).stream()
                .map(it -> mapToResponse(it, Map.of()))
                .toList();
    }

    @Override
    @Transactional
    public ItineraryResponse updateItinerary(UUID id, GenerateItineraryRequest request) {
        validateRequest(request);
        Itinerary itinerary = findItineraryOrThrow(id);

        itinerary.setUserId(request.getUserId());
        itinerary.setDestination(request.getDestination().trim());
        itinerary.setStartDate(request.getStartDate());
        itinerary.setEndDate(request.getEndDate());
        itinerary.setBudget(request.getBudget());

        if (request.getInterests() != null) {
            itinerary.getPreferences().clear();
            for (String interest : normalizeInterests(request.getInterests())) {
                ItineraryPreference pref = new ItineraryPreference();
                pref.setInterest(interest);
                pref.setWeight(1);
                pref.setItinerary(itinerary);
                itinerary.getPreferences().add(pref);
            }
        }

        Itinerary updatedItinerary = itineraryRepository.save(itinerary);

        // Publication asynchrone RabbitMQ (ItineraryUpdated)
        itineraryProducer.sendItineraryUpdated(
                updatedItinerary.getId(),
                updatedItinerary.getUserId(),
                updatedItinerary.getDestination()
        );

        return mapToResponse(updatedItinerary, Map.of());
    }

    @Override
    @Transactional
    public void deleteItinerary(UUID id) {
        Itinerary itinerary = findItineraryOrThrow(id);
        itineraryRepository.delete(itinerary);
    }

    @Override
    @Transactional
    public ItineraryItemResponse addItemToItinerary(UUID itineraryId, AddItineraryItemRequest request) {
        Itinerary itinerary = findItineraryOrThrow(itineraryId);

        if (request.startTime() != null && request.endTime() != null
                && request.endTime().isBefore(request.startTime())) {
            throw new BadRequestException("endTime ne peut pas être antérieure à startTime");
        }

        if (request.dayNumber() != null && itinerary.getStartDate() != null && itinerary.getEndDate() != null) {
            long totalDays = ChronoUnit.DAYS.between(itinerary.getStartDate(), itinerary.getEndDate()) + 1;
            if (request.dayNumber() > totalDays) {
                throw new BadRequestException("dayNumber (" + request.dayNumber()
                        + ") dépasse la durée de l'itinéraire (" + totalDays + " jour(s))");
            }
        }

        // Règle 1 : l'expérience doit exister dans experience-service (sinon 404 / 503)
        ExperienceDto experience = experienceClient.findById(request.experienceId());
        if (experience == null) {
            throw new ResourceNotFoundException("Expérience introuvable : " + request.experienceId());
        }

        // Règle 2 : l'expérience doit être publiée (sinon 409 Conflict)
        if (!PUBLISHED_STATUS.equalsIgnoreCase(experience.status())) {
            throw new BusinessConflictException("L'expérience n'est pas disponible (statut : " + experience.status() + ")");
        }

        // Règle 3 : une même expérience ne peut pas être ajoutée deux fois au même itinéraire (sinon 409 Conflict)
        if (itineraryItemRepository.existsByItineraryIdAndExperienceId(itineraryId, request.experienceId())) {
            throw new BusinessConflictException("Cette expérience est déjà présente dans l'itinéraire");
        }

        ItineraryItem item = new ItineraryItem();
        item.setItinerary(itinerary);
        item.setExperienceId(request.experienceId());
        item.setDayNumber(request.dayNumber() != null ? request.dayNumber() : 1);
        item.setStartTime(request.startTime());
        item.setEndTime(request.endTime());

        ItineraryItem savedItem = itineraryItemRepository.save(item);

        itineraryProducer.sendItineraryUpdated(
                itinerary.getId(),
                itinerary.getUserId(),
                itinerary.getDestination()
        );

        return new ItineraryItemResponse(
                savedItem.getId(),
                savedItem.getExperienceId(),
                savedItem.getDayNumber(),
                savedItem.getStartTime(),
                savedItem.getEndTime(),
                experience
        );
    }

    @Override
    public ExperienceDto getExperienceById(UUID experienceId) {
        return experienceClient.findById(experienceId);
    }

    @Override
    public AvailabilityCheckDto checkGuideAvailability(Long guideId, LocalDateTime requestedStart, LocalDateTime requestedEnd) {
        if (requestedEnd.isBefore(requestedStart)) {
            throw new BadRequestException("requestedEnd ne peut pas être antérieure à requestedStart");
        }
        return guideClient.checkAvailability(guideId, requestedStart, requestedEnd);
    }

    private Itinerary findItineraryOrThrow(UUID id) {
        return itineraryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Itinéraire introuvable : " + id));
    }

    private void validateRequest(GenerateItineraryRequest request) {
        if (request == null) {
            throw new BadRequestException("Le corps de la requête est obligatoire");
        }
        if (request.getUserId() == null) {
            throw new BadRequestException("userId est obligatoire");
        }
        if (request.getDestination() == null || request.getDestination().isBlank()) {
            throw new BadRequestException("destination est obligatoire");
        }
        if (request.getStartDate() != null && request.getStartDate().isBefore(LocalDate.now())) {
            throw new BadRequestException("startDate ne peut pas être dans le passé");
        }
        if (request.getStartDate() != null && request.getEndDate() != null
                && request.getEndDate().isBefore(request.getStartDate())) {
            throw new BadRequestException("endDate ne peut pas être antérieure à startDate");
        }
        if (request.getBudget() != null && request.getBudget().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("budget doit être strictement positif");
        }
    }

    private List<String> normalizeInterests(List<String> interests) {
        if (interests == null) {
            return List.of();
        }
        return interests.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private List<ExperienceDto> filterAndRankExperiences(
            List<ExperienceDto> experiences,
            String destination,
            List<String> interests
    ) {
        String normalizedDestination = destination.trim().toLowerCase(Locale.ROOT);

        return experiences.stream()
                .filter(exp -> exp != null && exp.id() != null)
                .filter(exp -> PUBLISHED_STATUS.equalsIgnoreCase(exp.status()))
                .filter(exp -> exp.city() != null
                        && exp.city().toLowerCase(Locale.ROOT).contains(normalizedDestination))
                .sorted(Comparator
                        .comparingInt((ExperienceDto exp) -> interestScore(exp, interests)).reversed()
                        .thenComparing(exp -> exp.price() != null ? exp.price() : BigDecimal.ZERO))
                .toList();
    }

    private int interestScore(ExperienceDto exp, List<String> interests) {
        if (interests.isEmpty()) {
            return 0;
        }
        String text = ((exp.title() != null ? exp.title() : "") + " "
                + (exp.description() != null ? exp.description() : "")).toLowerCase(Locale.ROOT);
        int score = 0;
        for (String interest : interests) {
            if (text.contains(interest.toLowerCase(Locale.ROOT))) {
                score++;
            }
        }
        return score;
    }

    private void scheduleExperiences(
            Itinerary itinerary,
            List<ExperienceDto> compatible,
            BigDecimal budget,
            Map<UUID, ExperienceDto> selectedExperienceMap
    ) {
        long totalDays = 1;
        if (itinerary.getStartDate() != null && itinerary.getEndDate() != null) {
            totalDays = ChronoUnit.DAYS.between(itinerary.getStartDate(), itinerary.getEndDate()) + 1;
        }

        int currentDay = 1;
        LocalTime currentTime = DAY_START;
        BigDecimal totalCost = BigDecimal.ZERO;

        for (ExperienceDto exp : compatible) {
            BigDecimal price = exp.price() != null ? exp.price() : BigDecimal.ZERO;
            if (budget != null && totalCost.add(price).compareTo(budget) > 0) {
                continue;
            }

            int durationMinutes = exp.durationMinutes() > 0 ? exp.durationMinutes() : DEFAULT_DURATION_MINUTES;
            LocalTime proposedEnd = currentTime.plusMinutes(durationMinutes);

            if (proposedEnd.isAfter(DAY_END) || proposedEnd.isBefore(currentTime)) {
                currentDay++;
                if (currentDay > totalDays) {
                    break;
                }
                currentTime = DAY_START;
                proposedEnd = currentTime.plusMinutes(durationMinutes);
                if (proposedEnd.isAfter(DAY_END) || proposedEnd.isBefore(currentTime)) {
                    continue;
                }
            }

            ItineraryItem item = new ItineraryItem();
            item.setItinerary(itinerary);
            item.setExperienceId(exp.id());
            item.setDayNumber(currentDay);
            item.setStartTime(currentTime);
            item.setEndTime(proposedEnd);
            itinerary.getItems().add(item);

            selectedExperienceMap.put(exp.id(), exp);
            totalCost = totalCost.add(price);
            currentTime = proposedEnd;
        }
    }

    private ItineraryResponse mapToResponse(Itinerary itinerary, Map<UUID, ExperienceDto> experienceMap) {
        ItineraryResponse response = new ItineraryResponse();
        response.setId(itinerary.getId());
        response.setUserId(itinerary.getUserId());
        response.setDestination(itinerary.getDestination());
        response.setStartDate(itinerary.getStartDate());
        response.setEndDate(itinerary.getEndDate());
        response.setBudget(itinerary.getBudget());
        response.setStatus(itinerary.getStatus());

        List<String> interests = itinerary.getPreferences().stream()
                .map(ItineraryPreference::getInterest)
                .toList();
        response.setInterests(interests);

        List<ItineraryItemResponse> itemResponses = itinerary.getItems().stream()
                .sorted(Comparator
                        .comparing(ItineraryItem::getDayNumber, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(ItineraryItem::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(item -> new ItineraryItemResponse(
                        item.getId(),
                        item.getExperienceId(),
                        item.getDayNumber(),
                        item.getStartTime(),
                        item.getEndTime(),
                        experienceMap.get(item.getExperienceId())
                ))
                .toList();
        response.setItems(itemResponses);

        BigDecimal estimatedCost = itemResponses.stream()
                .map(ItineraryItemResponse::experience)
                .filter(Objects::nonNull)
                .map(ExperienceDto::price)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        response.setEstimatedCost(estimatedCost);

        return response;
    }
}
