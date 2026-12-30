package com.hiddenpath.experience.repositories;

import com.hiddenpath.experience.entities.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {

    /** Keys are "queue:eventId": every consumer of this service that handled the event. */
    List<ProcessedEvent> findByIdEndingWith(String suffix);
}
