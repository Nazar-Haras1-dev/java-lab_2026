package com.example.library.imports;

import org.junit.jupiter.api.Test;
import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.core.io.ByteArrayResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogRowReaderTest {

    private static final String HEADER = "isbn,title,author,publishedYear,category,publisher,copies\n";

    private static FlatFileItemReader<CatalogRow> open(String content) {
        FlatFileItemReader<CatalogRow> reader = CatalogRowReader.create(new ByteArrayResource(content.getBytes()));
        reader.open(new ExecutionContext());
        return reader;
    }

    @Test
    void read_validRow_mapsAllColumnsAndLineNumber() throws Exception {
        FlatFileItemReader<CatalogRow> reader = open(HEADER + "9780306406157,Title,Author,2001,Science,Acme,5\n");

        CatalogRow row = reader.read();

        assertThat(row.getIsbn()).isEqualTo("9780306406157");
        assertThat(row.getTitle()).isEqualTo("Title");
        assertThat(row.getAuthor()).isEqualTo("Author");
        assertThat(row.getPublishedYear()).isEqualTo(2001);
        assertThat(row.getCategory()).isEqualTo("Science");
        assertThat(row.getPublisher()).isEqualTo("Acme");
        assertThat(row.getCopies()).isEqualTo(5);
        assertThat(row.getLineNumber()).isEqualTo(2);
    }

    @Test
    void read_severalRows_lineNumbersFollowFile() throws Exception {
        FlatFileItemReader<CatalogRow> reader = open(HEADER
                + "9780306406157,A,B,2001,C,D,1\n9780306406157,A,B,2001,C,D,1\n9780306406157,A,B,2001,C,D,1\n");

        assertThat(reader.read().getLineNumber()).isEqualTo(2);
        assertThat(reader.read().getLineNumber()).isEqualTo(3);
        assertThat(reader.read().getLineNumber()).isEqualTo(4);
        assertThat(reader.read()).isNull();
    }

    @Test
    void read_wrongColumnCount_throwsParseExceptionWithLineNumber() throws Exception {
        FlatFileItemReader<CatalogRow> reader = open(HEADER + "9780306406157,OnlyTwo\n");

        assertThatThrownBy(reader::read)
                .isInstanceOfSatisfying(FlatFileParseException.class, ex -> assertThat(ex.getLineNumber()).isEqualTo(2));
    }

    @Test
    void read_nonNumericYear_throwsParseException() throws Exception {
        FlatFileItemReader<CatalogRow> reader = open(HEADER + "9780306406157,A,B,abcd,C,D,1\n");

        assertThatThrownBy(reader::read).isInstanceOf(FlatFileParseException.class);
    }

    @Test
    void read_headerOnly_returnsNull() throws Exception {
        assertThat(open(HEADER).read()).isNull();
    }
}
