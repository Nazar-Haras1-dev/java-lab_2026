package com.example.library.audit;

import com.example.library.entity.Book;
import com.example.library.entity.Category;
import com.example.library.entity.Publisher;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

@Service
public class HistoryService {

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<RevisionEntry<BookVersion>> bookHistory(Long id) {
        return history(Book.class, id, HistoryService::toBookVersion);
    }

    @Transactional(readOnly = true)
    public List<RevisionEntry<NamedVersion>> categoryHistory(Long id) {
        return history(Category.class, id, category -> new NamedVersion(category.getId(), category.getName()));
    }

    @Transactional(readOnly = true)
    public List<RevisionEntry<NamedVersion>> publisherHistory(Long id) {
        return history(Publisher.class, id, publisher -> new NamedVersion(publisher.getId(), publisher.getName()));
    }

    private <E, T> List<RevisionEntry<T>> history(Class<E> type, Long id, Function<E, T> mapper) {
        AuditReader reader = AuditReaderFactory.get(entityManager);
        List<?> rows = reader.createQuery()
                .forRevisionsOfEntity(type, false, true)
                .add(AuditEntity.id().eq(id))
                .addOrder(AuditEntity.revisionNumber().asc())
                .getResultList();
        List<RevisionEntry<T>> result = new ArrayList<>();
        for (Object row : rows) {
            Object[] parts = (Object[]) row;
            AuditRevision revision = (AuditRevision) parts[1];
            RevisionType revisionType = (RevisionType) parts[2];
            T state = revisionType == RevisionType.DEL ? null : mapper.apply(type.cast(parts[0]));
            result.add(new RevisionEntry<>(revision.getId(), revisionType.name(),
                    Instant.ofEpochMilli(revision.getTimestamp()), revision.getChangedBy(), state));
        }
        return result;
    }

    private static BookVersion toBookVersion(Book book) {
        return new BookVersion(book.getId(), book.getTitle(), book.getAuthor(), book.getIsbn(),
                book.getPublishedYear(),
                book.getCategory() == null ? null : book.getCategory().getId(),
                book.getPublisher() == null ? null : book.getPublisher().getId());
    }
}
