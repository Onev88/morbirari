package io.blocktics.apps.morbirari.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Portado de app-morbirari (generación 1.x) a morbirari-service. */
class MorbiRariSanitizerTest {

    private final MorbiRariSanitizer sanitizer = new MorbiRariSanitizer();

    @Test
    void preservesAllowedClinicalEmphasisTags() {
        String raw = "Caracterizada por <i>genu valgum</i> y <b>pectus excavatum</b> con H<sub>2</sub>O.";
        String clean = sanitizer.sanitizeDefinition(raw);
        assertEquals("Caracterizada por <i>genu valgum</i> y <b>pectus excavatum</b> con H<sub>2</sub>O.", clean);
    }

    @Test
    void stripsScriptsAndEventHandlersEvenFromTrustedSources() {
        String raw = "Definición <script>alert('xss')</script><img src=x onerror=alert(1)><a href='javascript:evil()'>link</a>";
        String clean = sanitizer.sanitizeDefinition(raw);
        assertFalse(clean.contains("<script"));
        assertFalse(clean.contains("onerror"));
        assertFalse(clean.contains("javascript:"));
        assertTrue(clean.contains("Definición"));
    }
}
