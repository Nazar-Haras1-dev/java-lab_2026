package com.example.library.controller;

import com.example.library.audit.BookVersion;
import com.example.library.audit.HistoryService;
import com.example.library.audit.NamedVersion;
import com.example.library.audit.RevisionEntry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/history")
public class HistoryController {

    private final HistoryService history;

    public HistoryController(HistoryService history) {
        this.history = history;
    }

    @GetMapping("/books/{id}")
    public List<RevisionEntry<BookVersion>> book(@PathVariable Long id) {
        return history.bookHistory(id);
    }

    @GetMapping("/categories/{id}")
    public List<RevisionEntry<NamedVersion>> category(@PathVariable Long id) {
        return history.categoryHistory(id);
    }

    @GetMapping("/publishers/{id}")
    public List<RevisionEntry<NamedVersion>> publisher(@PathVariable Long id) {
        return history.publisherHistory(id);
    }
}
