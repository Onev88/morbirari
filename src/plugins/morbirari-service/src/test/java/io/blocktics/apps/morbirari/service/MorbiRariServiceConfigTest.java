package io.blocktics.apps.morbirari.service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MorbiRariServiceConfigTest {

    /** Reproduce el contexto hijo de un módulo: sin autoconfiguración, solo con las anotaciones del módulo. */
    @Test
    void leeLasVariablesDeEntornoEnUnContextoSinAutoconfiguracion() {
        assertThat(MorbiRariServiceConfig.class).hasAnnotation(EnableConfigurationProperties.class);
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of(
                        "BLOCKTICS_MORBIRARI_SCHEMA", "public",
                        "BLOCKTICS_MORBIRARI_DATASOURCE_URL", "jdbc:postgresql://db/x",
                        "BLOCKTICS_MORBIRARI_MEILI_API_KEY", "clave-de-prueba")));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.setEnvironment(env);
            context.register(OnlyProperties.class);
            context.refresh();

            MorbiRariProperties props = context.getBean(MorbiRariProperties.class);
            assertThat(props.getSchema()).isEqualTo("public");
            assertThat(props.getDatasourceUrl()).isEqualTo("jdbc:postgresql://db/x");
            assertThat(props.getMeiliApiKey()).isEqualTo("clave-de-prueba");
        }
    }

    @EnableConfigurationProperties
    @Import(MorbiRariProperties.class)
    static class OnlyProperties {
    }
}
