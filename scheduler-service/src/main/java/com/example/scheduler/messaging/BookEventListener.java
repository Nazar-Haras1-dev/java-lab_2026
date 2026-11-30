package com.example.scheduler.messaging;

import com.example.library.event.BookEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class BookEventListener {

    private static final Logger log = LoggerFactory.getLogger(BookEventListener.class);

    private final BookEventService service;

    public BookEventListener(BookEventService service) {
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.QUEUE)
    public void onBookEvent(BookEvent event) {
        if (service.register(event)) {
            log.info("Registered event {} {} for book {}", event.eventId(), event.type(), event.bookId());
        } else {
            log.info("Duplicate event {} ignored", event.eventId());
        }
    }
}
