package com.example.library.imports;

import jakarta.validation.constraints.NotBlank;

public record CatalogImportRequest(@NotBlank String file, boolean rerun) {
}
