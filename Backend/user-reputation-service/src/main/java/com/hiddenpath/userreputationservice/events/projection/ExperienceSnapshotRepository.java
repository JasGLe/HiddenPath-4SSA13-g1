package com.hiddenpath.userreputationservice.events.projection;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.UUID;

public interface ExperienceSnapshotRepository extends JpaRepository<ExperienceSnapshot, UUID> {

    /** guideId can be either id of the guide: older experiences carry User.id, newer ones the Keycloak id. */
    boolean existsByGuideIdIn(Collection<UUID> guideIds);
}
