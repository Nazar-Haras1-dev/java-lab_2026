package com.example.scheduler.messaging;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/events")
public class BookEventController {

    private final BookEventService service;

    public BookEventController(BookEventService service) {
        this.service = service;
    }

    @GetMapping
    public List<BookEventRecord> events() {
        return service.findAll();
    }
}
