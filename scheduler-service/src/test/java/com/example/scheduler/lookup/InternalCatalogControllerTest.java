package com.example.scheduler.lookup;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InternalCatalogControllerTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Mock
    private CatalogLookupService service;
    @InjectMocks
    private InternalCatalogController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter(
                JsonMapper.builder().findAndAddModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build());
        mockMvc = MockMvcBuilders.standaloneSetup(controller).setMessageConverters(converter).build();
    }

    @Test
    void latest_snapshotExists_returns200WithBody() throws Exception {
        when(service.latestSnapshot()).thenReturn(Optional.of(new SnapshotView(DAY, 12, "scheduled")));

        mockMvc.perform(get("/internal/catalog/snapshots/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshotDate").value("2026-12-01"))
                .andExpect(jsonPath("$.bookCount").value(12))
                .andExpect(jsonPath("$.source").value("scheduled"));
    }

    @Test
    void latest_noSnapshots_returns404() throws Exception {
        when(service.latestSnapshot()).thenReturn(Optional.empty());

        mockMvc.perform(get("/internal/catalog/snapshots/latest")).andExpect(status().isNotFound());
    }

    @Test
    void onDate_snapshotExists_returns200WithBody() throws Exception {
        when(service.snapshotOn(DAY)).thenReturn(Optional.of(new SnapshotView(DAY, 3, "catch-up")));

        mockMvc.perform(get("/internal/catalog/snapshots/2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookCount").value(3))
                .andExpect(jsonPath("$.source").value("catch-up"));
    }

    @Test
    void onDate_dateMissing_returns404() throws Exception {
        when(service.snapshotOn(DAY)).thenReturn(Optional.empty());

        mockMvc.perform(get("/internal/catalog/snapshots/2026-12-01")).andExpect(status().isNotFound());
    }

    @Test
    void onDate_malformedDate_returns400() throws Exception {
        mockMvc.perform(get("/internal/catalog/snapshots/yesterday")).andExpect(status().isBadRequest());
    }

    @Test
    void activity_bookHasEvents_returns200WithBody() throws Exception {
        when(service.activityOf(7L)).thenReturn(Optional.of(
                new BookActivity(7L, 2, "BOOK_UPDATED", Instant.parse("2026-12-02T10:00:00Z"))));

        mockMvc.perform(get("/internal/catalog/books/7/activity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookId").value(7))
                .andExpect(jsonPath("$.eventCount").value(2))
                .andExpect(jsonPath("$.lastEventType").value("BOOK_UPDATED"))
                .andExpect(jsonPath("$.lastEventAt").value("2026-12-02T10:00:00Z"));
    }

    @Test
    void activity_bookHasNoEvents_returns404() throws Exception {
        when(service.activityOf(8L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/internal/catalog/books/8/activity")).andExpect(status().isNotFound());
    }
}
