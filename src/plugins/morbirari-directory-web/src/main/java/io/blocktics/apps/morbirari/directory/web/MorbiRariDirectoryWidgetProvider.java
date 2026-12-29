package io.blocktics.apps.morbirari.directory.web;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariI18nService;
import io.blocktics.apps.morbirari.api.MorbiRariModels.CatalogStats;
import io.blocktics.apps.morbirari.api.MorbiRariModels.IngestRunItem;
import io.blocktics.apps.morbirari.api.MorbiRariSearchService;
import io.blocktics.platform.widget.PageWidgetDefinition;
import io.blocktics.platform.widget.PageWidgetDefinition.ConfigField;
import io.blocktics.platform.widget.PageWidgetProvider;
import io.blocktics.platform.widget.PageWidgetRenderContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Componentes de directorio GARD, fuentes científicas y aviso médico para Page Builder (ADR-0061).
 */
@Component
@ConditionalOnBean({MorbiRariCatalogService.class, MorbiRariSearchService.class})
public class MorbiRariDirectoryWidgetProvider implements PageWidgetProvider {

    private final MorbiRariCatalogService catalogService;
    private final MorbiRariSearchService searchService;
    private final MorbiRariI18nService i18n;

    public MorbiRariDirectoryWidgetProvider(
            MorbiRariCatalogService catalogService,
            MorbiRariSearchService searchService,
            MorbiRariI18nService i18n
    ) {
        this.catalogService = catalogService;
        this.searchService = searchService;
        this.i18n = i18n;
    }

    @Override
    public int order() {
        return 25;
    }

    @Override
    public List<PageWidgetDefinition> definitions() {
        return List.of(organizationsWidget(), sourcesWidget(), disclaimerWidget());
    }

    @Override
    public void enrichContext(String widgetCode, PageWidgetRenderContext ctx, Map<String, Object> out) {
        switch (widgetCode) {
            case "morbirari-organizations" -> enrichOrganizations(ctx, out);
            case "morbirari-sources" -> enrichSources(out);
            case "morbirari-disclaimer" -> enrichDisclaimer(ctx, out);
            default -> {}
        }
    }

    private void enrichOrganizations(PageWidgetRenderContext ctx, Map<String, Object> out) {
        String q = ctx.queryParam("org");
        var orgs = catalogService.searchOrganizations(q, 50);
        out.put("orgQuery", q);
        out.put("totalOrganizations", catalogService.countOrganizations());
        out.put("shownCount", orgs.size());
        out.put("hasOrgs", !orgs.isEmpty());
        out.put("organizations", orgs.stream().map(o -> {
            Map<String, Object> m = new HashMap<>();
            m.put("name", o.name());
            m.put("country", o.country() != null ? o.country() : "");
            m.put("website", o.website() != null ? o.website() : "");
            m.put("patientRegistryUrl", o.patientRegistryUrl() != null ? o.patientRegistryUrl() : "");
            m.put("expertDirectoryUrl", o.expertDirectoryUrl() != null ? o.expertDirectoryUrl() : "");
            return m;
        }).toList());
    }

    private void enrichSources(Map<String, Object> out) {
        CatalogStats stats = catalogService.getCatalogStats();
        List<IngestRunItem> runs = catalogService.listIngestRuns(25);
        out.put("activeDiseases", stats.activeDiseases());
        out.put("totalSources", stats.totalSources());
        out.put("totalIngestRuns", stats.totalIngestRuns());
        out.put("meiliHealthy", searchService.isMeilisearchHealthy());
        out.put("runs", runs.stream().map(this::runToMap).toList());
        out.put("hasRuns", !runs.isEmpty());
    }

    private void enrichDisclaimer(PageWidgetRenderContext ctx, Map<String, Object> out) {
        String lang = i18n.normalizeLocale(ctx.configString("lang", "es"));
        out.put("lang", lang);
        out.put("disclaimer", i18n.messagesFor(lang).get("disclaimer.text"));
    }

    private Map<String, Object> runToMap(IngestRunItem r) {
        Map<String, Object> m = new HashMap<>();
        m.put("sourceName", r.sourceName());
        m.put("licenseSpdx", r.licenseSpdx() != null ? r.licenseSpdx() : "—");
        m.put("status", r.status());
        m.put("sourceVersion", r.sourceVersion() != null ? r.sourceVersion() : "—");
        m.put("startedAt", r.startedAt() != null ? r.startedAt().toString() : "—");
        return m;
    }

    private PageWidgetDefinition organizationsWidget() {
        return new PageWidgetDefinition(
                "morbirari-organizations",
                "Fundaciones y Organizaciones (GARD)",
                "Referencia Médica",
                "Directorio buscable de fundaciones y asociaciones de pacientes de GARD.",
                "building-library",
                List.of("main"),
                Map.of(),
                List.of(),
                List.of("totalOrganizations", "organizations"),
                """
                <div style="background:#fbfbfa;color:#1a1a1a;padding:0.5rem 0;">
                  <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.5rem;margin-bottom:1.25rem;">
                    <h1 style="font-size:1.75rem;font-weight:800;margin:0 0 0.4rem;">Fundaciones y Asociaciones de Pacientes (GARD)</h1>
                    <p style="color:#5f6368;font-size:0.93rem;margin:0 0 1rem;">Directorio abierto de <strong>{{totalOrganizations}}</strong> organizaciones.</p>
                    <form method="get" action="" style="display:flex;gap:0.5rem;flex-wrap:wrap;">
                      <input type="search" name="org" value="{{orgQuery}}" placeholder="Buscar fundación, organización o país..." style="flex:1;min-width:220px;padding:0.65rem 0.9rem;border:1px solid #d4d4d0;border-radius:8px;font-size:0.95rem;"/>
                      <button type="submit" style="padding:0.65rem 1.3rem;background:#1a5f7a;color:#fff;border:0;border-radius:8px;font-weight:600;cursor:pointer;">Buscar</button>
                    </form>
                  </div>
                  <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;">
                    <div style="font-size:0.82rem;color:#5f6368;margin-bottom:0.75rem;">Mostrando {{shownCount}} organización(es)</div>
                    {{#if hasOrgs}}
                      {{#each organizations}}
                      <div style="padding:0.85rem 0;border-bottom:1px solid #ececea;">
                        <strong style="font-size:0.98rem;color:#1a1a1a;">{{name}}</strong>
                        {{#if country}}<span style="margin-left:0.5rem;font-size:0.78rem;color:#5f6368;">{{country}}</span>{{/if}}
                      </div>
                      {{/each}}
                    {{else}}
                      <p style="color:#5f6368;font-size:0.9rem;">No se encontraron organizaciones con ese criterio.</p>
                    {{/if}}
                  </div>
                </div>
                """
        );
    }

    private PageWidgetDefinition sourcesWidget() {
        return new PageWidgetDefinition(
                "morbirari-sources",
                "Fuentes y Licencias Morbi Rari",
                "Referencia Médica",
                "Muestra las fuentes científicas abiertas, licencias SPDX y registro de frescura de ingestas ETL.",
                "document-text",
                List.of("main"),
                Map.of("limit", 25),
                List.of(ConfigField.number("limit", "Máximo de ingestas a mostrar", "25")),
                List.of("activeDiseases", "totalSources", "runs"),
                """
                <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.5rem;">
                  <h1 style="font-size:1.75rem;font-weight:800;margin:0 0 0.5rem;color:#1a1a1a;">Fuentes Científicas, Licencias y Frescura</h1>
                  <p style="color:#5f6368;font-size:0.94rem;margin:0 0 1.25rem;">Catálogo activo: <strong>{{activeDiseases}}</strong> enfermedades en <strong>{{totalSources}}</strong> fuentes ({{totalIngestRuns}} ingestas).</p>
                  {{#if hasRuns}}
                  <table style="width:100%;border-collapse:collapse;font-size:0.86rem;">
                    <thead><tr style="border-bottom:2px solid #e3e3e0;text-align:left;color:#5f6368;"><th style="padding:0.6rem;">Fuente</th><th style="padding:0.6rem;">Licencia SPDX</th><th style="padding:0.6rem;">Estado</th><th style="padding:0.6rem;">Versión</th><th style="padding:0.6rem;">Fecha</th></tr></thead>
                    <tbody>
                      {{#each runs}}
                      <tr style="border-bottom:1px solid #ececea;"><td style="padding:0.6rem;font-weight:600;">{{sourceName}}</td><td style="padding:0.6rem;font-family:monospace;">{{licenseSpdx}}</td><td style="padding:0.6rem;font-family:monospace;">{{status}}</td><td style="padding:0.6rem;">{{sourceVersion}}</td><td style="padding:0.6rem;color:#5f6368;">{{startedAt}}</td></tr>
                      {{/each}}
                    </tbody>
                  </table>
                  {{/if}}
                </div>
                """
        );
    }

    private PageWidgetDefinition disclaimerWidget() {
        return new PageWidgetDefinition(
                "morbirari-disclaimer",
                "Aviso Médico Morbi Rari",
                "Referencia Médica",
                "Presenta el aviso médico legal y los límites regulatorios de la plataforma.",
                "shield-exclamation",
                List.of("main"),
                Map.of("lang", "es"),
                List.of(ConfigField.select("lang", "Idioma", List.of("es", "en", "fr", "it", "pt"))),
                List.of("disclaimer"),
                """
                <article style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.75rem;line-height:1.7;">
                  <div style="background:#fff8e6;border:1px solid #e6d5a8;color:#6b4e16;border-radius:8px;padding:0.9rem 1.1rem;font-weight:600;margin-bottom:1.25rem;">{{disclaimer}}</div>
                  <h1 style="font-size:1.65rem;font-weight:800;margin:0 0 0.75rem;">Alcance y Principios de Morbi Rari</h1>
                  <p>Obra de referencia basada en fuentes científicas abiertas (Orphanet, HPO, MONDO, EMA, ClinicalTrials.gov, GARD).</p>
                </article>
                """
        );
    }
}
