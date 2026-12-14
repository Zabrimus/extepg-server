package extepg.i18n;

import java.util.Locale;

public class LocalizedException extends IllegalStateException {

    private final String key;
    private final transient Object[] args;

    public LocalizedException(String key, Throwable cause, Object... args) {
        super(Messages.get(Messages.DEFAULT, key, args), cause);
        this.key = key;
        this.args = args;
    }

    public String getMessage(Locale locale) {
        return Messages.get(locale, key, args);
    }
}
