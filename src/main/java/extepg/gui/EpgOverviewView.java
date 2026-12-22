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
 */
@Route(value = "epg", layout = MainLayout.class)
public class EpgOverviewView extends Div {

    private static final String EVENT_INDEX = "Number(event.target.closest('[data-ev]')?.dataset.ev ?? -1)";
    private static final int SECONDS_PER_HOUR = 3600;

    private final GuiDao guiDao;
    private final DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm");

    private String vdr;
    private String group;
    private Set<String> categories = Set.of();
    private boolean timerOnly;
    // Mindestbewertung in Sternen (von 5), 0 = alle
    private int minStars;
    private LocalDate day;
    private int hour;
    private int span = 3;
    private ZoneId zone = ZoneId.systemDefault();

    // Sendungen der aktuellen Anzeige, Index = data-ev
    private final List<EventRef> shown = new ArrayList<>();
    private Html content;

    private ComboBox<String> groupBox;
    private DatePicker dayPicker;
    private Select<Integer> hourSelect;

    private record EventRef(String channelId, long startTime) {
    }

    public EpgOverviewView() {
        guiDao = CDI.current().select(GuiDao.class).get();

        addClassName("epgv-scroller");
        setSizeFull();

        getElement().addEventListener("click", e -> {
                    JsonNode node = e.getEventData().get(EVENT_INDEX);
                    int index = node == null ? -1 : node.asInt(-1);
                    if (index >= 0 && index < shown.size()) {
                        showEvent(shown.get(index));
                    }
                })
                .addEventData(EVENT_INDEX);

        setNow();
        refresh();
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
            new ShowEpgDialog(epg);
        }
    }

    private long windowStart() {
        return day.atTime(hour, 0).atZone(zone).toEpochSecond();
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
        long to = from + (long) span * SECONDS_PER_HOUR;

        GuiLoad.refresh(() -> guiDao.getEpgOverview(vdr, group, from, to), channels -> {
            Html html = new Html(render(channels, from, to));
            if (content != null) {
                replace(content, html);
            } else {
                add(html);
            }
            content = html;
        });
    }

    private String render(List<EpgGridModel.Channel> channels, long from, long to) {
        shown.clear();

        double length = to - from;
        long now = Instant.now().getEpochSecond();

        StringBuilder sb = new StringBuilder(64 * 1024);
        sb.append("<div class=\"epgv\" style=\"--epgv-slots:").append(span * 2).append("\">");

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

        for (EpgGridModel.Channel channel : channels) {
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
                if (event.timer() != null) {
                    tip.append("\n").append(I18n.t("active".equals(event.timer())
                            ? "epgview.timer.active" : "epgview.timer.inactive"));
                }

                sb.append("<div class=\"").append(cls).append("\" data-ev=\"").append(shown.size())
                        .append("\" style=\"left:").append(percent((start - from) / length))
                        .append(";width:").append(percent((stop - start) / length))
                        .append("\" title=\"").append(escape(tip.toString())).append("\">")
                        .append("<div class=\"epgv-line\">");
                if (event.timer() != null) {
                    sb.append("<span class=\"epgv-rec\"></span>");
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
        }

        // Linie für die aktuelle Uhrzeit über alle Kanäle
        if (now >= from && now < to) {
            sb.append("<div class=\"epgv-now\" style=\"--epgv-pos:")
                    .append(String.format(Locale.ROOT, "%.5f", (now - from) / length)).append("\"></div>");
        }

        sb.append("</div>");
        return sb.toString();
    }

    // Genre, Timer und Bewertung; was nicht passt, wird abgeblendet
    private boolean matches(EpgGridModel.Event event) {
        if (!categories.isEmpty() && event.categories().stream().noneMatch(categories::contains)) {
            return false;
        }
        if (timerOnly && event.timer() == null) {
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

        mainLayout.getNavigation().add(vdrBox, groupBox, categoryBox, ratingSelect, timerBox);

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

        mainLayout.addToSecondRow(
                moveButton("«", -2, "epgview.back2"), moveButton("‹", -1, "epgview.back1"),
                dayPicker, hourSelect, now,
                moveButton("›", 1, "epgview.forward1"), moveButton("»", 2, "epgview.forward2"),
                spanGroup);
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
