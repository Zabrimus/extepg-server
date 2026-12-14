package extepg.gui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import extepg.dao.GuiDao;
import extepg.model.TimerDuplicateDoneModel;
import jakarta.enterprise.inject.spi.CDI;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Route(layout = MainLayout.class)
public class TimerDuplicateDoneGridView extends Div {

    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final DateTimeFormatter timeFormat = I18n.formatter("format.datetime");

    private final GuiDao guiDao;
    private final VdrZoneCache vdrZones;
    private final Grid<TimerDuplicateDoneModel> grid;
    private final ListDataProvider<TimerDuplicateDoneModel> dataProvider;
    private final TextField filterField;
    private final Button deleteButton;

    public TimerDuplicateDoneGridView() {
        guiDao = CDI.current().select(GuiDao.class).get();
        vdrZones = new VdrZoneCache(guiDao);

        grid = new Grid<>(TimerDuplicateDoneModel.class, false);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);

        grid.addColumn(TimerDuplicateDoneModel::getVdrName)
                .setHeader("VDR")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(m -> m.getVdrName() != null ? m.getVdrName().toUpperCase() : ""));

        grid.addColumn(TimerDuplicateDoneModel::getChannelName)
                .setHeader(I18n.t("field.channel"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(m -> formatTime(m.getStartTime(), m.getVdrName(), timeFormat))
                .setHeader("Start")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(TimerDuplicateDoneModel::getStartTime, Comparator.nullsFirst(Comparator.naturalOrder())));

        grid.addColumn(m -> formatTime(m.getStopTime(), m.getVdrName(), CLOCK_FORMAT))
                .setHeader(I18n.t("field.end"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(TimerDuplicateDoneModel::getStopTime, Comparator.nullsFirst(Comparator.naturalOrder())));

        grid.addColumn(TimerDuplicateDoneModel::getTitle)
                .setHeader(I18n.t("field.title"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        grid.addColumn(TimerDuplicateDoneModel::getShortText)
                .setHeader(I18n.t("field.subtitle"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        grid.addColumn(m -> GuiFormat.seasonEpisode(m.getSeason(), m.getEpisode(), "??"))
                .setHeader("SxxExx")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(TimerDuplicateDoneModel::getSeason, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(TimerDuplicateDoneModel::getEpisode, Comparator.nullsFirst(Comparator.naturalOrder())));


        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);

        dataProvider = new ListDataProvider<>(GuiLoad.orEmpty(() -> {
            List<TimerDuplicateDoneModel> loaded = guiDao.getTimerDuplicateDone();
            vdrZones.reload(loaded.stream().map(TimerDuplicateDoneModel::getVdrName).distinct().toList());
            return loaded;
        }));

        grid.setDataProvider(dataProvider);

        filterField = new TextField();
        filterField.setPlaceholder(I18n.t("duplicates.filter"));
        filterField.setTooltipText(I18n.t("duplicates.filter.tip"));
        filterField.setPrefixComponent(VaadinIcon.SEARCH.create());
        filterField.setClearButtonVisible(true);
        filterField.setValueChangeMode(ValueChangeMode.LAZY);
        filterField.setWidth("24rem");
        filterField.addValueChangeListener(e -> applyFilter());

        Button refreshButton = new Button(I18n.t("button.refresh"), VaadinIcon.REFRESH.create());
        refreshButton.addClickListener(e -> refresh());

        deleteButton = new Button(I18n.t("duplicates.deleteselected"), VaadinIcon.TRASH.create());
        deleteButton.addThemeVariants(ButtonVariant.ERROR);
        deleteButton.setEnabled(false);
        deleteButton.addClickListener(e -> confirmDelete());

        grid.addSelectionListener(e -> deleteButton.setEnabled(!grid.getSelectedItems().isEmpty()));

        HorizontalLayout toolbar = new HorizontalLayout(filterField, refreshButton, deleteButton);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        VerticalLayout layout = new VerticalLayout(toolbar, grid);
        layout.setSizeFull();

        grid.setSizeFull();
        setSizeFull();
        add(layout);
    }

    // mehrere Suchwörter: jedes muss irgendwo im Eintrag vorkommen. Die Auswahl wird aufgehoben,
    // sonst würde "Ausgewählte löschen" auch ausgeblendete Einträge treffen
    private void applyFilter() {
        String value = filterField.getValue();
        List<String> words = value == null || value.isBlank() ? List.of()
                : Arrays.stream(value.trim().toLowerCase(Locale.ROOT).split("\\s+")).toList();
        grid.deselectAll();

        if (words.isEmpty()) {
            dataProvider.clearFilters();
        } else {
            dataProvider.setFilter(entry -> {
                String text = searchableText(entry);
                return words.stream().allMatch(text::contains);
            });
        }
    }

    // alles, was in den Spalten angezeigt wird
    private String searchableText(TimerDuplicateDoneModel m) {
        return String.join("\n",
                        Objects.toString(m.getVdrName(), ""),
                        Objects.toString(m.getChannelName(), ""),
                        formatTime(m.getStartTime(), m.getVdrName(), timeFormat),
                        formatTime(m.getStopTime(), m.getVdrName(), CLOCK_FORMAT),
                        Objects.toString(m.getTitle(), ""),
                        Objects.toString(m.getShortText(), ""),
                        GuiFormat.seasonEpisode(m.getSeason(), m.getEpisode(), "??"))
                .toLowerCase(Locale.ROOT);
    }

    private void refresh() {
        GuiLoad.refresh(() -> {
            List<TimerDuplicateDoneModel> loaded = guiDao.getTimerDuplicateDone();
            vdrZones.reload(loaded.stream().map(TimerDuplicateDoneModel::getVdrName).distinct().toList());
            return loaded;
        }, values -> {
            Collection<TimerDuplicateDoneModel> items = dataProvider.getItems();
            items.clear();
            items.addAll(values);
            dataProvider.refreshAll();
            grid.deselectAll();
        });
    }

    private void confirmDelete() {
        Set<TimerDuplicateDoneModel> selected = new HashSet<>(grid.getSelectedItems());

        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader(I18n.t("duplicates.delete.header"));
        dialog.setText(I18n.t("duplicates.delete.text", selected.size()));
        dialog.setCancelable(true);
        dialog.setCancelText(I18n.t("button.cancel"));
        dialog.setConfirmText(I18n.t("button.delete"));
        dialog.setConfirmButtonTheme("error primary");
        dialog.addConfirmListener(e -> delete(selected));
        dialog.open();
    }

    private void delete(Set<TimerDuplicateDoneModel> selected) {
        Set<Integer> ids = selected.stream()
                .map(TimerDuplicateDoneModel::getId)
                .collect(Collectors.toSet());

        try {
            guiDao.deleteTimerDuplicateDone(ids);
        } catch (IllegalStateException e) {
            I18n.showError(e);
            return;
        }

        Collection<TimerDuplicateDoneModel> items = dataProvider.getItems();
        items.removeAll(selected);
        dataProvider.refreshAll();
        grid.deselectAll();

        Notification.show(I18n.t("duplicates.deleted", ids.size()));
    }

    private String formatTime(Long epochSeconds, String vdrName, DateTimeFormatter formatter) {
        if (epochSeconds == null) {
            return "";
        }

        return Instant.ofEpochSecond(epochSeconds).atZone(vdrZones.getForDisplay(vdrName)).format(formatter);
    }
}
