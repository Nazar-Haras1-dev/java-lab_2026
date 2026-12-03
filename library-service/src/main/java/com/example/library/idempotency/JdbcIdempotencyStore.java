package com.example.library.idempotency;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public class JdbcIdempotencyStore implements IdempotencyStore {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Duration inProgressTimeout;

    public JdbcIdempotencyStore(JdbcTemplate jdbc, Clock clock, Duration inProgressTimeout) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.inProgressTimeout = inProgressTimeout;
    }

    @Override
    public Optional<StoredResponse> findCompleted(String username, String key) {
        return jdbc.query(
                        "SELECT response_status, content_type, location, response_body FROM idempotency_records "
                                + "WHERE username = ? AND idempotency_key = ? AND state = 'COMPLETED'",
                        (rs, i) -> new StoredResponse(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                        username, key)
                .stream()
                .findFirst();
    }

    @Override
    public boolean tryClaim(String username, String key) {
        Instant now = clock.instant();
        int inserted = jdbc.update(
                "INSERT INTO idempotency_records (username, idempotency_key, state, created_at) "
                        + "VALUES (?, ?, 'IN_PROGRESS', ?) ON CONFLICT (username, idempotency_key) DO NOTHING",
                username, key, Timestamp.from(now));
        if (inserted == 1) {
            return true;
        }
        int reclaimed = jdbc.update(
                "UPDATE idempotency_records SET created_at = ? "
                        + "WHERE username = ? AND idempotency_key = ? AND state = 'IN_PROGRESS' AND created_at < ?",
                Timestamp.from(now), username, key, Timestamp.from(now.minus(inProgressTimeout)));
        return reclaimed == 1;
    }

    @Override
    public void complete(String username, String key, StoredResponse response) {
        jdbc.update(
                "UPDATE idempotency_records SET state = 'COMPLETED', response_status = ?, content_type = ?, "
                        + "location = ?, response_body = ? WHERE username = ? AND idempotency_key = ?",
                response.status(), response.contentType(), response.location(), response.body(), username, key);
    }

    @Override
    public void release(String username, String key) {
        jdbc.update("DELETE FROM idempotency_records WHERE username = ? AND idempotency_key = ?", username, key);
    }
}
