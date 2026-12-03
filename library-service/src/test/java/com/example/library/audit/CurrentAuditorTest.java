package com.example.library.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentAuditorTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void require_authenticatedUser_returnsUsername() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("alice", null, List.of()));

        assertThat(CurrentAuditor.require()).isEqualTo("alice");
    }

    @Test
    void require_noAuthentication_throwsIllegalState() {
        assertThatThrownBy(CurrentAuditor::require)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No authenticated user");
    }

    @Test
    void require_anonymousAuthentication_throwsIllegalState() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        assertThatThrownBy(CurrentAuditor::require).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void require_unauthenticatedToken_throwsIllegalState() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.unauthenticated("bob", "x"));

        assertThatThrownBy(CurrentAuditor::require).isInstanceOf(IllegalStateException.class);
    }
}
