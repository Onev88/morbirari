package io.blocktics.apps.morbirari.explorer.web;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariI18nService;
import io.blocktics.apps.morbirari.api.MorbiRariModels.DiseaseDetail;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchHit;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchResult;
import io.blocktics.apps.morbirari.api.MorbiRariSearchService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.view.RedirectView;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Controller
@RequestMapping("/mr")
@ConditionalOnBean({MorbiRariSearchService.class, MorbiRariCatalogService.class})
public class MorbiRariPublicController {

    private final MorbiRariSearchService searchService;
    private final MorbiRariCatalogService catalogService;
    private final MorbiRariI18nService i18n;
    private final PluginTemplates templates;

    public MorbiRariPublicController(
            MorbiRariSearchService searchService,
            MorbiRariCatalogService catalogService,
            MorbiRariI18nService i18n,
            PluginTemplates templates
    ) {
        this.searchService = searchService;
        this.catalogService = catalogService;
        this.i18n = i18n;
        this.templates = templates;
    }

    @GetMapping({"", "/"})
    public View rootRedirect() {
        return new RedirectView("/mr/es", true);
    }

    @GetMapping("/{lang}")
    public View home(
            @PathVariable String lang,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String hpo,
            HttpServletRequest request,
            Model model
    ) {
        if (!i18n.isSupported(lang)) {
            return new RedirectView("/mr/es", true);
        }
        String normalized = i18n.normalizeLocale(lang);
        model.addAttribute("lang", normalized);
        model.addAttribute("locales", i18n.supportedLocales());
        model.addAttribute("localeNames", localeNames());
        model.addAttribute("msg", i18n.messagesFor(normalized));
        model.addAttribute("query", q != null ? q : "");
        model.addAttribute("hpo", hpo != null ? hpo : "");
        model.addAttribute("stats", catalogService.getCatalogStats());
        model.addAttribute("recentUpdates", catalogService.getHomeRecentUpdates(normalized, 5));
        model.addAttribute("canonicalUrl", baseUrl(request) + "/mr/" + normalized);
        model.addAttribute("baseUrl", baseUrl(request));

        if (hpo != null && !hpo.isBlank()) {
            List<String> hpoIds = Arrays.stream(hpo.split("[,\\s]+")).filter(s -> !s.isBlank()).toList();
            List<SearchHit> hits = catalogService.filterByPhenotypes(hpoIds, normalized, 30);
            model.addAttribute("results", new SearchResult(hits, false, "phenotype-boolean"));
        } else if (q != null && !q.isBlank()) {
            model.addAttribute("results", searchService.search(q, normalized, 25));
        }

        return templates.view("morbirari/public/index");
    }

    @GetMapping("/{lang}/d/{slug}")
    public View diseaseDetail(
            @PathVariable String lang,
            @PathVariable String slug,
            HttpServletRequest request,
            Model model
    ) {
        if (!i18n.isSupported(lang)) {
            return new RedirectView("/mr/es/d/" + slug, true);
        }
        String normalized = i18n.normalizeLocale(lang);
        DiseaseDetail detail = catalogService.findDiseaseBySlug(slug, normalized)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Enfermedad no encontrada"));

        List<String> trialCountries = detail.trials().stream()
                .flatMap(t -> t.countries().stream())
                .distinct()
                .sorted()
                .toList();
        long recruitingCount = detail.trials().stream()
                .filter(t -> "RECRUITING".equalsIgnoreCase(t.status()))
                .count();
        var researchInstitutes = detail.trials().stream()
                .flatMap(t -> t.locations().stream()
                        .filter(l -> l.facility() != null && !l.facility().isBlank())
                        .map(l -> java.util.Map.of(
                                "facility", l.facility(),
                                "city", l.city() != null ? l.city() : "",
                                "country", l.country() != null ? l.country() : "",
                                "nctId", t.nctId(),
                                "recruiting", "RECRUITING".equalsIgnoreCase(t.status())
                        )))
                .collect(java.util.stream.Collectors.collectingAndThen(
                        java.util.stream.Collectors.toMap(
                                m -> m.get("facility") + "|" + m.get("country"),
                                m -> m,
                                (a, b) -> Boolean.TRUE.equals(a.get("recruiting")) ? a : b,
                                java.util.LinkedHashMap::new
                        ),
                        m -> java.util.List.copyOf(m.values())
                ));

        model.addAttribute("lang", normalized);
        model.addAttribute("locales", i18n.supportedLocales());
        model.addAttribute("localeNames", localeNames());
        model.addAttribute("msg", i18n.messagesFor(normalized));
        model.addAttribute("disease", detail);
        model.addAttribute("trialCountries", trialCountries);
        model.addAttribute("recruitingCount", recruitingCount);
        model.addAttribute("researchInstitutes", researchInstitutes);
        model.addAttribute("baseUrl", baseUrl(request));
        model.addAttribute("canonicalUrl", baseUrl(request) + "/mr/" + normalized + "/d/" + detail.slug());
        return templates.view("morbirari/public/disease");
    }

    @GetMapping(value = "/{lang}/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap(@PathVariable String lang, HttpServletRequest request) {
        String normalized = i18n.normalizeLocale(lang);
        String base = baseUrl(request);
        List<String> slugs = catalogService.listActiveSlugs(5000);

        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        xml.append("  <url><loc>").append(base).append("/mr/").append(normalized).append("</loc></url>\n");
        for (String slug : slugs) {
            xml.append("  <url><loc>").append(base).append("/mr/").append(normalized).append("/d/").append(slug).append("</loc></url>\n");
        }
        xml.append("</urlset>\n");
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML).body(xml.toString());
    }

    /** Código y nombre de cada idioma en su propia lengua, para el selector. */
    private Map<String, String> localeNames() {
        Map<String, String> names = new LinkedHashMap<>();
        for (String code : i18n.supportedLocales()) {
            Locale locale = Locale.forLanguageTag(code);
            String name = locale.getDisplayLanguage(locale);
            names.put(code, name.substring(0, 1).toUpperCase(locale) + name.substring(1));
        }
        return names;
    }

    private static String baseUrl(HttpServletRequest req) {
        String scheme = req.getScheme();
        String host = req.getServerName();
        int port = req.getServerPort();
        boolean defaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
        return defaultPort ? (scheme + "://" + host) : (scheme + "://" + host + ":" + port);
    }
}
