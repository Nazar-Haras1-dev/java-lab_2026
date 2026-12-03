package com.example.library;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class ResilienceConfigDefaultsTest {

    private static final String RETRY = "resilience4j.retry.instances.catalogRemote.";
    private static final String BREAKER = "resilience4j.circuitbreaker.instances.catalogRemote.";

    private static Properties load() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        return yaml.getObject();
    }

    @Test
    void applicationYml_retry_numericParametersComeFromEnvironmentWithDefaults() {
        Properties props = load();

        assertThat(props.getProperty(RETRY + "max-attempts")).isEqualTo("${CATALOG_RETRY_MAX_ATTEMPTS:3}");
        assertThat(props.getProperty(RETRY + "wait-duration")).isEqualTo("${CATALOG_RETRY_WAIT_DURATION:300ms}");
    }

    @Test
    void applicationYml_circuitBreaker_numericParametersComeFromEnvironmentWithDefaults() {
        Properties props = load();

        assertThat(props.getProperty(BREAKER + "sliding-window-size")).isEqualTo("${CATALOG_CB_WINDOW_SIZE:10}");
        assertThat(props.getProperty(BREAKER + "minimum-number-of-calls")).isEqualTo("${CATALOG_CB_MIN_CALLS:5}");
        assertThat(props.getProperty(BREAKER + "failure-rate-threshold")).isEqualTo("${CATALOG_CB_FAILURE_RATE:50}");
        assertThat(props.getProperty(BREAKER + "wait-duration-in-open-state"))
                .isEqualTo("${CATALOG_CB_OPEN_DURATION:10s}");
        assertThat(props.getProperty(BREAKER + "permitted-number-of-calls-in-half-open-state"))
                .isEqualTo("${CATALOG_CB_HALF_OPEN_CALLS:3}");
    }

    @Test
    void applicationYml_retry_retriesOnlyUnavailableAndIgnoresNotFoundAndOpenCircuit() {
        Properties props = load();

        assertThat(props.getProperty(RETRY + "retry-exceptions[0]"))
                .isEqualTo("com.example.library.exception.RemoteServiceUnavailableException");
        assertThat(List.of(props.getProperty(RETRY + "ignore-exceptions[0]"), props.getProperty(RETRY + "ignore-exceptions[1]")))
                .containsExactlyInAnyOrder("com.example.library.exception.RemoteDataNotFoundException",
                        "com.example.library.exception.RemoteCircuitOpenException");
    }

    @Test
    void applicationYml_circuitBreaker_doesNotCountNotFoundAsFailure() {
        Properties props = load();

        assertThat(props.getProperty(BREAKER + "ignore-exceptions[0]"))
                .isEqualTo("com.example.library.exception.RemoteDataNotFoundException");
        assertThat(props.getProperty(BREAKER + "record-exceptions[0]"))
                .isEqualTo("com.example.library.exception.RemoteServiceUnavailableException");
    }
}
