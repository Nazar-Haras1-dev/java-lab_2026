package com.example.scheduler;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class BrokerAddressTest {

    private static String resolveHost(Map<String, Object> variables) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        Properties properties = yaml.getObject();
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addFirst(new MapPropertySource("variables", variables));
        return environment.resolvePlaceholders(properties.getProperty("spring.rabbitmq.host"));
    }

    @Test
    void rabbitHost_noVariable_defaultsToLocalhost() {
        assertThat(resolveHost(Map.of())).isEqualTo("localhost");
    }

    @Test
    void rabbitHost_variableSet_usesVariable() {
        assertThat(resolveHost(Map.of("RABBITMQ_HOST", "rabbitmq"))).isEqualTo("rabbitmq");
    }

    @Test
    void compose_serviceEnvironment_pointsToBrokerServiceName() throws IOException {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new org.springframework.core.io.ByteArrayResource(
                Files.readAllBytes(Path.of("..", "compose.yml"))));

        Properties compose = yaml.getObject();

        assertThat(compose.getProperty("services.scheduler-service.environment.RABBITMQ_HOST")).isEqualTo("rabbitmq");
        assertThat(compose.getProperty("services.rabbitmq.image")).startsWith("rabbitmq:");
    }
}
