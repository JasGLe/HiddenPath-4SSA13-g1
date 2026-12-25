package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.dto.ExperienceImageCreateRequest;
import com.hiddenpath.experience.dto.ExperienceImageResponse;
import com.hiddenpath.experience.services.ExperienceImageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Images", description = "Images d'une experience (ecriture : proprietaire ou admin)")
@ApiResponse(responseCode = "403", description = "Non proprietaire ou mauvais role")
@ApiResponse(responseCode = "404", description = "Experience ou image introuvable")
@RestController
@RequestMapping("/api/experiences/{experienceId}/images")
public class ExperienceImageController {

    private final ExperienceImageService imageService;

    public ExperienceImageController(ExperienceImageService imageService) {
        this.imageService = imageService;
    }

    @Operation(summary = "Ajouter une image")

    @PreAuthorize("hasAnyRole('guide','admin')")

    @PostMapping
    public ResponseEntity<ExperienceImageResponse> create(
            @PathVariable("experienceId") UUID experienceId,
            @Valid @RequestBody ExperienceImageCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(imageService.create(experienceId, request));
    }

    @Operation(summary = "Ajouter une photo envoyee en multipart (champ file : JPG, PNG ou WebP, 5 Mo maximum)")
    @ApiResponse(responseCode = "201", description = "Photo ajoutee")
    @ApiResponse(responseCode = "400", description = "Photo absente ou format refuse")
    @ApiResponse(responseCode = "409", description = "Experience en cours de validation ou archivee")
    @ApiResponse(responseCode = "413", description = "Photo de plus de 5 Mo")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ExperienceImageResponse> upload(
            @PathVariable("experienceId") UUID experienceId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "cover", defaultValue = "false") boolean cover) {
        return ResponseEntity.status(HttpStatus.CREATED).body(imageService.upload(experienceId, file, cover));
    }

    @GetMapping
    public List<ExperienceImageResponse> findAll(@PathVariable("experienceId") UUID experienceId) {
        return imageService.findAll(experienceId);
    }

    @GetMapping("/{imageId}")
    public ExperienceImageResponse findById(@PathVariable("experienceId") UUID experienceId,
                                            @PathVariable("imageId") UUID imageId) {
        return imageService.findById(experienceId, imageId);
    }

    @Operation(summary = "Modifier une image")

    @PreAuthorize("hasAnyRole('guide','admin')")

    @PutMapping("/{imageId}")
    public ExperienceImageResponse update(@PathVariable("experienceId") UUID experienceId,
                                          @PathVariable("imageId") UUID imageId,
                                          @Valid @RequestBody ExperienceImageCreateRequest request) {
        return imageService.update(experienceId, imageId, request);
    }

    @Operation(summary = "Supprimer une image")

    @PreAuthorize("hasAnyRole('guide','admin')")

    @DeleteMapping("/{imageId}")
    public ResponseEntity<Void> delete(@PathVariable("experienceId") UUID experienceId,
                                       @PathVariable("imageId") UUID imageId) {
        imageService.delete(experienceId, imageId);
        return ResponseEntity.noContent().build();
    }
}