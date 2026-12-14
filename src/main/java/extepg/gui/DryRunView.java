package extepg.gui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import extepg.dao.GuiDao;
import extepg.json.Mapper;
import extepg.model.DryRunSearchTimerModel;
import extepg.model.TimerModel;
import jakarta.enterprise.inject.spi.CDI;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

public class DryRunView extends Dialog {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final DateTimeFormatter dateFormat = I18n.formatter("format.datetime.short");

    private final GuiDao guiDao;
    private final Grid<DryRunSearchTimerModel> grid;
    private ZoneId vdrZone = ZoneId.systemDefault();
    private String vdrName;

    public DryRunView(String timerJson) {
        guiDao = CDI.current().select(GuiDao.class).get();

        setHeaderTitle(I18n.t("dryrun.title"));
        setWidth("90vw");
        setHeight("85vh");

        grid = new Grid<>(DryRunSearchTimerModel.class, false);
        grid.addColumn(DryRunSearchTimerModel::getChannelName)
                .setHeader(I18n.t("field.channel"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(DryRunSearchTimerModel::getChannelGroup)
                .setHeader(I18n.t("field.channelgroup"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(row -> formatTime(row.getStartTime(), dateFormat))
                .setHeader("Start")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(DryRunSearchTimerModel::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())));

        grid.addColumn(row -> formatTime(row.getStopTime(), TIME_FORMAT))
                .setHeader(I18n.t("field.end"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(DryRunSearchTimerModel::getStopTime, Comparator.nullsLast(Comparator.naturalOrder())));

        grid.addColumn(DryRunSearchTimerModel::getTitle)
                .setHeader(I18n.t("field.title"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        grid.addColumn(DryRunSearchTimerModel::getShortText)
                .setHeader(I18n.t("field.subtitle"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        grid.addColumn(row -> GuiFormat.seasonEpisode(row.getSeason(), row.getEpisode(), null))
                .setHeader("SxxExx")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(row -> row.getParentalRating() == null || row.getParentalRating() == 0 ? "" : String.valueOf(row.getParentalRating()))
                .setHeader(I18n.t("field.fsk"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(DryRunSearchTimerModel::getParentalRating, Comparator.nullsFirst(Comparator.naturalOrder())));

        grid.addColumn(DryRunSearchTimerModel::getCategory)
                .setHeader(I18n.t("field.category"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true);

        Grid.Column<DryRunSearchTimerModel> actionColumn = grid.addComponentColumn(row -> {
                    Button createButton = new Button(I18n.t("dryrun.createtimer"), e -> createTimerFrom(row));
                    createButton.addThemeVariants(ButtonVariant.SMALL);
                    return createButton;
                })
                .setHeader(I18n.t("field.action"))
                .setAutoWidth(true).setFlexGrow(0);

        grid.addItemClickListener(e -> {
            if (e.getColumn() != actionColumn) {
                showDescription(e.getItem());
            }
        });

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);
        grid.setSizeFull();

        VerticalLayout layout = new VerticalLayout();
        layout.setSizeFull();
        layout.add(grid);

        add(layout);

        Button closeButton = new Button(I18n.t("button.close"), e -> close());
        closeButton.addThemeVariants(ButtonVariant.TERTIARY);
        getFooter().add(closeButton);

        runDryRun(timerJson);
    }

    private void runDryRun(String json) {
        if (json == null || json.isBlank()) {
            Notification.show(I18n.t("dryrun.none"));
            return;
        }

        try {
            vdrZone = resolveVdrZone(json);
            vdrName = Mapper.readText(json, "vdr_name");
            List<DryRunSearchTimerModel> rows = guiDao.dryRunSearchTimer(json);
            grid.setItems(rows);
            Notification.show(I18n.t("dryrun.hits", rows.size()));
        } catch (IllegalStateException e) {
            Notification.show(I18n.t("dryrun.failed", I18n.message(e)));
        }
    }

    private void showDescription(DryRunSearchTimerModel row) {
        Dialog descriptionDialog = new Dialog();
        descriptionDialog.setHeaderTitle(row.getTitle() != null ? row.getTitle() : I18n.t("field.description"));
        descriptionDialog.setWidth("600px");

        if (row.getShortText() != null && !row.getShortText().isBlank()) {
            Div shortText = new Div(row.getShortText());
            shortText.getStyle().set("font-weight", "bold");
            descriptionDialog.add(shortText);
        }

        String description = row.getDescription();
        Div text = new Div(description != null && !description.isBlank() ? description : I18n.t("dryrun.nodescription"));
        text.getStyle().set("white-space", "pre-wrap");
        descriptionDialog.add(text);

        Button closeButton = new Button(I18n.t("button.close"), e -> descriptionDialog.close());
        closeButton.addThemeVariants(ButtonVariant.TERTIARY);
        descriptionDialog.getFooter().add(closeButton);

        descriptionDialog.open();
    }

    private void createTimerFrom(DryRunSearchTimerModel row) {
        TimerModel timer = new TimerModel();
        timer.setVdr(vdrName != null ? vdrName : GuiLoad.orEmpty(guiDao::getVdrs).stream().findFirst().orElse(null));
        timer.setChannelId(row.getChannelId());
        timer.setChannelName(row.getChannelName());
        timer.setTitle(row.getTitle());
        timer.setShortText(row.getShortText());
        timer.setFileName(row.getTitle());
        timer.setFlags(row.getTimerFlags() != null ? row.getTimerFlags() : 1);
        timer.setPriority(row.getTimerPriority() != null ? row.getTimerPriority() : 50);
        timer.setLifetime(row.getTimerLifetime() != null ? row.getTimerLifetime() : 99);
        if (row.getEventId() != null) {
            timer.setEventId(row.getEventId());
        }

        Long startTime = row.getTimerStartTime() != null ? row.getTimerStartTime() : row.getStartTime();
        Long stopTime = row.getTimerStopTime() != null ? row.getTimerStopTime() : row.getStopTime();
        if (startTime != null) {
            ZonedDateTime start = Instant.ofEpochSecond(startTime).atZone(vdrZone);
            timer.setDay(start.toLocalDate().atStartOfDay(vdrZone).toEpochSecond());
            timer.setStart(start.getHour() * 100 + start.getMinute());
        }

        if (stopTime != null) {
            ZonedDateTime stop = Instant.ofEpochSecond(stopTime).atZone(vdrZone);
            timer.setStop(stop.getHour() * 100 + stop.getMinute());
        }

        new EditTimerDialog(guiDao, timer, true);
    }

    private ZoneId resolveVdrZone(String json) {
        String tz = guiDao.getVdrTimezone(json);
        if (tz == null || tz.isBlank()) {
            return ZoneId.systemDefault();
        }

        try {
            return ZoneId.of(tz);
        } catch (java.time.DateTimeException e) {
            return ZoneId.systemDefault();
        }
    }

    private String formatTime(Long epochSeconds, DateTimeFormatter formatter) {
        if (epochSeconds == null) {
            return "";
        }

        return formatter.format(Instant.ofEpochSecond(epochSeconds).atZone(vdrZone));
    }

}
