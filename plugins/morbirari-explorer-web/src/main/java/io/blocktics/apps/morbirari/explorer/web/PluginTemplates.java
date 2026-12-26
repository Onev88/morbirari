package io.blocktics.apps.morbirari.explorer.web;

import org.springframework.context.ApplicationContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.View;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafView;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Vistas Thymeleaf cuyas plantillas viajan dentro de este módulo.
 *
 * <p>El motor del núcleo solo ve su propio classpath: devolver el nombre de la vista desde un módulo PF4J da
 * "Error resolving template". Este motor busca primero en el JAR del módulo y después donde busca el núcleo, así que
 * las plantillas pueden seguir usando sus layouts.</p>
 */
@Component
class PluginTemplates {

    private final SpringTemplateEngine engine = new SpringTemplateEngine();
    private final ApplicationContext webContext;

    PluginTemplates(SpringTemplateEngine coreEngine, ApplicationContext context) {
        ClassLoaderTemplateResolver own = new ClassLoaderTemplateResolver(getClass().getClassLoader());
        own.setPrefix("templates/");
        own.setSuffix(".html");
        own.setTemplateMode(TemplateMode.HTML);
        own.setCharacterEncoding("UTF-8");
        own.setCheckExistence(true);
        own.setOrder(0);

        engine.setDialects(coreEngine.getDialects());
        engine.setTemplateResolvers(coreEngine.getTemplateResolvers());
        engine.addTemplateResolver(own);
        engine.setTemplateEngineMessageSource(context);
        this.webContext = webContextOf(context);
    }

    View view(String template) {
        return new ModuleView(template);
    }

    /** El motor y el idioma de {@link ThymeleafView} solo se pueden fijar desde una subclase. */
    private final class ModuleView extends ThymeleafView {
        ModuleView(String template) {
            super(template);
            setApplicationContext(webContext);
            setTemplateEngine(engine);
            setContentType("text/html;charset=UTF-8");
            setLocale(LocaleContextHolder.getLocale());
        }
    }

    /** Las vistas necesitan el ServletContext, que solo tiene el contexto web del núcleo. */
    private static ApplicationContext webContextOf(ApplicationContext context) {
        ApplicationContext current = context;
        while (current != null && !(current instanceof WebApplicationContext)) current = current.getParent();
        return current != null ? current : context;
    }
}
