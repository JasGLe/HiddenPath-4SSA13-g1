package com.hiddenpath.experience.repositories;

import com.hiddenpath.experience.entities.Experience;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface ExperienceRepository extends JpaRepository<Experience, UUID>,
        JpaSpecificationExecutor<Experience> {

    boolean existsByCategory_Id(UUID categoryId);

    /** Category fetched with the page (ManyToOne join); images are batch-loaded (@BatchSize). */
    @Override
    @EntityGraph(attributePaths = "category")
    Page<Experience> findAll(Specification<Experience> spec, Pageable pageable);
}
