package com.example.library.remote.http;

import com.example.library.remote.CatalogSnapshotLookup;
import com.example.library.remote.CatalogSnapshotView;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;

public class HttpCatalogSnapshotLookup implements CatalogSnapshotLookup {

    private final CatalogHttpApi api;

    public HttpCatalogSnapshotLookup(CatalogHttpApi api) {
        this.api = api;
    }

    @Override
    public CatalogSnapshotView latest() {
        try {
            return api.latest();
        } catch (RestClientException ex) {
            throw HttpErrorTranslator.translate(ex, "latest snapshot");
        }
    }

    @Override
    public CatalogSnapshotView onDate(LocalDate date) {
        try {
            return api.onDate(date.toString());
        } catch (RestClientException ex) {
            throw HttpErrorTranslator.translate(ex, "snapshot for " + date);
        }
    }
}
