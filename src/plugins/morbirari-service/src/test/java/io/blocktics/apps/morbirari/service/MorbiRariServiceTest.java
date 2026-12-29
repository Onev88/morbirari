package io.blocktics.apps.morbirari.service;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchHit;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchResult;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MorbiRariServiceTest {

    @Test
    void sanitizesExternalHtmlRemovingScripts() {
        MorbiRariSanitizer sanitizer = new MorbiRariSanitizer();
        String out = sanitizer.sanitizeDefinition("<i>Texto seguro</i><script>alert(1)</script>");
        assertTrue(out.contains("Texto seguro"));
        assertFalse(out.contains("script"));
    }

    @Test
    void degradesGracefullyToPgTrgmWhenMeilisearchDisabled() {
        MorbiRariProperties props = new MorbiRariProperties();
        props.setMeiliEnabled(false);

        MorbiRariCatalogService catalog = mock(MorbiRariCatalogService.class);
        when(catalog.searchFallback("marfan", "es", 10)).thenReturn(List.of(
            new SearchHit("marfan", "558", "Síndrome de Marfan", List.of(), "Trastorno conectivo")
        ));

        DefaultMorbiRariSearchService search = new DefaultMorbiRariSearchService(
            props, catalog, JsonMapper.builder().build()
        );
        SearchResult res = search.search("marfan", "es", 10);

        assertTrue(res.degraded());
        assertEquals("pg_trgm", res.engine());
        assertEquals(1, res.hits().size());
    }
}
