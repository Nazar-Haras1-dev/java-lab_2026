package com.example.library.event;

import java.time.Instant;
import java.util.UUID;

public record BookEvent(UUID eventId,
                        BookEventType type,
                        Long bookId,
                        String title,
                        String isbn,
                        Instant occurredAt) {
}
