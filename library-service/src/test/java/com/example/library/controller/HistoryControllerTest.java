package com.example.library.controller;

import com.example.library.audit.BookVersion;
import com.example.library.audit.HistoryService;
import com.example.library.audit.NamedVersion;
import com.example.library.audit.RevisionEntry;
import com.example.library.exception.RestExceptionHandler;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class HistoryControllerTest {

    @Mock
    private HistoryService history;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter(
                JsonMapper.builder().findAndAddModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build());
        mockMvc = MockMvcBuilders.standaloneSetup(new HistoryController(history))
                .setControllerAdvice(new RestExceptionHandler())
                .setMessageConverters(converter)
                .build();
    }

    @Test
    void book_returnsRevisionsWithAuthorTimeAndState() throws Exception {
        when(history.bookHistory(1L)).thenReturn(List.of(
                new RevisionEntry<>(1, "ADD", Instant.parse("2026-12-01T10:00:00Z"), "alice",
                        new BookVersion(1L, "T", "A", "9780306406157", 2001, 3L, 4L)),
                new RevisionEntry<>(2, "MOD", Instant.parse("2026-12-02T10:00:00Z"), "batch:catalogImport",
                        new BookVersion(1L, "T2", "A", "9780306406157", 2001, 3L, 4L))));

        mockMvc.perform(get("/api/admin/history/books/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].revision").value(1))
                .andExpect(jsonPath("$[0].type").value("ADD"))
                .andExpect(jsonPath("$[0].changedBy").value("alice"))
                .andExpect(jsonPath("$[0].changedAt").value("2026-12-01T10:00:00Z"))
                .andExpect(jsonPath("$[1].changedBy").value("batch:catalogImport"))
                .andExpect(jsonPath("$[1].state.title").value("T2"));
    }

    @Test
    void category_returnsNamedVersions() throws Exception {
        when(history.categoryHistory(3L)).thenReturn(List.of(
                new RevisionEntry<>(5, "ADD", Instant.parse("2026-12-01T10:00:00Z"), "alice", new NamedVersion(3L, "Science"))));

        mockMvc.perform(get("/api/admin/history/categories/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state.name").value("Science"));
    }

    @Test
    void publisher_returnsNamedVersions() throws Exception {
        when(history.publisherHistory(4L)).thenReturn(List.of(
                new RevisionEntry<>(6, "ADD", Instant.parse("2026-12-01T10:00:00Z"), "alice", new NamedVersion(4L, "Acme"))));

        mockMvc.perform(get("/api/admin/history/publishers/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state.name").value("Acme"));
    }
}
