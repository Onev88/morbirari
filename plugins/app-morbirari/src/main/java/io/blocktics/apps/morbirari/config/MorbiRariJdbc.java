package io.blocktics.apps.morbirari.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * Contenedor privado del {@link JdbcTemplate} de solo lectura para Morbi Rari.
 *
 * <p>No se expone como bean de tipo {@link JdbcTemplate} para no desactivar
 * {@code JdbcTemplateAutoConfiguration} del core de BlockTics.</p>
 */
@Component
public class MorbiRariJdbc {

    private static final Logger log = LoggerFactory.getLogger(MorbiRariJdbc.class);

    private final JdbcTemplate jdbcTemplate;

    public MorbiRariJdbc(MorbiRariProperties props, DataSource primaryDataSource) {
        if (props.getDatasourceUrl() != null && !props.getDatasourceUrl().isBlank()) {
            log.info("app-morbirari conectado a datasource dedicado (schema={})", props.getSchema());
            DataSource dedicated = DataSourceBuilder.create()
                    .url(props.getDatasourceUrl())
                    .username(props.getDatasourceUsername())
                    .password(props.getDatasourcePassword())
                    .build();
            this.jdbcTemplate = new JdbcTemplate(dedicated);
        } else {
            log.info("app-morbirari reutilizando DataSource principal (schema={})", props.getSchema());
            this.jdbcTemplate = new JdbcTemplate(primaryDataSource);
        }
    }

    public JdbcTemplate template() {
        return jdbcTemplate;
    }
}
