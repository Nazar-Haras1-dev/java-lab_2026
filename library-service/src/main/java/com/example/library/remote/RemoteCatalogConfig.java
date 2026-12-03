package com.example.library.remote;

import com.example.library.remote.grpc.GrpcAdapterConfiguration;
import com.example.library.remote.http.HttpAdapterConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@EnableConfigurationProperties(RemoteCatalogProperties.class)
@Import({HttpAdapterConfiguration.class, GrpcAdapterConfiguration.class})
public class RemoteCatalogConfig {

    @Bean
    public ClientAdapter selectedClientAdapter(RemoteCatalogProperties properties) {
        return ClientAdapter.from(properties.adapter());
    }
}
