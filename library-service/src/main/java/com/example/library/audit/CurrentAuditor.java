package com.example.library.audit;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentAuditor {

    private CurrentAuditor() {
    }

    public static String require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new IllegalStateException("No authenticated user in SecurityContext: code that runs outside "
                    + "an authenticated request must set its own identity before changing audited data");
        }
        return authentication.getName();
    }
}
