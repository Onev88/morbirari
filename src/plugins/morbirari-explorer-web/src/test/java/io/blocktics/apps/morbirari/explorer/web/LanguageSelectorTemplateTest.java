package io.blocktics.apps.morbirari.explorer.web;

import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.linkbuilder.StandardLinkBuilder;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** El selector de idioma lleva a la misma página en cada idioma y funciona sin JavaScript. */
class LanguageSelectorTemplateTest {

    @Test
    void homeLinksToItselfInEveryLanguage() throws IOException {
        String html = render("morbirari/public/index", Set.of(), "");
        assertTrue(html.contains("href=\"/mr/fr\" lang=\"fr\""), html);
        assertTrue(html.contains("Search rare disease"), html);
        assertEquals(1, html.split("aria-current=\"true\"", -1).length - 1);
        assertFalse(html.contains("<script"));
    }

    @Test
    void diseaseKeepsItsPageWhenTheLanguageChanges() throws IOException {
        String html = render("morbirari/public/idiomas", Set.of("selector"), "/d/marfan-558");
        assertTrue(html.contains("href=\"/mr/it/d/marfan-558\""), html);
        assertTrue(Files.readString(Path.of("src/main/resources/templates/morbirari/public/disease.html"))
                .contains("idiomas :: selector(${'/d/' + disease.slug})"));
    }

    static String render(String template, Set<String> fragments, String path) throws IOException {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        engine.setLinkBuilder(new StandardLinkBuilder() {
            @Override
            protected String computeContextPath(IExpressionContext context, String base, Map<String, Object> parameters) {
                return "";
            }
        });
        Properties messages = new Properties();
        try (Reader in = Files.newBufferedReader(Path.of("../morbirari-service/src/main/resources/messages/morbirari_en.properties"))) {
            messages.load(in);
        }
        Map<String, String> names = new LinkedHashMap<>();
        for (String code : List.of("es", "en", "fr", "it", "pt")) names.put(code, code.toUpperCase());
        Map<String, Object> model = new HashMap<>(Map.of("lang", "en", "locales", names.keySet(), "localeNames", names,
                "msg", messages, "path", path, "baseUrl", "http://localhost", "canonicalUrl", "http://localhost/mr/en", "query", "", "hpo", ""));
        Context context = new Context(java.util.Locale.ENGLISH, model);
        return fragments.isEmpty() ? engine.process(template, context) : engine.process(template, fragments, context);
    }
}
