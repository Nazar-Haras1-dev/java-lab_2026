package com.example.library.controller;

import com.example.library.exception.RemoteCircuitOpenException;
import com.example.library.exception.RemoteDataNotFoundException;
import com.example.library.exception.RemoteServiceUnavailableException;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.exception.RestExceptionHandler;
import com.example.library.remote.BookActivityView;
import com.example.library.remote.CatalogSnapshotView;
import com.example.library.service.CatalogInsightService;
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

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CatalogInsightControllerTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Mock
    private CatalogInsightService service;
    @InjectMocks
    private CatalogInsightController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter(
                JsonMapper.builder().findAndAddModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build());
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new RestExceptionHandler())
                .setMessageConverters(converter)
                .build();
    }

    @Test
    void latestSnapshot_serviceAnswers_returns200WithBody() throws Exception {
        when(service.latestSnapshot()).thenReturn(new CatalogSnapshotView(DAY, 12, "scheduled"));

        mockMvc.perform(get("/api/catalog/snapshots/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshotDate").value("2026-12-01"))
                .andExpect(jsonPath("$.bookCount").value(12));
    }

    @Test
    void snapshotOn_serviceAnswers_returns200WithBody() throws Exception {
        when(service.snapshotOn(DAY)).thenReturn(new CatalogSnapshotView(DAY, 3, "catch-up"));

        mockMvc.perform(get("/api/catalog/snapshots/2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("catch-up"));
    }

    @Test
    void snapshotOn_malformedDate_returns400() throws Exception {
        mockMvc.perform(get("/api/catalog/snapshots/yesterday")).andExpect(status().isBadRequest());
    }

    @Test
    void bookActivity_serviceAnswers_returns200WithBody() throws Exception {
        when(service.bookActivity(7L)).thenReturn(
                new BookActivityView(7, 2, "BOOK_UPDATED", Instant.parse("2026-12-02T10:00:00Z")));

        mockMvc.perform(get("/api/books/7/activity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventCount").value(2))
                .andExpect(jsonPath("$.lastEventType").value("BOOK_UPDATED"));
    }

    @Test
    void bookActivity_unknownLocalBook_returns404() throws Exception {
        when(service.bookActivity(9L)).thenThrow(new ResourceNotFoundException("Book with id 9 not found"));

        mockMvc.perform(get("/api/books/9/activity")).andExpect(status().isNotFound());
    }

    @Test
    void bookActivity_remoteDataMissing_returns404() throws Exception {
        when(service.bookActivity(8L)).thenThrow(new RemoteDataNotFoundException("Not found: activity of book 8"));

        mockMvc.perform(get("/api/books/8/activity"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Not found: activity of book 8"));
    }

    @Test
    void latestSnapshot_remoteServiceDown_returns503() throws Exception {
        when(service.latestSnapshot()).thenThrow(new RemoteServiceUnavailableException("down", new RuntimeException()));

        mockMvc.perform(get("/api/catalog/snapshots/latest")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void latestSnapshot_circuitOpen_returns503WithReason() throws Exception {
        when(service.latestSnapshot()).thenThrow(new RemoteCircuitOpenException("circuit breaker is open", null));

        mockMvc.perform(get("/api/catalog/snapshots/latest"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("circuit breaker is open"));
    }
}
