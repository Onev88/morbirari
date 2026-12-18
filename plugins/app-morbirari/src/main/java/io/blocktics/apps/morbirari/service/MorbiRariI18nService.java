package io.blocktics.apps.morbirari.service;

import io.blocktics.apps.morbirari.config.MorbiRariProperties;
import io.blocktics.platform.i18n.MessageOverrideService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resuelve textos de interfaz multi-idioma para Morbi Rari ({@code es, en, fr, it, pt})
 * desde {@code messages/morbirari_{lang}.properties}, con fallback automático a inglés
 * y soporte para overrides de {@link MessageOverrideService} si está presente.
 */
@Service
public class MorbiRariI18nService {

    private final MorbiRariProperties properties;
    private final ObjectProvider<MessageOverrideService> overrideServiceProvider;
    private final Map<String, Map<String, String>> bundleCache = new ConcurrentHashMap<>();

    public MorbiRariI18nService(
            MorbiRariProperties properties,
            ObjectProvider<MessageOverrideService> overrideServiceProvider
    ) {
        this.properties = properties;
        this.overrideServiceProvider = overrideServiceProvider;
    }

    public List<String> supportedLocales() {
        return properties.getSupportedLocales();
    }

    public boolean isSupported(String lang) {
        return lang != null && properties.getSupportedLocales().contains(lang.toLowerCase(Locale.ROOT));
    }

    public String normalizeLocale(String lang) {
        if (lang == null) return "es";
        String lower = lang.trim().toLowerCase(Locale.ROOT);
        return isSupported(lower) ? lower : "es";
    }

    public Map<String, String> messagesFor(String lang) {
        String normalized = normalizeLocale(lang);
        Map<String, String> base = new HashMap<>(loadBundle("en"));
        base.putAll(loadBundle(normalized));
        return base;
    }

    private Map<String, String> loadBundle(String lang) {
        return bundleCache.computeIfAbsent(lang, l -> {
            String path = "messages/morbirari_" + l + ".properties";
            Properties props = new Properties();
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(path)) {
                if (in != null) {
                    props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                }
            } catch (IOException ignored) {
                // Fallback a inglés
            }
            Map<String, String> map = new HashMap<>();
            for (String name : props.stringPropertyNames()) {
                map.put(name, props.getProperty(name));
            }
            return map;
        });
    }
}
