package io.blocktics.apps.morbirari.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class MorbiRariJdbc {

    private static final Logger log = LoggerFactory.getLogger(MorbiRariJdbc.class);
    private final JdbcTemplate jdbcTemplate;

    public MorbiRariJdbc(MorbiRariProperties props, DataSource primaryDataSource) {
        if (props.getDatasourceUrl() != null && !props.getDatasourceUrl().isBlank()) {
            log.info("morbirari-service conectado a datasource dedicado (schema={})", props.getSchema());
            DataSource dedicated = DataSourceBuilder.create()
                    .url(props.getDatasourceUrl())
                    .username(props.getDatasourceUsername())
                    .password(props.getDatasourcePassword())
                    .build();
            this.jdbcTemplate = new JdbcTemplate(dedicated);
        } else {
            log.info("morbirari-service reutilizando DataSource principal (schema={})", props.getSchema());
            this.jdbcTemplate = new JdbcTemplate(primaryDataSource);
        }
    }

    public JdbcTemplate template() {
        return jdbcTemplate;
    }
}
