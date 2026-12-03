package com.example.library.idempotency;

public record StoredResponse(int status, String contentType, String location, String body) {
}
