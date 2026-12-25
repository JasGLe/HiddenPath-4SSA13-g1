package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.entity.Report;
import com.hiddenpath.userreputationservice.entity.Review;
import com.hiddenpath.userreputationservice.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {
    boolean existsByEmail(String email);
    boolean existsByKeycloakId(String keycloakId);
    Optional<User> findByKeycloakId(String keycloakId);

    /**
     * A user has two ids: ours, and the Keycloak "sub" that experience-service stores as the guide
     * of an experience. Use this where the id may come from another service.
     */
    default Optional<User> findByAnyId(UUID id) {
        return findById(id).or(() -> findByKeycloakId(id.toString()));
    }

}