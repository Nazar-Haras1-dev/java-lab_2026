package com.example.library.audit;

import java.time.Instant;

public record RevisionEntry<T>(int revision, String type, Instant changedAt, String changedBy, T state) {
}
