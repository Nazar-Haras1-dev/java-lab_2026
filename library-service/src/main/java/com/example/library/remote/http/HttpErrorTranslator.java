package com.example.library.remote.http;

import com.example.library.exception.RemoteDataNotFoundException;
import com.example.library.exception.RemoteServiceUnavailableException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

final class HttpErrorTranslator {

    private HttpErrorTranslator() {
    }

    static RuntimeException translate(RestClientException ex, String what) {
        if (ex instanceof HttpClientErrorException.NotFound) {
            return new RemoteDataNotFoundException("Not found: " + what);
        }
        return new RemoteServiceUnavailableException("Catalog service unavailable while requesting " + what, ex);
    }
}
