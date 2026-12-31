package com.hiddenpath.experience.services;

import com.hiddenpath.experience.dto.ExperienceCreateRequest;
import com.hiddenpath.experience.dto.ExperienceImageResponse;
import com.hiddenpath.experience.dto.ExperienceResponse;
import com.hiddenpath.experience.entities.Category;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceImage;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ExperienceEventPublisher;
import com.hiddenpath.experience.repositories.CategoryRepository;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class ExperienceService {

    private final ExperienceRepository experienceRepository;
    private final CategoryRepository categoryRepository;
    private final ExperienceEventPublisher publisher;
    private final ExperienceTimelineService timeline;

    public ExperienceService(
            ExperienceRepository experienceRepository,
            CategoryRepository categoryRepository,
            ExperienceEventPublisher publisher,
            ExperienceTimelineService timeline
    ) {
        this.experienceRepository = experienceRepository;
        this.categoryRepository = categoryRepository;
        this.publisher = publisher;
        this.timeline = timeline;
    }

    @Transactional
    public ExperienceResponse create(ExperienceCreateRequest request) {
        CurrentUser user = CurrentUser.get();
        if (user.id() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Identite du guide introuvable dans le jeton (claim sub).");
        }
        Category category = findCategory(request.categoryId());

        Experience experience = new Experience();
        // guideId comes from the JWT, never from the body
        experience.setGuideId(user.id());
        apply(experience, request, category);
        experience.setStatus(ExperienceStatus.DRAFT);

        Experience saved = experienceRepository.save(experience);
        timeline.record(saved, null, "Creation du brouillon");
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<ExperienceResponse> search(
            UUID categoryId,
            ExperienceStatus status,
            UUID guideId,
            String city,
            String q,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Pageable pageable
    ) {
        status = effectiveStatus(CurrentUser.get(), guideId, status);
        Specification<Experience> spec = (root, query, cb) -> cb.conjunction();

        if (categoryId != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("category").get("id"), categoryId));
        }
        if (status != null) {
            final ExperienceStatus st = status;
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), st));
        }
        if (guideId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("guideId"), guideId));
        }
        if (city != null && !city.isBlank()) {
            String c = city.trim().toLowerCase();
            spec = spec.and((root, query, cb) ->
                    cb.equal(cb.lower(root.get("city")), c));
        }
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), like),
                    cb.like(cb.lower(root.get("description")), like)
            ));
        }
        if (minPrice != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.<BigDecimal>get("price"), minPrice));
        }
        if (maxPrice != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThanOrEqualTo(root.<BigDecimal>get("price"), maxPrice));
        }

        java.util.Set<String> allowed = java.util.Set.of(
                "title", "price", "city", "status", "durationMinutes", "maxParticipants", "id");
        pageable.getSort().forEach(order -> {
            if (!allowed.contains(order.getProperty())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Champ de tri invalide : " + order.getProperty()
                                + ". Champs autorises : " + String.join(", ", new java.util.TreeSet<>(allowed)) + ".");
            }
        });

        return experienceRepository.findAll(spec, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public ExperienceResponse findById(UUID id) {
        return toResponse(findVisible(id));
    }

    /** Experiences of the connected guide (every status). */
    @Transactional(readOnly = true)
    public Page<ExperienceResponse> mine(ExperienceStatus status, Pageable pageable) {
        CurrentUser user = CurrentUser.get();
        if (user.id() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identite introuvable dans le jeton.");
        }
        return search(null, status, user.id(), null, null, null, null, pageable);
    }

    /**
     * Experience visible by the caller: admin and owner see every status, everybody else only
     * PUBLISHED (404, not 403, so that the existence of a draft is not revealed).
     */
    @Transactional(readOnly = true)
    public Experience findVisible(UUID id) {
        Experience e = findExperience(id);
        if (e.getStatus() != ExperienceStatus.PUBLISHED && !CurrentUser.get().canManage(e.getGuideId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Experience introuvable.");
        }
        return e;
    }

    /** Experience the caller may modify: owner or admin, otherwise 403. */
    @Transactional(readOnly = true)
    public Experience findManageable(UUID id) {
        Experience e = findExperience(id);
        requireOwnerOrAdmin(e);
        return e;
    }
    /** A traveler (or another guide) only ever sees PUBLISHED experiences. */
    public static ExperienceStatus effectiveStatus(CurrentUser user, UUID guideId, ExperienceStatus requested) {
        boolean privileged = user.admin() || (guideId != null && user.owns(guideId));
        return privileged ? requested : ExperienceStatus.PUBLISHED;
    }


    public static void requireOwnerOrAdmin(Experience e) {
        if (!CurrentUser.get().canManage(e.getGuideId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous n'etes pas le proprietaire de cette experience.");
        }
    }

    @Transactional
    public ExperienceResponse update(UUID id, ExperienceCreateRequest request) {
        Experience experience = lockExperience(id);
        requireOwnerOrAdmin(experience);
        ExperienceStatus current = experience.getStatus();

        if (current == ExperienceStatus.PENDING_REVIEW || current == ExperienceStatus.ARCHIVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Une experience en cours de validation ou archivee ne peut pas etre modifiee.");
        }

        Category category = findCategory(request.categoryId());
        apply(experience, request, category);

        if (current == ExperienceStatus.REJECTED) {
            experience.setStatus(ExperienceStatus.DRAFT);
            experience.setRejectionReason(null);
        }

        Experience saved = experienceRepository.save(experience);
        timeline.record(saved, current, "Correction apres rejet : retour en brouillon");
        ExperienceResponse response = toResponse(saved);
        if (current == ExperienceStatus.PUBLISHED) {
            publisher.publishUpdated(saved);
        }
        return response;
    }

    /** Connects (or disconnects with null) the guide-service profile whose calendar is used for availability. */
    @Transactional
    public ExperienceResponse linkGuideProfile(UUID id, Long guideProfileId) {
        Experience experience = lockExperience(id);
        requireOwnerOrAdmin(experience);
        experience.setGuideProfileId(guideProfileId);
        return toResponse(experienceRepository.save(experience));
    }

    @Transactional
    public void delete(UUID id) {
        Experience experience = lockExperience(id);
        requireOwnerOrAdmin(experience);

        switch (experience.getStatus()) {
            case PENDING_REVIEW -> throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Une experience en cours de validation ne peut pas etre supprimee.");
            case ARCHIVED -> throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette experience est deja archivee.");
            case PUBLISHED -> {
                experience.setStatus(ExperienceStatus.ARCHIVED);
                Experience saved = experienceRepository.save(experience);
                timeline.record(saved, ExperienceStatus.PUBLISHED, "Retrait de l'experience publiee");
                publisher.publishUnpublished(saved);
            }
            default -> {
                publisher.publishDeleted(experience);
                experienceRepository.delete(experience);
            }
        }
    }

    @Transactional
    public ExperienceResponse publish(UUID id) {
        Experience experience = lockExperience(id);
        requirePendingReview(experience, "publiee");

        experience.setStatus(ExperienceStatus.PUBLISHED);
        experience.setRejectionReason(null);
        Experience saved = experienceRepository.save(experience);
        timeline.record(saved, ExperienceStatus.PENDING_REVIEW, "Publication manuelle par un administrateur");
        ExperienceResponse response = toResponse(saved);
        publisher.publishPublished(saved);
        return response;
    }

    @Transactional
    public ExperienceResponse reject(UUID id, String reason) {
        Experience experience = lockExperience(id);
        requirePendingReview(experience, "rejetee");

        experience.setStatus(ExperienceStatus.REJECTED);
        experience.setRejectionReason(reason);
        Experience saved = experienceRepository.save(experience);
        timeline.record(saved, ExperienceStatus.PENDING_REVIEW, reason);
        ExperienceResponse response = toResponse(saved);
        publisher.publishRejected(saved, reason);
        return response;
    }

    private void requirePendingReview(Experience e, String action) {
        if (e.getStatus() != ExperienceStatus.PENDING_REVIEW) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seule une experience en attente de validation peut etre " + action
                            + " (statut actuel : " + e.getStatus() + ").");
        }
    }


    private Experience findExperience(UUID id) {
        return experienceRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Experience introuvable."));
    }

    /**
     * Same as findExperience, with the row locked until the end of the transaction: the status is checked
     * and changed without another request or the asynchronous moderation changing it in between.
     */
    private Experience lockExperience(UUID id) {
        return experienceRepository.findForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Experience introuvable."));
    }

    private Category findCategory(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Categorie introuvable."));
    }

    private void apply(Experience e, ExperienceCreateRequest r, Category category) {
        e.setTitle(r.title());
        e.setDescription(r.description());
        e.setPrice(r.price());
        e.setDurationMinutes(r.durationMinutes());
        e.setMaxParticipants(r.maxParticipants());
        e.setCity(r.city());
        e.setCategory(category);
    }

    private ExperienceResponse toResponse(Experience e) {
        List<ExperienceImage> sorted = e.getImages().stream()
                .sorted(Comparator.comparing(ExperienceImage::isCover).reversed())
                .toList();

        List<ExperienceImageResponse> images = sorted.stream()
                .map(i -> new ExperienceImageResponse(
                        i.getId(), i.getContent() != null ? i.getContent() : i.getUrl(), i.isCover(), e.getId()))
                .toList();

        String cover = sorted.stream()
                .filter(ExperienceImage::isCover)
                .map(i -> i.getContent() != null ? i.getContent() : i.getUrl())
                .findFirst()
                .orElse(null);

        return new ExperienceResponse(
                e.getId(),
                e.getGuideId(),
                e.getTitle(),
                e.getDescription(),
                e.getPrice(),
                e.getDurationMinutes(),
                e.getMaxParticipants(),
                e.getCity(),
                e.getStatus(),
                e.getCategory().getId(),
                e.getCategory().getName(),
                cover,
                images,
                e.getRejectionReason(),
                e.getGuideProfileId());
    }
}