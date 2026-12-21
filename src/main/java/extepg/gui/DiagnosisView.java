package extepg.gui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import extepg.dao.DiagnosisDao;
import extepg.dao.GuiDao;
import jakarta.enterprise.inject.spi.CDI;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Vordefinierte, nur lesende SQL-Abfragen zur Fehlersuche. Jede Ausführung landet im Bericht der Sitzung, den der
 * Benutzer als Markdown herunterladen und dem Entwickler schicken kann.
 */
@Route(value = "diagnosis", layout = MainLayout.class)
public class DiagnosisView extends VerticalLayout {

    static final int MAX_ROWS = 1000;
    private static final int MAX_GRID_CELL = 150;

    private final DiagnosisDao diagnosisDao;
    private final DiagnosisReport report;

    private final Select<Diagnosis> diagnosisSelect = new Select<>();
    private final Paragraph description = new Paragraph();
    private final ComboBox<String> channelField = new ComboBox<>();
    private final TextField titleField = new TextField();
    private final DatePicker dateField = new DatePicker();
    private final TimePicker timeField = new TimePicker();
    private final IntegerField hoursField = new IntegerField();
    private final SqlTextArea customSql = new SqlTextArea();
    private final HorizontalLayout params;
    private final Button editButton = new Button(I18n.t("diagnosis.custom.edit"), VaadinIcon.EDIT.create());
    // SQL der zuletzt angezeigten vordefinierten Abfrage, für "als eigene Abfrage bearbeiten"
    private String lastLiteralSql;
    private final Span status = new Span();
    private final Pre sqlText = new Pre();
    private final Details sqlDetails;
    private final Grid<String[]> grid = new Grid<>();
    private final Button downloadButton = new Button();
    private final Anchor downloadAnchor = new Anchor();
    private final Button clearButton = new Button(I18n.t("diagnosis.report.clear"), VaadinIcon.TRASH.create());

    private final List<String> channelIds = new ArrayList<>();
    private final Map<String, String> channelNames;

    public DiagnosisView() {
        diagnosisDao = CDI.current().select(DiagnosisDao.class).get();
        GuiDao guiDao = CDI.current().select(GuiDao.class).get();
        report = sessionReport();

        Map<String, String> names;
        try {
            names = guiDao.getChannelNamesById();
        } catch (IllegalStateException e) {
            I18n.showError(e);
            names = Map.of();
        }
        channelNames = names;
        channelIds.addAll(names.keySet());

        diagnosisSelect.setLabel(I18n.t("diagnosis.select"));
        diagnosisSelect.setItems(Diagnosis.values());
        diagnosisSelect.setItemLabelGenerator(d -> I18n.t("diagnosis." + d.key + ".title"));
        diagnosisSelect.setWidth("28em");
        diagnosisSelect.addValueChangeListener(e -> showDiagnosis(e.getValue()));

        description.getStyle().set("margin", "0").set("max-width", "60em");

        channelField.setLabel(I18n.t("diagnosis.param.channel"));
        channelField.setItems(channelIds);
        channelField.setItemLabelGenerator(id -> {
            String name = channelNames.get(id);
            return name == null ? id : id + "  " + name;
        });
        channelField.setAllowCustomValue(true);
        channelField.addCustomValueSetListener(e -> {
            String id = e.getDetail().strip();
            if (!id.isEmpty() && !channelIds.contains(id)) {
                channelIds.add(id);
                channelField.setItems(channelIds);
            }
            channelField.setValue(id.isEmpty() ? null : id);
        });
        channelField.setClearButtonVisible(true);
        channelField.setWidth("24em");

        titleField.setLabel(I18n.t("diagnosis.param.title"));
        titleField.setClearButtonVisible(true);
        titleField.setWidth("16em");

        dateField.setLabel(I18n.t("diagnosis.param.date"));
        dateField.setI18n(I18n.datePickerI18n());
        dateField.setLocale(I18n.formatLocale());
        dateField.setValue(LocalDate.now());
        dateField.setWidth("10em");

        timeField.setLabel(I18n.t("diagnosis.param.time"));
        timeField.setLocale(I18n.formatLocale());
        timeField.setValue(LocalTime.now().truncatedTo(ChronoUnit.HOURS));
        timeField.setWidth("7em");

        hoursField.setLabel(I18n.t("diagnosis.param.hours"));
        hoursField.setMin(1);
        hoursField.setMax(48);
        hoursField.setValue(6);
        hoursField.setStepButtonsVisible(true);
        hoursField.setWidth("8em");

        Button runButton = new Button(I18n.t("diagnosis.run"), VaadinIcon.PLAY.create());
        runButton.addThemeVariants(ButtonVariant.PRIMARY);
        runButton.addClickListener(e -> run());

        params = new HorizontalLayout(channelField, titleField, dateField, timeField, hoursField);
        params.setAlignItems(FlexComponent.Alignment.BASELINE);
        params.setWrap(true);
        // Enter nur in den Parameterfeldern; im SQL-Feld bedeutet Enter einen Zeilenumbruch
        runButton.addClickShortcut(com.vaadin.flow.component.Key.ENTER).listenOn(params);

        customSql.setPlaceholder(I18n.t("diagnosis.custom.placeholder"));
        // Strg+Enter im SQL-Feld führt aus; der Wert wird dabei mit übertragen, change käme erst beim Verlassen
        customSql.getElement().addEventListener("keydown", e -> run())
                .setFilter("event.key === 'Enter' && (event.ctrlKey || event.metaKey)")
                .synchronizeProperty("value");

        editButton.addThemeVariants(ButtonVariant.TERTIARY);
        editButton.setTooltipText(I18n.t("diagnosis.custom.edit.tooltip"));
        editButton.addClickListener(e -> {
            if (lastLiteralSql != null) {
                customSql.setValue(lastLiteralSql);
                diagnosisSelect.setValue(Diagnosis.CUSTOM);
            }
        });

        HorizontalLayout runRow = new HorizontalLayout(runButton, editButton);
        runRow.setAlignItems(FlexComponent.Alignment.CENTER);

        downloadButton.setIcon(VaadinIcon.DOWNLOAD.create());
        downloadAnchor.add(downloadButton);
        downloadAnchor.setHref(DownloadHandler.fromInputStream(event -> {
            String md = report.toMarkdown(MainLayout.serverVersion(), diagnosisDao.databaseInfo());
            byte[] bytes = md.getBytes(StandardCharsets.UTF_8);
            String name = "extepg-diagnosis-"
                    + DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").format(LocalDateTime.now()) + ".md";
            return new DownloadResponse(new ByteArrayInputStream(bytes), name, "text/markdown", bytes.length);
        }));
        clearButton.addClickListener(e -> {
            report.clear();
            updateReportButtons();
        });

        Paragraph reportHint = new Paragraph(I18n.t("diagnosis.report.hint", DiagnosisReport.MAX_ENTRIES));
        reportHint.getStyle().set("margin", "0").set("font-size", "0.875rem").set("opacity", "0.8");

        HorizontalLayout reportRow = new HorizontalLayout(downloadAnchor, clearButton, reportHint);
        reportRow.setAlignItems(FlexComponent.Alignment.CENTER);
        reportRow.setWrap(true);

        sqlText.getStyle().set("margin", "0").set("font-size", "0.8125rem").set("white-space", "pre-wrap");
        sqlDetails = new Details(I18n.t("diagnosis.sql"), sqlText);

        grid.addThemeVariants(GridVariant.ROW_STRIPES, GridVariant.COLUMN_BORDERS);
        grid.setSizeFull();
        grid.setMinHeight("15em");

        add(diagnosisSelect, description, params, customSql, runRow, reportRow, sqlDetails, status, grid);
        setFlexGrow(1, grid);
        setSizeFull();

        diagnosisSelect.setValue(Diagnosis.CHANNEL_SOURCES);
        updateReportButtons();
    }

    private static DiagnosisReport sessionReport() {
        VaadinSession session = VaadinSession.getCurrent();
        DiagnosisReport r = session.getAttribute(DiagnosisReport.class);
        if (r == null) {
            r = new DiagnosisReport();
            session.setAttribute(DiagnosisReport.class, r);
        }
        return r;
    }

    private void showDiagnosis(Diagnosis d) {
        if (d == null) {
            return;
        }
        description.setText(I18n.t("diagnosis." + d.key + ".description"));
        boolean custom = d == Diagnosis.CUSTOM;
        customSql.setVisible(custom);
        params.setVisible(!custom);
        sqlDetails.setVisible(!custom);
        editButton.setVisible(!custom && lastLiteralSql != null);
        channelField.setVisible(d.params.contains(Diagnosis.Param.CHANNEL));
        titleField.setVisible(d.params.contains(Diagnosis.Param.TITLE));
        dateField.setVisible(d.params.contains(Diagnosis.Param.FROM));
        timeField.setVisible(d.params.contains(Diagnosis.Param.FROM));
        hoursField.setVisible(d.params.contains(Diagnosis.Param.HOURS));

        channelField.setRequiredIndicatorVisible(d.required.contains(Diagnosis.Param.CHANNEL));
        titleField.setRequiredIndicatorVisible(d.required.contains(Diagnosis.Param.TITLE));
        channelField.setHelperText(d.required.contains(Diagnosis.Param.CHANNEL) ? null
                : I18n.t("diagnosis.param.optional"));
        titleField.setHelperText(d.required.contains(Diagnosis.Param.TITLE) ? null
                : I18n.t("diagnosis.param.optional"));
    }

    private void run() {
        Diagnosis d = diagnosisSelect.getValue();
        if (d == null) {
            return;
        }
        if (d == Diagnosis.CUSTOM) {
            runCustom();
            return;
        }

        String channel = d.params.contains(Diagnosis.Param.CHANNEL) ? blankToNull(channelField.getValue()) : null;
        String title = d.params.contains(Diagnosis.Param.TITLE) ? blankToNull(titleField.getValue()) : null;
        Long from = null;
        Long to = null;
        if (d.params.contains(Diagnosis.Param.FROM)) {
            if (dateField.getValue() == null || timeField.getValue() == null || hoursField.getValue() == null
                    || hoursField.getValue() < 1 || hoursField.getValue() > 48) {
                Notification.show(I18n.t("diagnosis.param.missing"), 4000, Notification.Position.MIDDLE);
                return;
            }
            from = ZonedDateTime.of(dateField.getValue(), timeField.getValue(), ZoneId.systemDefault())
                    .toEpochSecond();
            to = from + hoursField.getValue() * 3600L;
        }
        if ((d.required.contains(Diagnosis.Param.CHANNEL) && channel == null)
                || (d.required.contains(Diagnosis.Param.TITLE) && title == null)) {
            Notification.show(I18n.t("diagnosis.param.missing"), 4000, Notification.Position.MIDDLE);
            return;
        }

        Map<String, Object> values = new HashMap<>();
        values.put("channel", channel);
        values.put("title", title);
        values.put("from", from);
        values.put("to", to);
        values.put("tz", ZoneId.systemDefault().getId());
        Diagnosis.Bound bound = d.bind(values);

        StringJoiner paramText = new StringJoiner(", ");
        if (d.params.contains(Diagnosis.Param.CHANNEL)) {
            paramText.add("channel=" + (channel == null ? "-" : channel));
        }
        if (d.params.contains(Diagnosis.Param.TITLE)) {
            paramText.add("title=" + (title == null ? "-" : title));
        }
        if (from != null) {
            paramText.add("from=" + dateField.getValue() + " " + timeField.getValue() + ", hours="
                    + hoursField.getValue());
        }

        sqlText.setText(bound.literalSql().strip());
        lastLiteralSql = bound.literalSql().strip();
        editButton.setVisible(true);
        String reportTitle = I18n.t("diagnosis." + d.key + ".title") + " (" + d.key + ")";
        execute(reportTitle, paramText.toString(), bound.literalSql(),
                () -> diagnosisDao.run(bound.sql(), bound.params(), MAX_ROWS));
        if (lastError != null) {
            sqlDetails.setOpened(true);
        }
    }

    private void runCustom() {
        String sql = customSql.getValue();
        if (sql == null || sql.isBlank()) {
            Notification.show(I18n.t("diagnosis.custom.empty"), 4000, Notification.Position.MIDDLE);
            return;
        }
        execute(I18n.t("diagnosis.custom.title") + " (custom)", "", sql,
                () -> diagnosisDao.runCustom(sql, MAX_ROWS));
    }

    private String lastError;

    private void execute(String reportTitle, String paramText, String sql,
                         java.util.function.Supplier<DiagnosisDao.Result> query) {
        lastError = null;
        try {
            DiagnosisDao.Result result = query.get();
            showResult(result);
            report.add(new DiagnosisReport.Entry(ZonedDateTime.now(), reportTitle, paramText, sql, result, null));
        } catch (IllegalStateException e) {
            grid.removeAllColumns();
            grid.setItems(List.of());
            lastError = I18n.message(e);
            status.setText(lastError);
            report.add(new DiagnosisReport.Entry(ZonedDateTime.now(), reportTitle, paramText, sql, null,
                    e.getCause() instanceof java.sql.SQLException sqlError ? sqlError.getMessage() : lastError));
        }
        updateReportButtons();
    }

    private void showResult(DiagnosisDao.Result result) {
        grid.removeAllColumns();
        for (int i = 0; i < result.columns().size(); i++) {
            int index = i;
            grid.addColumn(row -> shorten(row[index]))
                    .setHeader(result.columns().get(i))
                    .setTooltipGenerator(row -> row[index] != null && row[index].length() > MAX_GRID_CELL
                            ? row[index] : null)
                    .setAutoWidth(true)
                    .setResizable(true);
        }
        grid.setItems(result.rows());

        status.setText(result.truncated()
                ? I18n.t("diagnosis.status.truncated", result.rows().size(), result.millis())
                : I18n.t("diagnosis.status", result.rows().size(), result.millis()));
    }

    private void updateReportButtons() {
        int n = report.size();
        downloadButton.setText(I18n.t("diagnosis.report.download", n));
        downloadAnchor.setEnabled(n > 0);
        downloadButton.setEnabled(n > 0);
        clearButton.setEnabled(n > 0);
    }

    private static String shorten(String value) {
        if (value == null) {
            return "NULL";
        }
        String s = value.replace('\n', ' ');
        return s.length() > MAX_GRID_CELL ? s.substring(0, MAX_GRID_CELL) + "…" : s;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
