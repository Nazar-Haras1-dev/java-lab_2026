package com.example.library.imports;

import com.example.library.audit.CurrentAuditor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.JobExecution;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogImportJobListenerTest {

    private final CatalogImportJobListener listener = new CatalogImportJobListener();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void beforeJob_setsBatchIdentityAsAuditor() {
        listener.beforeJob(new JobExecution(1L));

        assertThat(CurrentAuditor.require()).isEqualTo("batch:catalogImport");
    }

    @Test
    void afterJob_clearsIdentity() {
        listener.beforeJob(new JobExecution(1L));

        listener.afterJob(new JobExecution(1L));

        assertThatThrownBy(CurrentAuditor::require).isInstanceOf(IllegalStateException.class);
    }
}
