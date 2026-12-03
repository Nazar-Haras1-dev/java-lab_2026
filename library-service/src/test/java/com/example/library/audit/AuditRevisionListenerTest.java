package com.example.library.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditRevisionListenerTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void newRevision_authenticatedUser_storesAuthor() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("alice", null, List.of()));
        AuditRevision revision = new AuditRevision();

        new AuditRevisionListener().newRevision(revision);

        assertThat(revision.getChangedBy()).isEqualTo("alice");
    }

    @Test
    void newRevision_noUser_throwsIllegalState() {
        assertThatThrownBy(() -> new AuditRevisionListener().newRevision(new AuditRevision()))
                .isInstanceOf(IllegalStateException.class);
    }
}
