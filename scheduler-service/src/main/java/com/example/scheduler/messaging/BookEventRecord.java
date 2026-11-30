package com.example.scheduler.messaging;

import com.example.library.event.BookEvent;
import com.example.library.event.BookEventType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "book_event_log")
public class BookEventRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30)
    private BookEventType type;

    @Column(name = "book_id", nullable = false)
    private Long bookId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 20)
    private String isbn;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    protected BookEventRecord() {
    }

    public BookEventRecord(BookEvent event, Instant receivedAt) {
        this.eventId = event.eventId();
        this.type = event.type();
        this.bookId = event.bookId();
        this.title = event.title();
        this.isbn = event.isbn();
        this.occurredAt = event.occurredAt();
        this.receivedAt = receivedAt;
    }

    public Long getId() { return id; }
    public UUID getEventId() { return eventId; }
    public BookEventType getType() { return type; }
    public Long getBookId() { return bookId; }
    public String getTitle() { return title; }
    public String getIsbn() { return isbn; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getReceivedAt() { return receivedAt; }
}
