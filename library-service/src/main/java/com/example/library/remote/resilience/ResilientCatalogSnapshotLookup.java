package com.example.library.remote.resilience;

import com.example.library.exception.RemoteCircuitOpenException;
import com.example.library.remote.CatalogSnapshotLookup;
import com.example.library.remote.CatalogSnapshotView;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

import java.time.LocalDate;

public class ResilientCatalogSnapshotLookup implements CatalogSnapshotLookup {

    public static final String INSTANCE = "catalogRemote";

    private final CatalogSnapshotLookup delegate;

    public ResilientCatalogSnapshotLookup(CatalogSnapshotLookup delegate) {
        this.delegate = delegate;
    }

    @Override
    @Retry(name = INSTANCE)
    @CircuitBreaker(name = INSTANCE, fallbackMethod = "latestRejected")
    public CatalogSnapshotView latest() {
        return delegate.latest();
    }

    @Override
    @Retry(name = INSTANCE)
    @CircuitBreaker(name = INSTANCE, fallbackMethod = "onDateRejected")
    public CatalogSnapshotView onDate(LocalDate date) {
        return delegate.onDate(date);
    }

    public CatalogSnapshotView latestRejected(CallNotPermittedException ex) {
        throw rejected("latest snapshot", ex);
    }

    public CatalogSnapshotView onDateRejected(LocalDate date, CallNotPermittedException ex) {
        throw rejected("snapshot for " + date, ex);
    }

    private static RemoteCircuitOpenException rejected(String operation, CallNotPermittedException ex) {
        return new RemoteCircuitOpenException(
                "Catalog service is temporarily unavailable: circuit breaker is open, request for "
                        + operation + " was rejected without calling the service", ex);
    }
}
