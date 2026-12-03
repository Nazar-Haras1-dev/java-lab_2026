package com.example.library.remote;

import java.time.Instant;

public record BookActivityView(long bookId, long eventCount, String lastEventType, Instant lastEventAt) {
}
