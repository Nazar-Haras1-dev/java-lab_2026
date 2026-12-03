package com.example.library.idempotency;

import java.util.Optional;

public interface IdempotencyStore {

    Optional<StoredResponse> findCompleted(String username, String key);

    boolean tryClaim(String username, String key);

    void complete(String username, String key, StoredResponse response);

    void release(String username, String key);
}
