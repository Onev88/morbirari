package io.blocktics.apps.morbirari.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

/**
 * Sanitización estricta con lista blanca vía {@code jsoup} (Regla #18).
 *
 * <p>Las definiciones de Orphanet incluyen etiquetas de énfasis como {@code <i>} para
 * términos clínicos en latín (p. ej. {@code <i>genu valgum</i>}). Se permiten únicamente
 * etiquetas tipográficas seguras ({@code i, em, b, strong, sub, sup}) y se elimina todo
 * script, atributo de evento, enlace o etiqueta estructural aunque la fuente sea confiable.</p>
 */
@Component
public class MorbiRariSanitizer {

    private static final Safelist EMPHASIS_ONLY = Safelist.none()
            .addTags("i", "em", "b", "strong", "sub", "sup");

    private static final Document.OutputSettings OUTPUT_SETTINGS = new Document.OutputSettings()
            .prettyPrint(false);

    public String sanitizeDefinition(String rawHtml) {
        if (rawHtml == null || rawHtml.isBlank()) {
            return null;
        }
        return Jsoup.clean(rawHtml, "", EMPHASIS_ONLY, OUTPUT_SETTINGS).trim();
    }

    public String sanitizePlainText(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return Jsoup.clean(raw, Safelist.none()).trim();
    }
}
