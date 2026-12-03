package com.example.library.imports;

import com.example.library.dto.BookDto;
import com.example.library.entity.Book;
import com.example.library.entity.Category;
import com.example.library.entity.Publisher;
import com.example.library.repository.BookRepository;
import com.example.library.repository.CategoryRepository;
import com.example.library.repository.PublisherRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.batch.item.ItemProcessor;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class CatalogRowProcessor implements ItemProcessor<CatalogRow, Book> {

    private final BookRepository books;
    private final CategoryRepository categories;
    private final PublisherRepository publishers;
    private final Validator validator;
    private final Map<String, Integer> linesByIsbn = new HashMap<>();

    public CatalogRowProcessor(BookRepository books, CategoryRepository categories, PublisherRepository publishers,
                               Validator validator) {
        this.books = books;
        this.categories = categories;
        this.publishers = publishers;
        this.validator = validator;
    }

    @Override
    public Book process(CatalogRow row) {
        validate(row);
        String isbn = row.getIsbn().trim();
        rejectDuplicateInFile(row, isbn);

        Category category = findOrCreateCategory(row.getCategory().trim());
        Publisher publisher = findOrCreatePublisher(row.getPublisher().trim());

        Optional<Book> existing = books.findByIsbn(isbn);
        if (existing.isEmpty()) {
            Book created = new Book();
            created.setIsbn(isbn);
            apply(row, category, publisher, created);
            return created;
        }
        Book book = existing.get();
        return apply(row, category, publisher, book) ? book : null;
    }

    private void validate(CatalogRow row) {
        BookDto dto = new BookDto();
        dto.setIsbn(row.getIsbn());
        dto.setTitle(row.getTitle());
        dto.setAuthor(row.getAuthor());
        dto.setPublishedYear(row.getPublishedYear());
        Set<ConstraintViolation<BookDto>> violations = validator.validate(dto);
        if (!violations.isEmpty()) {
            String reason = violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw new InvalidCatalogRowException(row.getLineNumber(), reason);
        }
        if (isBlank(row.getCategory())) {
            throw new InvalidCatalogRowException(row.getLineNumber(), "category: must not be blank");
        }
        if (isBlank(row.getPublisher())) {
            throw new InvalidCatalogRowException(row.getLineNumber(), "publisher: must not be blank");
        }
        if (row.getCopies() == null || row.getCopies() < 0) {
            throw new InvalidCatalogRowException(row.getLineNumber(), "copies: must be a number not less than 0");
        }
    }

    private void rejectDuplicateInFile(CatalogRow row, String isbn) {
        Integer firstLine = linesByIsbn.putIfAbsent(isbn, row.getLineNumber());
        if (firstLine != null && firstLine != row.getLineNumber()) {
            throw new InvalidCatalogRowException(row.getLineNumber(),
                    "isbn: " + isbn + " already appears in line " + firstLine);
        }
    }

    private Category findOrCreateCategory(String name) {
        return categories.findByName(name).orElseGet(() -> categories.save(new Category(name)));
    }

    private Publisher findOrCreatePublisher(String name) {
        return publishers.findByName(name).orElseGet(() -> publishers.save(new Publisher(name)));
    }

    private static boolean apply(CatalogRow row, Category category, Publisher publisher, Book book) {
        boolean changed = false;
        if (!Objects.equals(book.getTitle(), row.getTitle())) {
            book.setTitle(row.getTitle());
            changed = true;
        }
        if (!Objects.equals(book.getAuthor(), row.getAuthor())) {
            book.setAuthor(row.getAuthor());
            changed = true;
        }
        if (!Objects.equals(book.getPublishedYear(), row.getPublishedYear())) {
            book.setPublishedYear(row.getPublishedYear());
            changed = true;
        }
        if (book.getCategory() == null || !Objects.equals(book.getCategory().getId(), category.getId())) {
            book.setCategory(category);
            changed = true;
        }
        if (book.getPublisher() == null || !Objects.equals(book.getPublisher().getId(), publisher.getId())) {
            book.setPublisher(publisher);
            changed = true;
        }
        if (book.getCopies() != row.getCopies()) {
            book.setCopies(row.getCopies());
            changed = true;
        }
        return changed;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
