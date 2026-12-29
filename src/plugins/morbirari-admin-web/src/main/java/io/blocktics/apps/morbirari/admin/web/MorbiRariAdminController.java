package io.blocktics.apps.morbirari.admin.web;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariSearchService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.View;

@Controller
@RequestMapping("/admin/morbirari")
@ConditionalOnBean({MorbiRariCatalogService.class, MorbiRariSearchService.class})
public class MorbiRariAdminController {

    private final MorbiRariCatalogService catalogService;
    private final MorbiRariSearchService searchService;
    private final PluginTemplates templates;

    public MorbiRariAdminController(MorbiRariCatalogService catalogService, MorbiRariSearchService searchService,
                                    PluginTemplates templates) {
        this.catalogService = catalogService;
        this.searchService = searchService;
        this.templates = templates;
    }

    @GetMapping
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public View monitor(Model model) {
        model.addAttribute("stats", catalogService.getCatalogStats());
        model.addAttribute("runs", catalogService.listIngestRuns(50));
        model.addAttribute("meiliHealthy", searchService.isMeilisearchHealthy());
        return templates.view("morbirari/admin/monitor");
    }

    @GetMapping("/widgets/ingests")
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public View ingestsWidget(Model model) {
        model.addAttribute("stats", catalogService.getCatalogStats());
        model.addAttribute("recentRuns", catalogService.listIngestRuns(5));
        model.addAttribute("meiliHealthy", searchService.isMeilisearchHealthy());
        return templates.view("morbirari/widgets/ingests");
    }
}
