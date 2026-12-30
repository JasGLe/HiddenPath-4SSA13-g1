package com.hiddenpath.userreputationservice.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Runs the outbox relay and the cleanups. events.scheduling.enabled=false turns them off (tests). */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "events.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class EventsSchedulingConfig {
}
