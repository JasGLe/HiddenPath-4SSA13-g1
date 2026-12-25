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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class ExperienceImageService {

    /** Column experience_images.url (varchar 255); uploaded photos go to the text column "content". */
    static final int MAX_URL_LENGTH = 255;
    /** Same limit as the web app (5 MB per photo). */
    static final long MAX_UPLOAD_BYTES = 5L * 1024 * 1024;
    static final String TOO_LARGE_MESSAGE = "La photo depasse 5 Mo.";
    static final String LOCKED_MESSAGE =
            "Les photos d'une experience en cours de validation ou archivee ne peuvent pas etre modifiees.";
    static final String LAST_PHOTO_MESSAGE =
            "Une experience publiee doit garder au moins une photo : ajoutez-en une autre avant de supprimer celle-ci.";

    private final ExperienceRepository experienceRepository;
    private final ExperienceImageRepository imageRepository;

    public ExperienceImageService(ExperienceRepository experienceRepository,
                                  ExperienceImageRepository imageRepository) {
        this.experienceRepository = experienceRepository;
        this.imageRepository = imageRepository;
    }

    @Transactional
    public ExperienceImageResponse create(UUID experienceId, ExperienceImageCreateRequest request) {
        Experience experience = findEditable(experienceId);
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

    /**
     * Photo sent as a multipart file (POST /images/upload). The real type is read from the first
     * bytes (not from the file name or the Content-Type sent by the browser), then the photo is
     * stored like the JSON upload, so both routes return the same response.
     */
    @Transactional
    public ExperienceImageResponse upload(UUID experienceId, MultipartFile file, boolean cover) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La photo est obligatoire.");
        }
        if (file.getSize() > MAX_UPLOAD_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, TOO_LARGE_MESSAGE);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo illisible.");
        }
        String mime = detectImageType(bytes);
        if (mime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Formats acceptes : JPG, PNG ou WebP.");
        }
        String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);
        return create(experienceId, new ExperienceImageCreateRequest(dataUrl, cover));
    }

    /** JPEG FF D8 FF, PNG 89 50 4E 47, WebP "RIFF....WEBP"; anything else: null. */
    static String detectImageType(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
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
        findEditable(experienceId);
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
        Experience experience = findEditable(experienceId);
        ExperienceImage image = findImage(experienceId, imageId);
        if (experience.getStatus() == ExperienceStatus.PUBLISHED
                && imageRepository.findAllByExperience_Id(experienceId).size() <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, LAST_PHOTO_MESSAGE);
        }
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
            if (value.length() > MAX_URL_LENGTH) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "L'adresse de l'image ne doit pas depasser " + MAX_URL_LENGTH + " caracteres.");
            }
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

    /** Photos follow the same rule as PUT /api/experiences/{id}: frozen during review and once archived. */
    private Experience findEditable(UUID experienceId) {
        Experience e = findManageable(experienceId);
        if (e.getStatus() == ExperienceStatus.PENDING_REVIEW || e.getStatus() == ExperienceStatus.ARCHIVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, LOCKED_MESSAGE);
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