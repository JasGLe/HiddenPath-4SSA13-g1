package com.hiddenpath.experience.repositories;

import com.hiddenpath.experience.entities.Experience;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface ExperienceRepository extends JpaRepository<Experience, UUID>,
        JpaSpecificationExecutor<Experience> {

    boolean existsByCategory_Id(UUID categoryId);
}