package extepg.gui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import extepg.dao.GuiDao;
import extepg.jobs.Recordings;
import extepg.model.RecordingModel;
import io.quarkus.logging.Log;
import jakarta.enterprise.inject.spi.CDI;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/** Aufnahmen aus {@code recording.dir}, gespeichert in der Tabelle {@code recordings}. */
@Route(layout = MainLayout.class)
public class RecordingGridView extends Div {

    private final DateTimeFormatter timeFormat = I18n.formatter("format.datetime");

    private final GuiDao guiDao;
    private final Recordings recordings;
    private final Grid<RecordingModel> grid;
    private final ListDataProvider<RecordingModel> dataProvider;
    private final TextField filterField;
    private final Span summary = new Span();
    private final Checkbox nameMismatchOnly;
    private final Grid.Column<RecordingModel> expectedColumn;
    // id -> erwarteter Name; nur geladen, solange "Name weicht ab" angehakt ist
    private Map<Integer, String> nameMismatches = Map.of();

    public RecordingGridView() {
        guiDao = CDI.current().select(GuiDao.class).get();
        recordings = CDI.current().select(Recordings.class).get();

        grid = new Grid<>(RecordingModel.class, false);
        grid.setSelectionMode(Grid.SelectionMode.NONE);

        grid.addColumn(m -> m.startTime() != null ? m.startTime().format(timeFormat) : "")
                .setHeader(I18n.t("field.start"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(RecordingModel::startTime, Comparator.nullsFirst(Comparator.naturalOrder())));

        grid.addColumn(RecordingModel::folder)
                .setHeader(I18n.t("recordings.col.folder"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(m -> m.folder().toUpperCase(Locale.ROOT)));

        grid.addColumn(RecordingModel::title)
                .setHeader(I18n.t("recordings.col.name"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true)
                .setComparator(Comparator.comparing(m -> m.title().toUpperCase(Locale.ROOT)));

        expectedColumn = grid.addColumn(m -> nameMismatches.getOrDefault(m.id(), ""))
                .setHeader(I18n.t("recordings.col.expected"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);
        expectedColumn.setVisible(false);

        grid.addColumn(m -> Objects.toString(m.shortText(), ""))
                .setHeader(I18n.t("field.shorttext"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        grid.addColumn(m -> Objects.toString(m.channelName(), ""))
                .setHeader(I18n.t("field.channel"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(m -> formatLength(m.length()))
                .setHeader(I18n.t("recordings.col.length"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(RecordingModel::length, Comparator.nullsFirst(Comparator.naturalOrder())));

        grid.addColumn(m -> formatSize(m.videoSize()))
                .setHeader(I18n.t("recordings.col.size"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparingLong(RecordingModel::videoSize));

        grid.addColumn(m -> m.errors() != null ? m.errors().toString() : "")
                .setHeader(I18n.t("recordings.col.errors"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(RecordingModel::errors, Comparator.nullsFirst(Comparator.naturalOrder())));

        grid.addColumn(this::status)
                .setHeader(I18n.t("recordings.col.status"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        // Klick auf eine Zeile zeigt alle Daten der Aufnahme
        grid.setItemDetailsRenderer(new ComponentRenderer<>(this::details));

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);

        dataProvider = new ListDataProvider<>(GuiLoad.orEmpty(guiDao::getRecordings));
        grid.setDataProvider(dataProvider);

        filterField = new TextField();
        filterField.setPlaceholder(I18n.t("recordings.filter"));
        filterField.setTooltipText(I18n.t("recordings.filter.tip"));
        filterField.setPrefixComponent(VaadinIcon.SEARCH.create());
        filterField.setClearButtonVisible(true);
        filterField.setValueChangeMode(ValueChangeMode.LAZY);
        filterField.setWidth("24rem");
        filterField.addValueChangeListener(e -> applyFilter());

        Button refreshButton = new Button(I18n.t("button.refresh"), VaadinIcon.REFRESH.create());
        refreshButton.addClickListener(e -> refresh());

        Button scanButton = new Button(I18n.t("recordings.scan"), VaadinIcon.FOLDER_OPEN.create());
        scanButton.setTooltipText(I18n.t("recordings.scan.tip"));
        scanButton.setDisableOnClick(true);
        scanButton.addClickListener(e -> {
            scan();
            scanButton.setEnabled(true);
        });
        scanButton.setVisible(recordings.isConfigured());

        nameMismatchOnly = new Checkbox(I18n.t("recordings.namemismatch"));
        nameMismatchOnly.setTooltipText(I18n.t("recordings.namemismatch.tip"));
        nameMismatchOnly.addValueChangeListener(e -> {
            loadNameMismatches();
            applyFilter();
        });

        HorizontalLayout toolbar = new HorizontalLayout(filterField, nameMismatchOnly, refreshButton, scanButton, summary);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        VerticalLayout layout = new VerticalLayout(toolbar);
        if (!recordings.isConfigured()) {
            layout.add(new Span(I18n.t("recordings.notconfigured")));
        }
        layout.add(grid);
        layout.setSizeFull();

        grid.setSizeFull();
        setSizeFull();
        add(layout);
        updateSummary();
    }

    private String status(RecordingModel m) {
        List<String> parts = new ArrayList<>();
        if (m.recording()) {
            parts.add(I18n.t("recordings.status.recording"));
        }
        if (m.edited()) {
            parts.add(I18n.t("recordings.status.edited"));
        }
        if (m.resumeFrame() != null) {
            parts.add(I18n.t("recordings.status.seen"));
        }
        if (!m.hasInfo()) {
            parts.add(I18n.t("recordings.status.noinfo"));
        }
        return String.join(", ", parts);
    }

    private Component details(RecordingModel m) {
        Div div = new Div();
        div.getStyle().set("white-space", "pre-wrap").set("padding", "var(--vaadin-padding-s, 0.5em)");

        StringBuilder sb = new StringBuilder();
        line(sb, "recordings.detail.name", m.name());
        line(sb, "recordings.detail.path", m.path());
        line(sb, "recordings.col.expected", nameMismatches.get(m.id()));
        if (m.infoTitle() != null && !m.infoTitle().equals(m.title())) {
            line(sb, "field.title", m.infoTitle());
        }
        line(sb, "field.shorttext", m.shortText());
        line(sb, "field.channel", join(" ", m.channelName(), m.channelId() != null ? "(" + m.channelId() + ")" : null,
                m.channelNumber() != null ? "#" + m.channelNumber() : null));
        line(sb, "recordings.detail.event", join(", ",
                m.eventStart() != null ? formatEpoch(m.eventStart()) : null,
                m.eventDuration() != null ? formatLength(m.eventDuration()) : null,
                m.eventId() != null ? "ID " + m.eventId() : null));
        line(sb, "recordings.detail.vps", m.vps() != null ? formatEpoch(m.vps()) : null);
        line(sb, "recordings.detail.genres", m.genres() == null || m.genres().isEmpty() ? null
                : m.genres().stream().map(g -> String.format("%02X", g)).collect(Collectors.joining(" ")));
        line(sb, "field.fsk", m.parentalRating() != null && m.parentalRating() > 0 ? m.parentalRating().toString() : null);
        line(sb, "field.priority", m.priority() != null ? m.priority().toString() : null);
        line(sb, "field.lifetime", m.lifetime() != null ? m.lifetime().toString() : null);
        line(sb, "recordings.detail.video", join(", ",
                m.fps() != null ? I18n.t("recordings.detail.fps", m.fps()) : null,
                m.frameParameters(),
                I18n.t("recordings.detail.files", m.videoFiles(), formatSize(m.videoSize())),
                m.frames() != null ? I18n.t("recordings.detail.frames", m.frames()) : null,
                m.pes() ? "PES" : null));
        if (m.components() != null) {
            for (RecordingModel.Component c : m.components()) {
                line(sb, "recordings.detail.component", join(" ",
                        String.format("%X/%02X", c.stream(), c.type()), c.language(), c.description()));
            }
        }
        line(sb, "recordings.detail.resume", m.resumeFrame() != null && m.fps() != null && m.fps() > 0
                ? formatLength((int) (m.resumeFrame() / m.fps())) : m.resumeFrame() != null ? m.resumeFrame().toString() : null);
        if (m.marks() != null) {
            for (RecordingModel.Mark mark : m.marks()) {
                line(sb, "recordings.detail.mark", join(" ", mark.position(), mark.comment()));
            }
        }
        if (m.otherFiles() != null && !m.otherFiles().isEmpty()) {
            line(sb, "recordings.detail.otherfiles", m.otherFiles().entrySet().stream()
                    .map(e -> e.getKey() + " (" + formatSize(e.getValue()) + ")")
                    .collect(Collectors.joining(", ")));
        }
        if (m.infoUnknown() != null) {
            m.infoUnknown().forEach((k, v) -> v.forEach(value -> sb.append(k).append(": ").append(value).append('\n')));
        }
        line(sb, "recordings.detail.aux", m.aux());
        line(sb, "recordings.detail.seen", join(" – ",
                m.firstSeen() != null ? m.firstSeen().atZoneSameInstant(ZoneId.systemDefault()).format(timeFormat) : null,
                m.lastSeen() != null ? m.lastSeen().atZoneSameInstant(ZoneId.systemDefault()).format(timeFormat) : null));
        if (m.description() != null && !m.description().isBlank()) {
            sb.append('\n').append(m.description());
        }

        div.setText(sb.toString());
        return div;
    }

    private static void line(StringBuilder sb, String labelKey, String value) {
        if (value != null && !value.isBlank()) {
            sb.append(I18n.t(labelKey)).append(": ").append(value).append('\n');
        }
    }

    private static String join(String delimiter, String... values) {
        return Arrays.stream(values).filter(v -> v != null && !v.isBlank()).collect(Collectors.joining(delimiter));
    }

    private String formatEpoch(long epochSeconds) {
        return Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).format(timeFormat);
    }

    private static String formatLength(Integer seconds) {
        if (seconds == null) {
            return "";
        }
        return String.format("%d:%02d", seconds / 3600, seconds / 60 % 60);
    }

    private static String formatSize(long bytes) {
        if (bytes >= 1L << 30) {
            return String.format(I18n.formatLocale(), "%.1f GB", bytes / (double) (1L << 30));
        }
        return String.format(I18n.formatLocale(), "%.0f MB", bytes / (double) (1L << 20));
    }

    private void loadNameMismatches() {
        if (!nameMismatchOnly.getValue()) {
            nameMismatches = Map.of();
            return;
        }
        try {
            nameMismatches = guiDao.getRecordingNameMismatches();
        } catch (IllegalStateException e) {
            I18n.showError(e);
            nameMismatches = Map.of();
        }
    }

    private void applyFilter() {
        String value = filterField.getValue();
        List<String> words = value == null || value.isBlank() ? List.of()
                : Arrays.stream(value.trim().toLowerCase(Locale.ROOT).split("\\s+")).toList();
        boolean mismatchOnly = nameMismatchOnly.getValue();
        if (words.isEmpty() && !mismatchOnly) {
            dataProvider.clearFilters();
        } else {
            dataProvider.setFilter(m -> {
                if (mismatchOnly && !nameMismatches.containsKey(m.id())) {
                    return false;
                }
                String text = searchableText(m);
                return words.stream().allMatch(text::contains);
            });
        }
        expectedColumn.setVisible(mismatchOnly);
        grid.recalculateColumnWidths();
        updateSummary();
    }

    private String searchableText(RecordingModel m) {
        return String.join("\n",
                        m.startTime() != null ? m.startTime().format(timeFormat) : "",
                        m.name(),
                        Objects.toString(m.infoTitle(), ""),
                        Objects.toString(m.shortText(), ""),
                        Objects.toString(m.channelName(), ""),
                        Objects.toString(m.description(), ""),
                        status(m))
                .toLowerCase(Locale.ROOT);
    }

    private void updateSummary() {
        List<RecordingModel> visible = dataProvider.fetch(new com.vaadin.flow.data.provider.Query<>(
                0, Integer.MAX_VALUE, null, null, dataProvider.getFilter())).toList();
        long size = visible.stream().mapToLong(RecordingModel::videoSize).sum();
        summary.setText(I18n.t("recordings.summary", visible.size(), formatSize(size)));
    }

    private void refresh() {
        GuiLoad.refresh(guiDao::getRecordings, values -> {
            Collection<RecordingModel> items = dataProvider.getItems();
            items.clear();
            items.addAll(values);
            loadNameMismatches();
            applyFilter();
        });
    }

    private void scan() {
        try {
            int count = recordings.scan();
            Notification.show(I18n.t("recordings.scanned", count));
        } catch (Exception e) {
            Log.error("Error reading recordings", e);
            I18n.showError(new IllegalStateException(I18n.t("recordings.scan.error", e.getMessage()), e));
            return;
        }
        refresh();
    }
}
