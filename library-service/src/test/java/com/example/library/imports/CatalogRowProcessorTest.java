package com.example.library.imports;

import com.example.library.entity.Book;
import com.example.library.entity.Category;
import com.example.library.entity.Publisher;
import com.example.library.repository.BookRepository;
import com.example.library.repository.CategoryRepository;
import com.example.library.repository.PublisherRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogRowProcessorTest {

    private static final String ISBN = "9780306406157";

    @Mock
    private BookRepository books;
    @Mock
    private CategoryRepository categories;
    @Mock
    private PublisherRepository publishers;

    private CatalogRowProcessor processor;
    private Category category;
    private Publisher publisher;

    @BeforeEach
    void setUp() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        processor = new CatalogRowProcessor(books, categories, publishers, validator);
        category = new Category("Science");
        ReflectionTestUtils.setField(category, "id", 1L);
        publisher = new Publisher("Acme");
        ReflectionTestUtils.setField(publisher, "id", 2L);
        lenient().when(categories.findByName("Science")).thenReturn(Optional.of(category));
        lenient().when(publishers.findByName("Acme")).thenReturn(Optional.of(publisher));
        lenient().when(books.findByIsbn(any())).thenReturn(Optional.empty());
    }

    private static CatalogRow row(int line, String isbn) {
        CatalogRow row = new CatalogRow();
        row.setLineNumber(line);
        row.setIsbn(isbn);
        row.setTitle("Title");
        row.setAuthor("Author");
        row.setPublishedYear(2001);
        row.setCategory("Science");
        row.setPublisher("Acme");
        row.setCopies(5);
        return row;
    }

    private Book existing() {
        Book book = new Book();
        book.setIsbn(ISBN);
        book.setTitle("Title");
        book.setAuthor("Author");
        book.setPublishedYear(2001);
        book.setCategory(category);
        book.setPublisher(publisher);
        book.setCopies(5);
        return book;
    }

    @Test
    void process_unknownIsbn_createsNewBook() {
        Book result = processor.process(row(2, ISBN));

        assertThat(result.getIsbn()).isEqualTo(ISBN);
        assertThat(result.getTitle()).isEqualTo("Title");
        assertThat(result.getCategory()).isSameAs(category);
        assertThat(result.getPublisher()).isSameAs(publisher);
        assertThat(result.getCopies()).isEqualTo(5);
    }

    @Test
    void process_existingBookWithChanges_updatesAndReturnsIt() {
        Book book = existing();
        book.setTitle("Old");
        when(books.findByIsbn(ISBN)).thenReturn(Optional.of(book));

        Book result = processor.process(row(2, ISBN));

        assertThat(result).isSameAs(book);
        assertThat(result.getTitle()).isEqualTo("Title");
    }

    @Test
    void process_existingBookCopiesChanged_updatesAndReturnsIt() {
        Book book = existing();
        book.setCopies(1);
        when(books.findByIsbn(ISBN)).thenReturn(Optional.of(book));

        assertThat(processor.process(row(2, ISBN))).isSameAs(book);
        assertThat(book.getCopies()).isEqualTo(5);
    }

    @Test
    void process_existingBookUnchanged_returnsNullSoItemIsFiltered() {
        when(books.findByIsbn(ISBN)).thenReturn(Optional.of(existing()));

        assertThat(processor.process(row(2, ISBN))).isNull();
    }

    @Test
    void process_unknownCategory_createsIt() {
        when(categories.findByName("New")).thenReturn(Optional.empty());
        when(categories.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));
        CatalogRow row = row(2, ISBN);
        row.setCategory("New");

        Book result = processor.process(row);

        assertThat(result.getCategory().getName()).isEqualTo("New");
        verify(categories).save(any(Category.class));
    }

    @Test
    void process_unknownPublisher_createsIt() {
        when(publishers.findByName("Fresh")).thenReturn(Optional.empty());
        when(publishers.save(any(Publisher.class))).thenAnswer(inv -> inv.getArgument(0));
        CatalogRow row = row(2, ISBN);
        row.setPublisher("Fresh");

        Book result = processor.process(row);

        assertThat(result.getPublisher().getName()).isEqualTo("Fresh");
        verify(publishers).save(any(Publisher.class));
    }

    @Test
    void process_invalidIsbn_throwsWithLineNumber() {
        assertThatThrownBy(() -> processor.process(row(7, "1234567890123")))
                .isInstanceOfSatisfying(InvalidCatalogRowException.class, ex -> {
                    assertThat(ex.getLineNumber()).isEqualTo(7);
                    assertThat(ex.getMessage()).contains("isbn");
                });
    }

    @Test
    void process_blankTitle_throws() {
        CatalogRow row = row(3, ISBN);
        row.setTitle(" ");

        assertThatThrownBy(() -> processor.process(row)).isInstanceOf(InvalidCatalogRowException.class);
    }

    @Test
    void process_blankCategory_throws() {
        CatalogRow row = row(3, ISBN);
        row.setCategory(" ");

        assertThatThrownBy(() -> processor.process(row))
                .isInstanceOf(InvalidCatalogRowException.class)
                .hasMessageContaining("category");
    }

    @Test
    void process_blankPublisher_throws() {
        CatalogRow row = row(3, ISBN);
        row.setPublisher(null);

        assertThatThrownBy(() -> processor.process(row))
                .isInstanceOf(InvalidCatalogRowException.class)
                .hasMessageContaining("publisher");
    }

    @Test
    void process_negativeCopies_throws() {
        CatalogRow row = row(3, ISBN);
        row.setCopies(-1);

        assertThatThrownBy(() -> processor.process(row))
                .isInstanceOf(InvalidCatalogRowException.class)
                .hasMessageContaining("copies");
    }

    @Test
    void process_missingCopies_throws() {
        CatalogRow row = row(3, ISBN);
        row.setCopies(null);

        assertThatThrownBy(() -> processor.process(row)).isInstanceOf(InvalidCatalogRowException.class);
    }

    @Test
    void process_sameIsbnOnAnotherLine_throwsMentioningFirstLine() {
        processor.process(row(2, ISBN));

        assertThatThrownBy(() -> processor.process(row(5, ISBN)))
                .isInstanceOf(InvalidCatalogRowException.class)
                .hasMessageContaining("line 2");
    }

    @Test
    void process_sameRowProcessedAgain_isNotTreatedAsDuplicate() {
        CatalogRow row = row(2, ISBN);
        processor.process(row);

        assertThat(processor.process(row)).isNotNull();
    }
}
