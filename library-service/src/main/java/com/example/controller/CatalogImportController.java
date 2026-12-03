package com.example.library.controller;

import com.example.library.annotation.CurrentUsername;
import com.example.library.imports.CatalogImportRequest;
import com.example.library.imports.CatalogImportService;
import com.example.library.imports.ImportStarted;
import com.example.library.imports.ImportStatus;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/admin/imports")
public class CatalogImportController {

    private final CatalogImportService service;

    public CatalogImportController(CatalogImportService service) {
        this.service = service;
    }

    @PostMapping("/catalog")
    public ResponseEntity<ImportStarted> start(@Valid @RequestBody CatalogImportRequest request,
                                               @CurrentUsername String username) {
        long executionId = service.start(request.file(), request.rerun(), username);
        return ResponseEntity.accepted()
                .location(URI.create("/api/admin/imports/" + executionId))
                .body(new ImportStarted(executionId));
    }

    @GetMapping("/{executionId}")
    public ImportStatus status(@PathVariable long executionId) {
        return service.status(executionId);
    }
}
