package extepg.gui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.server.VaadinSession;
import extepg.i18n.LocalizedException;
import extepg.i18n.Messages;

import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Übersetzungen und Formate in der Sprache der aktuellen UI.
 */
final class I18n {

    /**
     * interne Schlüssel der Wochentage, wie sie auch im Such-Timer gespeichert werden
     */
    static final List<String> DAY_KEYS = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");

    private I18n() {
    }

    static Locale locale() {
        UI ui = UI.getCurrent();
        if (ui != null) {
            return Messages.supported(ui.getLocale());
        }

        VaadinSession session = VaadinSession.getCurrent();
        return session != null ? Messages.supported(session.getLocale()) : Messages.DEFAULT;
    }

    static String t(String key, Object... params) {
        return Messages.get(locale(), key, params);
    }

    /**
     * Fehlertext in der Sprache des Benutzers
     */
    static String message(Throwable e) {
        if (e instanceof LocalizedException localized) {
            return localized.getMessage(locale());
        }

        return e.getMessage();
    }

    static void showError(Throwable e) {
        Notification.show(message(e), 5000, Notification.Position.MIDDLE);
    }

    /**
     * Locale für Datums-/Zeitformate und -auswahl (Englisch mit 24-Stunden-Uhr)
     */
    static Locale formatLocale() {
        return Locale.GERMAN.equals(locale()) ? Locale.GERMANY : Locale.UK;
    }

    static DateTimeFormatter formatter(String patternKey) {
        return DateTimeFormatter.ofPattern(t(patternKey), formatLocale());
    }

    static String dayName(String dayKey) {
        return t("day." + dayKey);
    }

    static String dayShortName(String dayKey) {
        return t("day." + dayKey + ".short");
    }

    /**
     * Beschriftung des Date-Pickers (Monats-/Tagesnamen usw.) in der Sprache der UI
     */
    static DatePicker.DatePickerI18n datePickerI18n() {
        Locale locale = formatLocale();
        List<String> months = Arrays.stream(java.time.Month.values())
                .map(m -> m.getDisplayName(TextStyle.FULL_STANDALONE, locale)).toList();

        // Date-Picker erwartet die Wochentage beginnend mit Sonntag
        List<DayOfWeek> days = List.of(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY);

        return new DatePicker.DatePickerI18n()
                .setMonthNames(months)
                .setWeekdays(days.stream().map(d -> d.getDisplayName(TextStyle.FULL, locale)).toList())
                .setWeekdaysShort(days.stream().map(d -> d.getDisplayName(TextStyle.SHORT, locale)).toList())
                .setFirstDayOfWeek(1)
                .setToday(t("datepicker.today"))
                .setCancel(t("button.cancel"))
                .setDateFormat(t("format.datepicker"));
    }
}
