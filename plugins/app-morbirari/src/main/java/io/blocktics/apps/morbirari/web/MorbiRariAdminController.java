package io.blocktics.apps.morbirari.web;

import io.blocktics.apps.morbirari.repository.MorbiRariRepository;
import io.blocktics.apps.morbirari.service.MorbiRariSearchService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin/morbirari")
public class MorbiRariAdminController {

    private final MorbiRariRepository repository;
    private final MorbiRariSearchService searchService;

    public MorbiRariAdminController(MorbiRariRepository repository, MorbiRariSearchService searchService) {
        this.repository = repository;
        this.searchService = searchService;
    }

    @GetMapping
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public String monitor(Model model) {
        model.addAttribute("stats", repository.getCatalogStats());
        model.addAttribute("runs", repository.listIngestRuns(50));
        model.addAttribute("meiliHealthy", searchService.isMeilisearchHealthy());
        return "morbirari/admin/monitor";
    }

    @GetMapping("/widgets/ingests")
    @PreAuthorize("@access.can('morbirari:monitor:read')")
    public String ingestsWidget(Model model) {
        model.addAttribute("stats", repository.getCatalogStats());
        model.addAttribute("recentRuns", repository.listIngestRuns(5));
        model.addAttribute("meiliHealthy", searchService.isMeilisearchHealthy());
        return "morbirari/widgets/ingests";
    }
}
