package io.blocktics.apps.morbirari.admin.web;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariSearchService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin/morbirari")
@ConditionalOnBean({MorbiRariCatalogService.class, MorbiRariSearchService.class})
public class MorbiRariAdminController {

    private final MorbiRariCatalogService catalogService;
    private final MorbiRariSearchService searchService;

    public MorbiRariAdminController(MorbiRariCatalogService catalogService, MorbiRariSearchService searchService) {
        this.catalogService = catalogService;
        this.searchService = searchService;
    }

    @GetMapping
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public String monitor(Model model) {
        model.addAttribute("stats", catalogService.getCatalogStats());
        model.addAttribute("runs", catalogService.listIngestRuns(50));
        model.addAttribute("meiliHealthy", searchService.isMeilisearchHealthy());
        return "morbirari/admin/monitor";
    }

    @GetMapping("/widgets/ingests")
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public String ingestsWidget(Model model) {
        model.addAttribute("stats", catalogService.getCatalogStats());
        model.addAttribute("recentRuns", catalogService.listIngestRuns(5));
        model.addAttribute("meiliHealthy", searchService.isMeilisearchHealthy());
        return "morbirari/widgets/ingests";
    }
}
