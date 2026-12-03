package com.example.scheduler.grpc;

import com.example.scheduler.lookup.CatalogLookupService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class GrpcServerConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(GrpcServerConfiguration.class)
            .withBean(CatalogLookupService.class, () -> mock(CatalogLookupService.class));

    @Test
    void context_propertyNotSet_serverIsNotCreated() {
        runner.run(context -> assertThat(context).doesNotHaveBean(GrpcServerLifecycle.class));
    }

    @Test
    void context_propertyFalse_serverIsNotCreated() {
        runner.withPropertyValues("grpc.server.enabled=false", "grpc.server.port=0")
                .run(context -> assertThat(context).doesNotHaveBean(GrpcServerLifecycle.class));
    }

    @Test
    void context_propertyTrue_serverStartsWithContext() {
        runner.withPropertyValues("grpc.server.enabled=true", "grpc.server.port=0")
                .run(context -> {
                    assertThat(context).hasSingleBean(GrpcServerLifecycle.class);
                    assertThat(context.getBean(GrpcServerLifecycle.class).isRunning()).isTrue();
                });
    }

    @Test
    void context_closed_serverStopsWithContext() {
        GrpcServerLifecycle[] holder = new GrpcServerLifecycle[1];

        runner.withPropertyValues("grpc.server.enabled=true", "grpc.server.port=0")
                .run(context -> holder[0] = context.getBean(GrpcServerLifecycle.class));

        assertThat(holder[0].isRunning()).isFalse();
    }
}
