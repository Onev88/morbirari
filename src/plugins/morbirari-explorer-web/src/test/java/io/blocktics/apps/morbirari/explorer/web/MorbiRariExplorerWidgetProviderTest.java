package io.blocktics.apps.morbirari.explorer.web;

import io.blocktics.apps.morbirari.api.MorbiRariCatalogService;
import io.blocktics.apps.morbirari.api.MorbiRariI18nService;
import io.blocktics.apps.morbirari.api.MorbiRariModels.CatalogStats;
import io.blocktics.apps.morbirari.api.MorbiRariModels.HomeRecentUpdates;
import io.blocktics.apps.morbirari.api.MorbiRariSearchService;
import io.blocktics.platform.widget.PageWidgetRenderContext;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class MorbiRariExplorerWidgetProviderTest {

    @Test
    void showsTheDisclaimerUnlessThePageAlreadyShowsItInThatLanguage() {
        assertEquals(true, render(Map.of(), Map.of()).get("showDisclaimer"));
        assertEquals(false, render(Map.of("showDisclaimer", false), Map.of()).get("showDisclaimer"));

        Map<String, Object> english = render(Map.of("showDisclaimer", false), Map.of("lang", "en"));
        assertEquals(true, english.get("showDisclaimer"));
        assertEquals("aviso en", english.get("disclaimer"));
    }

    @Test
    void writesTheCountsInsideTheEditableText() {
        String text = (String) render(Map.of("resumen", "{enfermedades} en {fuentes}, {ingestas} y {otra}"), Map.of()).get("resumen");
        assertEquals("10 en 2, 5 y {otra}", text);
    }

    private static Map<String, Object> render(Map<String, Object> config, Map<String, String> query) {
        MorbiRariCatalogService catalog = mock(MorbiRariCatalogService.class);
        when(catalog.getCatalogStats()).thenReturn(new CatalogStats(10, 0, 2, 5, 0));
        when(catalog.getHomeRecentUpdates(any(), anyInt())).thenReturn(new HomeRecentUpdates(List.of(), List.of()));
        MorbiRariI18nService i18n = mock(MorbiRariI18nService.class);
        when(i18n.normalizeLocale(any())).thenAnswer(c -> c.getArgument(0));
        when(i18n.messagesFor(any())).thenAnswer(c -> Map.of("disclaimer.text", "aviso " + c.getArgument(0)));

        Map<String, Object> out = new HashMap<>();
        new MorbiRariExplorerWidgetProvider(mock(MorbiRariSearchService.class), catalog, i18n).enrichContext("morbirari-explorer",
                new PageWidgetRenderContext(null, null, "", "", "", null, "", "", "", "", false, config, query), out);
        return out;
    }
}
