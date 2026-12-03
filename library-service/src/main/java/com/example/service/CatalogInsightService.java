package com.example.library.service;

import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.BookActivityView;
import com.example.library.remote.CatalogSnapshotLookup;
import com.example.library.remote.CatalogSnapshotView;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class CatalogInsightService {

    private final CatalogSnapshotLookup snapshots;
    private final BookActivityLookup activity;
    private final BookService books;

    public CatalogInsightService(CatalogSnapshotLookup snapshots, BookActivityLookup activity, BookService books) {
        this.snapshots = snapshots;
        this.activity = activity;
        this.books = books;
    }

    public CatalogSnapshotView latestSnapshot() {
        return snapshots.latest();
    }

    public CatalogSnapshotView snapshotOn(LocalDate date) {
        return snapshots.onDate(date);
    }

    public BookActivityView bookActivity(Long bookId) {
        books.findById(bookId);
        return activity.activityOf(bookId);
    }
}
