package com.example.scheduler;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class ShedLockConfigTest {

    private static Properties load() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        return yaml.getObject();
    }

    private static String read(String path) throws IOException {
        return new String(new ClassPathResource(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    @Test
    void shedLockConfig_enablesSchedulingAndSchedulerLock() {
        assertThat(ShedLockConfig.class.getAnnotation(EnableScheduling.class)).isNotNull();
        assertThat(ShedLockConfig.class.getAnnotation(EnableSchedulerLock.class)).isNotNull();
    }

    @Test
    void lockProvider_beanMethod_takesDataSourceAndReturnsLockProvider() throws NoSuchMethodException {
        Method method = ShedLockConfig.class.getMethod("lockProvider", DataSource.class);

        assertThat(method.getReturnType()).isEqualTo(LockProvider.class);
    }

    @Test
    void applicationYml_catalogReport_parametersComeFromEnvironmentWithDefaults() {
        Properties props = load();

        assertThat(props.getProperty("scheduler.catalog-report.interval")).isEqualTo("${CATALOG_REPORT_INTERVAL:PT15S}");
        assertThat(props.getProperty("scheduler.catalog-report.lock-at-most-for"))
                .isEqualTo("${CATALOG_REPORT_LOCK_AT_MOST_FOR:PT1M}");
        assertThat(props.getProperty("scheduler.catalog-report.lock-at-least-for"))
                .isEqualTo("${CATALOG_REPORT_LOCK_AT_LEAST_FOR:PT10S}");
    }

    @Test
    void applicationYml_instanceId_canBeOverriddenAndFallsBackToPort() {
        assertThat(load().getProperty("scheduler.instance-id")).isEqualTo("${INSTANCE_ID:instance-${server.port}}");
    }

    @Test
    void applicationYml_shedLockLogging_isEnabledToShowSkippedRuns() {
        assertThat(load().getProperty("logging.level.net.javacrumbs.shedlock.core")).isEqualTo("DEBUG");
    }

    @Test
    void changelog_shedLockTable_hasColumnsRequiredByJdbcProvider() throws IOException {
        String master = read("db/changelog/db.changelog-master.yaml");
        String changeSet = read("db/changelog/changes/005-create-shedlock-table.yaml");

        assertThat(master).contains("005-create-shedlock-table.yaml");
        assertThat(changeSet).contains("tableName: shedlock")
                .contains("name: name").contains("name: lock_until")
                .contains("name: locked_at").contains("name: locked_by");
    }
}
