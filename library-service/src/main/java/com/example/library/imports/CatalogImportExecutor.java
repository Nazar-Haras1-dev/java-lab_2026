package com.example.library.imports;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

public class CatalogImportExecutor implements DisposableBean {

    private final ThreadPoolTaskExecutor executor;

    public CatalogImportExecutor(CatalogImportProperties.Pool pool) {
        executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(pool.corePoolSize());
        executor.setMaxPoolSize(pool.maxPoolSize());
        executor.setQueueCapacity(pool.queueCapacity());
        executor.setThreadNamePrefix("catalog-import-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
    }

    public ThreadPoolTaskExecutor executor() {
        return executor;
    }

    @Override
    public void destroy() {
        executor.shutdown();
    }
}
