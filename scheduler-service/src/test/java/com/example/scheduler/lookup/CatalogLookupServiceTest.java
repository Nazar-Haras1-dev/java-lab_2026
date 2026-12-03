package com.example.scheduler.lookup;

import com.example.library.event.BookEvent;
import com.example.library.event.BookEventType;
import com.example.scheduler.CatalogSnapshot;
import com.example.scheduler.CatalogSnapshotRepository;
import com.example.scheduler.messaging.BookEventRecord;
import com.example.scheduler.messaging.BookEventRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogLookupServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Mock
    private CatalogSnapshotRepository snapshots;
    @Mock
    private BookEventRecordRepository events;
    @InjectMocks
    private CatalogLookupService service;

    private static CatalogSnapshot snapshot(long count) {
        return new CatalogSnapshot(DAY, count, "scheduled", Instant.parse("2026-12-01T02:00:00Z"));
    }

    private static BookEventRecord event(BookEventType type, Instant occurredAt) {
        BookEvent event = new BookEvent(UUID.randomUUID(), type, 7L, "Title", "9780201485677", occurredAt);
        return new BookEventRecord(event, occurredAt);
    }

    @Test
    void latestSnapshot_snapshotExists_returnsView() {
        when(snapshots.findFirstByOrderBySnapshotDateDesc()).thenReturn(Optional.of(snapshot(12)));

        Optional<SnapshotView> result = service.latestSnapshot();

        assertThat(result).contains(new SnapshotView(DAY, 12, "scheduled"));
    }

    @Test
    void latestSnapshot_noSnapshots_returnsEmpty() {
        when(snapshots.findFirstByOrderBySnapshotDateDesc()).thenReturn(Optional.empty());

        assertThat(service.latestSnapshot()).isEmpty();
    }

    @Test
    void snapshotOn_dateExists_returnsView() {
        when(snapshots.findBySnapshotDate(DAY)).thenReturn(Optional.of(snapshot(3)));

        assertThat(service.snapshotOn(DAY)).contains(new SnapshotView(DAY, 3, "scheduled"));
    }

    @Test
    void snapshotOn_dateMissing_returnsEmpty() {
        when(snapshots.findBySnapshotDate(DAY)).thenReturn(Optional.empty());

        assertThat(service.snapshotOn(DAY)).isEmpty();
    }

    @Test
    void activityOf_bookHasEvents_returnsCountAndLastEvent() {
        Instant at = Instant.parse("2026-12-02T10:00:00Z");
        when(events.findFirstByBookIdOrderByIdDesc(7L)).thenReturn(Optional.of(event(BookEventType.BOOK_UPDATED, at)));
        when(events.countByBookId(7L)).thenReturn(2L);

        Optional<BookActivity> result = service.activityOf(7L);

        assertThat(result).contains(new BookActivity(7L, 2L, "BOOK_UPDATED", at));
    }

    @Test
    void activityOf_bookHasNoEvents_returnsEmpty() {
        when(events.findFirstByBookIdOrderByIdDesc(8L)).thenReturn(Optional.empty());

        assertThat(service.activityOf(8L)).isEmpty();
    }
}
