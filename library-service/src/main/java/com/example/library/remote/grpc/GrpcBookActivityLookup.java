package com.example.library.remote.grpc;

import com.example.library.contract.BookActivityReply;
import com.example.library.contract.BookActivityRequest;
import com.example.library.contract.CatalogLookupGrpc;
import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.BookActivityView;
import io.grpc.StatusRuntimeException;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

public class GrpcBookActivityLookup implements BookActivityLookup {

    private final CatalogLookupGrpc.CatalogLookupBlockingStub stub;
    private final Duration deadline;

    public GrpcBookActivityLookup(CatalogLookupGrpc.CatalogLookupBlockingStub stub, Duration deadline) {
        this.stub = stub;
        this.deadline = deadline;
    }

    @Override
    public BookActivityView activityOf(long bookId) {
        try {
            BookActivityReply reply = stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
                    .getBookActivity(BookActivityRequest.newBuilder().setBookId(bookId).build());
            return new BookActivityView(reply.getBookId(), reply.getEventCount(), reply.getLastEventType(),
                    Instant.parse(reply.getLastEventAt()));
        } catch (StatusRuntimeException ex) {
            throw GrpcErrorTranslator.translate(ex, "activity of book " + bookId);
        }
    }
}
