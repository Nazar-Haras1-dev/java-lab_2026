package com.example.library.audit;

import com.example.library.entity.Book;
import com.example.library.entity.Category;
import com.example.library.entity.Publisher;
import jakarta.persistence.Column;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.junit.jupiter.api.Test;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class AuditMappingTest {

    @Test
    void auditableEntity_hasFourAuditFieldsWithSpringDataAnnotations() throws Exception {
        assertThat(AuditableEntity.class.getDeclaredField("createdAt").isAnnotationPresent(CreatedDate.class)).isTrue();
        assertThat(AuditableEntity.class.getDeclaredField("createdBy").isAnnotationPresent(CreatedBy.class)).isTrue();
        assertThat(AuditableEntity.class.getDeclaredField("updatedAt").isAnnotationPresent(LastModifiedDate.class)).isTrue();
        assertThat(AuditableEntity.class.getDeclaredField("updatedBy").isAnnotationPresent(LastModifiedBy.class)).isTrue();
    }

    @Test
    void createdFields_areNotUpdatable() throws Exception {
        Field createdAt = AuditableEntity.class.getDeclaredField("createdAt");
        Field createdBy = AuditableEntity.class.getDeclaredField("createdBy");

        assertThat(createdAt.getAnnotation(Column.class).updatable()).isFalse();
        assertThat(createdBy.getAnnotation(Column.class).updatable()).isFalse();
    }

    @Test
    void entities_extendAuditableEntity() {
        assertThat(AuditableEntity.class).isAssignableFrom(Book.class);
        assertThat(AuditableEntity.class).isAssignableFrom(Category.class);
        assertThat(AuditableEntity.class).isAssignableFrom(Publisher.class);
    }

    @Test
    void entities_areAudited() {
        assertThat(Book.class.isAnnotationPresent(Audited.class)).isTrue();
        assertThat(Category.class.isAnnotationPresent(Audited.class)).isTrue();
        assertThat(Publisher.class.isAnnotationPresent(Audited.class)).isTrue();
    }

    @Test
    void bookCopies_isExcludedFromHistory() throws Exception {
        assertThat(Book.class.getDeclaredField("copies").isAnnotationPresent(NotAudited.class)).isTrue();
        assertThat(Book.class.getDeclaredField("title").isAnnotationPresent(NotAudited.class)).isFalse();
    }
}
