package io.blocktics.apps.morbirari.api;

import java.util.List;
import java.util.Map;

public interface MorbiRariI18nService {
    List<String> supportedLocales();
    boolean isSupported(String lang);
    String normalizeLocale(String lang);
    Map<String, String> messagesFor(String lang);

    /** Texto editable de un componente: si está vacío o sigue siendo el original en español, se usa su traducción. */
    default String textOrTranslation(String text, String key, String lang) {
        boolean original = text == null || text.isBlank() || text.equals(messagesFor("es").get(key));
        return original ? messagesFor(lang).getOrDefault(key, "") : text;
    }
}
