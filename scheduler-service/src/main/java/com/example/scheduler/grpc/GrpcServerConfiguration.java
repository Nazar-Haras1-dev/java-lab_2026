package com.example.scheduler.grpc;

import com.example.scheduler.lookup.CatalogLookupService;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "grpc.server.enabled", havingValue = "true")
public class GrpcServerConfiguration {

    @Bean
    public CatalogLookupGrpcService catalogLookupGrpcService(CatalogLookupService service) {
        return new CatalogLookupGrpcService(service);
    }

    @Bean
    public GrpcServerLifecycle grpcServerLifecycle(CatalogLookupGrpcService service,
                                                   @Value("${grpc.server.port}") int port) {
        Server server = ServerBuilder.forPort(port).addService(service).build();
        return new GrpcServerLifecycle(server);
    }
}
