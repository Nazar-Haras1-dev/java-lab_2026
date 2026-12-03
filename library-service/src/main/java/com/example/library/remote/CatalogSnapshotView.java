package com.example.library.remote;

import java.time.LocalDate;

public record CatalogSnapshotView(LocalDate snapshotDate, long bookCount, String source) {
}
