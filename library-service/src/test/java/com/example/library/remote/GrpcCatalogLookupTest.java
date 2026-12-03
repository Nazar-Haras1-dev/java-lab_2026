package com.example.library.remote;

import com.example.library.contract.BookActivityReply;
import com.example.library.contract.BookActivityRequest;
import com.example.library.contract.CatalogLookupGrpc;
import com.example.library.contract.LatestSnapshotRequest;
import com.example.library.contract.SnapshotByDateRequest;
import com.example.library.contract.SnapshotReply;
import com.example.library.exception.RemoteDataNotFoundException;
import com.example.library.exception.RemoteServiceUnavailableException;
import com.example.library.remote.grpc.GrpcBookActivityLookup;
import com.example.library.remote.grpc.GrpcCatalogSnapshotLookup;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GrpcCatalogLookupTest {

    private static final Duration DEADLINE = Duration.ofMillis(300);

    private Consumer<StreamObserver<?>> behaviour;
    private Server server;
    private ManagedChannel channel;
    private GrpcCatalogSnapshotLookup snapshots;
    private GrpcBookActivityLookup activity;

    @BeforeEach
    void setUp() throws IOException {
        CatalogLookupGrpc.CatalogLookupImplBase fake = new CatalogLookupGrpc.CatalogLookupImplBase() {
            @Override
            public void getLatestSnapshot(LatestSnapshotRequest request, StreamObserver<SnapshotReply> observer) {
                behaviour.accept(observer);
            }

            @Override
            public void getSnapshotByDate(SnapshotByDateRequest request, StreamObserver<SnapshotReply> observer) {
                behaviour.accept(observer);
            }

            @Override
            public void getBookActivity(BookActivityRequest request, StreamObserver<BookActivityReply> observer) {
                behaviour.accept(observer);
            }
        };
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor().addService(fake).build().start();
        channel = InProcessChannelBuilder.forName(name).build();
        CatalogLookupGrpc.CatalogLookupBlockingStub stub = CatalogLookupGrpc.newBlockingStub(channel);
        snapshots = new GrpcCatalogSnapshotLookup(stub, DEADLINE);
        activity = new GrpcBookActivityLookup(stub, DEADLINE);
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @SuppressWarnings("unchecked")
    private static <T> void reply(StreamObserver<?> observer, T message) {
        StreamObserver<T> typed = (StreamObserver<T>) observer;
        typed.onNext(message);
        typed.onCompleted();
    }

    private static void fail(StreamObserver<?> observer, Status status) {
        observer.onError(status.asRuntimeException());
    }

    @Test
    void latest_serverReplies_mapsReplyToView() {
        behaviour = observer -> reply(observer, SnapshotReply.newBuilder()
                .setSnapshotDate("2026-12-01").setBookCount(12).setSource("scheduled").build());

        CatalogSnapshotView view = snapshots.latest();

        assertThat(view).isEqualTo(new CatalogSnapshotView(LocalDate.of(2026, 12, 1), 12, "scheduled"));
    }

    @Test
    void onDate_serverReplies_mapsReplyToView() {
        behaviour = observer -> reply(observer, SnapshotReply.newBuilder()
                .setSnapshotDate("2026-12-01").setBookCount(3).setSource("catch-up").build());

        CatalogSnapshotView view = snapshots.onDate(LocalDate.of(2026, 12, 1));

        assertThat(view.bookCount()).isEqualTo(3);
        assertThat(view.source()).isEqualTo("catch-up");
    }

    @Test
    void activityOf_serverReplies_mapsReplyToView() {
        behaviour = observer -> reply(observer, BookActivityReply.newBuilder().setBookId(7).setEventCount(2)
                .setLastEventType("BOOK_UPDATED").setLastEventAt("2026-12-02T10:00:00Z").build());

        BookActivityView view = activity.activityOf(7L);

        assertThat(view).isEqualTo(new BookActivityView(7, 2, "BOOK_UPDATED", Instant.parse("2026-12-02T10:00:00Z")));
    }

    @Test
    void latest_serverReturnsNotFound_throwsRemoteDataNotFound() {
        behaviour = observer -> fail(observer, Status.NOT_FOUND);

        assertThatThrownBy(() -> snapshots.latest()).isInstanceOf(RemoteDataNotFoundException.class);
    }

    @Test
    void activityOf_serverReturnsNotFound_throwsRemoteDataNotFound() {
        behaviour = observer -> fail(observer, Status.NOT_FOUND);

        assertThatThrownBy(() -> activity.activityOf(8L)).isInstanceOf(RemoteDataNotFoundException.class);
    }

    @Test
    void onDate_serverReturnsInternal_throwsRemoteServiceUnavailable() {
        behaviour = observer -> fail(observer, Status.INTERNAL);

        assertThatThrownBy(() -> snapshots.onDate(LocalDate.of(2026, 12, 1)))
                .isInstanceOf(RemoteServiceUnavailableException.class);
    }

    @Test
    void latest_serverReturnsUnavailable_throwsRemoteServiceUnavailable() {
        behaviour = observer -> fail(observer, Status.UNAVAILABLE);

        assertThatThrownBy(() -> snapshots.latest()).isInstanceOf(RemoteServiceUnavailableException.class);
    }

    @Test
    void activityOf_serverReturnsInvalidArgument_throwsRemoteServiceUnavailable() {
        behaviour = observer -> fail(observer, Status.INVALID_ARGUMENT);

        assertThatThrownBy(() -> activity.activityOf(7L)).isInstanceOf(RemoteServiceUnavailableException.class);
    }

    @Test
    void latest_serverNeverReplies_throwsRemoteServiceUnavailableAfterDeadline() {
        behaviour = observer -> { };
        long started = System.nanoTime();

        assertThatThrownBy(() -> snapshots.latest())
                .isInstanceOf(RemoteServiceUnavailableException.class)
                .hasMessageContaining("DEADLINE_EXCEEDED");

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void activityOf_connectionRefused_throwsRemoteServiceUnavailable() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        ManagedChannel deadChannel = ManagedChannelBuilder.forTarget("localhost:" + closedPort).usePlaintext().build();
        try {
            GrpcBookActivityLookup lookup = new GrpcBookActivityLookup(
                    CatalogLookupGrpc.newBlockingStub(deadChannel), Duration.ofSeconds(1));

            assertThatThrownBy(() -> lookup.activityOf(7L)).isInstanceOf(RemoteServiceUnavailableException.class);
        } finally {
            deadChannel.shutdownNow();
        }
    }
}
