package io.blocktics.apps.morbirari.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConfigurationProperties(prefix = "blocktics.morbirari")
public class MorbiRariProperties {

    /** Esquema Postgres donde el ETL Alembic crea las tablas (p. ej. "morbirari" o "public"). */
    private String schema = "morbirari";

    /** Datasource opcional dedicado (si se omite, reutiliza el DataSource del core). */
    private String datasourceUrl = "";
    private String datasourceUsername = "";
    private String datasourcePassword = "";

    /** Configuración opcional de Meilisearch (si falla o está desactivado, degrada a pg_trgm). */
    private boolean meiliEnabled = true;
    private String meiliUrl = "http://meilisearch:7700";
    private String meiliApiKey = "";
    private int meiliTimeoutMs = 1500;

    private List<String> supportedLocales = List.of("es", "en", "fr", "it", "pt");

    public String getSchema() { return schema; }
    public void setSchema(String schema) { this.schema = schema; }

    public String getDatasourceUrl() { return datasourceUrl; }
    public void setDatasourceUrl(String datasourceUrl) { this.datasourceUrl = datasourceUrl; }

    public String getDatasourceUsername() { return datasourceUsername; }
    public void setDatasourceUsername(String datasourceUsername) { this.datasourceUsername = datasourceUsername; }

    public String getDatasourcePassword() { return datasourcePassword; }
    public void setDatasourcePassword(String datasourcePassword) { this.datasourcePassword = datasourcePassword; }

    public boolean isMeiliEnabled() { return meiliEnabled; }
    public void setMeiliEnabled(boolean meiliEnabled) { this.meiliEnabled = meiliEnabled; }

    public String getMeiliUrl() { return meiliUrl; }
    public void setMeiliUrl(String meiliUrl) { this.meiliUrl = meiliUrl; }

    public String getMeiliApiKey() { return meiliApiKey; }
    public void setMeiliApiKey(String meiliApiKey) { this.meiliApiKey = meiliApiKey; }

    public int getMeiliTimeoutMs() { return meiliTimeoutMs; }
    public void setMeiliTimeoutMs(int meiliTimeoutMs) { this.meiliTimeoutMs = meiliTimeoutMs; }

    public List<String> getSupportedLocales() { return supportedLocales; }
    public void setSupportedLocales(List<String> supportedLocales) { this.supportedLocales = supportedLocales; }

    /** Valida que el nombre de schema sea un identificador SQL seguro. */
    public String safeSchemaPrefix() {
        if (schema == null || schema.isBlank() || !schema.matches("^[a-zA-Z_][a-zA-Z0-9_]*$")) {
            return "public.";
        }
        return schema + ".";
    }
}
