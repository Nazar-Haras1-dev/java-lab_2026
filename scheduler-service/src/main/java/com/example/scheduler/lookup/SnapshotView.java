package com.example.scheduler.lookup;

import java.time.LocalDate;

public record SnapshotView(LocalDate snapshotDate, long bookCount, String source) {
}
