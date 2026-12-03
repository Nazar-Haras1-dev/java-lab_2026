package com.example.library.imports;

import com.example.library.exception.ImportFileNotFoundException;
import com.example.library.exception.InvalidImportFileException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImportFileResolverTest {

    @TempDir
    Path directory;

    private ImportFileResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new ImportFileResolver(directory.toString());
    }

    @Test
    void resolve_existingCsv_returnsPathInsideDirectory() throws Exception {
        Path file = Files.writeString(directory.resolve("books.csv"), "x");

        assertThat(resolver.resolve("books.csv")).isEqualTo(file.toAbsolutePath().normalize());
    }

    @ParameterizedTest
    @ValueSource(strings = {"../secret.csv", "..\\secret.csv", "a/b.csv", "/etc/passwd.csv", "..", "sub\\x.csv",
            "C:\\x.csv", "a..b.csv"})
    void resolve_traversalOrSeparators_isRejected(String name) {
        assertThatThrownBy(() -> resolver.resolve(name)).isInstanceOf(InvalidImportFileException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void resolve_blankName_isRejected(String name) {
        assertThatThrownBy(() -> resolver.resolve(name)).isInstanceOf(InvalidImportFileException.class);
    }

    @Test
    void resolve_nullName_isRejected() {
        assertThatThrownBy(() -> resolver.resolve(null)).isInstanceOf(InvalidImportFileException.class);
    }

    @Test
    void resolve_nonCsvExtension_isRejected() throws Exception {
        Files.writeString(directory.resolve("books.txt"), "x");

        assertThatThrownBy(() -> resolver.resolve("books.txt")).isInstanceOf(InvalidImportFileException.class);
    }

    @Test
    void resolve_missingFile_throwsNotFound() {
        assertThatThrownBy(() -> resolver.resolve("missing.csv")).isInstanceOf(ImportFileNotFoundException.class);
    }

    @Test
    void resolve_directoryNamedLikeCsv_throwsNotFound() throws Exception {
        Files.createDirectory(directory.resolve("folder.csv"));

        assertThatThrownBy(() -> resolver.resolve("folder.csv")).isInstanceOf(ImportFileNotFoundException.class);
    }

    @Test
    void resolve_symlinkPointingOutside_isRejected() throws Exception {
        Path outside = Files.createTempFile("outside", ".csv");
        try {
            Files.createSymbolicLink(directory.resolve("link.csv"), outside);
        } catch (UnsupportedOperationException | java.io.IOException ex) {
            return;
        }

        assertThatThrownBy(() -> resolver.resolve("link.csv")).isInstanceOf(InvalidImportFileException.class);
        Files.deleteIfExists(outside);
    }
}
