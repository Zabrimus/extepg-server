package extepg.gui;

import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinRequest;
import extepg.i18n.Messages;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.servlet.http.Cookie;

import java.util.Enumeration;
import java.util.Locale;

@ApplicationScoped
public class LocaleInitializer {

    static final String COOKIE = "extepg-lang";

    static Locale resolve(VaadinRequest request) {
        if (request == null) {
            return Messages.DEFAULT;
        }

        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (COOKIE.equals(cookie.getName()) && cookie.getValue() != null) {
                    return Messages.supported(Locale.forLanguageTag(cookie.getValue()));
                }
            }
        }

        Enumeration<Locale> locales = request.getLocales();
        while (locales != null && locales.hasMoreElements()) {
            Locale locale = locales.nextElement();
            if (Messages.isSupportedLanguage(locale)) {
                return Messages.supported(locale);
            }
        }

        return Messages.DEFAULT;
    }

    void serviceInit(@Observes ServiceInitEvent event) {
        event.getSource().addUIInitListener(e -> e.getUI().setLocale(resolve(VaadinRequest.getCurrent())));
    }
}
