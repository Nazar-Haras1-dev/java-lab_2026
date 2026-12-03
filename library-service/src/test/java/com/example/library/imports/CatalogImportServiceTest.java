package com.example.library.imports;

import com.example.library.exception.ImportConflictException;
import com.example.library.exception.ImportExecutionNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogImportServiceTest {

    @Mock
    private JobLauncher launcher;
    @Mock
    private Job job;
    @Mock
    private JobExplorer explorer;
    @TempDir
    Path directory;

    private CatalogImportService service;

    @BeforeEach
    void setUp() throws Exception {
        Files.writeString(directory.resolve("books.csv"), "x");
        Clock clock = Clock.fixed(Instant.ofEpochMilli(1234567L), ZoneOffset.UTC);
        service = new CatalogImportService(launcher, job, explorer, new ImportFileResolver(directory.toString()), clock);
    }

    @Test
    void start_validFile_returnsExecutionIdAndIdentifyingFileParameter() throws Exception {
        when(launcher.run(any(), any())).thenReturn(new JobExecution(42L));

        long id = service.start("books.csv", false, "admin");

        assertThat(id).isEqualTo(42L);
        ArgumentCaptor<JobParameters> captor = ArgumentCaptor.forClass(JobParameters.class);
        verify(launcher).run(any(), captor.capture());
        JobParameters parameters = captor.getValue();
        assertThat(parameters.getString("file")).isEqualTo("books.csv");
        assertThat(parameters.getParameters().get("file").isIdentifying()).isTrue();
        assertThat(parameters.getParameters().get("requestedBy").isIdentifying()).isFalse();
        assertThat(parameters.getParameters()).doesNotContainKey("run.id");
    }

    @Test
    void start_rerunTrue_addsIdentifyingRunId() throws Exception {
        when(launcher.run(any(), any())).thenReturn(new JobExecution(43L));

        service.start("books.csv", true, "admin");

        ArgumentCaptor<JobParameters> captor = ArgumentCaptor.forClass(JobParameters.class);
        verify(launcher).run(any(), captor.capture());
        assertThat(captor.getValue().getLong("run.id")).isEqualTo(1234567L);
        assertThat(captor.getValue().getParameters().get("run.id").isIdentifying()).isTrue();
    }

    @Test
    void start_alreadyCompleted_throwsConflict() throws Exception {
        when(launcher.run(any(), any())).thenThrow(new JobInstanceAlreadyCompleteException("done"));

        assertThatThrownBy(() -> service.start("books.csv", false, "admin"))
                .isInstanceOf(ImportConflictException.class)
                .hasMessageContaining("rerun=true");
    }

    @Test
    void start_alreadyRunning_throwsConflict() throws Exception {
        when(launcher.run(any(), any())).thenThrow(new JobExecutionAlreadyRunningException("running"));

        assertThatThrownBy(() -> service.start("books.csv", false, "admin"))
                .isInstanceOf(ImportConflictException.class)
                .hasMessageContaining("running");
    }

    @Test
    void start_pathTraversal_neverLaunchesJob() {
        assertThatThrownBy(() -> service.start("../books.csv", false, "admin")).isInstanceOf(RuntimeException.class);

        org.mockito.Mockito.verifyNoInteractions(launcher);
    }

    @Test
    void status_knownExecution_sumsCountersOverSteps() {
        JobExecution execution = new JobExecution(5L, new JobParametersBuilder().addString("file", "books.csv").toJobParameters());
        execution.setStatus(BatchStatus.COMPLETED);
        execution.setExitStatus(ExitStatus.COMPLETED);
        StepExecution step = execution.createStepExecution("catalogImportStep");
        step.setReadCount(10);
        step.setWriteCount(6);
        step.setFilterCount(2);
        step.setReadSkipCount(1);
        step.setProcessSkipCount(1);
        step.setCommitCount(3);
        step.setRollbackCount(1);
        when(explorer.getJobExecution(5L)).thenReturn(execution);

        ImportStatus status = service.status(5L);

        assertThat(status.executionId()).isEqualTo(5L);
        assertThat(status.file()).isEqualTo("books.csv");
        assertThat(status.status()).isEqualTo("COMPLETED");
        assertThat(status.read()).isEqualTo(10);
        assertThat(status.write()).isEqualTo(6);
        assertThat(status.filter()).isEqualTo(2);
        assertThat(status.skip()).isEqualTo(2);
        assertThat(status.commits()).isEqualTo(3);
        assertThat(status.rollbacks()).isEqualTo(1);
    }

    @Test
    void status_unknownExecution_throwsNotFound() {
        when(explorer.getJobExecution(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.status(99L)).isInstanceOf(ImportExecutionNotFoundException.class);
    }
}
