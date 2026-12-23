package extepg.gui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.Route;
import extepg.dao.GuiDao;
import extepg.model.EpgGridModel;
import extepg.model.EpgModel;
import jakarta.enterprise.inject.spi.CDI;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Programmübersicht: je Kanal eine Zeile, die Sendungen eines Zeitfensters (2 bis 4 Stunden) als Kästchen, deren
 * Breite der Dauer entspricht. Daten aus epg_merge, also so, wie sie der VDR bekommt.
 * <p>
 * Die Übersicht ist ein einziges Html-Element statt einer Komponente je Sendung (bei allen Kanälen über 2000
 * Sendungen); ein Klick auf eine Sendung wird über data-ev am umgebenden Div erkannt.
 * <p>
 * Mit einem Filter (Genre, Bewertung, Timer) werden die Treffer hervorgehoben und der Rest abgeblendet. Weil das
 * Zeitfenster nur wenige Stunden zeigt, listet eine Trefferleiste darüber die nächsten Treffer über den ganzen
 * EPG-Zeitraum (get_epg_overview_hits); ein Klick darauf oder die Sprung-Buttons stellen das Zeitfenster auf den
 * Treffer und lassen ihn kurz aufblinken.
 */
@Route(value = "epg", layout = MainLayout.class)
public class EpgOverviewView extends Div {

    private static final String EVENT_INDEX = "Number(event.target.closest('[data-ev]')?.dataset.ev ?? -1)";
    private static final String HIT_INDEX = "Number(event.target.closest('[data-hit]')?.dataset.hit ?? -1)";
    private static final String HIT_TOGGLE = "event.target.closest('[data-toggle]') != null";
    private static final String SCROLL_TO_FLASH = "requestAnimationFrame(() => {"
            + " const e = this.querySelector('.epgv-flash');"
            + " if (e) e.scrollIntoView({block: 'center', inline: 'nearest', behavior: 'smooth'}); })";
    private static final int SECONDS_PER_HOUR = 3600;
    // Treffer in der Trefferleiste
    private static final int HIT_LIMIT = 50;
    // Auswahl "FSK ab", 0 = alle
    private static final List<Integer> FSK_LEVELS = List.of(0, 6, 12, 16, 18);

    private final GuiDao guiDao;
    private final DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm");

    private String vdr;
    private String group;
    private Set<String> categories = Set.of();
    private boolean timerOnly;
    // Mindestbewertung in Sternen (von 5), 0 = alle
    private int minStars;
    // FSK-Grenzen; Sendungen ohne FSK-Angabe passen nicht, sobald eine Grenze gesetzt ist
    // FSK ab (wie beim Suchtimer), 0 = alle; Sendungen ohne FSK-Angabe passen sonst nicht
    private int minFsk;
    // mit Filter nur Kanäle, die im Zeitfenster einen Treffer haben
    private boolean hitChannelsOnly;
    private LocalDate day;
    private int hour;
    private int span = 3;
    private ZoneId zone = ZoneId.systemDefault();

    // Sendungen der aktuellen Anzeige, Index = data-ev
    private final List<EventRef> shown = new ArrayList<>();
    private Html content;
    private final Div scroller = new Div();

    // Trefferleiste, Index = data-hit
    private final Div hitBar = new Div();
    private final List<EpgGridModel.Hit> barHits = new ArrayList<>();
    // Sendung, die nach einem Sprung aufblinkt (einmal)
    private EventRef flash;

    private ComboBox<String> groupBox;
    private DatePicker dayPicker;
    private Select<Integer> hourSelect;
    private Button prevHit;
    private Button nextHit;
    private Checkbox hitChannelsBox;

    private record EventRef(String channelId, long startTime) {
    }

    public EpgOverviewView() {
        guiDao = CDI.current().select(GuiDao.class).get();

        addClassName("epgv-view");
        setSizeFull();

        hitBar.addClassName("epgv-hits");
        hitBar.setVisible(false);
        scroller.addClassName("epgv-scroller");
        add(hitBar, scroller);

        scroller.getElement().addEventListener("click", e -> {
                    int index = index(e.getEventData().get(EVENT_INDEX));
                    if (index >= 0 && index < shown.size()) {
                        showEvent(shown.get(index));
                    }
                })
                .addEventData(EVENT_INDEX);

        // Klick auf einen Treffer springt hin; "Alle zeigen"/"Weniger" klappt die Leiste auf und zu
        hitBar.getElement().addEventListener("click", e -> {
                    JsonNode toggle = e.getEventData().get(HIT_TOGGLE);
                    if (toggle != null && toggle.asBoolean(false)) {
                        hitBar.setClassName("epgv-hits-open", !hitBar.hasClassName("epgv-hits-open"));
                        return;
                    }
                    int index = index(e.getEventData().get(HIT_INDEX));
                    if (index >= 0 && index < barHits.size()) {
                        jumpTo(barHits.get(index), false);
                    }
                })
                .addEventData(HIT_INDEX)
                .addEventData(HIT_TOGGLE);

        setNow();
        refresh();
    }

    private static int index(JsonNode node) {
        return node == null ? -1 : node.asInt(-1);
    }

    private void setNow() {
        ZonedDateTime now = ZonedDateTime.now(zone);
        day = now.toLocalDate();
        hour = now.getHour();
    }

    private void showEvent(EventRef ref) {
        EpgModel epg;
        try {
            epg = guiDao.getEpgOverviewEntry(ref.channelId(), ref.startTime(), vdr);
        } catch (IllegalStateException e) {
            I18n.showError(e);
            return;
        }

        if (epg == null) {
            Notification.show(I18n.t("epgview.gone"), 5000, Notification.Position.MIDDLE);
        } else {
            new ShowEpgDialog(epg, guiDao, vdr, this::refresh);
        }
    }

    private long windowStart() {
        return day.atTime(hour, 0).atZone(zone).toEpochSecond();
    }

    private long windowEnd() {
        return windowStart() + (long) span * SECONDS_PER_HOUR;
    }

    private boolean filterActive() {
        return !categories.isEmpty() || timerOnly || minStars > 0 || minFsk > 0;
    }

    // Zeitfenster auf den Treffer stellen und ihn aufblinken lassen. Aus der Trefferleiste bleibt das Fenster, wenn der
    // Treffer schon zu sehen ist; beim Sprung beginnt es immer mit dem Treffer (sonst fände "◀ Treffer" eine Sendung,
    // die ins Fenster hineinläuft, immer wieder).
    private void jumpTo(EpgGridModel.Hit hit, boolean always) {
        if (always || hit.startTime() >= windowEnd()
                || Math.max(hit.stopTime(), hit.startTime() + 1) <= windowStart()) {
            ZonedDateTime t = Instant.ofEpochSecond(hit.startTime()).atZone(zone);
            day = t.toLocalDate();
            hour = t.getHour();
            updateTimeFields();
        }
        flash = new EventRef(hit.channelId(), hit.startTime());
        refresh();
    }

    // zum vorigen Treffer vor bzw. nächsten Treffer nach dem Zeitfenster
    private void jump(boolean forward) {
        EpgGridModel.HitResult result;
        try {
            result = guiDao.getEpgOverviewHits(vdr, group, categories, minStars, timerOnly, minFsk,
                    forward ? windowEnd() : windowStart(), forward ? "next" : "prev", 1);
        } catch (IllegalStateException e) {
            I18n.showError(e);
            return;
        }

        if (result.hits().isEmpty()) {
            Notification.show(I18n.t(forward ? "epgview.hit.none.next" : "epgview.hit.none.prev"), 3000,
                    Notification.Position.MIDDLE);
        } else {
            jumpTo(result.hits().getFirst(), true);
        }
    }

    private void move(int hours) {
        LocalDateTime t = day.atTime(hour, 0).plusHours(hours);
        day = t.toLocalDate();
        hour = t.getHour();
        updateTimeFields();
        refresh();
    }

    private void updateTimeFields() {
        if (dayPicker != null) {
            dayPicker.setValue(day);
            hourSelect.setValue(hour);
        }
    }

    private void refresh() {
        long from = windowStart();
        long to = windowEnd();

        GuiLoad.refresh(() -> guiDao.getEpgOverview(vdr, group, from, to), channels -> {
            Html html = new Html(render(channels, from, to));
            if (content != null) {
                scroller.replace(content, html);
            } else {
                scroller.add(html);
            }
            content = html;

            if (flash != null) {
                scroller.getElement().executeJs(SCROLL_TO_FLASH);
                flash = null;
            }
        });

        refreshHits(from, to);
        updateHitControls();
    }

    // Trefferleiste: die nächsten Treffer ab dem Zeitfenster (auch laufende), nur mit Filter
    private void refreshHits(long from, long to) {
        barHits.clear();
        hitBar.removeAll();
        if (!filterActive()) {
            hitBar.setVisible(false);
            return;
        }

        EpgGridModel.HitResult result;
        try {
            result = guiDao.getEpgOverviewHits(vdr, group, categories, minStars, timerOnly, minFsk, from,
                    "list", HIT_LIMIT);
        } catch (IllegalStateException e) {
            I18n.showError(e);
            hitBar.setVisible(false);
            return;
        }

        barHits.addAll(result.hits());
        long total = result.total() == null ? barHits.size() : result.total();
        DateTimeFormatter hitFormat = I18n.formatter("epgview.hit.format");
        String since = Instant.ofEpochSecond(from).atZone(zone).format(hitFormat);

        // links Anzahl und Auf-/Zuklappen, rechts die Treffer, die umbrechen (eingeklappt zwei Zeilen, scrollbar)
        StringBuilder sb = new StringBuilder("<div class=\"epgv-hitlist\"><div class=\"epgv-hits-head\">");
        sb.append("<span class=\"epgv-hits-count\">")
                .append(escape(total == 0 ? I18n.t("epgview.hits.none", since) : I18n.t("epgview.hits.count", total, since)))
                .append("</span>");
        if (!barHits.isEmpty()) {
            sb.append("<span class=\"epgv-hits-toggle\" data-toggle=\"1\"><span class=\"epgv-hits-expand\">")
                    .append(escape(I18n.t("epgview.hits.expand"))).append("</span><span class=\"epgv-hits-collapse\">")
                    .append(escape(I18n.t("epgview.hits.collapse"))).append("</span></span>");
        }
        sb.append("</div><div class=\"epgv-hits-chips\">");

        for (int i = 0; i < barHits.size(); i++) {
            EpgGridModel.Hit hit = barHits.get(i);
            String title = hit.title() == null ? "" : hit.title();
            String stars = stars(hit.rating());
            boolean visible = hit.startTime() < to && Math.max(hit.stopTime(), hit.startTime() + 1) > from;

            StringBuilder tip = new StringBuilder(time(hit.startTime())).append("–").append(time(hit.stopTime()))
                    .append(' ').append(hit.channelName()).append("\n").append(title);
            if (hit.shortText() != null && !hit.shortText().isEmpty()) {
                tip.append("\n").append(hit.shortText());
            }

            sb.append("<span class=\"epgv-chip").append(visible ? " epgv-chip-in" : "")
                    .append(hit.timer() == null ? "" : "active".equals(hit.timer()) ? " epgv-timer" : " epgv-timer-off")
                    .append("\" data-hit=\"").append(i).append("\" title=\"").append(escape(tip.toString())).append("\">");
            if (hit.timer() != null) {
                sb.append("<span class=\"epgv-rec\"></span>");
            }
            sb.append("<span class=\"epgv-time\">")
                    .append(escape(Instant.ofEpochSecond(hit.startTime()).atZone(zone).format(hitFormat)))
                    .append("</span> <span class=\"epgv-chip-ch\">").append(escape(hit.channelName())).append("</span> ");
            if (stars != null) {
                sb.append("<span class=\"epgv-stars\">★").append(stars).append("</span> ");
            }
            sb.append("<span class=\"epgv-title\">").append(escape(title)).append("</span></span>");
        }

        if (total > barHits.size()) {
            sb.append("<span class=\"epgv-hits-more\">")
                    .append(escape(I18n.t("epgview.hits.more", total - barHits.size()))).append("</span>");
        }
        sb.append("</div></div>");

        hitBar.add(new Html(sb.toString()));
        hitBar.setVisible(true);
    }

    private void updateHitControls() {
        boolean active = filterActive();
        if (prevHit != null) {
            prevHit.setEnabled(active);
            nextHit.setEnabled(active);
            hitChannelsBox.setEnabled(active);
        }
    }

    private String render(List<EpgGridModel.Channel> channels, long from, long to) {
        shown.clear();

        double length = to - from;
        long now = Instant.now().getEpochSecond();

        boolean filtered = filterActive();
        StringBuilder sb = new StringBuilder(64 * 1024);
        sb.append("<div class=\"epgv").append(filtered ? " epgv-filtered" : "")
                .append("\" style=\"--epgv-slots:").append(span * 2).append("\">");

        // Zeitleiste: volle und halbe Stunden
        sb.append("<div class=\"epgv-row epgv-head\"><div class=\"epgv-ch\">")
                .append(escape(day.atTime(hour, 0).format(I18n.formatter("format.date.weekday"))))
                .append("</div><div class=\"epgv-tl\">");
        for (int slot = 0; slot < span * 2; slot++) {
            long t = from + slot * 1800L;
            sb.append("<span class=\"epgv-tick").append(slot % 2 == 0 ? " epgv-hour" : "")
                    .append("\" style=\"left:").append(percent((t - from) / length)).append("\">")
                    .append(time(t)).append("</span>");
        }
        sb.append("</div></div>");

        int rows = 0;
        for (EpgGridModel.Channel channel : channels) {
            if (filtered && hitChannelsOnly && channel.events().stream()
                    .noneMatch(event -> inWindow(event, from, to) && matches(event))) {
                continue;
            }
            rows++;

            sb.append("<div class=\"epgv-row\"><div class=\"epgv-ch\" title=\"").append(escape(channel.name()))
                    .append("\">").append(escape(channel.name())).append("</div><div class=\"epgv-tl\">");

            for (EpgGridModel.Event event : channel.events()) {
                long start = Math.max(event.startTime(), from);
                long stop = Math.min(Math.max(event.stopTime(), event.startTime()), to);
                if (stop <= start) {
                    continue;
                }

                StringBuilder cls = new StringBuilder("epgv-ev");
                if (event.stopTime() <= now) {
                    cls.append(" epgv-past");
                } else if (event.startTime() <= now) {
                    cls.append(" epgv-run");
                }
                if (!matches(event)) {
                    cls.append(" epgv-dim");
                } else if (filtered) {
                    cls.append(" epgv-hit");
                }
                if (flash != null && flash.startTime() == event.startTime()
                        && flash.channelId().equals(channel.channelId())) {
                    cls.append(" epgv-flash");
                }
                if ("active".equals(event.timer())) {
                    cls.append(" epgv-timer");
                } else if ("inactive".equals(event.timer())) {
                    cls.append(" epgv-timer-off");
                }
                if (event.startTime() < from) {
                    cls.append(" epgv-cont");
                }

                String title = event.title() == null ? "" : event.title();
                String shortText = event.shortText() == null ? "" : event.shortText();
                String episode = GuiFormat.seasonEpisode(event.season(), event.episode(), null);
                String times = time(event.startTime()) + "–" + time(event.stopTime());

                StringBuilder tip = new StringBuilder(times).append(' ').append(title);
                if (!shortText.isEmpty()) {
                    tip.append("\n").append(shortText);
                }
                if (episode != null && !episode.isEmpty()) {
                    tip.append("\n").append(episode);
                }
                if (!event.categories().isEmpty()) {
                    tip.append("\n").append(String.join(", ", event.categories()));
                }
                String stars = stars(event.rating());
                if (stars != null) {
                    tip.append("\n").append(I18n.t("epgview.rating.tip", stars));
                }
                if (event.parentalRating() != null) {
                    tip.append("\n").append(I18n.t("epgview.fsk.tip", event.parentalRating()));
                }
                if (event.timer() != null) {
                    tip.append("\n").append(I18n.t("active".equals(event.timer())
                            ? "epgview.timer.active" : "epgview.timer.inactive"));
                }
                if (event.switchTimer()) {
                    tip.append("\n").append(I18n.t("epgview.switch"));
                }

                sb.append("<div class=\"").append(cls).append("\" data-ev=\"").append(shown.size())
                        .append("\" style=\"left:").append(percent((start - from) / length))
                        .append(";width:").append(percent((stop - start) / length))
                        .append("\" title=\"").append(escape(tip.toString())).append("\">")
                        .append("<div class=\"epgv-line\">");
                if (event.timer() != null) {
                    sb.append("<span class=\"epgv-rec\"></span>");
                }
                if (event.switchTimer()) {
                    sb.append("<span class=\"epgv-switch\">⇄</span>");
                }
                sb.append("<span class=\"epgv-time\">").append(time(event.startTime())).append("</span> ");
                if (stars != null) {
                    sb.append("<span class=\"epgv-stars\">★").append(stars).append("</span> ");
                }
                sb.append("<span class=\"epgv-title\">").append(escape(title)).append("</span></div>");
                if (!shortText.isEmpty()) {
                    sb.append("<div class=\"epgv-short\">").append(escape(shortText)).append("</div>");
                }
                sb.append("</div>");

                shown.add(new EventRef(channel.channelId(), event.startTime()));
            }

            sb.append("</div></div>");
        }

        if (channels.isEmpty()) {
            sb.append("<div class=\"epgv-empty\">").append(escape(I18n.t("epgview.empty"))).append("</div>");
        } else if (rows == 0) {
            sb.append("<div class=\"epgv-empty\">").append(escape(I18n.t("epgview.hitchannels.empty")))
                    .append("</div>");
        }

        // Linie für die aktuelle Uhrzeit über alle Kanäle
        if (now >= from && now < to) {
            sb.append("<div class=\"epgv-now\" style=\"--epgv-pos:")
                    .append(String.format(Locale.ROOT, "%.5f", (now - from) / length)).append("\"></div>");
        }

        sb.append("</div>");
        return sb.toString();
    }

    private static boolean inWindow(EpgGridModel.Event event, long from, long to) {
        return Math.max(event.startTime(), from) < Math.min(Math.max(event.stopTime(), event.startTime()), to);
    }

    // Genre, Timer und Bewertung; was nicht passt, wird abgeblendet
    private boolean matches(EpgGridModel.Event event) {
        if (!categories.isEmpty() && event.categories().stream().noneMatch(categories::contains)) {
            return false;
        }
        if (timerOnly && event.timer() == null) {
            return false;
        }
        if (minFsk > 0 && (event.parentalRating() == null || event.parentalRating() < minFsk)) {
            return false;
        }
        return minStars == 0 || (event.rating() != null && event.rating() * 5 >= minStars - 0.001);
    }

    // Bewertung auf 5 Sterne umgerechnet, z.B. "3.5"; null ohne Bewertung
    private static String stars(Double rating) {
        if (rating == null) {
            return null;
        }

        double value = Math.round(Math.min(Math.max(rating, 0), 1) * 10) / 2.0;
        return value == Math.floor(value) ? String.valueOf((int) value) : String.format(Locale.ROOT, "%.1f", value);
    }

    private String time(long epochSecond) {
        return Instant.ofEpochSecond(epochSecond).atZone(zone).format(timeFormat);
    }

    private static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.4f%%", fraction * 100);
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }

        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private List<String> loadGroups() {
        try {
            return guiDao.getChannelGroups(vdr);
        } catch (IllegalStateException e) {
            return List.of();
        }
    }

    private List<String> loadCategories() {
        try {
            return guiDao.getCategories();
        } catch (IllegalStateException e) {
            return List.of();
        }
    }

    private Button moveButton(String text, int hours, String tooltipKey) {
        Button button = new Button(text, e -> move(hours));
        button.addThemeVariants(ButtonVariant.TERTIARY);
        button.setTooltipText(I18n.t(tooltipKey));
        button.getStyle().set("flex-shrink", "0");
        return button;
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);

        MainLayout mainLayout = MainLayout.getInstance();
        if (mainLayout == null) {
            return;
        }

        groupBox = new ComboBox<>();
        groupBox.setItems(loadGroups());
        groupBox.setPlaceholder(I18n.t("epgview.group.all"));
        groupBox.setTooltipText(I18n.t("epgview.group.tip"));
        groupBox.setClearButtonVisible(true);
        groupBox.setWidth("14em");
        groupBox.getStyle().set("flex-shrink", "0");
        groupBox.setValue(group);
        groupBox.addValueChangeListener(e -> {
            group = e.getValue();
            refresh();
        });

        ComboBox<String> vdrBox = VdrFilter.create(guiDao, vdr, value -> {
            vdr = value;
            try {
                zone = guiDao.getVdrZone(vdr);
            } catch (IllegalStateException e) {
                zone = ZoneId.systemDefault();
            }
            // Gruppen in der Reihenfolge der channels.conf dieses VDR
            String keep = group;
            groupBox.setItems(loadGroups());
            group = keep;
            groupBox.setValue(keep);
            refresh();
        });

        MultiSelectComboBox<String> categoryBox = new MultiSelectComboBox<>();
        categoryBox.setItems(loadCategories());
        categoryBox.setPlaceholder(I18n.t("epgview.category"));
        categoryBox.setTooltipText(I18n.t("epgview.category.tip"));
        categoryBox.setClearButtonVisible(true);
        categoryBox.setWidth("16em");
        categoryBox.getStyle().set("flex-shrink", "0");
        categoryBox.setValue(categories);
        categoryBox.addValueChangeListener(e -> {
            categories = new HashSet<>(e.getValue());
            refresh();
        });

        Checkbox timerBox = new Checkbox(I18n.t("epgview.timer"));
        timerBox.setTooltipText(I18n.t("epgview.timer.tip"));
        timerBox.getStyle().set("flex-shrink", "0").set("align-self", "center");
        timerBox.setValue(timerOnly);
        timerBox.addValueChangeListener(e -> {
            timerOnly = e.getValue();
            refresh();
        });

        Select<Integer> ratingSelect = new Select<>();
        ratingSelect.setItems(0, 1, 2, 3, 4, 5);
        ratingSelect.setItemLabelGenerator(n -> n == 0 ? I18n.t("epgview.rating.all")
                : I18n.t("epgview.rating.min", "★".repeat(n)));
        ratingSelect.setTooltipText(I18n.t("epgview.rating.select.tip"));
        ratingSelect.setWidth("12em");
        ratingSelect.getStyle().set("flex-shrink", "0");
        ratingSelect.setValue(minStars);
        ratingSelect.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                minStars = e.getValue();
                refresh();
            }
        });

        Select<Integer> fskSelect = new Select<>();
        fskSelect.setItems(FSK_LEVELS);
        fskSelect.setItemLabelGenerator(n -> n == 0 ? I18n.t("epgview.fsk.all") : I18n.t("epgview.fsk.min", n));
        fskSelect.setTooltipText(I18n.t("epgview.fsk.select.tip"));
        fskSelect.setWidth("9.5em");
        fskSelect.getStyle().set("flex-shrink", "0");
        fskSelect.setValue(minFsk);
        fskSelect.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                minFsk = e.getValue();
                refresh();
            }
        });

        mainLayout.getNavigation().add(vdrBox, groupBox, categoryBox, ratingSelect, fskSelect, timerBox);

        dayPicker = new DatePicker();
        dayPicker.setI18n(I18n.datePickerI18n());
        dayPicker.setLocale(I18n.formatLocale());
        dayPicker.setWidth("10em");
        dayPicker.getStyle().set("flex-shrink", "0");
        dayPicker.setValue(day);
        dayPicker.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                day = e.getValue();
                refresh();
            }
        });

        hourSelect = new Select<>();
        hourSelect.setItems(IntStream.range(0, 24).boxed().toList());
        hourSelect.setItemLabelGenerator(h -> String.format("%02d:00", h));
        hourSelect.setWidth("6.5em");
        hourSelect.getStyle().set("flex-shrink", "0");
        hourSelect.setValue(hour);
        hourSelect.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                hour = e.getValue();
                refresh();
            }
        });

        Button now = new Button(I18n.t("epgview.now"), e -> {
            setNow();
            updateTimeFields();
            refresh();
        });
        now.getStyle().set("flex-shrink", "0");

        Select<Integer> spanGroup = new Select<>();
        spanGroup.setItems(2, 3, 4, 6);
        spanGroup.setItemLabelGenerator(h -> I18n.t("epgview.hours", h));
        spanGroup.setValue(span);
        spanGroup.setTooltipText(I18n.t("epgview.span.tip"));
        spanGroup.setWidth("7em");
        spanGroup.getStyle().set("flex-shrink", "0");
        spanGroup.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                span = e.getValue();
                refresh();
            }
        });

        prevHit = new Button(I18n.t("epgview.hit.prev"), e -> jump(false));
        prevHit.setTooltipText(I18n.t("epgview.hit.prev.tip"));
        prevHit.getStyle().set("flex-shrink", "0");
        nextHit = new Button(I18n.t("epgview.hit.next"), e -> jump(true));
        nextHit.setTooltipText(I18n.t("epgview.hit.next.tip"));
        nextHit.getStyle().set("flex-shrink", "0");

        hitChannelsBox = new Checkbox(I18n.t("epgview.hitchannels"));
        hitChannelsBox.setTooltipText(I18n.t("epgview.hitchannels.tip"));
        hitChannelsBox.getStyle().set("flex-shrink", "0").set("align-self", "center");
        hitChannelsBox.setValue(hitChannelsOnly);
        hitChannelsBox.addValueChangeListener(e -> {
            hitChannelsOnly = e.getValue();
            refresh();
        });
        updateHitControls();

        mainLayout.addToSecondRow(
                moveButton("«", -2, "epgview.back2"), moveButton("‹", -1, "epgview.back1"),
                dayPicker, hourSelect, now,
                moveButton("›", 1, "epgview.forward1"), moveButton("»", 2, "epgview.forward2"),
                spanGroup, prevHit, nextHit, hitChannelsBox);
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        MainLayout mainLayout = MainLayout.getInstance();
        if (mainLayout != null) {
            mainLayout.clearNavigation();
        }

        super.onDetach(detachEvent);
    }
}
