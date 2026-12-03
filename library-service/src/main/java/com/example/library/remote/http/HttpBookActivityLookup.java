package com.example.library.remote.http;

import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.BookActivityView;
import org.springframework.web.client.RestClientException;

public class HttpBookActivityLookup implements BookActivityLookup {

    private final CatalogHttpApi api;

    public HttpBookActivityLookup(CatalogHttpApi api) {
        this.api = api;
    }

    @Override
    public BookActivityView activityOf(long bookId) {
        try {
            return api.activity(bookId);
        } catch (RestClientException ex) {
            throw HttpErrorTranslator.translate(ex, "activity of book " + bookId);
        }
    }
}
