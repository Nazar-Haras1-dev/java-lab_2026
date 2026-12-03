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
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogLookupGrpcServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Mock
    private CatalogLookupService service;

    private Server server;
    private ManagedChannel channel;
    private CatalogLookupGrpc.CatalogLookupBlockingStub stub;

    @BeforeEach
    void setUp() throws Exception {
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor()
                .addService(new CatalogLookupGrpcService(service)).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        stub = CatalogLookupGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    private static Status.Code codeOf(Throwable throwable) {
        return ((StatusRuntimeException) throwable).getStatus().getCode();
    }

    @Test
    void getLatestSnapshot_snapshotExists_returnsReply() {
        when(service.latestSnapshot()).thenReturn(Optional.of(new SnapshotView(DAY, 12, "scheduled")));

        SnapshotReply reply = stub.getLatestSnapshot(LatestSnapshotRequest.getDefaultInstance());

        assertThat(reply.getSnapshotDate()).isEqualTo("2026-12-01");
        assertThat(reply.getBookCount()).isEqualTo(12);
        assertThat(reply.getSource()).isEqualTo("scheduled");
    }

    @Test
    void getLatestSnapshot_noSnapshots_failsWithNotFound() {
        when(service.latestSnapshot()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stub.getLatestSnapshot(LatestSnapshotRequest.getDefaultInstance()))
                .isInstanceOf(StatusRuntimeException.class)
                .satisfies(ex -> assertThat(codeOf(ex)).isEqualTo(Status.Code.NOT_FOUND));
    }

    @Test
    void getSnapshotByDate_dateExists_returnsReply() {
        when(service.snapshotOn(DAY)).thenReturn(Optional.of(new SnapshotView(DAY, 3, "catch-up")));

        SnapshotReply reply = stub.getSnapshotByDate(SnapshotByDateRequest.newBuilder().setDate("2026-12-01").build());

        assertThat(reply.getBookCount()).isEqualTo(3);
        assertThat(reply.getSource()).isEqualTo("catch-up");
    }

    @Test
    void getSnapshotByDate_dateMissing_failsWithNotFound() {
        when(service.snapshotOn(DAY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stub.getSnapshotByDate(SnapshotByDateRequest.newBuilder().setDate("2026-12-01").build()))
                .satisfies(ex -> assertThat(codeOf(ex)).isEqualTo(Status.Code.NOT_FOUND));
    }

    @Test
    void getSnapshotByDate_malformedDate_failsWithInvalidArgument() {
        assertThatThrownBy(() -> stub.getSnapshotByDate(SnapshotByDateRequest.newBuilder().setDate("yesterday").build()))
                .satisfies(ex -> assertThat(codeOf(ex)).isEqualTo(Status.Code.INVALID_ARGUMENT));
    }

    @Test
    void getBookActivity_bookHasEvents_returnsReply() {
        when(service.activityOf(7L)).thenReturn(Optional.of(
                new BookActivity(7L, 2, "BOOK_UPDATED", Instant.parse("2026-12-02T10:00:00Z"))));

        BookActivityReply reply = stub.getBookActivity(BookActivityRequest.newBuilder().setBookId(7).build());

        assertThat(reply.getBookId()).isEqualTo(7);
        assertThat(reply.getEventCount()).isEqualTo(2);
        assertThat(reply.getLastEventType()).isEqualTo("BOOK_UPDATED");
        assertThat(reply.getLastEventAt()).isEqualTo("2026-12-02T10:00:00Z");
    }

    @Test
    void getBookActivity_bookHasNoEvents_failsWithNotFound() {
        when(service.activityOf(8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stub.getBookActivity(BookActivityRequest.newBuilder().setBookId(8).build()))
                .satisfies(ex -> assertThat(codeOf(ex)).isEqualTo(Status.Code.NOT_FOUND));
    }
}
