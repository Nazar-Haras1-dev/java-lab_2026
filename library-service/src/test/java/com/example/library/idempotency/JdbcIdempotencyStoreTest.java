package com.example.library.idempotency;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Queue;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcIdempotencyStoreTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final RecordingJdbc jdbc = new RecordingJdbc();
    private final JdbcIdempotencyStore store =
            new JdbcIdempotencyStore(jdbc, Clock.fixed(NOW, ZoneOffset.UTC), TIMEOUT);

    @Test
    void tryClaim_rowInserted_returnsTrueWithoutReclaim() {
        jdbc.updateResults.add(1);

        boolean claimed = store.tryClaim("alice", "key-1");

        assertThat(claimed).isTrue();
        assertThat(jdbc.statements).hasSize(1);
        assertThat(jdbc.statements.get(0)).startsWith("INSERT INTO idempotency_records").contains("ON CONFLICT");
        assertThat(jdbc.arguments.get(0)).containsExactly("alice", "key-1", Timestamp.from(NOW));
    }

    @Test
    void tryClaim_rowExistsButStale_reclaimsIt() {
        jdbc.updateResults.add(0);
        jdbc.updateResults.add(1);

        boolean claimed = store.tryClaim("alice", "key-1");

        assertThat(claimed).isTrue();
        assertThat(jdbc.statements.get(1)).startsWith("UPDATE idempotency_records SET created_at");
        assertThat(jdbc.arguments.get(1)).containsExactly(
                Timestamp.from(NOW), "alice", "key-1", Timestamp.from(NOW.minus(TIMEOUT)));
    }

    @Test
    void tryClaim_rowExistsAndFresh_returnsFalse() {
        jdbc.updateResults.add(0);
        jdbc.updateResults.add(0);

        assertThat(store.tryClaim("alice", "key-1")).isFalse();
    }

    @Test
    void complete_savesResponseForUserAndKey() {
        store.complete("alice", "key-1", new StoredResponse(201, "application/json", "/api/books/1", "{\"id\":1}"));

        assertThat(jdbc.statements.get(0)).contains("state = 'COMPLETED'");
        assertThat(jdbc.arguments.get(0)).containsExactly(
                201, "application/json", "/api/books/1", "{\"id\":1}", "alice", "key-1");
    }

    @Test
    void release_deletesRowOfUserAndKey() {
        store.release("alice", "key-1");

        assertThat(jdbc.statements.get(0)).startsWith("DELETE FROM idempotency_records");
        assertThat(jdbc.arguments.get(0)).containsExactly("alice", "key-1");
    }

    @Test
    void findCompleted_noRows_returnsEmpty() {
        assertThat(store.findCompleted("alice", "key-1")).isEmpty();
        assertThat(jdbc.statements.get(0)).contains("state = 'COMPLETED'");
        assertThat(jdbc.arguments.get(0)).containsExactly("alice", "key-1");
    }

    @Test
    void findCompleted_rowExists_returnsStoredResponse() {
        StoredResponse saved = new StoredResponse(409, "application/problem+json", null, "{}");
        jdbc.rows.add(saved);

        Optional<StoredResponse> found = store.findCompleted("alice", "key-1");

        assertThat(found).contains(saved);
    }

    static class RecordingJdbc extends JdbcTemplate {

        final List<String> statements = new ArrayList<>();
        final List<Object[]> arguments = new ArrayList<>();
        final Queue<Integer> updateResults = new ArrayDeque<>();
        final List<StoredResponse> rows = new ArrayList<>();

        @Override
        public int update(String sql, Object... args) {
            statements.add(sql);
            arguments.add(args);
            Integer result = updateResults.poll();
            return result == null ? 1 : result;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
            statements.add(sql);
            arguments.add(args);
            return (List<T>) new ArrayList<>(rows);
        }

        @Override
        public String toString() {
            return Arrays.toString(statements.toArray());
        }
    }
}
