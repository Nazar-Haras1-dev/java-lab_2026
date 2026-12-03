package com.example.library.remote.resilience;

import com.example.library.exception.RemoteCircuitOpenException;
import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.BookActivityView;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

public class ResilientBookActivityLookup implements BookActivityLookup {

    public static final String INSTANCE = ResilientCatalogSnapshotLookup.INSTANCE;

    private final BookActivityLookup delegate;

    public ResilientBookActivityLookup(BookActivityLookup delegate) {
        this.delegate = delegate;
    }

    @Override
    @Retry(name = INSTANCE)
    @CircuitBreaker(name = INSTANCE, fallbackMethod = "activityRejected")
    public BookActivityView activityOf(long bookId) {
        return delegate.activityOf(bookId);
    }

    public BookActivityView activityRejected(long bookId, CallNotPermittedException ex) {
        throw new RemoteCircuitOpenException(
                "Catalog service is temporarily unavailable: circuit breaker is open, request for activity of book "
                        + bookId + " was rejected without calling the service", ex);
    }
}
