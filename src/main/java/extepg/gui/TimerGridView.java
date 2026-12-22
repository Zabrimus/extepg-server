package extepg.gui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import extepg.dao.GuiDao;
import extepg.model.EpgModel;
import extepg.model.TimerModel;
import io.quarkus.logging.Log;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.eventbus.MessageConsumer;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import org.apache.commons.lang3.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Route(layout = MainLayout.class)
public class TimerGridView extends Div {

    private static final int NO_SEARCHTIMER = 0;
    private final DateTimeFormatter dateFormat = I18n.formatter("format.date.weekday");
    private final DateTimeFormatter duplicateFormat = I18n.formatter("format.datetime.weekday");
    private final String weekdayLetters = I18n.t("timer.weekdays.letters");
    private final GuiDao timerDao;
    private final Grid<TimerModel> grid;
    private final ListDataProvider<TimerModel> dataProvider;
    private final GuiLoad.Sequence refreshSequence = new GuiLoad.Sequence();
    private final VdrZoneCache vdrZones;

    @Inject
    EventBus bus;

    private boolean onlyDuplicates;
    private boolean onlyInactive;
    private boolean onlyEpgWarning;
    private boolean onlyMismatch;
    private Set<Integer> mismatchIds = Set.of();
    private List<String> searchWords = List.of();
    private String vdrFilter;
    // Suchtimer-Filter: null = alle, NO_SEARCHTIMER = Timer ohne Suchtimer, sonst die ID des Suchtimers
    private Integer searchTimerFilter;
    private MessageConsumer<Object> consumer;

    public TimerGridView() {
        timerDao = CDI.current().select(GuiDao.class).get();
        vdrZones = new VdrZoneCache(timerDao);

        grid = new Grid<>(TimerModel.class, false);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);

        grid.addColumn(TimerModel::getChannelName)
                .setHeader(I18n.t("field.channel"))
                .setPartNameGenerator(a -> "timer-grid-channel")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(LitRenderer
                        .<TimerModel>of("<vaadin-icon icon='${item.icon}' ?hidden='${!item.icon}'></vaadin-icon>")
                        .withProperty("icon", t -> statusIcon(t.getStatus())))
                .setHeader(VaadinIcon.COGS.create())
                .setPartNameGenerator(a -> "timer-grid-date")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(TimerModel::getStatus);

        grid.addColumn(LitRenderer
                        .<TimerModel>of("<span>${item.weekdays}</span>")
                        .withProperty("weekdays", t -> t.getWeekdays() > 0 ? weekdays(t.getWeekdays()) : ""))
                .setHeader(I18n.t("timer.col.weekdays"))
                .setPartNameGenerator(a -> "timer-grid-whd")
                .setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparingInt(TimerModel::getWeekdays));

        grid.addColumn(LitRenderer
                        .<TimerModel>of("<div class='timer-cell'><span>${item.date}</span>"
                                + "<span class='timer-time'>${item.time}</span></div>")
                        .withProperty("date", this::getStartDate)
                        .withProperty("time", t -> GuiFormat.hhmm(t.getStart()) + " - " + GuiFormat.hhmm(t.getStop())))
                .setHeader(I18n.t("timer.col.time"))
                .setPartNameGenerator(a -> "timer-grid-date")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparingLong(TimerModel::getStartTime));

        grid.addColumn(LitRenderer
                        .<TimerModel>of("<div class='timer-cell'>"
                                + "<span>"
                                + "<vaadin-icon class='timer-epg-warning' icon='vaadin:warning' title='${item.epgWarning}' ?hidden='${!item.epgWarning}'></vaadin-icon>"
                                + "<vaadin-icon class='timer-duplicate' icon='vaadin:copy-o' title='${item.dup}' ?hidden='${!item.dup}'></vaadin-icon>"
                                + "${item.title}</span>"
                                + "<span class='clamp-2' title='${item.shortText}' ?hidden='${!item.shortText}'>${item.shortText}</span>"
                                + "<a class='timer-searchtimer' href='#' title='" + I18n.t("timer.searchtimer.open") + "'"
                                + " ?hidden='${!item.searchtimer}'"
                                + " @click='${e => { e.preventDefault(); e.stopPropagation(); openSearchTimer(); }}'>"
                                + "<vaadin-icon icon='vaadin:search'></vaadin-icon>${item.searchtimer}</a>"
                                + "</div>")
                        .withProperty("title", this::getEventTitle)
                        .withProperty("shortText", t -> StringUtils.isNotEmpty(t.getTitle()) ? StringUtils.defaultString(t.getShortText()) : "")
                        .withProperty("searchtimer", t -> StringUtils.defaultString(t.getSearchtimerName()))
                        .withProperty("dup", this::getDuplicateHint)
                        .withProperty("epgWarning", this::getEpgWarningHint)
                        .withFunction("openSearchTimer", this::openSearchTimer)
                ).setHeader(I18n.t("timer.col.event"))
                .setPartNameGenerator(a -> "timer-grid-event")
                .setSortable(true)
                .setComparator(Comparator.comparing((TimerModel t) -> StringUtils.defaultString(getEventTitle(t)), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(t -> StringUtils.defaultString(t.getShortText()), String.CASE_INSENSITIVE_ORDER));

        grid.addColumn(this::getEpisode)
                .setHeader(I18n.t("timer.col.episode"))
                .setPartNameGenerator(a -> "timer-grid-episode")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(LitRenderer
                        .<TimerModel>of("<div class='timer-cell'><span>${item.vdr}</span>"
                                + "<span class='timer-file'>${item.file}</span></div>")
                        .withProperty("vdr", t -> StringUtils.defaultString(t.getVdr()))
                        .withProperty("file", t -> StringUtils.defaultString(t.getFileName())))
                .setHeader("VDR")
                .setPartNameGenerator(a -> "timer-grid-vdr")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing((TimerModel t) -> StringUtils.defaultString(t.getVdr()), String.CASE_INSENSITIVE_ORDER));

        Grid.Column<TimerModel> actionColumn = grid.addColumn(createTimerActionRenderer()).setFrozenToEnd(true)
                .setAutoWidth(true).setFlexGrow(0);

        grid.setPartNameGenerator(a -> {
            if (!isActive(a) && "V".equals(a.getStatus())) {
                return "inactive";
            } else if (!isActive(a) && !"V".equals(a.getStatus())) {
                return "inactive-pend";
            } else if (isActive(a) && "V".equals(a.getStatus())) {
                return "active";
            } else if (isActive(a) && !"V".equals(a.getStatus())) {
                return "active-pend";
            }

            return null;
        });

        grid.addClassName("styling");

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);
        grid.addThemeVariants(GridVariant.WRAP_CELL_CONTENT);

        dataProvider = new ListDataProvider<>(GuiLoad.orEmpty(() -> {
            List<TimerModel> loaded = timerDao.readAllTimer();
            vdrZones.reload(loaded.stream().map(TimerModel::getVdr).distinct().toList());
            return loaded;
        }));

        grid.setDataProvider(dataProvider);

        grid.addItemClickListener(event -> {
            if (event.getColumn() == actionColumn) {
                return;
            }

            EpgModel epg;
            try {
                epg = timerDao.getEpg(event.getItem().getId());
            } catch (IllegalStateException e) {
                showError(e);
                return;
            }

            if (epg == null) {
                Notification.show(I18n.t("timer.noepg"), 5000, Notification.Position.MIDDLE);
            } else {
                new ShowEpgDialog(epg);
            }
        });

        add(grid);
        grid.setSizeFull();
        setSizeFull();
    }

    private static void showError(RuntimeException e) {
        I18n.showError(e);
    }

    private static String statusIcon(String status) {
        return switch (status == null ? "" : status) {
            case "U" -> "vaadin:plus-minus";
            case "D" -> "vaadin:minus";
            case "A" -> "vaadin:plus";
            default -> "";
        };
    }

    private boolean isActive(TimerModel timerModel) {
        return (timerModel.getFlags() & 0x01) != 0;
    }

    private String getEpisode(TimerModel timerModel) {
        if (timerModel.getSeason() == 0 && timerModel.getEpisode() == 0) {
            return "";
        }

        return String.format("S%02d", timerModel.getSeason()) + "E" + String.format("%02d", timerModel.getEpisode());
    }

    private String getStartDate(TimerModel timerModel) {
        ZoneId zone = vdrZones.getForDisplay(timerModel.getVdr());
        LocalDate localDate = timerModel.getWeekdays() > 0 && timerModel.getStartTime() > 0
                ? Instant.ofEpochSecond(timerModel.getStartTime()).atZone(zone).toLocalDate()
                : GuiFormat.timerDate(timerModel, zone);

        return localDate == null ? "" : localDate.format(dateFormat);
    }

    private String getEventTitle(TimerModel timerModel) {
        return StringUtils.isNotEmpty(timerModel.getTitle()) ? timerModel.getTitle() : StringUtils.defaultString(timerModel.getFileName());
    }

    private void openSearchTimer(TimerModel timerModel) {
        try {
            timerDao.readAllSearchTimer().stream()
                    .filter(s -> s.getId() == timerModel.getSearchTimerId())
                    .findFirst()
                    .ifPresentOrElse(s -> new EditSearchTimerDialog(timerDao, s),
                            () -> Notification.show(I18n.t("timer.searchtimer.gone"), 3000, Notification.Position.MIDDLE));
        } catch (IllegalStateException e) {
            showError(e);
        }
    }

    // Hinweis, wenn Timer und zugeordnete Sendung nicht zusammenpassen (z.B. Sendung verschoben)
    private String getEpgWarningHint(TimerModel timerModel) {
        String warning = timerModel.getEpgWarning();
        if (warning == null || warning.isEmpty()) {
            return "";
        }

        StringBuilder hint = new StringBuilder(I18n.t("timer.epgwarning"));
        if (warning.contains("partial")) {
            hint.append(' ').append(I18n.t("timer.epgwarning.partial"));
        }
        if (warning.contains("title")) {
            hint.append(' ').append(I18n.t("timer.epgwarning.title"));
        }

        return hint.append(' ').append(I18n.t("timer.epgwarning.suffix")).toString();
    }

    private String getDuplicateHint(TimerModel timerModel) {
        if (timerModel.getDuplicateSearchtimer() == null) {
            return "";
        }

        StringBuilder hint = new StringBuilder(I18n.t("timer.duplicate.hint", timerModel.getDuplicateSearchtimer()));
        if (timerModel.getDuplicateStartTime() > 0) {
            ZoneId zone = vdrZones.getForDisplay(timerModel.getVdr());
            hint.append(' ').append(I18n.t("timer.duplicate.at", Instant.ofEpochSecond(timerModel.getDuplicateStartTime())
                    .atZone(zone).format(duplicateFormat)));
        }

        if (timerModel.getDuplicateChannelName() != null) {
            hint.append(' ').append(I18n.t("timer.duplicate.on", timerModel.getDuplicateChannelName()));
        }

        return hint.append(' ').append(I18n.t("timer.duplicate.suffix")).toString();
    }

    private Renderer<TimerModel> createTimerActionRenderer() {
        return LitRenderer.<TimerModel>of(
                        "<vaadin-button @click=\"${handleEdit}\" theme=\"tertiary\" title=\"" + I18n.t("timer.action.edit") + "\">" +
                                "<vaadin-icon icon=\"vaadin:edit\"></vaadin-icon>" +
                                "</vaadin-button>" +
                                "<vaadin-button @click=\"${handleDelete}\" theme=\"tertiary\" title=\"" + I18n.t("timer.action.delete") + "\">" +
                                "<vaadin-icon icon=\"vaadin:trash\"></vaadin-icon>" +
                                "</vaadin-button>"
                )
                .withFunction("handleEdit", timer -> new EditTimerDialog(timerDao, timer))
                .withFunction("handleDelete", t -> {
                    try {
                        timerDao.deleteTimers(Set.of(t.getId()));
                    } catch (IllegalStateException e) {
                        showError(e);
                    }
                });
    }

    private void applyToSelection(Consumer<Set<Integer>> action) {
        Set<Integer> sel = grid.getSelectedItems().stream().map(TimerModel::getId).collect(Collectors.toSet());
        if (sel.isEmpty()) {
            return;
        }

        try {
            action.accept(sel);
            grid.deselectAll();
        } catch (IllegalStateException e) {
            showError(e);
        }
    }

    private String weekdays(int bits) {
        StringBuilder sb = new StringBuilder(7);
        for (int i = 0; i < 7; i++) {
            sb.append((bits & (1 << i)) != 0 ? weekdayLetters.charAt(i) : '-');
        }

        return sb.toString();
    }

    // add buttons to navbar
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);

        MainLayout mainLayout = MainLayout.getInstance();

        if (mainLayout != null) {
            Button neuerTimer = new Button(I18n.t("timer.new"));
            neuerTimer.addClickListener(s -> new EditTimerDialog(timerDao));
            mainLayout.getNavigation().add(neuerTimer);

            TextField search = new TextField();
            search.setPlaceholder(I18n.t("timer.search"));
            search.setTooltipText(I18n.t("timer.search.tip"));
            search.setPrefixComponent(VaadinIcon.SEARCH.create());
            search.setClearButtonVisible(true);
            search.setValueChangeMode(ValueChangeMode.LAZY);
            search.setWidth("12em");
            search.setValue(String.join(" ", searchWords));
            search.addValueChangeListener(e -> setSearchText(e.getValue()));
            mainLayout.getNavigation().add(search);

            mainLayout.getNavigation().add(VdrFilter.create(timerDao, vdrFilter, this::setVdrFilter));
            mainLayout.getNavigation().add(createSearchTimerFilter());

            NativeLabel nativeLabel = new NativeLabel(I18n.t("timer.selected"));
            nativeLabel.setClassName("selected-timers-label");
            mainLayout.addToSecondRow(nativeLabel);

            Button deleteSelected = new Button(I18n.t("timer.selected.delete"));
            deleteSelected.addClickListener(s -> applyToSelection(timerDao::deleteTimers));
            mainLayout.addToSecondRow(deleteSelected);

            Button activeSelected = new Button(I18n.t("timer.selected.activate"));
            activeSelected.addClickListener(s -> applyToSelection(timerDao::activateTimers));
            mainLayout.addToSecondRow(activeSelected);

            Button invertSelection = new Button(I18n.t("timer.selected.invert"));
            invertSelection.setTooltipText(I18n.t("timer.selected.invert.tip"));
            invertSelection.addClickListener(s -> invertSelection());

            Button deactiveSelected = new Button(I18n.t("timer.selected.deactivate"));
            deactiveSelected.addClickListener(s -> applyToSelection(timerDao::deactivateTimers));
            mainLayout.addToSecondRow(deactiveSelected);
            mainLayout.addToSecondRow(invertSelection);

            Checkbox inactiveOnly = new Checkbox(I18n.t("timer.inactiveonly"), onlyInactive);
            inactiveOnly.setTooltipText(I18n.t("timer.inactiveonly.tip"));
            inactiveOnly.addValueChangeListener(e -> {
                onlyInactive = e.getValue();
                applyFilter();
            });
            mainLayout.addToSecondRow(inactiveOnly);

            Checkbox duplicatesOnly = new Checkbox(I18n.t("timer.duplicatesonly"), onlyDuplicates);
            duplicatesOnly.setTooltipText(I18n.t("timer.duplicatesonly.tip"));
            duplicatesOnly.addValueChangeListener(e -> setOnlyDuplicates(e.getValue()));
            mainLayout.addToSecondRow(duplicatesOnly);

            Checkbox mismatchOnly = new Checkbox(I18n.t("timer.mismatchonly"), onlyMismatch);
            mismatchOnly.setTooltipText(I18n.t("timer.mismatchonly.tip"));
            mismatchOnly.addValueChangeListener(e -> setOnlyMismatch(e.getValue()));
            mainLayout.addToSecondRow(mismatchOnly);

            Checkbox epgWarningOnly = new Checkbox(I18n.t("timer.epgwarningonly"), onlyEpgWarning);
            epgWarningOnly.setTooltipText(I18n.t("timer.epgwarningonly.tip"));
            epgWarningOnly.addValueChangeListener(e -> {
                onlyEpgWarning = e.getValue();
                applyFilter();
            });
            mainLayout.addToSecondRow(epgWarningOnly);

        }

        UI ui = UI.getCurrent();
        consumer = bus.consumer("TimerUpdate", t -> Thread.ofVirtual().start(() -> {
            Log.debug("TimerUpdate received, Refresh timer list");

            GuiLoad.refreshInBackground(ui, refreshSequence, () -> {
                List<TimerModel> loaded = timerDao.readAllTimer();
                vdrZones.reload(loaded.stream().map(TimerModel::getVdr).distinct().toList());
                if (onlyMismatch) {
                    Set<Integer> ids = timerDao.getSearchTimerMismatchIds();
                    ui.access(() -> mismatchIds = ids);
                }
                return loaded;
            }, timers -> {
                Set<Integer> selectedIds = grid.getSelectedItems().stream()
                        .map(TimerModel::getId)
                        .collect(Collectors.toSet());

                Collection<TimerModel> values = dataProvider.getItems();
                values.clear();
                values.addAll(timers);

                grid.deselectAll();
                grid.getDataProvider().refreshAll();
                timers.stream()
                        .filter(tm -> selectedIds.contains(tm.getId()))
                        .filter(this::matchesFilter)
                        .forEach(grid::select);
            });
        }));
    }

    private ComboBox<Integer> createSearchTimerFilter() {
        Map<Integer, String> names = new LinkedHashMap<>();
        names.put(NO_SEARCHTIMER, I18n.t("timer.filter.searchtimer.none"));
        try {
            timerDao.readAllSearchTimer().stream()
                    .sorted(Comparator.comparing(s -> StringUtils.defaultString(s.getName()), String.CASE_INSENSITIVE_ORDER))
                    .forEach(s -> names.put(s.getId(), s.getName()));
        } catch (IllegalStateException e) {
            showError(e);
        }

        // gewählter Suchtimer bleibt auswählbar, auch wenn er inzwischen gelöscht wurde
        if (searchTimerFilter != null) {
            names.putIfAbsent(searchTimerFilter, String.valueOf(searchTimerFilter));
        }

        ComboBox<Integer> box = new ComboBox<>();
        box.setItems(names.keySet());
        box.setItemLabelGenerator(id -> names.getOrDefault(id, String.valueOf(id)));
        box.setPlaceholder(I18n.t("timer.filter.searchtimer.all"));
        box.setTooltipText(I18n.t("timer.filter.searchtimer.tip"));
        box.setClearButtonVisible(true);
        box.setWidth("14em");
        box.setOverlayWidth("22em");
        box.getStyle().set("flex-shrink", "0");
        box.setValue(searchTimerFilter);
        box.addValueChangeListener(e -> {
            searchTimerFilter = e.getValue();
            applyFilter();
        });

        return box;
    }

    // sichtbare (gefilterte) Timer: ausgewählte abwählen, die übrigen auswählen
    private void invertSelection() {
        Set<TimerModel> selected = grid.getSelectedItems();
        Set<TimerModel> add = new HashSet<>();
        Set<TimerModel> remove = new HashSet<>();
        dataProvider.getItems().stream()
                .filter(this::matchesFilter)
                .forEach(t -> (selected.contains(t) ? remove : add).add(t));
        // ausgewählte, die gerade nicht sichtbar sind, gibt es nicht (applyFilter wählt ab)
        grid.asMultiSelect().updateSelection(add, remove);
    }

    private void setVdrFilter(String vdr) {
        vdrFilter = vdr;
        applyFilter();
    }

    private void setOnlyMismatch(boolean value) {
        onlyMismatch = value;
        if (value) {
            try {
                mismatchIds = timerDao.getSearchTimerMismatchIds();
            } catch (IllegalStateException e) {
                I18n.showError(e);
                mismatchIds = Set.of();
            }
        }

        applyFilter();
    }

    private void setOnlyDuplicates(boolean value) {
        onlyDuplicates = value;
        applyFilter();
    }

    // mehrere Suchwörter: jedes muss irgendwo im Timer vorkommen
    private void setSearchText(String text) {
        searchWords = text == null || text.isBlank() ? List.of()
                : Arrays.stream(text.trim().toLowerCase(Locale.ROOT).split("\\s+")).toList();
        applyFilter();
    }

    // ausgeblendete Timer nicht ausgewählt lassen, sonst würden "löschen" usw. auch sie treffen
    private void applyFilter() {
        grid.deselectAll();
        if (!onlyDuplicates && !onlyInactive && !onlyMismatch && !onlyEpgWarning && vdrFilter == null && searchTimerFilter == null && searchWords.isEmpty()) {
            dataProvider.clearFilters();
        } else {
            dataProvider.setFilter(this::matchesFilter);
        }
    }

    private boolean matchesFilter(TimerModel t) {
        if (onlyInactive && isActive(t)) {
            return false;
        }

        if (onlyDuplicates && t.getDuplicateSearchtimer() == null) {
            return false;
        }

        if (onlyEpgWarning && (t.getEpgWarning() == null || t.getEpgWarning().isEmpty())) {
            return false;
        }

        if (vdrFilter != null && !vdrFilter.equals(t.getVdr())) {
            return false;
        }

        if (onlyMismatch && !mismatchIds.contains(t.getId())) {
            return false;
        }

        if (searchTimerFilter != null && t.getSearchTimerId() != searchTimerFilter) {
            return false;
        }

        if (searchWords.isEmpty()) {
            return true;
        }

        String text = searchableText(t);
        return searchWords.stream().allMatch(text::contains);
    }

    // alles, was in den Spalten angezeigt wird
    private String searchableText(TimerModel t) {
        return String.join("\n",
                        StringUtils.defaultString(t.getChannelName()),
                        t.getWeekdays() > 0 ? weekdays(t.getWeekdays()) : "",
                        getStartDate(t),
                        GuiFormat.hhmm(t.getStart()) + " - " + GuiFormat.hhmm(t.getStop()),
                        getEventTitle(t),
                        StringUtils.defaultString(t.getShortText()),
                        StringUtils.defaultString(t.getSearchtimerName()),
                        getEpisode(t),
                        StringUtils.defaultString(t.getVdr()),
                        StringUtils.defaultString(t.getFileName()),
                        StringUtils.defaultString(t.getDuplicateSearchtimer()))
                .toLowerCase(Locale.ROOT);
    }

    // remove buttons from navbar
    protected void onDetach(DetachEvent detachEvent) {
        consumer.unregister();

        MainLayout mainLayout = MainLayout.getInstance();
        if (mainLayout != null) {
            mainLayout.clearNavigation();
        }

        super.onDetach(detachEvent);
    }
}
