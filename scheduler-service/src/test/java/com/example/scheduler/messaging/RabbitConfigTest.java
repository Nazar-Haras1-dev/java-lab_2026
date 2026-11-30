package com.example.scheduler.messaging;

import com.example.library.event.BookEvent;
import com.example.library.event.BookEventType;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitConfigTest {

    private final RabbitConfig config = new RabbitConfig();

    @Test
    void bookEventsQueue_declaration_isDurableWithDeadLetterExchange() {
        assertThat(config.bookEventsQueue().isDurable()).isTrue();
        assertThat(config.bookEventsQueue().getArguments())
                .containsEntry("x-dead-letter-exchange", RabbitConfig.DEAD_LETTER_EXCHANGE)
                .containsEntry("x-dead-letter-routing-key", RabbitConfig.DEAD_LETTER_QUEUE);
        assertThat(config.bookEventsExchange().isDurable()).isTrue();
    }

    @Test
    void messageConverter_bookEvent_survivesRoundTripAsPersistentMessage() {
        MessageConverter converter = config.messageConverter();
        BookEvent event = new BookEvent(UUID.randomUUID(), BookEventType.BOOK_UPDATED,
                1L, "Clean Code", "9780132350884", Instant.parse("2026-11-30T10:00:00Z"));

        Message message = converter.toMessage(event, new MessageProperties());

        assertThat(message.getMessageProperties().getDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(converter.fromMessage(message)).isEqualTo(event);
    }
}
