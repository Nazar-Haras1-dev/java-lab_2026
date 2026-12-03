package com.example.library.imports;

import com.example.library.exception.ImportFileNotFoundException;
import com.example.library.exception.InvalidImportFileException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;

public class ImportFileResolver {

    private final Path directory;

    public ImportFileResolver(String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public Path resolve(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new InvalidImportFileException("File name must not be blank");
        }
        if (fileName.contains("/") || fileName.contains("\\") || fileName.contains("..") || fileName.contains("\0")) {
            throw new InvalidImportFileException("File name must not contain path separators or '..'");
        }
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new InvalidImportFileException("Only .csv files can be imported");
        }
        Path resolved;
        try {
            resolved = directory.resolve(fileName).normalize();
        } catch (InvalidPathException ex) {
            throw new InvalidImportFileException("File name is not valid");
        }
        if (!directory.equals(resolved.getParent())) {
            throw new InvalidImportFileException("File must be located directly in the import directory");
        }
        if (!Files.isRegularFile(resolved)) {
            throw new ImportFileNotFoundException("Import file not found: " + fileName);
        }
        try {
            if (!resolved.toRealPath().startsWith(directory.toRealPath())) {
                throw new InvalidImportFileException("File must be located directly in the import directory");
            }
        } catch (IOException ex) {
            throw new ImportFileNotFoundException("Import file not found: " + fileName);
        }
        return resolved;
    }
}
