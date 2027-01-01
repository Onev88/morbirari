package io.blocktics.apps.morbirari.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** El aviso médico nace como contenido web y debe estar en cada idioma del sitio y visible en sus páginas. */
class InitializerContentsTest {

    private static final Path DIR = Path.of("../../initializer");

    @Test
    @SuppressWarnings("unchecked")
    void disclaimerContentMatchesEveryLanguage() throws Exception {
        JsonNode notice = contents().get("aviso-medico");
        var i18n = new DefaultMorbiRariI18nService(new MorbiRariProperties(), mock(ObjectProvider.class));
        for (String lang : i18n.supportedLocales()) {
            JsonNode data = "es".equals(lang) ? notice.path("data") : notice.path("translations").path(lang).path("data");
            assertEquals(i18n.messagesFor(lang).get("disclaimer.text"), data.path("texto").asString(""), lang);
        }
    }

    @Test
    void pagesUseDeclaredContentsAndKeepTheDisclaimer() throws Exception {
        Map<String, JsonNode> contents = contents();
        Map<String, List<String>> used = new HashMap<>();
        for (JsonNode page : read("pages.json")) {
            used.put(page.path("slug").asString(""), page.findValues("contentSlug").stream().map(n -> n.asString("")).toList());
        }
        used.values().forEach(slugs -> slugs.forEach(s -> assertTrue(contents.containsKey(s), s)));
        assertTrue(used.get("inicio").contains("aviso-medico"));
        assertTrue(used.get("aviso-medico").contains("aviso-medico"));
    }

    private static Map<String, JsonNode> contents() throws Exception {
        Map<String, JsonNode> bySlug = new HashMap<>();
        for (JsonNode c : read("contents.json")) bySlug.put(c.path("slug").asString(""), c);
        return bySlug;
    }

    private static JsonNode read(String file) throws Exception {
        return JsonMapper.builder().build().readTree(Files.readString(DIR.resolve(file)));
    }
}
