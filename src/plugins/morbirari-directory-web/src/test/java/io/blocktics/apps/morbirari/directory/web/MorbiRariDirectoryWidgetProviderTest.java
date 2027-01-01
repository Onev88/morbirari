package io.blocktics.apps.morbirari.directory.web;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MorbiRariDirectoryWidgetProviderTest {

    @Test
    void separatesCountsFromTheEditableText() {
        assertEquals(List.of(Map.of("texto", "Hay ", "cifra", "0"), Map.of("texto", " de {otra}.", "cifra", "")),
                MorbiRariDirectoryWidgetProvider.withCounts("Hay {fuentes} de {otra}.", Map.of("fuentes", 0L)));
    }

    @Test
    void keepsTextWithoutCounts() {
        assertEquals(List.of(Map.of("texto", "Sin cifras", "cifra", "")),
                MorbiRariDirectoryWidgetProvider.withCounts("Sin cifras", Map.of("fuentes", 3L)));
    }
}
