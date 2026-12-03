package com.example.library;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class RemoteConfigDefaultsTest {

    private static String resolve(String key, Map<String, Object> variables) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        Properties properties = yaml.getObject();
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addFirst(new MapPropertySource("variables", variables));
        return environment.resolvePlaceholders(properties.getProperty(key));
    }

    @Test
    void httpBaseUrl_noVariable_defaultsToLocalhost() {
        assertThat(resolve("catalog.remote.http.base-url", Map.of())).isEqualTo("http://localhost:8081");
    }

    @Test
    void httpBaseUrl_variableSet_usesVariable() {
        assertThat(resolve("catalog.remote.http.base-url", Map.of("SCHEDULER_HTTP_URL", "http://scheduler-service:8081")))
                .isEqualTo("http://scheduler-service:8081");
    }

    @Test
    void grpcTarget_noVariable_defaultsToLocalhost() {
        assertThat(resolve("catalog.remote.grpc.target", Map.of())).isEqualTo("localhost:9090");
    }

    @Test
    void grpcTarget_variableSet_usesVariable() {
        assertThat(resolve("catalog.remote.grpc.target", Map.of("SCHEDULER_GRPC_TARGET", "scheduler-service:9090")))
                .isEqualTo("scheduler-service:9090");
    }

    @Test
    void adapter_noVariable_defaultsToHttp() {
        assertThat(resolve("catalog.remote.adapter", Map.of())).isEqualTo("http");
    }

    @Test
    void timeouts_noVariable_areExplicitInConfiguration() {
        assertThat(resolve("catalog.remote.http.connect-timeout", Map.of())).isEqualTo("1s");
        assertThat(resolve("catalog.remote.http.read-timeout", Map.of())).isEqualTo("2s");
        assertThat(resolve("catalog.remote.grpc.deadline", Map.of())).isEqualTo("2s");
    }

    @Test
    void compose_libraryService_pointsToSchedulerServiceName() throws IOException {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ByteArrayResource(Files.readAllBytes(Path.of("..", "compose.yml"))));

        Properties compose = yaml.getObject();

        assertThat(compose.getProperty("services.library-service.environment.SCHEDULER_HTTP_URL"))
                .isEqualTo("http://scheduler-service:8081");
        assertThat(compose.getProperty("services.library-service.environment.SCHEDULER_GRPC_TARGET"))
                .isEqualTo("scheduler-service:9090");
        assertThat(compose.getProperty("services.scheduler-service.environment.GRPC_SERVER_ENABLED")).isEqualTo("true");
    }
}
