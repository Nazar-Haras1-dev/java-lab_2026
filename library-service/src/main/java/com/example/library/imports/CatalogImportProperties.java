package com.example.library.imports;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "catalog.import")
public record CatalogImportProperties(String directory, int chunkSize, int skipLimit, Pool pool) {

    public record Pool(int corePoolSize, int maxPoolSize, int queueCapacity) {
    }
}
