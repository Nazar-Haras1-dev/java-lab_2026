package com.example.library.idempotency;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(IdempotencyConfig.class)
            .withBean(JdbcTemplate.class, () -> org.mockito.Mockito.mock(JdbcTemplate.class))
            .withBean(Clock.class, Clock::systemUTC);

    @Test
    void context_defaults_createsStoreAndFilterForBooksPath() {
        runner.run(context -> {
            assertThat(context.getBean(IdempotencyStore.class)).isInstanceOf(JdbcIdempotencyStore.class);
            assertThat(context.getBean(IdempotencyFilter.class)).isNotNull();
            IdempotencyProperties properties = context.getBean(IdempotencyProperties.class);
            assertThat(properties.path()).isEqualTo("/api/books");
            assertThat(properties.inProgressTimeout()).isEqualTo(Duration.ofSeconds(30));
        });
    }

    @Test
    void context_customProperties_areBound() {
        runner.withPropertyValues("idempotency.path=/api/orders", "idempotency.in-progress-timeout=5s").run(context -> {
            IdempotencyProperties properties = context.getBean(IdempotencyProperties.class);
            assertThat(properties.path()).isEqualTo("/api/orders");
            assertThat(properties.inProgressTimeout()).isEqualTo(Duration.ofSeconds(5));
        });
    }

    @Test
    void applicationYml_idempotency_hasPathAndTimeoutFromEnvironment() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        Properties props = yaml.getObject();

        assertThat(props.getProperty("idempotency.path")).isEqualTo("/api/books");
        assertThat(props.getProperty("idempotency.in-progress-timeout"))
                .isEqualTo("${IDEMPOTENCY_IN_PROGRESS_TIMEOUT:30s}");
    }

    @Test
    void changelog_idempotencyTable_hasUniqueConstraintOnUserAndKey() throws IOException {
        String master = read("db/changelog/db.changelog-master.yaml");
        String changeSet = read("db/changelog/changes/002-create-idempotency-records-table.yaml");

        assertThat(master).contains("002-create-idempotency-records-table.yaml");
        assertThat(changeSet).contains("tableName: idempotency_records")
                .contains("columnNames: username, idempotency_key");
    }

    private static String read(String path) throws IOException {
        return new String(new ClassPathResource(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
