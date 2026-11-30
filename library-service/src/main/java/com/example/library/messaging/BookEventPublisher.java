package com.example.library.messaging;

import com.example.library.event.BookEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Locale;

@Component
public class BookEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(BookEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public BookEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(BookEvent event) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey(event), event);
            log.info("Published event {} {} for book {}", event.eventId(), event.type(), event.bookId());
        } catch (AmqpException ex) {
            log.error("Event {} {} for book {} was not published", event.eventId(), event.type(), event.bookId(), ex);
        }
    }

    static String routingKey(BookEvent event) {
        return event.type().name().toLowerCase(Locale.ROOT).replace('_', '.');
    }
}
