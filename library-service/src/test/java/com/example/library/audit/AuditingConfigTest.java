package com.example.library.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditingConfigTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void auditingConfig_enablesJpaAuditingWithNamedAuditor() {
        EnableJpaAuditing annotation = AuditingConfig.class.getAnnotation(EnableJpaAuditing.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.auditorAwareRef()).isEqualTo("auditorAware");
    }

    @Test
    void auditorAware_authenticatedUser_returnsUsername() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("batch:catalogImport", null, List.of()));
        AuditorAware<String> auditor = new AuditingConfig().auditorAware();

        assertThat(auditor.getCurrentAuditor()).contains("batch:catalogImport");
    }

    @Test
    void auditorAware_noUser_failsExplicitly() {
        AuditorAware<String> auditor = new AuditingConfig().auditorAware();

        assertThatThrownBy(auditor::getCurrentAuditor).isInstanceOf(IllegalStateException.class);
    }
}
