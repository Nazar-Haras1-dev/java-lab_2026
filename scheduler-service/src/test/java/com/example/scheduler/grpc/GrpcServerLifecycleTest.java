package com.example.scheduler.grpc;

import io.grpc.Server;
import io.grpc.inprocess.InProcessServerBuilder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GrpcServerLifecycleTest {

    private static Server newServer() {
        return InProcessServerBuilder.forName(InProcessServerBuilder.generateName()).build();
    }

    @Test
    void isRunning_beforeStart_returnsFalse() {
        GrpcServerLifecycle lifecycle = new GrpcServerLifecycle(newServer());

        assertThat(lifecycle.isRunning()).isFalse();
    }

    @Test
    void start_notStartedServer_serverBecomesRunning() {
        Server server = newServer();
        GrpcServerLifecycle lifecycle = new GrpcServerLifecycle(server);

        lifecycle.start();

        assertThat(lifecycle.isRunning()).isTrue();
        assertThat(server.isShutdown()).isFalse();
        lifecycle.stop();
    }

    @Test
    void stop_runningServer_serverIsTerminated() {
        Server server = newServer();
        GrpcServerLifecycle lifecycle = new GrpcServerLifecycle(server);
        lifecycle.start();

        lifecycle.stop();

        assertThat(lifecycle.isRunning()).isFalse();
        assertThat(server.isTerminated()).isTrue();
    }
}
