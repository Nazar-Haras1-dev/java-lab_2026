package com.example.library.idempotency;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

class InMemoryIdempotencyStore implements IdempotencyStore {

    private final Map<String, Optional<StoredResponse>> records = new ConcurrentHashMap<>();

    private static String id(String username, String key) {
        return username + "|" + key;
    }

    @Override
    public Optional<StoredResponse> findCompleted(String username, String key) {
        return records.getOrDefault(id(username, key), Optional.empty());
    }

    @Override
    public boolean tryClaim(String username, String key) {
        return records.putIfAbsent(id(username, key), Optional.empty()) == null;
    }

    @Override
    public void complete(String username, String key, StoredResponse response) {
        records.put(id(username, key), Optional.of(response));
    }

    @Override
    public void release(String username, String key) {
        records.remove(id(username, key));
    }

    boolean contains(String username, String key) {
        return records.containsKey(id(username, key));
    }
}
