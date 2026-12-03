package com.example.library.idempotency;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(IdempotencyProperties.class)
public class IdempotencyConfig {

    @Bean
    public IdempotencyStore idempotencyStore(JdbcTemplate jdbcTemplate, Clock clock, IdempotencyProperties properties) {
        return new JdbcIdempotencyStore(jdbcTemplate, clock, properties.inProgressTimeout());
    }

    @Bean
    public IdempotencyFilter idempotencyFilter(IdempotencyStore store, IdempotencyProperties properties) {
        return new IdempotencyFilter(store, properties.path());
    }
}
