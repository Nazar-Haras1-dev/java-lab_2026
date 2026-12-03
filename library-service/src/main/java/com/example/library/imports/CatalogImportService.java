package com.example.library.imports;

import com.example.library.exception.ImportConflictException;
import com.example.library.exception.ImportExecutionNotFoundException;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.repository.JobRestartException;

import java.time.Clock;
import java.util.Objects;

public class CatalogImportService {

    public static final String FILE_PARAMETER = "file";
    public static final String REQUESTED_BY_PARAMETER = "requestedBy";
    public static final String RUN_ID_PARAMETER = "run.id";

    private final JobLauncher launcher;
    private final Job job;
    private final JobExplorer explorer;
    private final ImportFileResolver resolver;
    private final Clock clock;

    public CatalogImportService(JobLauncher launcher, Job job, JobExplorer explorer, ImportFileResolver resolver,
                                Clock clock) {
        this.launcher = launcher;
        this.job = job;
        this.explorer = explorer;
        this.resolver = resolver;
        this.clock = clock;
    }

    public long start(String file, boolean rerun, String requestedBy) {
        String fileName = resolver.resolve(file).getFileName().toString();
        JobParametersBuilder builder = new JobParametersBuilder()
                .addString(FILE_PARAMETER, fileName, true)
                .addString(REQUESTED_BY_PARAMETER, requestedBy == null ? "unknown" : requestedBy, false);
        if (rerun) {
            builder.addLong(RUN_ID_PARAMETER, clock.millis(), true);
        }
        JobParameters parameters = builder.toJobParameters();
        try {
            return launcher.run(job, parameters).getId();
        } catch (JobInstanceAlreadyCompleteException ex) {
            throw new ImportConflictException("File " + fileName
                    + " has already been imported; use rerun=true to import it again");
        } catch (JobExecutionAlreadyRunningException ex) {
            throw new ImportConflictException("Import of file " + fileName + " is already running");
        } catch (JobRestartException | JobParametersInvalidException ex) {
            throw new ImportConflictException("Import of file " + fileName + " cannot be started: " + ex.getMessage());
        }
    }

    public ImportStatus status(long executionId) {
        JobExecution execution = explorer.getJobExecution(executionId);
        if (execution == null) {
            throw new ImportExecutionNotFoundException("Import execution " + executionId + " not found");
        }
        long read = 0;
        long write = 0;
        long filter = 0;
        long skip = 0;
        long commits = 0;
        long rollbacks = 0;
        for (StepExecution step : execution.getStepExecutions()) {
            read += step.getReadCount();
            write += step.getWriteCount();
            filter += step.getFilterCount();
            skip += step.getSkipCount();
            commits += step.getCommitCount();
            rollbacks += step.getRollbackCount();
        }
        return new ImportStatus(execution.getId(),
                execution.getJobParameters().getString(FILE_PARAMETER),
                execution.getStatus().name(),
                execution.getExitStatus().getExitCode(),
                read, write, filter, skip, commits, rollbacks,
                Objects.toString(execution.getStartTime(), null),
                Objects.toString(execution.getEndTime(), null));
    }
}
