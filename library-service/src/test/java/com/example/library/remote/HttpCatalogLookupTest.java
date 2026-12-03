package com.example.library.remote;

import com.example.library.exception.RemoteDataNotFoundException;
import com.example.library.exception.RemoteServiceUnavailableException;
import com.example.library.remote.http.CatalogHttpApi;
import com.example.library.remote.http.HttpAdapterConfiguration;
import com.example.library.remote.http.HttpBookActivityLookup;
import com.example.library.remote.http.HttpCatalogSnapshotLookup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpCatalogLookupTest {

    private MockRestServiceServer server;
    private HttpCatalogSnapshotLookup snapshots;
    private HttpBookActivityLookup activity;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://scheduler");
        server = MockRestServiceServer.bindTo(builder).build();
        CatalogHttpApi api = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(builder.build()))
                .build().createClient(CatalogHttpApi.class);
        snapshots = new HttpCatalogSnapshotLookup(api);
        activity = new HttpBookActivityLookup(api);
    }

    @Test
    void latest_serviceAnswers200_mapsBodyToView() {
        server.expect(requestTo("http://scheduler/internal/catalog/snapshots/latest"))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andRespond(withSuccess("{\"snapshotDate\":\"2026-12-01\",\"bookCount\":12,\"source\":\"scheduled\"}",
                        MediaType.APPLICATION_JSON));

        CatalogSnapshotView view = snapshots.latest();

        assertThat(view).isEqualTo(new CatalogSnapshotView(LocalDate.of(2026, 12, 1), 12, "scheduled"));
        server.verify();
    }

    @Test
    void onDate_serviceAnswers200_requestsPathWithIsoDate() {
        server.expect(requestTo("http://scheduler/internal/catalog/snapshots/2026-12-01"))
                .andRespond(withSuccess("{\"snapshotDate\":\"2026-12-01\",\"bookCount\":3,\"source\":\"catch-up\"}",
                        MediaType.APPLICATION_JSON));

        CatalogSnapshotView view = snapshots.onDate(LocalDate.of(2026, 12, 1));

        assertThat(view.bookCount()).isEqualTo(3);
        server.verify();
    }

    @Test
    void activityOf_serviceAnswers200_mapsBodyToView() {
        server.expect(requestTo("http://scheduler/internal/catalog/books/7/activity"))
                .andRespond(withSuccess("{\"bookId\":7,\"eventCount\":2,\"lastEventType\":\"BOOK_UPDATED\","
                        + "\"lastEventAt\":\"2026-12-02T10:00:00Z\"}", MediaType.APPLICATION_JSON));

        BookActivityView view = activity.activityOf(7L);

        assertThat(view).isEqualTo(new BookActivityView(7, 2, "BOOK_UPDATED", Instant.parse("2026-12-02T10:00:00Z")));
        server.verify();
    }

    @Test
    void latest_serviceAnswers404_throwsRemoteDataNotFound() {
        server.expect(requestTo("http://scheduler/internal/catalog/snapshots/latest"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> snapshots.latest()).isInstanceOf(RemoteDataNotFoundException.class);
    }

    @Test
    void activityOf_serviceAnswers404_throwsRemoteDataNotFound() {
        server.expect(requestTo("http://scheduler/internal/catalog/books/8/activity"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> activity.activityOf(8L)).isInstanceOf(RemoteDataNotFoundException.class);
    }

    @Test
    void onDate_serviceAnswers500_throwsRemoteServiceUnavailable() {
        server.expect(requestTo("http://scheduler/internal/catalog/snapshots/2026-12-01"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> snapshots.onDate(LocalDate.of(2026, 12, 1)))
                .isInstanceOf(RemoteServiceUnavailableException.class);
    }

    @Test
    void latest_serviceAnswers503_throwsRemoteServiceUnavailable() {
        server.expect(requestTo("http://scheduler/internal/catalog/snapshots/latest"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> snapshots.latest()).isInstanceOf(RemoteServiceUnavailableException.class);
    }

    @Test
    void activityOf_serviceAnswers403_throwsRemoteServiceUnavailable() {
        server.expect(requestTo("http://scheduler/internal/catalog/books/7/activity"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> activity.activityOf(7L)).isInstanceOf(RemoteServiceUnavailableException.class);
    }

    @Test
    void latest_connectionRefused_throwsRemoteServiceUnavailable() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        HttpCatalogSnapshotLookup lookup = realLookup("http://localhost:" + closedPort,
                Duration.ofMillis(500), Duration.ofMillis(500));

        assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);
    }

    @Test
    void latest_serviceDoesNotAnswerInTime_throwsRemoteServiceUnavailableAfterReadTimeout() throws IOException {
        try (ServerSocket silent = new ServerSocket(0)) {
            HttpCatalogSnapshotLookup lookup = realLookup("http://localhost:" + silent.getLocalPort(),
                    Duration.ofMillis(500), Duration.ofMillis(300));
            long started = System.nanoTime();

            assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);

            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(3));
        }
    }

    private static HttpCatalogSnapshotLookup realLookup(String baseUrl, Duration connect, Duration read) {
        RemoteCatalogProperties properties = new RemoteCatalogProperties("http",
                new RemoteCatalogProperties.Http(baseUrl, connect, read), null);
        return new HttpCatalogSnapshotLookup(new HttpAdapterConfiguration().catalogHttpApi(properties));
    }
}
