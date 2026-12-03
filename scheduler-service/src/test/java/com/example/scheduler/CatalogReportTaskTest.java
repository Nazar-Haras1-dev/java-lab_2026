package com.example.scheduler;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogReportTaskTest {

    private static final AtomicInteger COUNTS = new AtomicInteger();
    private static final InMemoryLockProvider STORAGE = new InMemoryLockProvider();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(LockedTaskConfig.class)
            .withPropertyValues(
                    "scheduler.instance-id=test-instance",
                    "scheduler.catalog-report.interval=PT15S",
                    "scheduler.catalog-report.lock-at-most-for=PT1M",
                    "scheduler.catalog-report.lock-at-least-for=PT10S");

    @BeforeEach
    void resetSharedState() {
        COUNTS.set(0);
        STORAGE.clear();
    }

    @Test
    void report_called_logsInstanceIdAndBookCount() {
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        Logger logger = (Logger) LoggerFactory.getLogger(CatalogReportTask.class);
        logger.addAppender(appender);
        try {
            new CatalogReportTask(() -> 12L, "instance-a").report();
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage)
                .containsExactly("CatalogReportTask executed by instance 'instance-a': 12 books in catalog");
    }

    @Test
    void report_method_isScheduledAndLockedWithConfiguredDurations() throws NoSuchMethodException {
        Method method = CatalogReportTask.class.getMethod("report");

        Scheduled scheduled = method.getAnnotation(Scheduled.class);
        SchedulerLock lock = method.getAnnotation(SchedulerLock.class);

        assertThat(scheduled.fixedDelayString()).isEqualTo("${scheduler.catalog-report.interval}");
        assertThat(lock.name()).isEqualTo("catalogReport");
        assertThat(lock.lockAtMostFor()).isEqualTo("${scheduler.catalog-report.lock-at-most-for}");
        assertThat(lock.lockAtLeastFor()).isEqualTo("${scheduler.catalog-report.lock-at-least-for}");
    }

    @Test
    void report_calledTwiceWhileLockIsHeld_executesOnlyOnce() {
        runner.run(context -> {
            CatalogReportTask task = context.getBean(CatalogReportTask.class);

            task.report();
            task.report();

            assertThat(COUNTS.get()).isEqualTo(1);
        });
    }

    @Test
    void report_twoInstancesSharingLockStorage_executeOnlyOnOne() {
        runner.run(first -> runner.run(second -> {
            first.getBean(CatalogReportTask.class).report();
            second.getBean(CatalogReportTask.class).report();

            assertThat(COUNTS.get()).isEqualTo(1);
        }));
    }

    @Configuration
    @EnableSchedulerLock(defaultLockAtMostFor = "PT1M")
    static class LockedTaskConfig {

        @Bean
        LockProvider lockProvider() {
            return STORAGE;
        }

        @Bean
        BookCountProvider bookCountProvider() {
            return () -> {
                COUNTS.incrementAndGet();
                return 5L;
            };
        }

        @Bean
        CatalogReportTask catalogReportTask(BookCountProvider books,
                                            @Value("${scheduler.instance-id}") String id) {
            return new CatalogReportTask(books, id);
        }
    }

    static class InMemoryLockProvider implements LockProvider {

        private final Map<String, Instant> lockedUntil = new ConcurrentHashMap<>();

        void clear() {
            lockedUntil.clear();
        }

        @Override
        public Optional<SimpleLock> lock(LockConfiguration configuration) {
            Instant now = Instant.now();
            boolean[] acquired = {false};
            lockedUntil.compute(configuration.getName(), (name, until) -> {
                if (until == null || until.isBefore(now)) {
                    acquired[0] = true;
                    return configuration.getLockAtMostUntil();
                }
                return until;
            });
            if (!acquired[0]) {
                return Optional.empty();
            }
            return Optional.of(() -> lockedUntil.put(configuration.getName(), configuration.getLockAtLeastUntil()));
        }
    }
}
