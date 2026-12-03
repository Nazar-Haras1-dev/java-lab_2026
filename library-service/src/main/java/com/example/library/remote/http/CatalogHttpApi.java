package com.example.library.remote.http;

import com.example.library.remote.BookActivityView;
import com.example.library.remote.CatalogSnapshotView;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange("/internal/catalog")
public interface CatalogHttpApi {

    @GetExchange("/snapshots/latest")
    CatalogSnapshotView latest();

    @GetExchange("/snapshots/{date}")
    CatalogSnapshotView onDate(@PathVariable String date);

    @GetExchange("/books/{bookId}/activity")
    BookActivityView activity(@PathVariable long bookId);
}
