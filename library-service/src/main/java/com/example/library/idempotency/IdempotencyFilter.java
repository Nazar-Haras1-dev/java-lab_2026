package com.example.library.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String KEY_HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotency-Replayed";

    private static final Logger log = LoggerFactory.getLogger(IdempotencyFilter.class);
    private static final String IN_PROGRESS_BODY =
            "{\"status\":409,\"title\":\"Conflict\","
                    + "\"detail\":\"A request with this Idempotency-Key is still being processed\"}";

    private final IdempotencyStore store;
    private final String protectedPath;

    public IdempotencyFilter(IdempotencyStore store, String protectedPath) {
        this.store = store;
        this.protectedPath = protectedPath;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod()) || !protectedPath.equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader(KEY_HEADER);
        String username = currentUsername();
        if (key == null || key.isBlank() || username == null) {
            chain.doFilter(request, response);
            return;
        }

        Optional<StoredResponse> stored = store.findCompleted(username, key);
        if (stored.isPresent()) {
            replay(response, stored.get(), username, key);
            return;
        }
        if (!store.tryClaim(username, key)) {
            Optional<StoredResponse> late = store.findCompleted(username, key);
            if (late.isPresent()) {
                replay(response, late.get(), username, key);
            } else {
                write(response, 409, MediaType.APPLICATION_PROBLEM_JSON_VALUE, null, IN_PROGRESS_BODY);
            }
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        boolean finished = false;
        try {
            chain.doFilter(request, wrapper);
            int status = wrapper.getStatus();
            if (status >= 500) {
                store.release(username, key);
                log.info("Idempotency-Key '{}' of user '{}' not stored: response status {}", key, username, status);
            } else {
                store.complete(username, key, new StoredResponse(status, wrapper.getContentType(),
                        wrapper.getHeader(HttpHeaders.LOCATION),
                        new String(wrapper.getContentAsByteArray(), StandardCharsets.UTF_8)));
                log.info("Idempotency-Key '{}' of user '{}' stored with response status {}", key, username, status);
            }
            finished = true;
        } finally {
            if (!finished) {
                store.release(username, key);
            }
        }
        wrapper.copyBodyToResponse();
    }

    private void replay(HttpServletResponse response, StoredResponse stored, String username, String key)
            throws IOException {
        log.info("Idempotency-Key '{}' of user '{}' replayed with stored status {}", key, username, stored.status());
        response.setHeader(REPLAYED_HEADER, "true");
        write(response, stored.status(), stored.contentType(), stored.location(), stored.body());
    }

    private static void write(HttpServletResponse response, int status, String contentType, String location,
                              String body) throws IOException {
        response.setStatus(status);
        if (contentType != null) {
            response.setContentType(contentType);
        }
        if (location != null) {
            response.setHeader(HttpHeaders.LOCATION, location);
        }
        if (body != null && !body.isEmpty()) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            response.setContentLength(bytes.length);
            response.getOutputStream().write(bytes);
        }
    }

    private static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return authentication.getName();
    }
}
