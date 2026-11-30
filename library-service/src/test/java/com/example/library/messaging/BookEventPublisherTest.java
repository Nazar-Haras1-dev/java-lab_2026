package com.example.library.messaging;

import com.example.library.event.BookEvent;
import com.example.library.event.BookEventType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class BookEventPublisherTest {

    private AnnotationConfigApplicationContext context;
    private RabbitTemplate rabbitTemplate;
    private TransactionTemplate transaction;

    private final BookEvent event = new BookEvent(UUID.randomUUID(), BookEventType.BOOK_CREATED,
            1L, "Clean Code", "9780132350884", Instant.parse("2026-11-30T10:00:00Z"));

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigApplicationContext(Config.class);
        rabbitTemplate = context.getBean(RabbitTemplate.class);
        transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        clearInvocations(rabbitTemplate);
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void publish_transactionCommitted_sendsEventOnlyAfterCommit() {
        transaction.executeWithoutResult(status -> {
            context.publishEvent(event);
            verifyNoInteractions(rabbitTemplate);
        });

        verify(rabbitTemplate, times(1)).convertAndSend(RabbitConfig.EXCHANGE, "book.created", event);
    }

    @Test
    void publish_transactionRolledBack_sendsNothing() {
        transaction.executeWithoutResult(status -> {
            context.publishEvent(event);
            status.setRollbackOnly();
        });

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void publish_actionThrows_sendsNothing() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            context.publishEvent(event);
            throw new IllegalStateException("failure");
        })).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void publish_brokerUnavailable_doesNotFailCommittedAction() {
        doThrow(new AmqpConnectException(new RuntimeException("down")))
                .when(rabbitTemplate).convertAndSend(RabbitConfig.EXCHANGE, "book.created", event);

        assertThatCode(() -> transaction.executeWithoutResult(status -> context.publishEvent(event)))
                .doesNotThrowAnyException();
    }

    @Configuration
    @EnableTransactionManagement
    static class Config {

        @Bean
        RabbitTemplate rabbitTemplate() {
            return mock(RabbitTemplate.class);
        }

        @Bean
        BookEventPublisher bookEventPublisher(RabbitTemplate rabbitTemplate) {
            return new BookEventPublisher(rabbitTemplate);
        }

        @Bean
        PlatformTransactionManager transactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override
                protected Object doGetTransaction() {
                    return new Object();
                }

                @Override
                protected void doBegin(Object transaction, TransactionDefinition definition) {
                }

                @Override
                protected void doCommit(DefaultTransactionStatus status) {
                }

                @Override
                protected void doRollback(DefaultTransactionStatus status) {
                }
            };
        }
    }
}
