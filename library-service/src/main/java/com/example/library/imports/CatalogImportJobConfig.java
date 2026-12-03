package com.example.library.imports;

import com.example.library.entity.Book;
import com.example.library.repository.BookRepository;
import com.example.library.repository.CategoryRepository;
import com.example.library.repository.PublisherRepository;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceException;
import jakarta.validation.Validator;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.support.TaskExecutorJobLauncher;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.database.JpaItemWriter;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(CatalogImportProperties.class)
public class CatalogImportJobConfig {

    public static final String JOB_NAME = "catalogImport";

    @Bean
    public ImportFileResolver importFileResolver(CatalogImportProperties properties) {
        return new ImportFileResolver(properties.directory());
    }

    @Bean
    public CatalogImportExecutor catalogImportExecutor(CatalogImportProperties properties) {
        return new CatalogImportExecutor(properties.pool());
    }

    @Bean
    public CatalogImportService catalogImportService(JobRepository jobRepository, CatalogImportExecutor executor,
                                                     Job catalogImportJob, JobExplorer jobExplorer,
                                                     ImportFileResolver resolver, Clock clock) throws Exception {
        TaskExecutorJobLauncher launcher = new TaskExecutorJobLauncher();
        launcher.setJobRepository(jobRepository);
        launcher.setTaskExecutor(executor.executor());
        launcher.afterPropertiesSet();
        return new CatalogImportService(launcher, catalogImportJob, jobExplorer, resolver, clock);
    }

    @Bean
    public Job catalogImportJob(JobRepository jobRepository, Step catalogImportStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .listener(new CatalogImportJobListener())
                .start(catalogImportStep)
                .build();
    }

    @Bean
    public Step catalogImportStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                  FlatFileItemReader<CatalogRow> catalogReader, CatalogRowProcessor catalogProcessor,
                                  JpaItemWriter<Book> catalogWriter, CatalogImportProperties properties) {
        return new StepBuilder("catalogImportStep", jobRepository)
                .<CatalogRow, Book>chunk(properties.chunkSize(), transactionManager)
                .reader(catalogReader)
                .processor(catalogProcessor)
                .writer(catalogWriter)
                .faultTolerant()
                .skipLimit(properties.skipLimit())
                .skip(FlatFileParseException.class)
                .skip(InvalidCatalogRowException.class)
                .skip(DataIntegrityViolationException.class)
                .skip(PersistenceException.class)
                .listener(new CatalogImportSkipListener())
                .build();
    }

    @Bean
    @StepScope
    public FlatFileItemReader<CatalogRow> catalogReader(@Value("#{jobParameters['file']}") String file,
                                                        ImportFileResolver resolver) {
        return CatalogRowReader.create(new FileSystemResource(resolver.resolve(file)));
    }

    @Bean
    @StepScope
    public CatalogRowProcessor catalogProcessor(BookRepository books, CategoryRepository categories,
                                                PublisherRepository publishers, Validator validator) {
        return new CatalogRowProcessor(books, categories, publishers, validator);
    }

    @Bean
    public JpaItemWriter<Book> catalogWriter(EntityManagerFactory entityManagerFactory) {
        JpaItemWriter<Book> writer = new JpaItemWriter<>();
        writer.setEntityManagerFactory(entityManagerFactory);
        return writer;
    }
}
