package io.blocktics.apps.morbirari.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.blocktics.apps.morbirari.config.MorbiRariProperties;
import io.blocktics.apps.morbirari.model.MorbiRariModels.SearchHit;
import io.blocktics.apps.morbirari.model.MorbiRariModels.SearchResult;
import io.blocktics.apps.morbirari.repository.MorbiRariRepository;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MorbiRariSearchServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void degradesToPgTrgmWhenMeilisearchFails() throws Exception {
        MorbiRariProperties props = new MorbiRariProperties();
        props.setMeiliEnabled(true);
        props.setMeiliUrl("http://localhost:7700");

        MorbiRariRepository repo = mock(MorbiRariRepository.class);
        when(repo.searchFallback("fibrosis quistica", "es", 20)).thenReturn(List.of(
                new SearchHit("fibrosis-quistica", "586", "Fibrosis quística", List.of(), null)
        ));

        HttpClient httpClient = mock(HttpClient.class);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Connection refused"));

        MorbiRariSearchService service = new MorbiRariSearchService(props, repo, new ObjectMapper(), httpClient);
        SearchResult result = service.search("fibrosis quistica", "es", 20);

        assertTrue(result.degraded());
        assertEquals("pg_trgm", result.engine());
        assertEquals(1, result.hits().size());
        assertEquals("586", result.hits().getFirst().orphaCode());
        verify(repo).searchFallback("fibrosis quistica", "es", 20);
    }

    @Test
    @SuppressWarnings("unchecked")
    void federatesLocaleAndEnglishIndexesWithoutDuplicates() throws Exception {
        MorbiRariProperties props = new MorbiRariProperties();
        props.setMeiliEnabled(true);
        props.setMeiliUrl("http://localhost:7700");

        MorbiRariRepository repo = mock(MorbiRariRepository.class);
        HttpClient httpClient = mock(HttpClient.class);

        HttpResponse<String> esResp = mock(HttpResponse.class);
        when(esResp.statusCode()).thenReturn(200);
        when(esResp.body()).thenReturn("""
                {"hits":[{"slug":"sindrome-marfan","orpha_code":"558","preferred_label":"Síndrome de Marfan","synonyms":[]}]}
                """);

        HttpResponse<String> enResp = mock(HttpResponse.class);
        when(enResp.statusCode()).thenReturn(200);
        when(enResp.body()).thenReturn("""
                {"hits":[
                  {"slug":"sindrome-marfan","orpha_code":"558","preferred_label":"Marfan syndrome","synonyms":[]},
                  {"slug":"loeys-dietz","orpha_code":"60030","preferred_label":"Loeys-Dietz syndrome","synonyms":[]}
                ]}
                """);

        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(esResp)
                .thenReturn(enResp);

        MorbiRariSearchService service = new MorbiRariSearchService(props, repo, new ObjectMapper(), httpClient);
        SearchResult result = service.search("marfan", "es", 10);

        assertFalse(result.degraded());
        assertEquals("meilisearch", result.engine());
        assertEquals(2, result.hits().size());
        assertEquals("Síndrome de Marfan", result.hits().get(0).preferredLabel());
        assertEquals("Loeys-Dietz syndrome", result.hits().get(1).preferredLabel());
    }
}
