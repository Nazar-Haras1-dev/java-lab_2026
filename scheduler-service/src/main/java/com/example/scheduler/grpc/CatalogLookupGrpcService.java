package com.example.scheduler.grpc;

import com.example.library.contract.BookActivityReply;
import com.example.library.contract.BookActivityRequest;
import com.example.library.contract.CatalogLookupGrpc;
import com.example.library.contract.LatestSnapshotRequest;
import com.example.library.contract.SnapshotByDateRequest;
import com.example.library.contract.SnapshotReply;
import com.example.scheduler.lookup.BookActivity;
import com.example.scheduler.lookup.CatalogLookupService;
import com.example.scheduler.lookup.SnapshotView;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;

public class CatalogLookupGrpcService extends CatalogLookupGrpc.CatalogLookupImplBase {

    private final CatalogLookupService service;

    public CatalogLookupGrpcService(CatalogLookupService service) {
        this.service = service;
    }

    @Override
    public void getLatestSnapshot(LatestSnapshotRequest request, StreamObserver<SnapshotReply> observer) {
        replySnapshot(service.latestSnapshot(), "No snapshots yet", observer);
    }

    @Override
    public void getSnapshotByDate(SnapshotByDateRequest request, StreamObserver<SnapshotReply> observer) {
        LocalDate date;
        try {
            date = LocalDate.parse(request.getDate());
        } catch (DateTimeParseException ex) {
            observer.onError(Status.INVALID_ARGUMENT
                    .withDescription("Date must be ISO yyyy-MM-dd: " + request.getDate())
                    .asRuntimeException());
            return;
        }
        replySnapshot(service.snapshotOn(date), "No snapshot for " + date, observer);
    }

    @Override
    public void getBookActivity(BookActivityRequest request, StreamObserver<BookActivityReply> observer) {
        Optional<BookActivity> activity = service.activityOf(request.getBookId());
        if (activity.isEmpty()) {
            observer.onError(Status.NOT_FOUND
                    .withDescription("No events for book " + request.getBookId())
                    .asRuntimeException());
            return;
        }
        BookActivity value = activity.get();
        observer.onNext(BookActivityReply.newBuilder()
                .setBookId(value.bookId())
                .setEventCount(value.eventCount())
                .setLastEventType(value.lastEventType())
                .setLastEventAt(value.lastEventAt().toString())
                .build());
        observer.onCompleted();
    }

    private void replySnapshot(Optional<SnapshotView> snapshot, String notFoundMessage,
                               StreamObserver<SnapshotReply> observer) {
        if (snapshot.isEmpty()) {
            observer.onError(Status.NOT_FOUND.withDescription(notFoundMessage).asRuntimeException());
            return;
        }
        SnapshotView value = snapshot.get();
        observer.onNext(SnapshotReply.newBuilder()
                .setSnapshotDate(value.snapshotDate().toString())
                .setBookCount(value.bookCount())
                .setSource(value.source())
                .build());
        observer.onCompleted();
    }
}
