package com.example.library.remote.grpc;

import com.example.library.contract.CatalogLookupGrpc;
import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.CatalogSnapshotLookup;
import com.example.library.remote.RemoteCatalogProperties;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "catalog.remote", name = "adapter", havingValue = "grpc")
public class GrpcAdapterConfiguration {

    @Bean(destroyMethod = "shutdownNow")
    public ManagedChannel catalogChannel(RemoteCatalogProperties properties) {
        return ManagedChannelBuilder.forTarget(properties.grpc().target()).usePlaintext().build();
    }

    @Bean
    public CatalogLookupGrpc.CatalogLookupBlockingStub catalogStub(ManagedChannel catalogChannel) {
        return CatalogLookupGrpc.newBlockingStub(catalogChannel);
    }

    @Bean
    public CatalogSnapshotLookup catalogSnapshotLookup(CatalogLookupGrpc.CatalogLookupBlockingStub stub,
                                                       RemoteCatalogProperties properties) {
        return new GrpcCatalogSnapshotLookup(stub, properties.grpc().deadline());
    }

    @Bean
    public BookActivityLookup bookActivityLookup(CatalogLookupGrpc.CatalogLookupBlockingStub stub,
                                                 RemoteCatalogProperties properties) {
        return new GrpcBookActivityLookup(stub, properties.grpc().deadline());
    }
}
