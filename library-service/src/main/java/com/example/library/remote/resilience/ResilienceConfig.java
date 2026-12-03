package com.example.library.remote.resilience;

import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.CatalogSnapshotLookup;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.core.registry.RegistryEventConsumer;
import io.github.resilience4j.retry.Retry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class ResilienceConfig {

    @Bean
    @Primary
    public CatalogSnapshotLookup resilientCatalogSnapshotLookup(
            @Qualifier("catalogSnapshotLookup") CatalogSnapshotLookup adapter) {
        return new ResilientCatalogSnapshotLookup(adapter);
    }

    @Bean
    @Primary
    public BookActivityLookup resilientBookActivityLookup(
            @Qualifier("bookActivityLookup") BookActivityLookup adapter) {
        return new ResilientBookActivityLookup(adapter);
    }

    @Bean
    public RegistryEventConsumer<Retry> retryLoggingConsumer() {
        return ResilienceLogging.retryLogger();
    }

    @Bean
    public RegistryEventConsumer<CircuitBreaker> circuitBreakerLoggingConsumer() {
        return ResilienceLogging.circuitBreakerLogger();
    }
}
