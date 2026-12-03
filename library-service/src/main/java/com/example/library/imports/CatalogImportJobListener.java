package com.example.library.imports;

import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

public class CatalogImportJobListener implements JobExecutionListener {

    public static final String IDENTITY = "batch:catalogImport";

    @Override
    public void beforeJob(JobExecution jobExecution) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(IDENTITY, null, List.of()));
        SecurityContextHolder.setContext(context);
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        SecurityContextHolder.clearContext();
    }
}
