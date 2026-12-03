package com.example.scheduler.lookup;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

@RestController
@RequestMapping("/internal/catalog")
public class InternalCatalogController {

    private final CatalogLookupService service;

    public InternalCatalogController(CatalogLookupService service) {
        this.service = service;
    }

    @GetMapping("/snapshots/latest")
    public SnapshotView latest() {
        return service.latestSnapshot()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No snapshots yet"));
    }

    @GetMapping("/snapshots/{date}")
    public SnapshotView onDate(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.snapshotOn(date)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No snapshot for " + date));
    }

    @GetMapping("/books/{bookId}/activity")
    public BookActivity activity(@PathVariable long bookId) {
        return service.activityOf(bookId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No events for book " + bookId));
    }
}
