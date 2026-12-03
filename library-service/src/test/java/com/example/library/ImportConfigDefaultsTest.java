package com.example.library;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class ImportConfigDefaultsTest {

    private static Properties load() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        return yaml.getObject();
    }

    private static String resource(String path) throws Exception {
        return new String(new ClassPathResource(path).getInputStream().readAllBytes());
    }

    @Test
    void applicationYml_importSettings_comeFromEnvironmentWithDefaults() {
        Properties props = load();

        assertThat(props.getProperty("catalog.import.chunk-size")).isEqualTo("${CATALOG_IMPORT_CHUNK_SIZE:100}");
        assertThat(props.getProperty("catalog.import.skip-limit")).isEqualTo("${CATALOG_IMPORT_SKIP_LIMIT:20}");
        assertThat(props.getProperty("catalog.import.directory")).contains("CATALOG_IMPORT_DIR");
    }

    @Test
    void applicationYml_batch_doesNotCreateSchemaOrRunJobsOnStartup() {
        Properties props = load();

        assertThat(props.getProperty("spring.batch.jdbc.initialize-schema")).isEqualTo("never");
        assertThat(props.getProperty("spring.batch.job.enabled")).isEqualTo("false");
    }

    @Test
    void applicationYml_hibernate_onlyValidatesSchema() {
        assertThat(load().getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test
    void applicationYml_envers_usesAudSuffixAndRevColumns() {
        Properties props = load();

        assertThat(props.getProperty("spring.jpa.properties.org.hibernate.envers.audit_table_suffix")).isEqualTo("_aud");
        assertThat(props.getProperty("spring.jpa.properties.org.hibernate.envers.revision_field_name")).isEqualTo("rev");
        assertThat(props.getProperty("spring.jpa.properties.org.hibernate.envers.revision_type_field_name"))
                .isEqualTo("revtype");
    }

    @Test
    void liquibaseMaster_includesAuditEnversAndBatchChangelogs() throws Exception {
        String master = resource("db/changelog/db.changelog-master.yaml");

        assertThat(master).contains("003-create-categories-and-publishers.yaml")
                .contains("004-add-audit-columns-to-books.yaml")
                .contains("005-create-envers-tables.yaml")
                .contains("006-create-spring-batch-tables.yaml")
                .contains("007-fix-spring-batch-step-start-time.yaml");
    }

    @Test
    void liquibase_createsEnversTablesForAllAuditedEntities() throws Exception {
        String changelog = resource("db/changelog/changes/005-create-envers-tables.yaml");

        assertThat(changelog).contains("tableName: revinfo").contains("tableName: books_aud")
                .contains("tableName: categories_aud").contains("tableName: publishers_aud")
                .contains("name: changed_by");
    }

    @Test
    void liquibase_batchSchemaDefinesAllSpringBatchTablesAndSequences() throws Exception {
        String sql = resource("db/changelog/sql/spring-batch-schema-postgresql.sql");

        assertThat(sql).contains("CREATE TABLE BATCH_JOB_INSTANCE").contains("CREATE TABLE BATCH_JOB_EXECUTION ")
                .contains("CREATE TABLE BATCH_JOB_EXECUTION_PARAMS").contains("CREATE TABLE BATCH_STEP_EXECUTION ")
                .contains("CREATE TABLE BATCH_STEP_EXECUTION_CONTEXT").contains("CREATE TABLE BATCH_JOB_EXECUTION_CONTEXT")
                .contains("CREATE SEQUENCE BATCH_STEP_EXECUTION_SEQ").contains("CREATE SEQUENCE BATCH_JOB_EXECUTION_SEQ")
                .contains("CREATE SEQUENCE BATCH_JOB_SEQ");
    }

    @Test
    void liquibase_auditColumnsMigrationCoversBooks() throws Exception {
        String changelog = resource("db/changelog/changes/004-add-audit-columns-to-books.yaml");

        assertThat(changelog).contains("tableName: books").contains("name: created_by").contains("name: updated_by")
                .contains("name: created_at").contains("name: updated_at");
    }

    @Test
    void liquibase_stepStartTimeIsNullableBecauseStepIsSavedBeforeItStarts() throws Exception {
        String changelog = resource("db/changelog/changes/007-fix-spring-batch-step-start-time.yaml");

        assertThat(changelog).contains("dropNotNullConstraint").contains("tableName: BATCH_STEP_EXECUTION")
                .contains("columnName: START_TIME");
    }
}
