package com.example.library.idempotency;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "idempotency")
public record IdempotencyProperties(String path, Duration inProgressTimeout) {

    public IdempotencyProperties {
        path = path == null ? "/api/books" : path;
        inProgressTimeout = inProgressTimeout == null ? Duration.ofSeconds(30) : inProgressTimeout;
    }
}
