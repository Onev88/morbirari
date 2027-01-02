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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Componentes de directorio GARD y fuentes científicas para Page Builder (ADR-0061).
 *
 * <p>Muestran datos. El título de cada página y el aviso médico son contenidos web ({@code src/initializer/contents.json}).</p>
 */
@Component
@ConditionalOnBean({MorbiRariCatalogService.class, MorbiRariSearchService.class})
public class MorbiRariDirectoryWidgetProvider implements PageWidgetProvider {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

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
        return List.of(organizationsWidget(), sourcesWidget());
    }

    @Override
    public void enrichContext(String widgetCode, PageWidgetRenderContext ctx, Map<String, Object> out) {
        // BlockTics deja en «lang» el idioma que eligió el visitante
        String lang = i18n.normalizeLocale(String.valueOf(out.get("lang")));
        switch (widgetCode) {
            case "morbirari-organizations" -> enrichOrganizations(ctx, out, lang);
            case "morbirari-sources" -> enrichSources(ctx, out, lang);
            default -> {}
        }
    }

    private void enrichOrganizations(PageWidgetRenderContext ctx, Map<String, Object> out, String lang) {
        Map<String, String> msg = i18n.messagesFor(lang);
        String q = ctx.queryParam("org");
        var orgs = catalogService.searchOrganizations(q, 50);
        out.put("orgQuery", q);
        long total = catalogService.countOrganizations();
        out.put("totalOrganizations", total);
        out.put("resumen", withCounts(i18n.textOrTranslation(ctx.configString("resumen", ""), "organizations.summary", lang), Map.of("organizaciones", total)));
        out.put("searchButton", msg.get("search.button"));
        out.put("placeholder", msg.get("organizations.placeholder"));
        out.put("shownCount", msg.getOrDefault("organizations.count", "{total}").replace("{total}", String.valueOf(orgs.size())));
        out.put("emptyNotice", msg.get("organizations.empty"));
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

    private void enrichSources(PageWidgetRenderContext ctx, Map<String, Object> out, String lang) {
        Map<String, String> msg = i18n.messagesFor(lang);
        CatalogStats stats = catalogService.getCatalogStats();
        List<IngestRunItem> runs = catalogService.listIngestRuns(25);
        out.put("activeDiseases", stats.activeDiseases());
        out.put("totalSources", stats.totalSources());
        out.put("totalIngestRuns", stats.totalIngestRuns());
        out.put("resumen", withCounts(
                i18n.textOrTranslation(ctx.configString("resumen", ""), "sources.summary", lang)
                        .replace("{ingestas}", String.valueOf(stats.totalIngestRuns())),
                Map.of("enfermedades", stats.activeDiseases(), "fuentes", stats.totalSources())));
        out.put("meiliHealthy", searchService.isMeilisearchHealthy());
        out.put("runs", runs.stream().map(this::runToMap).toList());
        out.put("hasRuns", !runs.isEmpty());
        out.put("logLabel", msg.get("sources.log"));
        out.put("columns", List.of(msg.get("sources.source"), msg.get("sources.license"), msg.get("sources.status"),
                msg.get("sources.version"), msg.get("sources.date")).stream().map(c -> Map.of("nombre", c)).toList());
    }

    /** Parte el texto en tramos {@code texto + cifra}: la plantilla escapa cada tramo y resalta las cifras. */
    static List<Map<String, Object>> withCounts(String text, Map<String, ? extends Number> counts) {
        List<Map<String, Object>> parts = new ArrayList<>();
        Matcher m = PLACEHOLDER.matcher(text);
        int from = 0;
        while (m.find()) {
            Number count = counts.get(m.group(1));
            if (count == null) continue;
            parts.add(Map.of("texto", text.substring(from, m.start()), "cifra", count.toString()));
            from = m.end();
        }
        parts.add(Map.of("texto", text.substring(from), "cifra", ""));
        return parts;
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
        String summary = i18n.messagesFor("es").get("organizations.summary");
        return new PageWidgetDefinition(
                "morbirari-organizations",
                "Fundaciones y Organizaciones (GARD)",
                "Referencia Médica",
                "Directorio buscable de fundaciones y asociaciones de pacientes de GARD.",
                "building-library",
                List.of("main"),
                Map.of("resumen", summary),
                List.of(ConfigField.textarea("resumen", "Texto del conteo (el original se traduce solo)", summary)),
                List.of("totalOrganizations", "organizations"),
                """
                <div class="mr-marco mr-organizaciones" style="background:#fbfbfa;color:#1a1a1a;padding:0.5rem 0;">
                  <div class="mr-cuerpo" style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.5rem;margin-bottom:1.25rem;">
                    <p style="color:#5f6368;font-size:0.93rem;margin:0 0 1rem;">{{#each resumen}}{{texto}}<strong>{{cifra}}</strong>{{/each}}</p>
                    <form method="get" action="" style="display:flex;gap:0.5rem;flex-wrap:wrap;">
                      <input type="search" name="org" value="{{orgQuery}}" placeholder="{{placeholder}}" style="flex:1;min-width:220px;padding:0.65rem 0.9rem;border:1px solid #d4d4d0;border-radius:8px;font-size:0.95rem;"/>
                      <button type="submit" style="padding:0.65rem 1.3rem;background:#1a5f7a;color:#fff;border:0;border-radius:8px;font-weight:600;cursor:pointer;">{{searchButton}}</button>
                    </form>
                  </div>
                  <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;">
                    <div style="font-size:0.82rem;color:#5f6368;margin-bottom:0.75rem;">{{shownCount}}</div>
                    {{#if hasOrgs}}
                      {{#each organizations}}
                      <div style="padding:0.85rem 0;border-bottom:1px solid #ececea;">
                        <strong style="font-size:0.98rem;color:#1a1a1a;">{{name}}</strong>
                        {{#if country}}<span style="margin-left:0.5rem;font-size:0.78rem;color:#5f6368;">{{country}}</span>{{/if}}
                      </div>
                      {{/each}}
                    {{else}}
                      <p style="color:#5f6368;font-size:0.9rem;">{{emptyNotice}}</p>
                    {{/if}}
                  </div>
                </div>
                """
        );
    }

    private PageWidgetDefinition sourcesWidget() {
        String summary = i18n.messagesFor("es").get("sources.summary");
        return new PageWidgetDefinition(
                "morbirari-sources",
                "Fuentes y Licencias Morbi Rari",
                "Referencia Médica",
                "Muestra las fuentes científicas abiertas, licencias SPDX y registro de frescura de ingestas ETL.",
                "document-text",
                List.of("main"),
                Map.of("limit", 25, "resumen", summary),
                List.of(
                        ConfigField.textarea("resumen", "Texto del conteo (el original se traduce solo)", summary),
                        ConfigField.number("limit", "Máximo de ingestas a mostrar", "25")),
                List.of("activeDiseases", "totalSources", "runs"),
                """
                <div class="mr-cuerpo" style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.5rem;">
                  <p style="color:#5f6368;font-size:0.94rem;margin:0.1rem 0 1.25rem;">{{#each resumen}}{{texto}}<strong>{{cifra}}</strong>{{/each}}</p>
                  {{#if hasRuns}}
                  <div role="region" aria-label="{{logLabel}}" tabindex="0" style="overflow-x:auto;">
                    <table style="width:100%;border-collapse:collapse;font-size:0.86rem;">
                      <thead><tr style="border-bottom:2px solid #e3e3e0;text-align:left;color:#5f6368;">{{#each columns}}<th style="padding:0.6rem;">{{nombre}}</th>{{/each}}</tr></thead>
                      <tbody>
                        {{#each runs}}
                        <tr style="border-bottom:1px solid #ececea;"><td style="padding:0.6rem;font-weight:600;">{{sourceName}}</td><td style="padding:0.6rem;font-family:monospace;">{{licenseSpdx}}</td><td style="padding:0.6rem;font-family:monospace;">{{status}}</td><td style="padding:0.6rem;">{{sourceVersion}}</td><td style="padding:0.6rem;color:#5f6368;">{{startedAt}}</td></tr>
                        {{/each}}
                      </tbody>
                    </table>
                  </div>
                  {{/if}}
                </div>
                """
        );
    }
}
