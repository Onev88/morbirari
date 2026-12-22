package io.blocktics.apps.morbirari.rest;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariI18nService;
import io.blocktics.apps.morbirari.api.MorbiRariModels.CatalogStats;
import io.blocktics.apps.morbirari.api.MorbiRariModels.DiseaseDetail;
import io.blocktics.apps.morbirari.api.MorbiRariModels.IngestRunItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchResult;
import io.blocktics.apps.morbirari.api.MorbiRariSearchService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/morbirari")
@ConditionalOnBean({MorbiRariSearchService.class, MorbiRariCatalogService.class})
public class MorbiRariApiController {

    private final MorbiRariSearchService searchService;
    private final MorbiRariCatalogService catalogService;
    private final MorbiRariI18nService i18n;

    public MorbiRariApiController(
            MorbiRariSearchService searchService,
            MorbiRariCatalogService catalogService,
            MorbiRariI18nService i18n
    ) {
        this.searchService = searchService;
        this.catalogService = catalogService;
        this.i18n = i18n;
    }

    @GetMapping("/public/search")
    public SearchResult search(
            @RequestParam String q,
            @RequestParam(defaultValue = "es") String lang,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return searchService.search(q, i18n.normalizeLocale(lang), Math.max(1, Math.min(limit, 50)));
    }

    @GetMapping("/public/diseases/{slug}")
    public ResponseEntity<DiseaseDetail> disease(
            @PathVariable String slug,
            @RequestParam(defaultValue = "es") String lang
    ) {
        return catalogService.findDiseaseBySlug(slug, i18n.normalizeLocale(lang))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/admin/ingest-runs")
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public Map<String, Object> ingestRuns(@RequestParam(defaultValue = "30") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        CatalogStats stats = catalogService.getCatalogStats();
        List<IngestRunItem> runs = catalogService.listIngestRuns(safeLimit);
        return Map.of(
                "stats", stats,
                "meilisearchHealthy", searchService.isMeilisearchHealthy(),
                "runs", runs
        );
    }
}
