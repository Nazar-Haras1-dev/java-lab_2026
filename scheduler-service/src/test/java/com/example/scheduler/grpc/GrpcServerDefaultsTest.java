package com.example.scheduler.grpc;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class GrpcServerDefaultsTest {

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
    void enabled_noVariable_defaultsToFalse() {
        assertThat(resolve("grpc.server.enabled", Map.of())).isEqualTo("false");
    }

    @Test
    void enabled_variableSet_usesVariable() {
        assertThat(resolve("grpc.server.enabled", Map.of("GRPC_SERVER_ENABLED", "true"))).isEqualTo("true");
    }

    @Test
    void port_noVariable_defaultsTo9090() {
        assertThat(resolve("grpc.server.port", Map.of())).isEqualTo("9090");
    }
}
