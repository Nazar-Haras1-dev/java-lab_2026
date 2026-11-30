package com.example.scheduler.messaging;

import com.example.library.event.BookEvent;
import com.example.library.event.BookEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookEventServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:05Z");

    private final List<BookEventRecord> stored = new ArrayList<>();
    private BookEventRecordRepository repository;
    private BookEventService service;

    @BeforeEach
    void setUp() {
        repository = mock(BookEventRecordRepository.class);
        when(repository.existsByEventId(any())).thenAnswer(call -> stored.stream()
                .anyMatch(r -> r.getEventId().equals(call.getArgument(0))));
        when(repository.save(any())).thenAnswer(call -> {
            stored.add(call.getArgument(0));
            return call.getArgument(0);
        });
        service = new BookEventService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static BookEvent event(UUID id) {
        return new BookEvent(id, BookEventType.BOOK_CREATED, 1L, "Clean Code", "9780132350884",
                Instant.parse("2026-11-30T10:00:00Z"));
    }

    @Test
    void register_newEvent_savesRecord() {
        BookEvent event = event(UUID.randomUUID());

        boolean registered = service.register(event);

        assertThat(registered).isTrue();
        assertThat(stored).singleElement().satisfies(record -> {
            assertThat(record.getEventId()).isEqualTo(event.eventId());
            assertThat(record.getBookId()).isEqualTo(1L);
            assertThat(record.getReceivedAt()).isEqualTo(NOW);
        });
    }

    @Test
    void register_sameEventTwice_keepsSingleRecord() {
        BookEvent event = event(UUID.randomUUID());

        service.register(event);
        boolean secondResult = service.register(event);

        assertThat(secondResult).isFalse();
        assertThat(stored).hasSize(1);
    }

    @Test
    void register_twoDifferentEvents_savesBoth() {
        service.register(event(UUID.randomUUID()));
        service.register(event(UUID.randomUUID()));

        assertThat(stored).hasSize(2);
    }

    @Test
    void register_missingEventId_throwsAndSavesNothing() {
        assertThatThrownBy(() -> service.register(event(null)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }
}
