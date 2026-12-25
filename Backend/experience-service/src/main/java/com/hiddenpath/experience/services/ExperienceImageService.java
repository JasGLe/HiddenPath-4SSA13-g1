package com.hiddenpath.experience.services;

import com.hiddenpath.experience.dto.ExperienceImageCreateRequest;
import com.hiddenpath.experience.dto.ExperienceImageResponse;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceImage;
import com.hiddenpath.experience.repositories.ExperienceImageRepository;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class ExperienceImageService {

    private final ExperienceRepository experienceRepository;
    private final ExperienceImageRepository imageRepository;

    public ExperienceImageService(ExperienceRepository experienceRepository,
                                  ExperienceImageRepository imageRepository) {
        this.experienceRepository = experienceRepository;
        this.imageRepository = imageRepository;
    }

    @Transactional
    public ExperienceImageResponse create(UUID experienceId, ExperienceImageCreateRequest request) {
        Experience experience = findManageable(experienceId);
        boolean first = imageRepository.findAllByExperience_Id(experienceId).isEmpty();
        boolean cover = request.cover() || first;
        if (cover) {
            unsetCovers(experienceId, null);
        }
        ExperienceImage image = new ExperienceImage();
        applyUrl(image, request.url().trim());
        image.setCover(cover);
        image.setExperience(experience);
        return toResponse(imageRepository.save(image));
    }

    @Transactional(readOnly = true)
    public List<ExperienceImageResponse> findAll(UUID experienceId) {
        findVisible(experienceId);
        return imageRepository.findAllByExperience_Id(experienceId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ExperienceImageResponse findById(UUID experienceId, UUID imageId) {
        findVisible(experienceId);
        return toResponse(findImage(experienceId, imageId));
    }

    @Transactional
    public ExperienceImageResponse update(UUID experienceId, UUID imageId,
                                          ExperienceImageCreateRequest request) {
        findManageable(experienceId);
        ExperienceImage image = findImage(experienceId, imageId);
        if (request.cover()) {
            unsetCovers(experienceId, imageId);
        } else if (image.isCover()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Definissez une autre image de couverture plutot que de retirer celle-ci.");
        }
        applyUrl(image, request.url().trim());
        image.setCover(request.cover());
        return toResponse(imageRepository.save(image));
    }

    @Transactional
    public void delete(UUID experienceId, UUID imageId) {
        findManageable(experienceId);
        ExperienceImage image = findImage(experienceId, imageId);
        boolean wasCover = image.isCover();
        imageRepository.delete(image);
        if (wasCover) {
            imageRepository.findAllByExperience_Id(experienceId).stream()
                    .filter(item -> !item.getId().equals(imageId))
                    .findFirst()
                    .ifPresent(item -> item.setCover(true));
        }
    }

    /** A "data:image/..." value is a photo uploaded from the PC: kept in the text column "content". */
    private void applyUrl(ExperienceImage image, String value) {
        if (value.startsWith("data:")) {
            if (!(value.startsWith("data:image/jpeg;base64,") || value.startsWith("data:image/png;base64,") || value.startsWith("data:image/webp;base64,"))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Formats acceptes : JPG, PNG ou WebP.");
            }
            image.setContent(value);
            image.setUrl(null);
        } else {
            image.setUrl(value);
            image.setContent(null);
        }
    }

    private void unsetCovers(UUID experienceId, UUID exceptId) {
        imageRepository.findAllByExperience_Id(experienceId).stream()
                .filter(item -> item.isCover() && !item.getId().equals(exceptId))
                .forEach(item -> item.setCover(false));
    }

    private ExperienceImage findImage(UUID experienceId, UUID imageId) {
        return imageRepository.findById(imageId)
                .filter(item -> item.getExperience().getId().equals(experienceId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Image introuvable pour cette experience."));
    }

    private Experience findExperience(UUID experienceId) {
        return experienceRepository.findById(experienceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Experience introuvable."));
    }
    private Experience findManageable(UUID experienceId) {
        Experience e = findExperience(experienceId);
        if (!CurrentUser.get().canManage(e.getGuideId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous n'etes pas le proprietaire de cette experience.");
        }
        return e;
    }

    private Experience findVisible(UUID experienceId) {
        Experience e = findExperience(experienceId);
        if (e.getStatus() != ExperienceStatus.PUBLISHED && !CurrentUser.get().canManage(e.getGuideId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Experience introuvable.");
        }
        return e;
    }

    private ExperienceImageResponse toResponse(ExperienceImage image) {
        return new ExperienceImageResponse(image.getId(),
                image.getContent() != null ? image.getContent() : image.getUrl(), image.isCover(),
                image.getExperience().getId());
    }
}