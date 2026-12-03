package com.example.scheduler.lookup;

import java.time.Instant;

public record BookActivity(long bookId, long eventCount, String lastEventType, Instant lastEventAt) {
}
