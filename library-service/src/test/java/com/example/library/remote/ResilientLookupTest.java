package com.example.library.remote;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.library.exception.RemoteCircuitOpenException;
import com.example.library.exception.RemoteDataNotFoundException;
import com.example.library.exception.RemoteServiceUnavailableException;
import com.example.library.remote.resilience.ResilienceConfig;
import com.example.library.remote.resilience.ResilienceLogging;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class ResilientLookupTest {

    private static final String UNAVAILABLE = "com.example.library.exception.RemoteServiceUnavailableException";
    private static final String NOT_FOUND = "com.example.library.exception.RemoteDataNotFoundException";
    private static final String CIRCUIT_OPEN = "com.example.library.exception.RemoteCircuitOpenException";
    private static final CatalogSnapshotView SNAPSHOT = new CatalogSnapshotView(LocalDate.of(2026, 12, 1), 7, "test");
    private static final BookActivityView ACTIVITY = new BookActivityView(5, 2, "CREATED", Instant.parse("2026-12-01T10:00:00Z"));

    private final ScriptedSnapshots snapshots = new ScriptedSnapshots();
    private final ScriptedActivity activity = new ScriptedActivity();
    private ListAppender<ILoggingEvent> appender;

    private ApplicationContextRunner runner(String... overrides) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        AopAutoConfiguration.class, RetryAutoConfiguration.class, CircuitBreakerAutoConfiguration.class))
                .withUserConfiguration(ResilienceConfig.class)
                .withBean("catalogSnapshotLookup", CatalogSnapshotLookup.class, () -> snapshots)
                .withBean("bookActivityLookup", BookActivityLookup.class, () -> activity)
                .withPropertyValues(
                        "resilience4j.retry.instances.catalogRemote.max-attempts=3",
                        "resilience4j.retry.instances.catalogRemote.wait-duration=1ms",
                        "resilience4j.retry.instances.catalogRemote.retry-exceptions=" + UNAVAILABLE,
                        "resilience4j.retry.instances.catalogRemote.ignore-exceptions=" + NOT_FOUND + "," + CIRCUIT_OPEN,
                        "resilience4j.circuitbreaker.instances.catalogRemote.sliding-window-size=4",
                        "resilience4j.circuitbreaker.instances.catalogRemote.minimum-number-of-calls=4",
                        "resilience4j.circuitbreaker.instances.catalogRemote.failure-rate-threshold=50",
                        "resilience4j.circuitbreaker.instances.catalogRemote.wait-duration-in-open-state=300ms",
                        "resilience4j.circuitbreaker.instances.catalogRemote.permitted-number-of-calls-in-half-open-state=2",
                        "resilience4j.circuitbreaker.instances.catalogRemote.automatic-transition-from-open-to-half-open-enabled=true",
                        "resilience4j.circuitbreaker.instances.catalogRemote.record-exceptions=" + UNAVAILABLE,
                        "resilience4j.circuitbreaker.instances.catalogRemote.ignore-exceptions=" + NOT_FOUND)
                .withPropertyValues(overrides);
    }

    @BeforeEach
    void attachAppender() {
        appender = new ListAppender<>();
        appender.start();
        ((Logger) LoggerFactory.getLogger(ResilienceLogging.class)).addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        ((Logger) LoggerFactory.getLogger(ResilienceLogging.class)).detachAppender(appender);
    }

    private List<String> logged() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    void latest_failsTwiceThenSucceeds_retriesAndReturnsResult() {
        snapshots.script(unavailable(), unavailable(), SNAPSHOT);

        runner().run(context -> {
            CatalogSnapshotView result = context.getBean(CatalogSnapshotLookup.class).latest();

            assertThat(result).isEqualTo(SNAPSHOT);
            assertThat(snapshots.calls()).isEqualTo(3);
        });
    }

    @Test
    void latest_alwaysUnavailable_triesMaxAttemptsAndThrowsUnavailable() {
        snapshots.alwaysFail(unavailable());

        runner().run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);

            assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);
            assertThat(snapshots.calls()).isEqualTo(3);
        });
    }

    @Test
    void latest_notFound_isNotRetried() {
        snapshots.alwaysFail(new RemoteDataNotFoundException("no snapshot"));

        runner().run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);

            assertThatThrownBy(lookup::latest).isInstanceOf(RemoteDataNotFoundException.class);
            assertThat(snapshots.calls()).isEqualTo(1);
        });
    }

    @Test
    void activityOf_failsOnceThenSucceeds_retriesAndReturnsResult() {
        activity.script(unavailable(), ACTIVITY);

        runner().run(context -> {
            BookActivityView result = context.getBean(BookActivityLookup.class).activityOf(5);

            assertThat(result).isEqualTo(ACTIVITY);
            assertThat(activity.calls()).isEqualTo(2);
        });
    }

    @Test
    void latest_retries_logsEveryAttempt() {
        snapshots.alwaysFail(unavailable());

        runner().run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);
            assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);

            assertThat(logged()).filteredOn(m -> m.startsWith("Retry 'catalogRemote': attempt")).hasSize(2);
            assertThat(logged()).filteredOn(m -> m.startsWith("Retry 'catalogRemote': gave up after 3")).hasSize(1);
        });
    }

    @Test
    void latest_enoughFailures_opensCircuitAndRejectsWithoutCallingService() {
        snapshots.alwaysFail(unavailable());

        runner("resilience4j.retry.instances.catalogRemote.max-attempts=1").run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);
            for (int i = 0; i < 4; i++) {
                assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);
            }

            assertThatThrownBy(lookup::latest).isInstanceOf(RemoteCircuitOpenException.class);

            assertThat(snapshots.calls()).isEqualTo(4);
            assertThat(circuitBreaker(context.getBean(CircuitBreakerRegistry.class)).getState())
                    .isEqualTo(CircuitBreaker.State.OPEN);
        });
    }

    @Test
    void circuitOpen_allThreeOperations_throwCircuitOpenException() {
        snapshots.alwaysFail(unavailable());

        runner("resilience4j.retry.instances.catalogRemote.max-attempts=1").run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);
            BookActivityLookup activityLookup = context.getBean(BookActivityLookup.class);
            for (int i = 0; i < 4; i++) {
                assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);
            }

            assertThatThrownBy(lookup::latest).isInstanceOf(RemoteCircuitOpenException.class);
            assertThatThrownBy(() -> lookup.onDate(LocalDate.of(2026, 12, 1)))
                    .isInstanceOf(RemoteCircuitOpenException.class);
            assertThatThrownBy(() -> activityLookup.activityOf(5)).isInstanceOf(RemoteCircuitOpenException.class);
            assertThat(activity.calls()).isZero();
        });
    }

    @Test
    void circuitOpenException_isDifferentTypeFromUnavailableException() {
        assertThat(RemoteServiceUnavailableException.class.isAssignableFrom(RemoteCircuitOpenException.class)).isFalse();
    }

    @Test
    void latest_manyNotFoundAnswers_doNotOpenCircuit() {
        snapshots.alwaysFail(new RemoteDataNotFoundException("no snapshot"));

        runner().run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);
            for (int i = 0; i < 10; i++) {
                assertThatThrownBy(lookup::latest).isInstanceOf(RemoteDataNotFoundException.class);
            }

            assertThat(snapshots.calls()).isEqualTo(10);
            assertThat(circuitBreaker(context.getBean(CircuitBreakerRegistry.class)).getState())
                    .isEqualTo(CircuitBreaker.State.CLOSED);
        });
    }

    @Test
    void circuit_afterWaitAndSuccessfulProbes_closesAgain() {
        snapshots.alwaysFail(unavailable());

        runner("resilience4j.retry.instances.catalogRemote.max-attempts=1").run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);
            CircuitBreaker breaker = circuitBreaker(context.getBean(CircuitBreakerRegistry.class));
            for (int i = 0; i < 4; i++) {
                assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);
            }
            assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

            await().atMost(Duration.ofSeconds(3))
                    .untilAsserted(() -> assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.HALF_OPEN));
            snapshots.alwaysSucceed(SNAPSHOT);
            assertThat(lookup.latest()).isEqualTo(SNAPSHOT);
            assertThat(lookup.latest()).isEqualTo(SNAPSHOT);

            assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        });
    }

    @Test
    void circuit_stateChanges_areLogged() {
        snapshots.alwaysFail(unavailable());

        runner("resilience4j.retry.instances.catalogRemote.max-attempts=1").run(context -> {
            CatalogSnapshotLookup lookup = context.getBean(CatalogSnapshotLookup.class);
            for (int i = 0; i < 4; i++) {
                assertThatThrownBy(lookup::latest).isInstanceOf(RemoteServiceUnavailableException.class);
            }
            await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                    assertThat(logged()).anyMatch(m -> m.contains("changed state: OPEN -> HALF_OPEN")));

            assertThat(logged()).anyMatch(m -> m.contains("changed state: CLOSED -> OPEN"));
        });
    }

    private static CircuitBreaker circuitBreaker(CircuitBreakerRegistry registry) {
        return registry.circuitBreaker("catalogRemote");
    }

    private static RemoteServiceUnavailableException unavailable() {
        return new RemoteServiceUnavailableException("service B is down", new RuntimeException("refused"));
    }

    static class ScriptedSnapshots implements CatalogSnapshotLookup {

        private final Queue<Object> script = new ArrayDeque<>();
        private final AtomicInteger calls = new AtomicInteger();
        private volatile Object fallback = SNAPSHOT;

        void script(Object... outcomes) {
            script.addAll(List.of(outcomes));
        }

        void alwaysFail(RuntimeException failure) {
            fallback = failure;
        }

        void alwaysSucceed(CatalogSnapshotView view) {
            fallback = view;
        }

        int calls() {
            return calls.get();
        }

        private CatalogSnapshotView next() {
            calls.incrementAndGet();
            Object outcome = script.isEmpty() ? fallback : script.poll();
            if (outcome instanceof RuntimeException failure) {
                throw failure;
            }
            return (CatalogSnapshotView) outcome;
        }

        @Override
        public CatalogSnapshotView latest() {
            return next();
        }

        @Override
        public CatalogSnapshotView onDate(LocalDate date) {
            return next();
        }
    }

    static class ScriptedActivity implements BookActivityLookup {

        private final Queue<Object> script = new ArrayDeque<>();
        private final AtomicInteger calls = new AtomicInteger();

        void script(Object... outcomes) {
            script.addAll(List.of(outcomes));
        }

        int calls() {
            return calls.get();
        }

        @Override
        public BookActivityView activityOf(long bookId) {
            calls.incrementAndGet();
            Object outcome = script.isEmpty() ? ACTIVITY : script.poll();
            if (outcome instanceof RuntimeException failure) {
                throw failure;
            }
            return (BookActivityView) outcome;
        }
    }
}
