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
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.router.Route;
import extepg.VDRTrigger;
import extepg.dao.GuiDao;
import extepg.model.SwitchTimerModel;
import jakarta.enterprise.inject.spi.CDI;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Umschalttimer: das Plugin (Option -s) fragt 60 Sekunden vor Beginn im OSD, ob es umschalten soll. Angelegt werden sie
 * im Detaildialog der Programmübersicht.
 */
@Route(layout = MainLayout.class)
public class SwitchTimerGridView extends Div {

    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final DateTimeFormatter timeFormat = I18n.formatter("format.datetime");

    private final GuiDao guiDao;
    private final VdrZoneCache vdrZones;
    private final Grid<SwitchTimerModel> grid;
    private final ListDataProvider<SwitchTimerModel> dataProvider;

    public SwitchTimerGridView() {
        guiDao = CDI.current().select(GuiDao.class).get();
        vdrZones = new VdrZoneCache(guiDao);

        grid = new Grid<>(SwitchTimerModel.class, false);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);

        grid.addColumn(SwitchTimerModel::vdrName)
                .setHeader("VDR")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(m -> m.vdrName() != null ? m.vdrName().toUpperCase() : ""));

        grid.addColumn(SwitchTimerModel::channelName)
                .setHeader(I18n.t("field.channel"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(m -> formatTime(m.startTime(), m.vdrName(), timeFormat))
                .setHeader("Start")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparingLong(SwitchTimerModel::startTime));

        grid.addColumn(m -> formatTime(m.stopTime(), m.vdrName(), CLOCK_FORMAT))
                .setHeader(I18n.t("field.end"))
                .setAutoWidth(true).setFlexGrow(0);

        grid.addColumn(SwitchTimerModel::title)
                .setHeader(I18n.t("field.title"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        grid.addColumn(SwitchTimerModel::shortText)
                .setHeader(I18n.t("field.subtitle"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        grid.addColumn(this::status)
                .setHeader(I18n.t("switch.status"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setTooltipGenerator(m -> I18n.t("switch.status." + statusKey(m) + ".tip"));

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);

        dataProvider = new ListDataProvider<>(new ArrayList<>(GuiLoad.orEmpty(this::load)));
        grid.setDataProvider(dataProvider);

        Button refreshButton = new Button(I18n.t("button.refresh"), VaadinIcon.REFRESH.create());
        refreshButton.addClickListener(e -> refresh());

        Button deleteButton = new Button(I18n.t("switch.deleteselected"), VaadinIcon.TRASH.create());
        deleteButton.addThemeVariants(ButtonVariant.ERROR);
        deleteButton.setEnabled(false);
        deleteButton.addClickListener(e -> confirmDelete());

        grid.addSelectionListener(e -> deleteButton.setEnabled(!grid.getSelectedItems().isEmpty()));

        HorizontalLayout toolbar = new HorizontalLayout(refreshButton, deleteButton);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        VerticalLayout layout = new VerticalLayout(toolbar, grid);
        layout.setSizeFull();

        grid.setSizeFull();
        setSizeFull();
        add(layout);
    }

    // P wartet; eine wartende Sendung, die schon zu Ende ist, hat das Plugin verpasst (VDR aus oder ohne Option -s)
    private static String statusKey(SwitchTimerModel m) {
        String status = m.status() == null ? "" : m.status().trim();
        return switch (status) {
            case "S" -> "switched";
            case "D" -> "declined";
            case "F" -> "failed";
            default -> Math.max(m.startTime() + 300, m.stopTime()) < Instant.now().getEpochSecond() ? "missed" : "pending";
        };
    }

    private String status(SwitchTimerModel m) {
        String text = I18n.t("switch.status." + statusKey(m));
        return m.statusTime() == null ? text : text + " " + formatTime(m.statusTime(), m.vdrName(), CLOCK_FORMAT);
    }

    private List<SwitchTimerModel> load() {
        List<SwitchTimerModel> loaded = guiDao.getSwitchTimers();
        vdrZones.reload(loaded.stream().map(SwitchTimerModel::vdrName).distinct().toList());
        return loaded;
    }

    private void refresh() {
        GuiLoad.refresh(this::load, values -> {
            Collection<SwitchTimerModel> items = dataProvider.getItems();
            items.clear();
            items.addAll(values);
            dataProvider.refreshAll();
            grid.deselectAll();
        });
    }

    private void confirmDelete() {
        Set<SwitchTimerModel> selected = new HashSet<>(grid.getSelectedItems());

        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader(I18n.t("switch.delete.header"));
        dialog.setText(I18n.t("switch.delete.text", selected.size()));
        dialog.setCancelable(true);
        dialog.setCancelText(I18n.t("button.cancel"));
        dialog.setConfirmText(I18n.t("button.delete"));
        dialog.setConfirmButtonTheme("error primary");
        dialog.addConfirmListener(e -> delete(selected));
        dialog.open();
    }

    private void delete(Set<SwitchTimerModel> selected) {
        Set<Integer> ids = selected.stream().map(SwitchTimerModel::id).collect(Collectors.toSet());

        try {
            guiDao.deleteSwitchTimers(ids);
            CDI.current().select(VDRTrigger.class).get().triggerSwitchTimers(
                    selected.stream().map(SwitchTimerModel::vdrName).collect(Collectors.toSet()));
        } catch (IllegalStateException e) {
            I18n.showError(e);
            return;
        }

        Collection<SwitchTimerModel> items = dataProvider.getItems();
        items.removeAll(selected);
        dataProvider.refreshAll();
        grid.deselectAll();

        Notification.show(I18n.t("switch.deleted", ids.size()));
    }

    private String formatTime(Long epochSeconds, String vdrName, DateTimeFormatter formatter) {
        if (epochSeconds == null) {
            return "";
        }

        return Instant.ofEpochSecond(epochSeconds).atZone(vdrZones.getForDisplay(vdrName)).format(formatter);
    }
}
