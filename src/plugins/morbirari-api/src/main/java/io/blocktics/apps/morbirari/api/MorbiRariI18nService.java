package io.blocktics.apps.morbirari.api;

import java.util.List;
import java.util.Map;

public interface MorbiRariI18nService {
    List<String> supportedLocales();
    boolean isSupported(String lang);
    String normalizeLocale(String lang);
    Map<String, String> messagesFor(String lang);
}
