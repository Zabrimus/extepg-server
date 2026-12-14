package extepg.i18n;

import io.quarkus.logging.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class Messages {

    public static final Locale DEFAULT = Locale.ENGLISH;
    public static final List<Locale> LOCALES = List.of(Locale.ENGLISH, Locale.GERMAN);

    private static final Properties ENGLISH = load("vaadin-i18n/translations.properties");
    private static final Properties GERMAN = load("vaadin-i18n/translations_de.properties");

    private Messages() {
    }

    public static Locale supported(Locale locale) {
        return locale != null && Locale.GERMAN.getLanguage().equals(locale.getLanguage()) ? Locale.GERMAN : DEFAULT;
    }

    public static boolean isSupportedLanguage(Locale locale) {
        return locale != null && LOCALES.stream().anyMatch(l -> l.getLanguage().equals(locale.getLanguage()));
    }

    public static String get(Locale locale, String key, Object... params) {
        Locale supported = supported(locale);
        String pattern = (supported == Locale.GERMAN ? GERMAN : ENGLISH).getProperty(key);
        if (pattern == null) {
            pattern = ENGLISH.getProperty(key);
        }

        if (pattern == null) {
            Log.warnf("Missing translation for key '%s'", key);
            return "!" + key + "!";
        }

        if (params == null || params.length == 0) {
            return pattern;
        }

        return new MessageFormat(pattern, supported).format(params);
    }

    private static Properties load(String resource) {
        Properties properties = new Properties();
        try (InputStream in = Messages.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                Log.errorf("Translation file %s not found", resource);
                return properties;
            }
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.errorf(e, "Translation file %s could not be read", resource);
        }

        return properties;
    }
}
