package com.example.library.imports;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.library.entity.Book;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogImportSkipListenerTest {

    private final CatalogImportSkipListener listener = new CatalogImportSkipListener();
    private ListAppender<ILoggingEvent> appender;
    private Logger logger;

    @BeforeEach
    void attach() {
        logger = (Logger) LoggerFactory.getLogger(CatalogImportSkipListener.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detach() {
        logger.detachAppender(appender);
    }

    @Test
    void onSkipInRead_parseException_logsLineNumberAndReason() {
        listener.onSkipInRead(new FlatFileParseException("bad", new IllegalArgumentException("cannot parse"), "x,y", 4));

        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        assertThat(event.getFormattedMessage()).contains("row 4").contains("cannot parse").contains("x,y");
    }

    @Test
    void onSkipInProcess_invalidRow_logsLineNumberAndReason() {
        CatalogRow row = new CatalogRow();
        row.setLineNumber(9);

        listener.onSkipInProcess(row, new InvalidCatalogRowException(9, "isbn: invalid"));

        assertThat(appender.list.get(0).getFormattedMessage()).contains("row 9").contains("isbn: invalid");
    }

    @Test
    void onSkipInWrite_logsIsbnAndRootCause() {
        Book book = new Book();
        book.setIsbn("9780306406157");

        listener.onSkipInWrite(book, new DataIntegrityViolationException("outer", new RuntimeException("duplicate key")));

        assertThat(appender.list.get(0).getFormattedMessage()).contains("9780306406157").contains("duplicate key");
    }
}
