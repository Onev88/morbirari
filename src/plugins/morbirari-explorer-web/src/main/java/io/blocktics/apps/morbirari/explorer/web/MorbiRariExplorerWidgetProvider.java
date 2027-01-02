package io.blocktics.apps.morbirari.explorer.web;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariI18nService;
import io.blocktics.apps.morbirari.api.MorbiRariModels.CatalogStats;
import io.blocktics.apps.morbirari.api.MorbiRariModels.HomeRecentDrug;
import io.blocktics.apps.morbirari.api.MorbiRariModels.HomeRecentTrial;
import io.blocktics.apps.morbirari.api.MorbiRariModels.HomeRecentUpdates;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchHit;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchResult;
import io.blocktics.apps.morbirari.api.MorbiRariSearchService;
import io.blocktics.platform.widget.PageWidgetDefinition;
import io.blocktics.platform.widget.PageWidgetDefinition.ConfigField;
import io.blocktics.platform.widget.PageWidgetProvider;
import io.blocktics.platform.widget.PageWidgetRenderContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Componente arrastrable {@code morbirari-explorer} para el Page Builder (ADR-0061).
 */
@Component
@ConditionalOnBean({MorbiRariSearchService.class, MorbiRariCatalogService.class})
public class MorbiRariExplorerWidgetProvider implements PageWidgetProvider {

    private final MorbiRariSearchService searchService;
    private final MorbiRariCatalogService catalogService;
    private final MorbiRariI18nService i18n;

    public MorbiRariExplorerWidgetProvider(
            MorbiRariSearchService searchService,
            MorbiRariCatalogService catalogService,
            MorbiRariI18nService i18n
    ) {
        this.searchService = searchService;
        this.catalogService = catalogService;
        this.i18n = i18n;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public List<PageWidgetDefinition> definitions() {
        String summary = i18n.messagesFor("es").get("home.summary");
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("lang", "es");
        defaults.put("resumen", summary);
        defaults.put("showDisclaimer", true);
        defaults.put("showRecentUpdates", true);
        defaults.put("showPhenotypeFilter", true);

        String template = """
                <div class="mr-marco mr-explorador" style="background:#fbfbfa;color:#1a1a1a;padding:1.25rem 0;">
                  {{#if showDisclaimer}}
                  <div role="note" style="background:#fff8e6;border:1px solid #e6d5a8;color:#6b4e16;border-radius:8px;padding:0.75rem 1rem;font-size:0.86rem;margin-bottom:1.5rem;">
                    {{disclaimer}}
                  </div>
                  {{/if}}
                  <p style="color:#5f6368;margin:0.35rem 0 1.25rem;font-size:0.96rem;">{{resumen}}</p>
                  <form method="get" action="" role="search" style="display:flex;gap:0.5rem;flex-wrap:wrap;background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:0.85rem;margin-bottom:1.25rem;">
                    <input type="search" name="q" value="{{query}}" placeholder="{{placeholder}}"
                           style="flex:1;min-width:240px;padding:0.7rem 0.95rem;border:1px solid #d4d4d0;border-radius:8px;font-size:0.98rem;"/>
                    <button type="submit" style="padding:0.7rem 1.4rem;background:#1a5f7a;color:#fff;border:0;border-radius:8px;font-weight:600;cursor:pointer;">
                      {{searchButton}}
                    </button>
                  </form>
                  {{#if showPhenotypeFilter}}
                  <details class="mr-fenotipos" style="margin-bottom:1.25rem;font-size:0.88rem;"{{#if hpo}} open{{/if}}>
                    <summary style="color:#1a5f7a;cursor:pointer;">{{phenotypeHeading}}</summary>
                    <p style="color:#5f6368;margin:0.5rem 0;">{{phenotypeNote}}</p>
                    <form method="get" action="" style="display:flex;gap:0.5rem;flex-wrap:wrap;">
                      <input type="text" name="hpo" value="{{hpo}}" aria-label="{{phenotypeHeading}}" placeholder="HP:0001250, HP:0001263"
                             style="flex:1;min-width:220px;padding:0.55rem 0.8rem;border:1px solid #d4d4d0;border-radius:8px;"/>
                      <button type="submit" style="padding:0.55rem 1.1rem;background:#1a5f7a;color:#fff;border:0;border-radius:8px;font-weight:600;cursor:pointer;">{{searchButton}}</button>
                    </form>
                  </details>
                  {{/if}}
                  {{#if hasSearch}}
                    {{#if degraded}}
                    <div style="background:#fff8e6;border:1px solid #e6d5a8;color:#6b4e16;border-radius:8px;padding:0.7rem 1rem;font-size:0.85rem;margin-bottom:1rem;">
                      {{degradedNotice}}
                    </div>
                    {{/if}}
                    <div style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;margin-bottom:1.5rem;">
                      <div style="font-size:0.82rem;color:#5f6368;margin-bottom:0.85rem;">{{resultCount}}</div>
                      {{#if hasHits}}
                        {{#each hits}}
                        <article style="padding:0.85rem 0;border-bottom:1px solid #ececea;">
                          <a href="{{url}}" style="color:#1a5f7a;font-weight:700;font-size:1.05rem;text-decoration:none;">{{preferredLabel}}</a>
                          <span style="display:inline-block;margin-left:0.5rem;font-family:monospace;font-size:0.76rem;background:#e8f1f5;color:#1a5f7a;padding:0.12rem 0.45rem;border-radius:4px;">ORPHA:{{orphaCode}}</span>
                          {{#if hasDefinition}}<p style="margin:0.35rem 0 0;font-size:0.88rem;color:#5f6368;">{{definition}}</p>{{/if}}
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
                        <h2 style="font-size:1.05rem;font-weight:700;margin:0 0 0.85rem;color:#1a1a1a;">{{trialsHeading}}</h2>
                        {{#each recentTrials}}
                        <div style="padding:0.7rem 0;border-bottom:1px solid #ececea;">
                          <a href="{{url}}" style="color:#1a5f7a;font-weight:700;font-size:0.94rem;text-decoration:none;">{{diseaseLabel}}</a>
                          <span style="margin-left:0.4rem;font-family:monospace;font-size:0.74rem;background:#e8f1f5;color:#1a5f7a;padding:0.1rem 0.4rem;border-radius:4px;">{{nctId}}</span>
                          <div style="font-size:0.84rem;color:#5f6368;margin-top:0.2rem;">{{trialTitle}}</div>
                        </div>
                        {{/each}}
                      </section>
                      {{/if}}
                      {{#if hasRecentDrugs}}
                      <section style="background:#fff;border:1px solid #e3e3e0;border-radius:10px;padding:1.25rem;">
                        <h2 style="font-size:1.05rem;font-weight:700;margin:0 0 0.85rem;color:#1a1a1a;">{{drugsHeading}}</h2>
                        {{#each recentDrugs}}
                        <div style="padding:0.7rem 0;border-bottom:1px solid #ececea;">
                          <a href="{{url}}" style="color:#1a5f7a;font-weight:700;font-size:0.94rem;text-decoration:none;">{{diseaseLabel}}</a>
                          <span style="margin-left:0.4rem;font-family:monospace;font-size:0.74rem;background:#e8f1f5;color:#1a5f7a;padding:0.1rem 0.4rem;border-radius:4px;">{{agency}}</span>
                          <div style="font-size:0.86rem;font-weight:600;margin-top:0.2rem;">{{displayName}}</div>
                        </div>
                        {{/each}}
                      </section>
                      {{/if}}
                    </div>
                  {{/if}}
                </div>
                """;

        return List.of(new PageWidgetDefinition(
                "morbirari-explorer",
                "Explorador Morbi Rari (SSR)",
                "Referencia Médica",
                "Buscador tolerante a erratas (Meilisearch + fallback pg_trgm), filtro booleano HPO y actividad reciente del catálogo.",
                "magnifying-glass",
                List.of("main", "hero"),
                defaults,
                List.of(
                        ConfigField.select("lang", "Idioma si el del sitio no está disponible", List.of("es", "en", "fr", "it", "pt")),
                        ConfigField.textarea("resumen", "Texto del conteo (el original se traduce solo)", summary),
                        ConfigField.bool("showDisclaimer", "Mostrar el aviso médico (quítalo solo si la página ya lo muestra como contenido)"),
                        ConfigField.bool("showRecentUpdates", "Mostrar ensayos y designaciones recientes"),
                        ConfigField.bool("showPhenotypeFilter", "Mostrar filtro booleano por fenotipos HPO")
                ),
                List.of("activeDiseases", "hits", "recentTrials", "recentDrugs", "degraded"),
                template
        ));
    }

    @Override
    public void enrichContext(String widgetCode, PageWidgetRenderContext ctx, Map<String, Object> out) {
        if (!"morbirari-explorer".equals(widgetCode)) return;
        // BlockTics deja en «lang» el idioma que eligió el visitante (?lang=, cookie o navegador)
        String siteLang = String.valueOf(out.get("lang"));
        String lang = i18n.isSupported(siteLang) ? siteLang : i18n.normalizeLocale(ctx.configString("lang", "es"));
        String query = ctx.queryParam("q");
        String hpo = ctx.queryParam("hpo");

        CatalogStats stats = catalogService.getCatalogStats();
        Map<String, String> msg = i18n.messagesFor(lang);

        out.put("lang", lang);
        out.put("query", query);
        out.put("hpo", hpo);
        out.put("hasSearch", !query.isEmpty() || !hpo.isEmpty());
        out.put("showDisclaimer", !"false".equals(ctx.configString("showDisclaimer", "true")));
        out.put("disclaimer", msg.get("disclaimer.text"));
        out.put("placeholder", msg.get("search.placeholder"));
        out.put("searchButton", msg.get("search.button"));
        out.put("degradedNotice", msg.get("search.degraded"));
        out.put("emptyNotice", msg.get("search.empty"));
        out.put("trialsHeading", msg.get("home.trials"));
        out.put("drugsHeading", msg.get("home.drugs"));
        out.put("phenotypeHeading", msg.get("phenotype.heading"));
        out.put("phenotypeNote", msg.get("phenotype.note"));
        out.put("showPhenotypeFilter", !"false".equals(ctx.configString("showPhenotypeFilter", "true")));
        out.put("activeDiseases", stats.activeDiseases());
        out.put("totalSources", stats.totalSources());
        out.put("totalIngestRuns", stats.totalIngestRuns());
        out.put("resumen", i18n.textOrTranslation(ctx.configString("resumen", ""), "home.summary", lang)
                .replace("{enfermedades}", String.valueOf(stats.activeDiseases()))
                .replace("{fuentes}", String.valueOf(stats.totalSources()))
                .replace("{ingestas}", String.valueOf(stats.totalIngestRuns())));

        if (!hpo.isEmpty()) {
            List<String> hpoIds = Arrays.stream(hpo.split("[,\\s]+")).filter(s -> !s.isBlank()).toList();
            List<SearchHit> hits = catalogService.filterByPhenotypes(hpoIds, lang, 25);
            out.put("hits", hits.stream().map(h -> hitToMap(h, lang)).toList());
            out.put("resultCount", resultCount(msg, hits.size(), "phenotype-boolean"));
            out.put("hasHits", !hits.isEmpty());
            out.put("degraded", false);
        } else if (!query.isEmpty()) {
            SearchResult res = searchService.search(query, lang, 25);
            out.put("hits", res.hits().stream().map(h -> hitToMap(h, lang)).toList());
            out.put("resultCount", resultCount(msg, res.hits().size(), res.engine()));
            out.put("hasHits", !res.hits().isEmpty());
            out.put("degraded", res.degraded());
        } else {
            HomeRecentUpdates updates = catalogService.getHomeRecentUpdates(lang, 4);
            out.put("recentTrials", updates.trials().stream().map(t -> trialToMap(t, lang)).toList());
            out.put("hasRecentTrials", !updates.trials().isEmpty());
            out.put("recentDrugs", updates.drugs().stream().map(d -> drugToMap(d, lang)).toList());
            out.put("hasRecentDrugs", !updates.drugs().isEmpty());
        }
    }

    private static String resultCount(Map<String, String> msg, int total, String engine) {
        return msg.getOrDefault("search.count", "{total}").replace("{total}", String.valueOf(total)).replace("{motor}", engine);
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
}
