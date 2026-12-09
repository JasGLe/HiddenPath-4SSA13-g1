package com.hiddenpath.experience.services;

import com.hiddenpath.experience.dto.ExperienceCreateRequest;
import com.hiddenpath.experience.dto.ExperienceImageResponse;
import com.hiddenpath.experience.dto.ExperienceResponse;
import com.hiddenpath.experience.entities.Category;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceImage;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.repositories.CategoryRepository;
import com.hiddenpath.experience.repositories.ExperienceRepository;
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

    public ExperienceService(
            ExperienceRepository experienceRepository,
            CategoryRepository categoryRepository
    ) {
        this.experienceRepository = experienceRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional
    public ExperienceResponse create(ExperienceCreateRequest request) {
        Category category = findCategory(request.categoryId());

        Experience experience = new Experience();
        experience.setGuideId(request.guideId());
        apply(experience, request, category);
        experience.setStatus(ExperienceStatus.DRAFT);

        return toResponse(experienceRepository.save(experience));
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
        Specification<Experience> spec = (root, query, cb) -> cb.conjunction();

        if (categoryId != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("category").get("id"), categoryId));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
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
        return toResponse(findExperience(id));
    }

    @Transactional
    public ExperienceResponse update(UUID id, ExperienceCreateRequest request) {
        Experience experience = findExperience(id);

        if (experience.getStatus() == ExperienceStatus.PENDING_REVIEW
                || experience.getStatus() == ExperienceStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Une experience en cours de validation ou publiee ne peut pas etre modifiee.");
        }
        if (!experience.getGuideId().equals(request.guideId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le guide d'une experience ne peut pas etre modifie.");
        }

        Category category = findCategory(request.categoryId());
        apply(experience, request, category);

        if (experience.getStatus() == ExperienceStatus.REJECTED) {
            experience.setStatus(ExperienceStatus.DRAFT);
        }

        return toResponse(experienceRepository.save(experience));
    }

    @Transactional
    public void delete(UUID id) {
        Experience experience = findExperience(id);

        if (experience.getStatus() == ExperienceStatus.PENDING_REVIEW
                || experience.getStatus() == ExperienceStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Une experience en cours de validation ou publiee ne peut pas etre supprimee.");
        }

        experienceRepository.delete(experience);
    }

    private Experience findExperience(UUID id) {
        return experienceRepository.findById(id)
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
                        i.getId(), i.getUrl(), i.isCover(), e.getId()))
                .toList();

        String cover = sorted.stream()
                .filter(ExperienceImage::isCover)
                .map(ExperienceImage::getUrl)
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
                images
        );
    }
}