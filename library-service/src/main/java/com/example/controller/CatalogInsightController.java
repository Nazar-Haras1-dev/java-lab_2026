package com.example.library.controller;

import com.example.library.remote.BookActivityView;
import com.example.library.remote.CatalogSnapshotView;
import com.example.library.service.CatalogInsightService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api")
public class CatalogInsightController {

    private final CatalogInsightService service;

    public CatalogInsightController(CatalogInsightService service) {
        this.service = service;
    }

    @GetMapping("/catalog/snapshots/latest")
    public CatalogSnapshotView latestSnapshot() {
        return service.latestSnapshot();
    }

    @GetMapping("/catalog/snapshots/{date}")
    public CatalogSnapshotView snapshotOn(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.snapshotOn(date);
    }

    @GetMapping("/books/{id}/activity")
    public BookActivityView bookActivity(@PathVariable Long id) {
        return service.bookActivity(id);
    }
}
