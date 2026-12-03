package com.example.library.remote;

import java.time.LocalDate;

public interface CatalogSnapshotLookup {

    CatalogSnapshotView latest();

    CatalogSnapshotView onDate(LocalDate date);
}
