package io.blocktics.apps.morbirari.service;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * El contexto de un módulo PF4J no trae la autoconfiguración de Spring Boot: sin {@link EnableConfigurationProperties},
 * {@link MorbiRariProperties} se queda con los valores por defecto (sin clave del buscador ni base propia).
 */
@Configuration
@EnableConfigurationProperties
@ComponentScan(basePackages = "io.blocktics.apps.morbirari.service")
public class MorbiRariServiceConfig {
}
