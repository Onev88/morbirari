package io.blocktics.apps.morbirari.widget;

import io.blocktics.apps.morbirari.model.MorbiRariModels.CatalogStats;
import io.blocktics.apps.morbirari.model.MorbiRariModels.HomeRecentDrug;
import io.blocktics.apps.morbirari.model.MorbiRariModels.HomeRecentTrial;
import io.blocktics.apps.morbirari.model.MorbiRariModels.HomeRecentUpdates;
import io.blocktics.apps.morbirari.model.MorbiRariModels.IngestRunItem;
import io.blocktics.apps.morbirari.model.MorbiRariModels.SearchHit;
import io.blocktics.apps.morbirari.model.MorbiRariModels.SearchResult;
import io.blocktics.apps.morbirari.repository.MorbiRariRepository;
import io.blocktics.apps.morbirari.service.MorbiRariI18nService;
import io.blocktics.apps.morbirari.service.MorbiRariSearchService;
import io.blocktics.platform.widget.PageWidgetDefinition;
import io.blocktics.platform.widget.PageWidgetDefinition.ConfigField;
import io.blocktics.platform.widget.PageWidgetProvider;
import io.blocktics.platform.widget.PageWidgetRenderContext;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aporta los widgets CMS nativos de Morbi Rari para que las páginas públicas del sitio BlockTics
 * ({@code inicio}, {@code fuentes}, {@code aviso-medico}) rendericen el catálogo SSR completo
 * con la paleta clínica editorial de Morbi Rari ({@code #1a5f7a} / {@code #fbfbfa}) y sin JS obligatorio.
 */
@Component
public class MorbiRariPageWidgetProvider implements PageWidgetProvider {

    private final MorbiRariSearchService searchService;
    private final MorbiRariRepository repository;
    private final MorbiRariI18nService i18n;

    public MorbiRariPageWidgetProvider(
            MorbiRariSearchService searchService,
            MorbiRariRepository repository,
            MorbiRariI18nService i18n
    ) {
        this.searchService = searchService;
        this.repository = repository;
        this.i18n = i18n;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public List<PageWidgetDefinition> definitions() {
        return List.of(explorerWidget(), organizationsWidget(), sourcesWidget(), disclaimerWidget());
    }

    @Override
    public void enrichContext(String widgetCode,
                              PageWidgetRenderContext renderContext,
                              Map<String, Object> templateContext) {
        switch (widgetCode) {
            case "morbirari-explorer" -> enrichExplorer(renderContext, templateContext);
            case "morbirari-organizations" -> enrichOrganizations(renderContext, templateContext);
            case "morbirari-sources" -> enrichSources(renderContext, templateContext);
            case "morbirari-disclaimer" -> enrichDisclaimer(renderContext, templateContext);
            default -> {}
        }
    }

    private void enrichExplorer(PageWidgetRenderContext ctx, Map<String, Object> out) {
        String lang = i18n.normalizeLocale(ctx.queryParam("lang").isEmpty()
                ? ctx.configString("lang", "es")
                : ctx.queryParam("lang"));
        String query = ctx.queryParam("q");
        String hpo = ctx.queryParam("hpo");

        CatalogStats stats = repository.getCatalogStats();
        Map<String, String> msg = i18n.messagesFor(lang);

        out.put("lang", lang);
        out.put("query", query);
        out.put("hpo", hpo);
        out.put("hasSearch", !query.isEmpty() || !hpo.isEmpty());
        out.put("disclaimer", msg.get("disclaimer.text"));
        out.put("placeholder", msg.get("search.placeholder"));
        out.put("searchButton", msg.get("search.button"));
        out.put("degradedNotice", msg.get("search.degraded"));
        out.put("emptyNotice", msg.get("search.empty"));
        out.put("phenotypeHeading", msg.get("phenotype.heading"));
        out.put("phenotypeNote", msg.get("phenotype.note"));
        out.put("activeDiseases", stats.activeDiseases());
        out.put("totalSources", stats.totalSources());
        out.put("totalIngestRuns", stats.totalIngestRuns());

        if (!hpo.isEmpty()) {
            List<String> hpoIds = Arrays.stream(hpo.split("[,\\s]+")).filter(s -> !s.isBlank()).toList();
            List<SearchHit> hits = repository.filterByPhenotypes(hpoIds, lang, 25);
            out.put("hits", hits.stream().map(h -> hitToMap(h, lang)).toList());
            out.put("hitCount", hits.size());
            out.put("hasHits", !hits.isEmpty());
            out.put("degraded", false);
            out.put("engine", "phenotype-boolean");
        } else if (!query.isEmpty()) {
            SearchResult res = searchService.search(query, lang, 25);
            out.put("hits", res.hits().stream().map(h -> hitToMap(h, lang)).toList());
            out.put("hitCount", res.hits().size());
            out.put("hasHits", !res.hits().isEmpty());
            out.put("degraded", res.degraded());
            out.put("engine", res.engine());
        } else {
            HomeRecentUpdates updates = repository.getHomeRecentUpdates(lang, 4);
            out.put("recentTrials", updates.trials().stream().map(t -> trialToMap(t, lang)).toList());
            out.put("hasRecentTrials", !updates.trials().isEmpty());
            out.put("recentDrugs", updates.drugs().stream().map(d -> drugToMap(d, lang)).toList());
            out.put("hasRecentDrugs", !updates.drugs().isEmpty());
        }
    }

    private void enrichOrganizations(PageWidgetRenderContext ctx, Map<String, Object> out) {
        String q = ctx.queryParam("org");
        var orgs = repository.searchOrganizations(q, 50);
        out.put("orgQuery", q);
        out.put("totalOrganizations", repository.countOrganizations());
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

    private void enrichSources(PageWidgetRenderContext ctx, Map<String, Object> out) {
        CatalogStats stats = repository.getCatalogStats();
        List<IngestRunItem> runs = repository.listIngestRuns(25);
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

    private Map<String, Object> hitToMap(SearchHit h, String lang) {
        Map<String, Object> m = new HashMap<>();
        m.put("url", "/mr/" + lang + "/d/" + h.slug());
        m.put("slug", h.slug());
        m.put("orphaCode", h.orphaCode());
        m.put("preferredLabel", h.preferredLabel());
        m.put("definition", h.definition() != null ? h.definition() : "");
        m.put("hasDefinition", h.definition() != null && !h.definition().isBlank());
        return m;
    }

    private Map<String, Object> trialToMap(HomeRecentTrial t, String lang) {
        Map<String, Object> m = new HashMap<>();
        m.put("url", "/mr/" + lang + "/d/" + t.diseaseSlug());
        m.put("diseaseLabel", t.diseaseLabel());
        m.put("nctId", t.nctId());
        m.put("trialTitle", t.trialTitle());
        m.put("trialStatus", t.trialStatus());
        m.put("lastUpdate", t.lastUpdate() != null ? t.lastUpdate() : "");
        return m;
    }

    private Map<String, Object> drugToMap(HomeRecentDrug d, String lang) {
        Map<String, Object> m = new HashMap<>();
        m.put("url", "/mr/" + lang + "/d/" + d.diseaseSlug());
        m.put("diseaseLabel", d.diseaseLabel());
        m.put("agency", d.agency());
        m.put("displayName", d.medicineName() != null && !d.medicineName().isBlank() ? d.medicineName() : d.activeSubstance());
        m.put("designationDate", d.designationDate() != null ? d.designationDate() : "");
        return m;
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

    private PageWidgetDefinition explorerWidget() {
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("lang", "es");
        defaults.put("showRecentUpdates", true);
        defaults.put("showPhenotypeFilter", true);

        String template = """
                <div style="background:#fbfbfa;color:#1a1a1a;padding:1.25rem 0;">
                  <div style="background:#fff8e6;border:1px solid #e6d5a8;color:#6b4e16;border-radius:8px;padding:0.75rem 1rem;font-size:0.86rem;margin-bottom:1.5rem;">
                    {{disclaimer}}
                  </div>

                  <div style="display:flex;justify-content:space-between;align-items:flex-end;flex-wrap:wrap;gap:1rem;margin-bottom:1.25rem;">
                    <div>
                      <h1 style="font-size:2rem;font-weight:800;color:#1a1a1a;margin:0;">Morbi Rari</h1>
                      <p style="color:#5f6368;margin:0.35rem 0 0;font-size:0.96rem;">
                        Referencia abierta sobre enfermedades raras — {{activeDiseases}} enfermedades activas · {{totalSources}} fuentes · {{totalIngestRuns}} ingestas verificadas.
                      </p>
                    </div>
                    <div style="display:flex;gap:0.4rem;">
                      <a href="/mr/es" style="padding:0.3rem 0.6rem;border-radius:6px;background:#1a5f7a;color:#fff;font-size:0.78rem;font-weight:600;text-decoration:none;">ES</a>
                      <a href="/mr/en" style="padding:0.3rem 0.6rem;border-radius:6px;background:#e8f1f5;color:#1a5f7a;font-size:0.78rem;font-weight:600;text-decoration:none;">EN</a>
                      <a href="/mr/fr" style="padding:0.3rem 0.6rem;border-radius:6px;background:#e8f1f5;color:#1a5f7a;font-size:0.78rem;font-weight:600;text-decoration:none;">FR</a>
                      <a href="/mr/it" style="padding:0.3rem 0.6rem;border-radius:6px;background:#e8f1f5;color:#1a5f7a;font-size:0.78rem;font-weight:600;text-decoration:none;">IT</a>
                      <a href="/mr/pt" style="padding:0.3rem 0.6rem;border-radius:6px;background:#e8f1f5;color:#1a5f7a;font-size:0.78rem;font-weight:600;text-decoration:none;">PT</a>
                    </div>
                  </div>

                  <form method="get" action="" role="search" style="display:flex;gap:0.5rem;flex-wrap:wrap;background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:0.85rem;margin-bottom:1.25rem;">
                    <input type="search" name="q" value="{{query}}" placeholder="{{placeholder}}"
                           style="flex:1;min-width:240px;padding:0.7rem 0.95rem;border:1px solid #d4d4d0;border-radius:8px;font-size:0.98rem;"/>
                    <button type="submit" style="padding:0.7rem 1.4rem;background:#1a5f7a;color:#fff;border:0;border-radius:8px;font-weight:600;cursor:pointer;">
                      {{searchButton}}
                    </button>
                  </form>

                  {{#if hasSearch}}
                    {{#if degraded}}
                    <div style="background:#fff8e6;border:1px solid #e6d5a8;color:#6b4e16;border-radius:8px;padding:0.7rem 1rem;font-size:0.85rem;margin-bottom:1rem;">
                      {{degradedNotice}}
                    </div>
                    {{/if}}
                    <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;margin-bottom:1.5rem;">
                      <div style="font-size:0.82rem;color:#5f6368;margin-bottom:0.85rem;">
                        {{hitCount}} resultado(s) · motor: {{engine}}
                      </div>
                      {{#if hasHits}}
                        {{#each hits}}
                        <article style="padding:0.85rem 0;border-bottom:1px solid #ececea;">
                          <a href="{{url}}" style="color:#1a5f7a;font-weight:700;font-size:1.05rem;text-decoration:none;">{{preferredLabel}}</a>
                          <span style="display:inline-block;margin-left:0.5rem;font-family:monospace;font-size:0.76rem;background:#e8f1f5;color:#1a5f7a;padding:0.12rem 0.45rem;border-radius:4px;">ORPHA:{{orphaCode}}</span>
                          {{#if hasDefinition}}
                          <p style="margin:0.35rem 0 0;font-size:0.88rem;color:#5f6368;">{{definition}}</p>
                          {{/if}}
                        </article>
                        {{/each}}
                      {{else}}
                        <p style="color:#5f6368;font-size:0.92rem;margin:0;">{{emptyNotice}}</p>
                      {{/if}}
                    </div>
                  {{else}}
                    <div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(320px,1fr));gap:1.25rem;margin-bottom:1.5rem;">
                      {{#if hasRecentTrials}}
                      <section style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;">
                        <h2 style="font-size:1.05rem;font-weight:700;margin:0 0 0.85rem;color:#1a1a1a;">Ensayos clínicos recientes</h2>
                        {{#each recentTrials}}
                        <div style="padding:0.7rem 0;border-bottom:1px solid #ececea;">
                          <a href="{{url}}" style="color:#1a5f7a;font-weight:700;font-size:0.94rem;text-decoration:none;">{{diseaseLabel}}</a>
                          <span style="margin-left:0.4rem;font-family:monospace;font-size:0.74rem;background:#e8f1f5;color:#1a5f7a;padding:0.1rem 0.4rem;border-radius:4px;">{{nctId}}</span>
                          <div style="font-size:0.84rem;color:#5f6368;margin-top:0.2rem;">{{trialTitle}}</div>
                          <div style="font-size:0.76rem;color:#5f6368;margin-top:0.15rem;">{{trialStatus}} {{#if lastUpdate}}· {{lastUpdate}}{{/if}}</div>
                        </div>
                        {{/each}}
                      </section>
                      {{/if}}

                      {{#if hasRecentDrugs}}
                      <section style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;">
                        <h2 style="font-size:1.05rem;font-weight:700;margin:0 0 0.85rem;color:#1a1a1a;">Designaciones de fármacos huérfanos</h2>
                        {{#each recentDrugs}}
                        <div style="padding:0.7rem 0;border-bottom:1px solid #ececea;">
                          <a href="{{url}}" style="color:#1a5f7a;font-weight:700;font-size:0.94rem;text-decoration:none;">{{diseaseLabel}}</a>
                          <span style="margin-left:0.4rem;font-family:monospace;font-size:0.74rem;background:#e8f1f5;color:#1a5f7a;padding:0.1rem 0.4rem;border-radius:4px;">{{agency}}</span>
                          <div style="font-size:0.86rem;font-weight:600;margin-top:0.2rem;">{{displayName}}</div>
                          {{#if designationDate}}<div style="font-size:0.76rem;color:#5f6368;">{{designationDate}}</div>{{/if}}
                        </div>
                        {{/each}}
                      </section>
                      {{/if}}
                    </div>
                  {{/if}}

                  <section style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;">
                    <h2 style="font-size:1rem;font-weight:700;margin:0 0 0.25rem;">{{phenotypeHeading}}</h2>
                    <p style="font-size:0.82rem;color:#5f6368;margin:0 0 0.75rem;">{{phenotypeNote}}</p>
                    <form method="get" action="" style="display:flex;gap:0.5rem;flex-wrap:wrap;">
                      <input type="text" name="hpo" value="{{hpo}}" placeholder="HP:0001250, HP:0001263"
                             style="flex:1;min-width:220px;padding:0.65rem 0.9rem;border:1px solid #d4d4d0;border-radius:8px;font-size:0.92rem;"/>
                      <button type="submit" style="padding:0.65rem 1.25rem;background:#104281;color:#fff;border:0;border-radius:8px;font-weight:600;cursor:pointer;">
                        {{searchButton}}
                      </button>
                    </form>
                  </section>
                </div>
                """;

        return new PageWidgetDefinition(
                "morbirari-explorer",
                "Explorador Morbi Rari (SSR)",
                "Referencia Médica",
                "Buscador tolerante a erratas (Meilisearch + fallback pg_trgm), filtro booleano HPO y actividad reciente del catálogo de enfermedades raras.",
                "magnifying-glass",
                List.of("main", "hero"),
                defaults,
                List.of(
                        ConfigField.select("lang", "Idioma por defecto", List.of("es", "en", "fr", "it", "pt")),
                        ConfigField.bool("showRecentUpdates", "Mostrar ensayos y designaciones recientes"),
                        ConfigField.bool("showPhenotypeFilter", "Mostrar filtro booleano por fenotipos HPO")
                ),
                List.of("activeDiseases", "hits", "recentTrials", "recentDrugs", "degraded"),
                template
        );
    }

    private PageWidgetDefinition organizationsWidget() {
        String template = """
                <div style="background:#fbfbfa;color:#1a1a1a;padding:0.5rem 0;">
                  <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.5rem;margin-bottom:1.25rem;">
                    <h1 style="font-size:1.75rem;font-weight:800;margin:0 0 0.4rem;">Fundaciones y Asociaciones de Pacientes (GARD)</h1>
                    <p style="color:#5f6368;font-size:0.93rem;margin:0 0 1rem;">
                      Directorio abierto de <strong>{{totalOrganizations}}</strong> organizaciones y fundaciones de apoyo, registros de pacientes y directorios de especialistas (dominio público GARD / NIH).
                    </p>
                    <form method="get" action="" style="display:flex;gap:0.5rem;flex-wrap:wrap;">
                      <input type="search" name="org" value="{{orgQuery}}" placeholder="Buscar fundación, organización o país..."
                             style="flex:1;min-width:220px;padding:0.65rem 0.9rem;border:1px solid #d4d4d0;border-radius:8px;font-size:0.95rem;"/>
                      <button type="submit" style="padding:0.65rem 1.3rem;background:#1a5f7a;color:#fff;border:0;border-radius:8px;font-weight:600;cursor:pointer;">Buscar</button>
                    </form>
                  </div>

                  <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;">
                    <div style="font-size:0.82rem;color:#5f6368;margin-bottom:0.75rem;">Mostrando {{shownCount}} organización(es)</div>
                    {{#if hasOrgs}}
                      {{#each organizations}}
                      <div style="padding:0.85rem 0;border-bottom:1px solid #ececea;">
                        <div style="display:flex;justify-content:space-between;gap:0.75rem;flex-wrap:wrap;align-items:center;">
                          <strong style="font-size:0.98rem;color:#1a1a1a;">{{name}}</strong>
                          {{#if country}}<span style="font-size:0.78rem;color:#5f6368;">{{country}}</span>{{/if}}
                        </div>
                        <div style="display:flex;flex-wrap:wrap;gap:0.45rem;margin-top:0.4rem;">
                          {{#if website}}<a href="{{website}}" target="_blank" rel="noopener noreferrer" style="font-size:0.78rem;background:#e8f1f5;color:#1a5f7a;padding:0.18rem 0.55rem;border-radius:6px;text-decoration:none;font-weight:600;">Sitio web ↗</a>{{/if}}
                          {{#if expertDirectoryUrl}}<a href="{{expertDirectoryUrl}}" target="_blank" rel="noopener noreferrer" style="font-size:0.78rem;background:#e8f1f5;color:#1a5f7a;padding:0.18rem 0.55rem;border-radius:6px;text-decoration:none;font-weight:600;">Directorio de especialistas ↗</a>{{/if}}
                          {{#if patientRegistryUrl}}<a href="{{patientRegistryUrl}}" target="_blank" rel="noopener noreferrer" style="font-size:0.78rem;background:#e8f1f5;color:#1a5f7a;padding:0.18rem 0.55rem;border-radius:6px;text-decoration:none;font-weight:600;">Registro de pacientes ↗</a>{{/if}}
                        </div>
                      </div>
                      {{/each}}
                    {{else}}
                      <p style="color:#5f6368;font-size:0.9rem;">No se encontraron organizaciones con ese criterio.</p>
                    {{/if}}
                  </div>
                </div>
                """;
        return new PageWidgetDefinition(
                "morbirari-organizations",
                "Fundaciones y Organizaciones (GARD)",
                "Referencia Médica",
                "Directorio buscable de fundaciones y asociaciones de pacientes de GARD con sitios web, registros y directorios de especialistas.",
                "building-library",
                List.of("main"),
                Map.of(),
                List.of(),
                List.of("totalOrganizations", "organizations"),
                template
        );
    }

    private PageWidgetDefinition sourcesWidget() {
        String template = """
                <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.5rem;">
                  <h1 style="font-size:1.75rem;font-weight:800;margin:0 0 0.5rem;color:#1a1a1a;">Fuentes Científicas, Licencias y Frescura</h1>
                  <p style="color:#5f6368;font-size:0.94rem;margin:0 0 1.25rem;">
                    Cada dato en Morbi Rari conserva su procedencia y fecha de recuperación. Catálogo activo: <strong>{{activeDiseases}}</strong> enfermedades en <strong>{{totalSources}}</strong> fuentes ({{totalIngestRuns}} ingestas).
                  </p>
                  {{#if hasRuns}}
                  <div style="overflow-x:auto;">
                    <table style="width:100%;border-collapse:collapse;font-size:0.86rem;">
                      <thead>
                        <tr style="border-bottom:2px solid #e3e3e0;text-align:left;color:#5f6368;">
                          <th style="padding:0.6rem;">Fuente</th>
                          <th style="padding:0.6rem;">Licencia SPDX</th>
                          <th style="padding:0.6rem;">Estado</th>
                          <th style="padding:0.6rem;">Versión</th>
                          <th style="padding:0.6rem;">Fecha</th>
                        </tr>
                      </thead>
                      <tbody>
                        {{#each runs}}
                        <tr style="border-bottom:1px solid #ececea;">
                          <td style="padding:0.6rem;font-weight:600;">{{sourceName}}</td>
                          <td style="padding:0.6rem;font-family:monospace;">{{licenseSpdx}}</td>
                          <td style="padding:0.6rem;font-family:monospace;">{{status}}</td>
                          <td style="padding:0.6rem;">{{sourceVersion}}</td>
                          <td style="padding:0.6rem;color:#5f6368;">{{startedAt}}</td>
                        </tr>
                        {{/each}}
                      </tbody>
                    </table>
                  </div>
                  {{/if}}
                </div>
                """;
        return new PageWidgetDefinition(
                "morbirari-sources",
                "Fuentes y Licencias Morbi Rari",
                "Referencia Médica",
                "Muestra las fuentes científicas abiertas, licencias SPDX y el registro de frescura de ingestas ETL.",
                "document-text",
                List.of("main"),
                Map.of("limit", 25),
                List.of(ConfigField.number("limit", "Máximo de ingestas a mostrar", "25")),
                List.of("activeDiseases", "totalSources", "runs"),
                template
        );
    }

    private PageWidgetDefinition disclaimerWidget() {
        String template = """
                <article style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.75rem;line-height:1.7;">
                  <div style="background:#fff8e6;border:1px solid #e6d5a8;color:#6b4e16;border-radius:8px;padding:0.9rem 1.1rem;font-weight:600;margin-bottom:1.25rem;">
                    {{disclaimer}}
                  </div>
                  <h1 style="font-size:1.65rem;font-weight:800;margin:0 0 0.75rem;">Alcance y Principios de Morbi Rari</h1>
                  <ul style="padding-left:1.25rem;color:#333;">
                    <li><strong>Obra de referencia, no dispositivo médico:</strong> Morbi Rari consolida fichas de fuentes públicas (Orphanet, HPO, MONDO, EMA, ClinicalTrials.gov, GARD) sin emitir diagnósticos ni recomendaciones terapéuticas.</li>
                    <li><strong>Filtro por fenotipos sin puntuación (ADR-0002):</strong> La exploración por términos HPO realiza recuperación booleana determinista sin porcentajes de probabilidad ni inferencia clínica.</li>
                    <li><strong>Distinción regulatoria:</strong> Una designación de medicamento huérfano no equivale automáticamente a una autorización de comercialización; los ensayos clínicos listados corresponden a actividad investigadora.</li>
                    <li><strong>Respeto estricto a licencias:</strong> OMIM se referencia únicamente mediante enlace externo a su código MIM sin derivar texto propietario.</li>
                  </ul>
                </article>
                """;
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
                template
        );
    }
}
