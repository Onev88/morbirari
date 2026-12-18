package io.blocktics.apps.morbirari.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.blocktics.apps.morbirari.config.MorbiRariProperties;
import io.blocktics.apps.morbirari.model.MorbiRariModels.SearchHit;
import io.blocktics.apps.morbirari.model.MorbiRariModels.SearchResult;
import io.blocktics.apps.morbirari.repository.MorbiRariRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Motor de búsqueda de Morbi Rari (Reglas #1 y #10):
 * <ul>
 *   <li>Un índice por idioma en Meilisearch ({@code diseases_{lang}}) federado con {@code diseases_en}.</li>
 *   <li>Degradación automática y probada a PostgreSQL {@code pg_trgm} cuando Meilisearch no responde.</li>
 * </ul>
 */
@Service
public class MorbiRariSearchService {

    private static final Logger log = LoggerFactory.getLogger(MorbiRariSearchService.class);

    private final MorbiRariProperties properties;
    private final MorbiRariRepository repository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public MorbiRariSearchService(
            MorbiRariProperties properties,
            MorbiRariRepository repository,
            ObjectMapper objectMapper
    ) {
        this(properties, repository, objectMapper, HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(300, properties.getMeiliTimeoutMs())))
                .build());
    }

    MorbiRariSearchService(
            MorbiRariProperties properties,
            MorbiRariRepository repository,
            ObjectMapper objectMapper,
            HttpClient httpClient
    ) {
        this.properties = properties;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    public SearchResult search(String query, String lang, int limit) {
        if (query == null || query.isBlank()) {
            return new SearchResult(List.of(), false, "none");
        }
        int safeLimit = Math.max(1, Math.min(limit, 50));

        if (!properties.isMeiliEnabled() || properties.getMeiliUrl() == null || properties.getMeiliUrl().isBlank()) {
            return new SearchResult(repository.searchFallback(query, lang, safeLimit), true, "pg_trgm");
        }

        try {
            List<String> langs = "en".equals(lang) ? List.of("en") : List.of(lang, "en");
            Set<String> seenSlugs = new LinkedHashSet<>();
            List<SearchHit> merged = new ArrayList<>();

            for (String indexLang : langs) {
                for (SearchHit hit : queryMeiliIndex("diseases_" + indexLang, query, safeLimit)) {
                    if (seenSlugs.add(hit.slug())) {
                        merged.add(hit);
                        if (merged.size() >= safeLimit) {
                            break;
                        }
                    }
                }
                if (merged.size() >= safeLimit) {
                    break;
                }
            }
            return new SearchResult(merged, false, "meilisearch");
        } catch (Exception ex) {
            log.warn("Meilisearch no disponible ({}), degradando a pg_trgm", ex.getMessage());
            return new SearchResult(repository.searchFallback(query, lang, safeLimit), true, "pg_trgm");
        }
    }

    public boolean isMeilisearchHealthy() {
        if (!properties.isMeiliEnabled() || properties.getMeiliUrl() == null || properties.getMeiliUrl().isBlank()) {
            return false;
        }
        try {
            String base = properties.getMeiliUrl().replaceAll("/+$", "");
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/health"))
                    .timeout(Duration.ofMillis(Math.max(300, properties.getMeiliTimeoutMs())))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() == 200;
        } catch (Exception ex) {
            return false;
        }
    }

    private List<SearchHit> queryMeiliIndex(String indexName, String query, int limit) throws Exception {
        String base = properties.getMeiliUrl().replaceAll("/+$", "");
        String payload = objectMapper.writeValueAsString(Map.of(
                "q", query,
                "limit", limit,
                "attributesToRetrieve", List.of("slug", "orpha_code", "preferred_label", "synonyms", "definition")
        ));
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(base + "/indexes/" + indexName + "/search"))
                .timeout(Duration.ofMillis(Math.max(300, properties.getMeiliTimeoutMs())))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload));
        if (properties.getMeiliApiKey() != null && !properties.getMeiliApiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + properties.getMeiliApiKey());
        }
        HttpResponse<String> resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("Meilisearch HTTP " + resp.statusCode());
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode hitsNode = root.path("hits");
        List<SearchHit> hits = new ArrayList<>();
        if (hitsNode.isArray()) {
            for (JsonNode n : hitsNode) {
                List<String> synonyms = new ArrayList<>();
                JsonNode synNode = n.path("synonyms");
                if (synNode.isArray()) {
                    synNode.forEach(s -> synonyms.add(s.asText()));
                }
                hits.add(new SearchHit(
                        n.path("slug").asText(""),
                        n.path("orpha_code").asText(""),
                        n.path("preferred_label").asText(""),
                        synonyms,
                        n.hasNonNull("definition") ? n.get("definition").asText() : null
                ));
            }
        }
        return hits;
    }
}
