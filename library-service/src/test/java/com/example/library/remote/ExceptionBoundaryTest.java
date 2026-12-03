package com.example.library.remote;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ExceptionBoundaryTest {

    private static final List<String> TRANSPORT_TYPES = List.of(
            "RestClientException", "FeignException", "StatusRuntimeException", "StatusException", "io.grpc");

    private static List<Path> sourcesOutsideAdapters() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src", "main", "java"))) {
            return files.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> !path.toString().replace('\\', '/').contains("/remote/http/"))
                    .filter(path -> !path.toString().replace('\\', '/').contains("/remote/grpc/"))
                    .toList();
        }
    }

    @Test
    void sources_outsideAdapterPackages_doNotReferenceTransportExceptions() throws IOException {
        List<Path> sources = sourcesOutsideAdapters();

        assertThat(sources).isNotEmpty();
        for (Path source : sources) {
            String content = Files.readString(source);
            for (String type : TRANSPORT_TYPES) {
                assertThat(content).as(source + " must not reference " + type).doesNotContain(type);
            }
        }
    }
}
