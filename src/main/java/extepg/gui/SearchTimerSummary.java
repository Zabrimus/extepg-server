package extepg.gui;

import extepg.model.SearchTimerModel;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Kurzfassung der Suchkriterien eines Such-Timers für die Übersicht und die Bereiche des Such-Timer-Dialogs.
 */
final class SearchTimerSummary {

    static final int TYPE_EXACT = 1;
    static final int TYPE_CONTAINS = 2;
    static final int TYPE_REGEXP = 3;

    private static final int MAX_LIST = 3;

    private SearchTimerSummary() {
    }

    static String of(SearchTimerModel t, Function<String, String> channelLabel) {
        List<String> parts = new ArrayList<>();

        add(parts, labeled(I18n.t("section.title"), textCriteria(
                criterion(t.getTitle(), t.getTitleType(), t.isTitleCase()),
                criterion(t.getExcludeTitle(), t.getExcludeTitleType(), t.isExcludeTitleCase()))));

        add(parts, labeled(I18n.t("section.shorttext"), textCriteria(
                criterion(t.getShortText(), t.getShortTextType(), t.isShortTextCase()),
                criterion(t.getExcludeShortText(), t.getExcludeShortTextType(), t.isExcludeShortTextCase()))));

        add(parts, labeled(I18n.t("section.description"), textCriteria(
                criterion(t.getDescription(), t.getDescriptionType(), t.isDescriptionCase()),
                criterion(t.getExcludeDescription(), t.getExcludeDescriptionType(), t.isExcludeDescriptionCase()))));

        add(parts, labeled(I18n.t("section.channels"), listCriteria(
                join(t.getIncludedChannelIds(), channelLabel, MAX_LIST),
                join(t.getExcludedChannelIds(), channelLabel, MAX_LIST))));

        add(parts, labeled(I18n.t("summary.groups"), listCriteria(
                join(t.getIncludedChannelGroups(), Function.identity(), MAX_LIST),
                join(t.getExcludedChannelGroups(), Function.identity(), MAX_LIST))));

        add(parts, labeled(I18n.t("section.categories"), listCriteria(
                join(t.getIncludedCategories(), Function.identity(), MAX_LIST),
                join(t.getExcludedCategories(), Function.identity(), MAX_LIST))));

        add(parts, seasonEpisodeFsk(t.getSeason(), t.getEpisode(), t.getFsk(), t.isNoSeries()));

        add(parts, days(t.getDays()));
        add(parts, range(I18n.t("summary.start"), t.getTimeFromFrom(), t.getTimeFromTo()));
        add(parts, range(I18n.t("summary.end"), t.getTimeToFrom(), t.getTimeToTo()));

        return String.join(" · ", parts);
    }

    /**
     * "enthält „x“ (Groß/Klein)" usw.; null ohne Suchtext
     */
    static String criterion(String value, int type, boolean matchCase) {
        if (!notEmpty(value)) {
            return null;
        }

        String key = switch (type) {
            case TYPE_CONTAINS -> "summary.criterion.contains";
            case TYPE_REGEXP -> "summary.criterion.regexp";
            default -> "summary.criterion.exact";
        };

        String text = I18n.t(key, value);
        return matchCase ? text + " " + I18n.t("summary.matchcase") : text;
    }

    /**
     * Suchtext und ausgeschlossener Suchtext
     */
    static String textCriteria(String include, String exclude) {
        if (include == null && exclude == null) {
            return null;
        }

        if (exclude == null) {
            return include;
        }

        String not = I18n.t("summary.not", exclude);
        return include == null ? not : include + ", " + not;
    }

    /**
     * gewählte und ausgeschlossene Werte einer Liste
     */
    static String listCriteria(String include, String exclude) {
        if (include == null && exclude == null) {
            return null;
        }

        if (exclude == null) {
            return include;
        }

        String without = I18n.t("summary.without", exclude);
        return include == null ? without : include + ", " + without;
    }

    static String join(Collection<String> values, Function<String, String> toLabel, int max) {
        if (values == null || values.isEmpty()) {
            return null;
        }

        List<String> labels = values.stream().map(toLabel).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        String text = String.join(", ", labels.subList(0, Math.min(max, labels.size())));
        return labels.size() > max ? text + " +" + (labels.size() - max) : text;
    }

    static String seasonEpisodeFsk(String season, String episode, Integer fsk, boolean noSeries) {
        List<String> parts = new ArrayList<>();
        if (noSeries) {
            parts.add(I18n.t("summary.noseries"));
        }

        if (notEmpty(season)) {
            parts.add(I18n.t("summary.season", season));
        }

        if (notEmpty(episode)) {
            parts.add(I18n.t("summary.episode", episode));
        }

        if (fsk != null) {
            parts.add(I18n.t("summary.fsk", String.valueOf(fsk)));
        }

        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    /**
     * Kurznamen der gewählten Wochentage; null, wenn keine oder alle gewählt sind
     */
    static String days(Collection<String> days) {
        if (days == null || days.isEmpty() || days.containsAll(I18n.DAY_KEYS)) {
            return null;
        }

        return I18n.DAY_KEYS.stream()
                .filter(days::contains)
                .map(I18n::dayShortName)
                .collect(Collectors.joining(" "));
    }

    static String range(String label, LocalTime from, LocalTime to) {
        if (from == null && to == null) {
            return null;
        }

        if (from == null) {
            return I18n.t("summary.range.until", label, to);
        }

        if (to == null) {
            return I18n.t("summary.range.from", label, from);
        }

        return I18n.t("summary.range", label, from, to);
    }

    private static String labeled(String label, String text) {
        return text == null ? null : label + " " + text;
    }

    private static void add(List<String> parts, String part) {
        if (part != null) {
            parts.add(part);
        }
    }

    private static boolean notEmpty(String s) {
        return s != null && !s.isEmpty();
    }
}
