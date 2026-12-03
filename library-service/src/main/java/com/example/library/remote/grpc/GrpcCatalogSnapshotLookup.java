package com.example.library.remote.grpc;

import com.example.library.contract.CatalogLookupGrpc;
import com.example.library.contract.LatestSnapshotRequest;
import com.example.library.contract.SnapshotByDateRequest;
import com.example.library.contract.SnapshotReply;
import com.example.library.remote.CatalogSnapshotLookup;
import com.example.library.remote.CatalogSnapshotView;
import io.grpc.StatusRuntimeException;

import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

public class GrpcCatalogSnapshotLookup implements CatalogSnapshotLookup {

    private final CatalogLookupGrpc.CatalogLookupBlockingStub stub;
    private final Duration deadline;

    public GrpcCatalogSnapshotLookup(CatalogLookupGrpc.CatalogLookupBlockingStub stub, Duration deadline) {
        this.stub = stub;
        this.deadline = deadline;
    }

    @Override
    public CatalogSnapshotView latest() {
        try {
            return toView(withDeadline().getLatestSnapshot(LatestSnapshotRequest.getDefaultInstance()));
        } catch (StatusRuntimeException ex) {
            throw GrpcErrorTranslator.translate(ex, "latest snapshot");
        }
    }

    @Override
    public CatalogSnapshotView onDate(LocalDate date) {
        try {
            return toView(withDeadline().getSnapshotByDate(
                    SnapshotByDateRequest.newBuilder().setDate(date.toString()).build()));
        } catch (StatusRuntimeException ex) {
            throw GrpcErrorTranslator.translate(ex, "snapshot for " + date);
        }
    }

    private CatalogLookupGrpc.CatalogLookupBlockingStub withDeadline() {
        return stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS);
    }

    private static CatalogSnapshotView toView(SnapshotReply reply) {
        return new CatalogSnapshotView(LocalDate.parse(reply.getSnapshotDate()), reply.getBookCount(), reply.getSource());
    }
}
