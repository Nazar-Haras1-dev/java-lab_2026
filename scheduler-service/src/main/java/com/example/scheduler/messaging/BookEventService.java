package com.example.scheduler.messaging;

import com.example.library.event.BookEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class BookEventService {

    private final BookEventRecordRepository records;
    private final Clock clock;

    public BookEventService(BookEventRecordRepository records, Clock clock) {
        this.records = records;
        this.clock = clock;
    }

    @Transactional
    public boolean register(BookEvent event) {
        if (event.eventId() == null || event.type() == null) {
            throw new IllegalArgumentException("eventId and type are required");
        }
        if (records.existsByEventId(event.eventId())) {
            return false;
        }
        records.save(new BookEventRecord(event, Instant.now(clock)));
        return true;
    }

    public List<BookEventRecord> findAll() {
        return records.findAllByOrderByIdDesc();
    }
}
