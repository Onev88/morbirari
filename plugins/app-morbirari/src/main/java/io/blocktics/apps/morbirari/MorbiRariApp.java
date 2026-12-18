package io.blocktics.apps.morbirari;

import io.blocktics.platform.app.AppContext;
import io.blocktics.platform.app.AppDescriptor;
import io.blocktics.platform.app.NavContribution;
import io.blocktics.platform.app.Permission;
import io.blocktics.platform.app.PlatformApp;
import io.blocktics.platform.app.RouteDefinition;
import io.blocktics.platform.app.SlotContribution;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(prefix = "blocktics.features.morbirari", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MorbiRariApp implements PlatformApp {

    private static final Logger log = LoggerFactory.getLogger(MorbiRariApp.class);

    @Override
    public AppDescriptor descriptor() {
        return AppDescriptor.of(
                "morbirari",
                "1.0.0",
                "Morbi Rari",
                "Portal SSR multi-idioma SEO-first de enfermedades raras con Meilisearch + fallback pg_trgm y monitor de ingestas ETL",
                new String[]{"medical-reference", "seo-catalog", "i18n-ssr"},
                new String[0]
        );
    }

    @Override
    public List<RouteDefinition> routes() {
        return List.of(
                RouteDefinition.publicPrefix("/mr"),
                RouteDefinition.publicPrefix("/api/v1/morbirari/public"),
                RouteDefinition.prefix("/admin/morbirari"),
                RouteDefinition.prefix("/api/v1/morbirari/admin")
        );
    }

    @Override
    public List<Permission> permissions() {
        return List.of(
                Permission.of("morbirari:monitor:read"),
                Permission.of("morbirari:config:manage")
        );
    }

    @Override
    public void onInstall(AppContext ctx) {
        // Regla #8 (ADR-0003): Alembic en el ETL Python es el único dueño del DDL.
        log.info("Instalando app-morbirari en modo solo lectura sobre esquema morbirari (instancia {})",
                ctx != null ? ctx.instanceId() : "default");
    }

    @Override
    public List<NavContribution> navigation() {
        return List.of(
                NavContribution.controlPanel("Monitor Morbi Rari", "globe-alt", "/admin/morbirari", 60, "morbirari:monitor:read")
        );
    }

    @Override
    public List<SlotContribution> widgets() {
        return List.of(
                SlotContribution.secured("dashboard.widgets", "/admin/morbirari/widgets/ingests", 40, "morbirari:monitor:read")
        );
    }
}
