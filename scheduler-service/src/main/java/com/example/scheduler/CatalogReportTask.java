package com.example.scheduler;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CatalogReportTask {

    public static final String LOCK_NAME = "catalogReport";

    private static final Logger log = LoggerFactory.getLogger(CatalogReportTask.class);

    private final BookCountProvider books;
    private final String instanceId;

    public CatalogReportTask(BookCountProvider books, @Value("${scheduler.instance-id}") String instanceId) {
        this.books = books;
        this.instanceId = instanceId;
    }

    @Scheduled(fixedDelayString = "${scheduler.catalog-report.interval}")
    @SchedulerLock(name = LOCK_NAME,
            lockAtMostFor = "${scheduler.catalog-report.lock-at-most-for}",
            lockAtLeastFor = "${scheduler.catalog-report.lock-at-least-for}")
    public void report() {
        log.info("CatalogReportTask executed by instance '{}': {} books in catalog", instanceId, books.countBooks());
    }
}
