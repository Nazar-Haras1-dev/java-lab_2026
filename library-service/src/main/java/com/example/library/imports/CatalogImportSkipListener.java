package com.example.library.imports;

import com.example.library.entity.Book;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.item.file.FlatFileParseException;

public class CatalogImportSkipListener implements SkipListener<CatalogRow, Book> {

    private static final Logger log = LoggerFactory.getLogger(CatalogImportSkipListener.class);

    @Override
    public void onSkipInRead(Throwable throwable) {
        if (throwable instanceof FlatFileParseException parseException) {
            log.warn("Import skipped row {} while reading: {} (input: {})",
                    parseException.getLineNumber(), reason(parseException), parseException.getInput());
        } else {
            log.warn("Import skipped a row while reading: {}", reason(throwable));
        }
    }

    @Override
    public void onSkipInProcess(CatalogRow item, Throwable throwable) {
        log.warn("Import skipped row {} while processing: {}", item.getLineNumber(), reason(throwable));
    }

    @Override
    public void onSkipInWrite(Book item, Throwable throwable) {
        log.warn("Import skipped book with ISBN {} while writing: {}", item.getIsbn(), reason(throwable));
    }

    static String reason(Throwable throwable) {
        if (throwable instanceof InvalidCatalogRowException) {
            return throwable.getMessage();
        }
        Throwable root = throwable;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage();
    }
}
