package com.example.library.remote;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "catalog.remote")
public record RemoteCatalogProperties(String adapter, Http http, Grpc grpc) {

    public RemoteCatalogProperties {
        adapter = adapter == null ? "http" : adapter;
    }

    public record Http(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }

    public record Grpc(String target, Duration deadline) {
    }
}
