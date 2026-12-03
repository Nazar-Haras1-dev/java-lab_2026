package com.example.library.remote.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.core.registry.EntryAddedEvent;
import io.github.resilience4j.core.registry.EntryRemovedEvent;
import io.github.resilience4j.core.registry.EntryReplacedEvent;
import io.github.resilience4j.core.registry.RegistryEventConsumer;
import io.github.resilience4j.retry.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ResilienceLogging {

    private static final Logger log = LoggerFactory.getLogger(ResilienceLogging.class);

    private ResilienceLogging() {
    }

    public static RegistryEventConsumer<Retry> retryLogger() {
        return new RegistryEventConsumer<>() {
            @Override
            public void onEntryAddedEvent(EntryAddedEvent<Retry> event) {
                Retry retry = event.getAddedEntry();
                retry.getEventPublisher()
                        .onRetry(e -> log.warn("Retry '{}': attempt {} of {} failed, next attempt in {} ms, cause: {}",
                                e.getName(), e.getNumberOfRetryAttempts(), retry.getRetryConfig().getMaxAttempts(),
                                e.getWaitInterval().toMillis(), e.getLastThrowable().getMessage()))
                        .onError(e -> log.warn("Retry '{}': gave up after {} attempts, cause: {}",
                                e.getName(), e.getNumberOfRetryAttempts(), e.getLastThrowable().getMessage()));
            }

            @Override
            public void onEntryRemovedEvent(EntryRemovedEvent<Retry> event) {
            }

            @Override
            public void onEntryReplacedEvent(EntryReplacedEvent<Retry> event) {
            }
        };
    }

    public static RegistryEventConsumer<CircuitBreaker> circuitBreakerLogger() {
        return new RegistryEventConsumer<>() {
            @Override
            public void onEntryAddedEvent(EntryAddedEvent<CircuitBreaker> event) {
                event.getAddedEntry().getEventPublisher()
                        .onStateTransition(e -> log.warn("Circuit breaker '{}' changed state: {} -> {}",
                                e.getCircuitBreakerName(),
                                e.getStateTransition().getFromState(),
                                e.getStateTransition().getToState()))
                        .onCallNotPermitted(e -> log.warn("Circuit breaker '{}' is open, call rejected",
                                e.getCircuitBreakerName()));
            }

            @Override
            public void onEntryRemovedEvent(EntryRemovedEvent<CircuitBreaker> event) {
            }

            @Override
            public void onEntryReplacedEvent(EntryReplacedEvent<CircuitBreaker> event) {
            }
        };
    }
}
