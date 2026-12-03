package com.example.library.remote;

import com.example.library.remote.grpc.GrpcBookActivityLookup;
import com.example.library.remote.grpc.GrpcCatalogSnapshotLookup;
import com.example.library.remote.http.HttpBookActivityLookup;
import com.example.library.remote.http.HttpCatalogSnapshotLookup;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class RemoteCatalogConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(RemoteCatalogConfig.class)
            .withPropertyValues(
                    "catalog.remote.http.base-url=http://localhost:8081",
                    "catalog.remote.http.connect-timeout=1s",
                    "catalog.remote.http.read-timeout=2s",
                    "catalog.remote.grpc.target=localhost:9090",
                    "catalog.remote.grpc.deadline=2s");

    @Test
    void context_adapterHttp_usesHttpAdaptersForBothPorts() {
        runner.withPropertyValues("catalog.remote.adapter=http").run(context -> {
            assertThat(context.getBean(CatalogSnapshotLookup.class)).isInstanceOf(HttpCatalogSnapshotLookup.class);
            assertThat(context.getBean(BookActivityLookup.class)).isInstanceOf(HttpBookActivityLookup.class);
        });
    }

    @Test
    void context_adapterGrpc_usesGrpcAdaptersForBothPorts() {
        runner.withPropertyValues("catalog.remote.adapter=grpc").run(context -> {
            assertThat(context.getBean(CatalogSnapshotLookup.class)).isInstanceOf(GrpcCatalogSnapshotLookup.class);
            assertThat(context.getBean(BookActivityLookup.class)).isInstanceOf(GrpcBookActivityLookup.class);
        });
    }

    @Test
    void context_adapterNotSet_usesHttp() {
        runner.run(context ->
                assertThat(context.getBean(CatalogSnapshotLookup.class)).isInstanceOf(HttpCatalogSnapshotLookup.class));
    }

    @Test
    void context_unknownAdapter_failsToStart() {
        runner.withPropertyValues("catalog.remote.adapter=soap").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalStateException.class);
            assertThat(context.getStartupFailure().getMessage() + rootMessage(context.getStartupFailure()))
                    .contains("soap");
        });
    }

    private static String rootMessage(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage();
    }
}
