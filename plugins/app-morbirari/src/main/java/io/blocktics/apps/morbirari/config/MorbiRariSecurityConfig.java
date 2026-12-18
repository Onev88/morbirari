package io.blocktics.apps.morbirari.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Permite acceso público de solo lectura (GET/HEAD) al portal SSR indexable {@code /mr/**}
 * y a los endpoints de consulta {@code /api/v1/morbirari/public/**} sin acoplar {@code module-auth}
 * a este plugin.
 */
@Configuration
public class MorbiRariSecurityConfig {

    @Bean
    @Order(0)
    public SecurityFilterChain morbiRariPublicFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher("/mr", "/mr/**", "/morbirari/**", "/api/v1/morbirari/public/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/mr", "/mr/**", "/morbirari/**", "/api/v1/morbirari/public/**").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/mr", "/mr/**", "/morbirari/**", "/api/v1/morbirari/public/**").permitAll()
                        .anyRequest().denyAll()
                )
                .build();
    }
}
