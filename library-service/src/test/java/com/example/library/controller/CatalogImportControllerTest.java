package com.example.library.controller;

import com.example.library.exception.ImportConflictException;
import com.example.library.exception.ImportExecutionNotFoundException;
import com.example.library.exception.InvalidImportFileException;
import com.example.library.exception.RestExceptionHandler;
import com.example.library.imports.CatalogImportService;
import com.example.library.imports.ImportStatus;
import com.example.library.resolver.CurrentUsernameArgumentResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CatalogImportControllerTest {

    @Mock
    private CatalogImportService service;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CatalogImportController(service))
                .setControllerAdvice(new RestExceptionHandler())
                .setCustomArgumentResolvers(new CurrentUsernameArgumentResolver())
                .build();
    }

    @Test
    void start_validRequest_returns202WithExecutionIdAndLocation() throws Exception {
        when(service.start(eq("books.csv"), eq(false), any())).thenReturn(7L);

        mockMvc.perform(post("/api/admin/imports/catalog").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"file\":\"books.csv\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/api/admin/imports/7"))
                .andExpect(jsonPath("$.executionId").value(7));
    }

    @Test
    void start_rerunTrue_passesFlagToService() throws Exception {
        when(service.start(eq("books.csv"), eq(true), any())).thenReturn(8L);

        mockMvc.perform(post("/api/admin/imports/catalog").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"file\":\"books.csv\",\"rerun\":true}"))
                .andExpect(status().isAccepted());

        verify(service).start(eq("books.csv"), eq(true), any());
    }

    @Test
    void start_blankFile_returns400() throws Exception {
        mockMvc.perform(post("/api/admin/imports/catalog").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"file\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void start_invalidFileName_returns400() throws Exception {
        when(service.start(any(), anyBoolean(), any())).thenThrow(new InvalidImportFileException("bad name"));

        mockMvc.perform(post("/api/admin/imports/catalog").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"file\":\"../x.csv\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("bad name"));
    }

    @Test
    void start_alreadyImported_returns409() throws Exception {
        when(service.start(any(), anyBoolean(), any())).thenThrow(new ImportConflictException("already imported"));

        mockMvc.perform(post("/api/admin/imports/catalog").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"file\":\"books.csv\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("already imported"));
    }

    @Test
    void status_knownExecution_returnsCounters() throws Exception {
        when(service.status(7L)).thenReturn(new ImportStatus(7L, "books.csv", "COMPLETED", "COMPLETED",
                10, 6, 2, 2, 3, 1, "s", "e"));

        mockMvc.perform(get("/api/admin/imports/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(10))
                .andExpect(jsonPath("$.write").value(6))
                .andExpect(jsonPath("$.filter").value(2))
                .andExpect(jsonPath("$.skip").value(2))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void status_unknownExecution_returns404() throws Exception {
        when(service.status(99L)).thenThrow(new ImportExecutionNotFoundException("not found"));

        mockMvc.perform(get("/api/admin/imports/99")).andExpect(status().isNotFound());
    }
}
