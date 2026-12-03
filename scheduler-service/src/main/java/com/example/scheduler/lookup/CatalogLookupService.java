package com.example.scheduler.lookup;

import com.example.scheduler.CatalogSnapshot;
import com.example.scheduler.CatalogSnapshotRepository;
import com.example.scheduler.messaging.BookEventRecord;
import com.example.scheduler.messaging.BookEventRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class CatalogLookupService {

    private final CatalogSnapshotRepository snapshots;
    private final BookEventRecordRepository events;

    public CatalogLookupService(CatalogSnapshotRepository snapshots, BookEventRecordRepository events) {
        this.snapshots = snapshots;
        this.events = events;
    }

    public Optional<SnapshotView> latestSnapshot() {
        return snapshots.findFirstByOrderBySnapshotDateDesc().map(CatalogLookupService::toView);
    }

    public Optional<SnapshotView> snapshotOn(LocalDate date) {
        return snapshots.findBySnapshotDate(date).map(CatalogLookupService::toView);
    }

    public Optional<BookActivity> activityOf(long bookId) {
        Optional<BookEventRecord> last = events.findFirstByBookIdOrderByIdDesc(bookId);
        return last.map(event -> new BookActivity(
                bookId, events.countByBookId(bookId), event.getType().name(), event.getOccurredAt()));
    }

    private static SnapshotView toView(CatalogSnapshot snapshot) {
        return new SnapshotView(snapshot.getSnapshotDate(), snapshot.getBookCount(), snapshot.getSource());
    }
}
