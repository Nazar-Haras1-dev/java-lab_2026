package com.example.scheduler.messaging;

import com.example.library.event.BookEvent;
import com.example.library.event.BookEventType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BookEventListenerTest {

    @Test
    void onBookEvent_messageReceived_delegatesToService() {
        BookEventService service = mock(BookEventService.class);
        BookEvent event = new BookEvent(UUID.randomUUID(), BookEventType.BOOK_DELETED,
                1L, "Clean Code", "9780132350884", Instant.parse("2026-11-30T10:00:00Z"));

        new BookEventListener(service).onBookEvent(event);

        verify(service).register(event);
    }
}
