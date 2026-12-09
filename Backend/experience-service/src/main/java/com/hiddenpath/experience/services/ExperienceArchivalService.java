package com.hiddenpath.experience.services;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ExperienceArchivalService {

    private final ExperienceRepository experienceRepository;

    public ExperienceArchivalService(ExperienceRepository experienceRepository) {
        this.experienceRepository = experienceRepository;
    }

    @Transactional
    public List<Experience> archivePublishedByGuide(UUID guideId) {
        Specification<Experience> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("guideId"), guideId),
                cb.equal(root.get("status"), ExperienceStatus.PUBLISHED));

        List<Experience> published = experienceRepository.findAll(spec);
        published.forEach(e -> e.setStatus(ExperienceStatus.ARCHIVED));
        return experienceRepository.saveAll(published);
    }
}