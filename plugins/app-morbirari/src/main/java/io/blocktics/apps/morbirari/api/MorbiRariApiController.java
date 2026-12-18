package io.blocktics.apps.morbirari.api;

import io.blocktics.apps.morbirari.model.MorbiRariModels.CatalogStats;
import io.blocktics.apps.morbirari.model.MorbiRariModels.DiseaseDetail;
import io.blocktics.apps.morbirari.model.MorbiRariModels.IngestRunItem;
import io.blocktics.apps.morbirari.model.MorbiRariModels.SearchResult;
import io.blocktics.apps.morbirari.repository.MorbiRariRepository;
import io.blocktics.apps.morbirari.service.MorbiRariI18nService;
import io.blocktics.apps.morbirari.service.MorbiRariSearchService;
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
public class MorbiRariApiController {

    private final MorbiRariSearchService searchService;
    private final MorbiRariRepository repository;
    private final MorbiRariI18nService i18n;

    public MorbiRariApiController(
            MorbiRariSearchService searchService,
            MorbiRariRepository repository,
            MorbiRariI18nService i18n
    ) {
        this.searchService = searchService;
        this.repository = repository;
        this.i18n = i18n;
    }

    @GetMapping("/public/search")
    public SearchResult search(
            @RequestParam String q,
            @RequestParam(defaultValue = "es") String lang,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return searchService.search(q, i18n.normalizeLocale(lang), limit);
    }

    @GetMapping("/public/diseases/{slug}")
    public ResponseEntity<DiseaseDetail> disease(
            @PathVariable String slug,
            @RequestParam(defaultValue = "es") String lang
    ) {
        return repository.findDiseaseBySlug(slug, i18n.normalizeLocale(lang))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/admin/ingest-runs")
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public Map<String, Object> ingestRuns(@RequestParam(defaultValue = "30") int limit) {
        CatalogStats stats = repository.getCatalogStats();
        List<IngestRunItem> runs = repository.listIngestRuns(limit);
        return Map.of(
                "stats", stats,
                "meilisearchHealthy", searchService.isMeilisearchHealthy(),
                "runs", runs
        );
    }
}
