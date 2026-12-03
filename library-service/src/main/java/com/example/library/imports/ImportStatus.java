package com.example.library.imports;

public record ImportStatus(long executionId, String file, String status, String exitCode, long read, long write,
                           long filter, long skip, long commits, long rollbacks, String startedAt, String finishedAt) {
}
