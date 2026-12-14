package extepg.gui;

import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.checkbox.CheckboxGroupVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import extepg.dao.GuiDao;
import extepg.json.Mapper;
import extepg.model.TimerModel;
import org.vaadin.stefan.table.Table;
import org.vaadin.stefan.table.TableRow;

import java.time.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class EditTimerDialog extends Dialog {

    private static final int VPS_FLAG = 4;
    private static final int ACTIVE_FLAG = 1;
    private final GuiDao timerDao;
    private final VdrZoneCache vdrZones;
    private final Map<String, String> channels;
    private final Set<String> duplicateChannelNames;
    private final List<String> vdrs;
    private final String timerPattern = "([01]\\d|2[0-3]):([0-5]\\d)";
    private final Pattern compiledTimerPattern = Pattern.compile(timerPattern);
    private final TimerModel timer;
    private final Binder<TimerModel> formBinder = new Binder<>(TimerModel.class);
    private LocalDate selectedDate;

    public EditTimerDialog(GuiDao dao) {
        this(dao, new TimerModel(), true, false);
    }

    public EditTimerDialog(GuiDao dao, TimerModel prefilledTimer, boolean prefilled) {
        this(dao, prefilledTimer, true, prefilled);
    }

    public EditTimerDialog(GuiDao dao, TimerModel timer) {
        this(dao, timer, false, false);
    }

    private EditTimerDialog(GuiDao dao, TimerModel timer, boolean isNewTimer, boolean prefilled) {
        timerDao = dao;
        vdrZones = new VdrZoneCache(dao);
        this.timer = timer;


        Map<String, String> loadedChannels = null;
        List<String> loadedVdrs = null;
        try {
            loadedChannels = timerDao.getChannelNamesById();
            loadedVdrs = timerDao.getVdrs();
        } catch (IllegalStateException e) {
            I18n.showError(e);
        }

        channels = loadedChannels != null ? loadedChannels : Map.of();
        Set<String> seen = new HashSet<>();
        duplicateChannelNames = channels.values().stream().filter(n -> !seen.add(n)).collect(Collectors.toSet());
        vdrs = loadedVdrs != null ? loadedVdrs : List.of();

        if (loadedChannels == null || loadedVdrs == null) {
            return;
        }

        createDialog(isNewTimer, timer, prefilled);
    }

    private static RadioButtonGroup<Boolean> yesNoGroup(boolean initial) {
        RadioButtonGroup<Boolean> group = new RadioButtonGroup<>();
        group.addThemeVariants(RadioGroupVariant.AURA_HORIZONTAL);
        group.setItems(true, false);
        group.setItemLabelGenerator(v -> I18n.t(v ? "common.yes" : "common.no"));
        group.setValue(initial);

        return group;
    }

    /**
     * Ende einer Ausführung am Tag date; liegt die Stoppzeit nicht nach der Startzeit, endet sie am Folgetag.
     */
    private static ZonedDateTime stopTime(LocalDate date, LocalTime startLocal, LocalTime stopLocal, ZoneId vdrZone) {
        ZonedDateTime stop = ZonedDateTime.of(date, stopLocal, vdrZone);
        return stopLocal.isAfter(startLocal) ? stop : ZonedDateTime.of(date.plusDays(1), stopLocal, vdrZone);
    }

    private static void setFlag(TimerModel timerModel, int flag, Boolean value) {
        if (Boolean.TRUE.equals(value)) {
            timerModel.setFlags(timerModel.getFlags() | flag);
        } else {
            timerModel.setFlags(timerModel.getFlags() & ~flag);
        }
    }

    private static boolean hasFlag(TimerModel timerModel, int flag) {
        return (timerModel.getFlags() & flag) != 0;
    }

    /**
     * HH:MM als hhmm-Wert; der Validator hat das Format bereits geprüft.
     */
    private static int parseHhmm(Matcher m) {
        return Integer.parseInt(m.group(1)) * 100 + Integer.parseInt(m.group(2));
    }

    private void createDialog(boolean isNewTimer, TimerModel timer, boolean prefilled) {
        setModality(ModalityMode.STRICT);
        setCloseOnEsc(false);
        setCloseOnOutsideClick(false);
        setDraggable(true);

        if (isNewTimer) {
            setHeaderTitle(I18n.t("timer.dialog.add"));
        } else {
            setHeaderTitle(I18n.t("timer.dialog.edit"));
        }

        VerticalLayout layout = new VerticalLayout();
        add(layout);

        Table table = new Table();

        // aktiv
        NativeLabel activeLabel = new NativeLabel(I18n.t("timer.field.active"));
        TableRow activeRow = table.addRow();
        activeRow.addDataCell().add(activeLabel);

        RadioButtonGroup<Boolean> activeGroup = yesNoGroup(true);
        activeRow.addDataCell().add(activeGroup);

        // Kanal
        NativeLabel channelLabel = new NativeLabel(I18n.t("field.channel"));
        TableRow channelRow = table.addRow();
        channelRow.addDataCell().add(channelLabel);

        ComboBox<String> channelComboBox = new ComboBox<>();
        channelComboBox.setItems(channels.keySet());
        channelComboBox.setItemLabelGenerator(this::channelLabel);

        if (!channels.isEmpty()) {
            channelComboBox.setValue(channels.keySet().iterator().next());
        }

        channelRow.addDataCell().add(channelComboBox);

        if (!isNewTimer) {
            channelComboBox.setEnabled(false);
        }

        // Titel
        TextField titleTextField = null;
        if (!isNewTimer) {
            NativeLabel titleLabel = new NativeLabel(I18n.t("field.title"));
            TableRow titleRow = table.addRow();
            titleRow.addDataCell().add(titleLabel);

            titleTextField = new TextField();
            titleTextField.setSizeFull();
            titleTextField.setEnabled(false);
            titleRow.addDataCell().add(titleTextField);
        }

        // Shorttext
        TextField shortTextTextField = null;
        if (!isNewTimer) {
            NativeLabel shortTextLabel = new NativeLabel(I18n.t("field.shorttext"));
            TableRow shortTextRow = table.addRow();
            shortTextRow.addDataCell().add(shortTextLabel);

            shortTextTextField = new TextField();
            shortTextTextField.setSizeFull();
            shortTextTextField.setEnabled(false);
            shortTextRow.addDataCell().add(shortTextTextField);
        }

        // Server
        NativeLabel serverLabel = new NativeLabel("Server");
        TableRow serverRow = table.addRow();
        serverRow.addDataCell().add(serverLabel);

        ComboBox<String> serverComboBox = new ComboBox<>();
        serverComboBox.setItems(vdrs);

        if (!vdrs.isEmpty()) {
            serverComboBox.setValue(vdrs.getFirst());
        }
        serverRow.addDataCell().add(serverComboBox);

        // Verzeichnis
        NativeLabel directoryLabel = new NativeLabel(I18n.t("timer.field.directory"));
        TableRow directoryRow = table.addRow();
        directoryRow.addDataCell().add(directoryLabel);

        TextField directoryTextField = new TextField();
        directoryTextField.setSizeFull();
        directoryRow.addDataCell().add(directoryTextField);

        // Wochentag
        NativeLabel dayLabel = new NativeLabel(I18n.t("timer.field.weekday"));
        TableRow dayRow = table.addRow();
        dayRow.addDataCell().add(dayLabel);

        CheckboxGroup<String> dayCheckboxGroup = new CheckboxGroup<>();
        dayCheckboxGroup.setItems(I18n.DAY_KEYS);
        dayCheckboxGroup.setItemLabelGenerator(I18n::dayName);
        dayCheckboxGroup.addThemeVariants(CheckboxGroupVariant.AURA_HORIZONTAL);
        dayRow.addDataCell().add(dayCheckboxGroup);

        NativeLabel dateLabel = new NativeLabel(I18n.t("timer.field.date"));
        TableRow dateRow = table.addRow();
        dateRow.addDataCell().add(dateLabel);

        DatePicker datePicker = new DatePicker();
        datePicker.setRequired(true);
        datePicker.setLocale(I18n.formatLocale());
        datePicker.setI18n(I18n.datePickerI18n());
        dateRow.addDataCell().add(datePicker);

        // Anfang
        NativeLabel startLabel = new NativeLabel(I18n.t("field.start"));
        TableRow startRow = table.addRow();
        startRow.addDataCell().add(startLabel);

        TextField startTextField = new TextField();
        startTextField.setPattern(timerPattern);
        startTextField.setRequired(true);
        startRow.addDataCell().add(startTextField);

        // Ende
        NativeLabel stopLabel = new NativeLabel(I18n.t("field.end"));
        TableRow stopRow = table.addRow();
        stopRow.addDataCell().add(stopLabel);

        TextField stopTextField = new TextField();
        stopTextField.setPattern(timerPattern);
        stopTextField.setRequired(true);
        stopRow.addDataCell().add(stopTextField);

        // Überwachung
        NativeLabel vpsLabel = new NativeLabel("VPS");
        TableRow vpsRow = table.addRow();
        vpsRow.addDataCell().add(vpsLabel);

        RadioButtonGroup<Boolean> vpsRadioGroup = yesNoGroup(false);
        vpsRow.addDataCell().add(vpsRadioGroup);

        // Prio
        NativeLabel priorityLabel = new NativeLabel(I18n.t("field.priority"));
        TableRow priorityRow = table.addRow();
        priorityRow.addDataCell().add(priorityLabel);

        IntegerField prioField = new IntegerField();
        prioField.setLabel(I18n.t("field.priority"));
        prioField.setRequiredIndicatorVisible(false);
        prioField.setMin(0);
        prioField.setMax(99);
        prioField.setValue(50);
        prioField.setStepButtonsVisible(true);
        prioField.setI18n(new IntegerField.IntegerFieldI18n()
                .setBadInputErrorMessage(I18n.t("validation.number.format"))
                .setMinErrorMessage("Minimum 0")
                .setMaxErrorMessage("Maximum 99"));

        priorityRow.addDataCell().add(prioField);

        // Lifetime
        NativeLabel lifeLabel = new NativeLabel(I18n.t("field.lifetime"));
        TableRow lifeRow = table.addRow();
        lifeRow.addDataCell().add(lifeLabel);

        IntegerField lifetimeField = new IntegerField();
        lifetimeField.setLabel(I18n.t("field.lifetime"));
        lifetimeField.setRequiredIndicatorVisible(false);
        lifetimeField.setMin(0);
        lifetimeField.setMax(99);
        lifetimeField.setValue(50);
        lifetimeField.setStepButtonsVisible(true);
        lifetimeField.setI18n(new IntegerField.IntegerFieldI18n()
                .setBadInputErrorMessage(I18n.t("validation.number.format"))
                .setMinErrorMessage("Minimum 0")
                .setMaxErrorMessage("Maximum 99"));
        lifeRow.addDataCell().add(lifetimeField);

        layout.add(table);

        Button saveButton = new Button(I18n.t("button.save"));
        saveButton.addClickListener(e -> {
            TimerModel toSave = Mapper.copy(timer, TimerModel.class);

            try {
                formBinder.writeBean(toSave);
                applyUtcTimes(toSave);
                if (toSave.getWeekdays() == 0 && toSave.getStopTime() <= Instant.now().getEpochSecond()) {
                    Notification.show(I18n.t("timer.past"), 5000, Notification.Position.MIDDLE);
                    return;
                }
                timerDao.updateTimer(toSave);
                close();
            } catch (ValidationException err) {
                Notification.show(I18n.t("validation.check"), 3000, Notification.Position.MIDDLE);
            } catch (IllegalStateException err) {
                I18n.showError(err);
            }
        });

        getFooter().add(saveButton);

        Button cancelButton = new Button(I18n.t("button.cancel"), (e) -> close());
        cancelButton.addThemeVariants(ButtonVariant.TERTIARY);
        getFooter().add(cancelButton);

        // bind form elements to SearchTimerModel
        formBinder.forField(activeGroup)
                .bind(t -> hasFlag(t, ACTIVE_FLAG), (t, v) -> setFlag(t, ACTIVE_FLAG, v));

        formBinder.forField(channelComboBox)
                .asRequired(I18n.t("validation.channel.required"))
                .bind(this::getChannel, this::setChannel);

        if (!isNewTimer) {
            formBinder.forField(titleTextField)
                    .bind(TimerModel::getTitle, TimerModel::setTitle);

            formBinder.forField(shortTextTextField)
                    .bind(TimerModel::getShortText, TimerModel::setShortText);
        }

        formBinder.forField(serverComboBox)
                .withValidator(s -> s != null && !s.isEmpty(), I18n.t("validation.server.required"))
                .bind(TimerModel::getVdr, TimerModel::setVdr);

        formBinder.forField(directoryTextField)
                .bind(TimerModel::getFileName, TimerModel::setFileName);

        formBinder.forField(dayCheckboxGroup)
                .bind(this::getDays, this::setDays);

        formBinder.forField(datePicker)
                .withValidator(Objects::nonNull, I18n.t("validation.date.required"))
                .bind(this::getDay, this::setDay);

        formBinder.forField(startTextField)
                .withValidator(s -> !s.isEmpty(), I18n.t("validation.start.required"))
                .withValidator(this::isValidTime, I18n.t("validation.time.format", "07:30"))
                .bind(this::getStart, this::setStart);

        formBinder.forField(stopTextField)
                .withValidator(s -> !s.isEmpty(), I18n.t("validation.stop.required"))
                .withValidator(this::isValidTime, I18n.t("validation.time.format", "20:15"))
                .bind(this::getStop, this::setStop);

        formBinder.forField(vpsRadioGroup)
                .bind(t -> hasFlag(t, VPS_FLAG), (t, v) -> setFlag(t, VPS_FLAG, v));

        formBinder.forField(prioField)
                .asRequired(I18n.t("validation.range.required"))
                .withValidator(s -> s >= 0 && s <= 99, I18n.t("validation.range"))
                .bind(TimerModel::getPriority, TimerModel::setPriority);

        formBinder.forField(lifetimeField)
                .asRequired(I18n.t("validation.range.required"))
                .withValidator(s -> s >= 0 && s <= 99, I18n.t("validation.range"))
                .bind(TimerModel::getLifetime, TimerModel::setLifetime);

        // set all bind values
        if (!isNewTimer || prefilled) {
            formBinder.readBean(timer);
        }

        setWidth("800px");
        open();
    }

    private String getChannel(TimerModel timerModel) {
        if (timerModel.getChannelId() != null && !timerModel.getChannelId().isEmpty()) {
            return timerModel.getChannelId();
        }

        return channels.entrySet().stream()
                .filter(e -> e.getValue().equals(timerModel.getChannelName()))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    private void setChannel(TimerModel timerModel, String channelId) {
        timerModel.setChannelId(channelId);
        timerModel.setChannelName(channelId == null ? null : channels.getOrDefault(channelId, timerModel.getChannelName()));
    }

    private String channelLabel(String channelId) {
        String name = channels.get(channelId);
        if (name == null) {
            return channelId;
        }

        return duplicateChannelNames.contains(name) ? name + " (" + channelId + ")" : name;
    }

    private void applyUtcTimes(TimerModel timerModel) {
        ZoneId vdrZone = vdrZones.get(timerModel.getVdr());

        LocalTime startLocal = LocalTime.of(timerModel.getStart() / 100, timerModel.getStart() % 100);
        LocalTime stopLocal = LocalTime.of(timerModel.getStop() / 100, timerModel.getStop() % 100);

        LocalDate runDate = selectedDate;
        int weekdays = timerModel.getWeekdays();
        if (weekdays > 0) {
            ZonedDateTime now = ZonedDateTime.now(vdrZone);
            LocalDate candidate = selectedDate.isBefore(now.toLocalDate().minusDays(1)) ? now.toLocalDate().minusDays(1) : selectedDate;
            for (int i = 0; i < 9; i++, candidate = candidate.plusDays(1)) {
                boolean dayMatches = (weekdays & (1 << (candidate.getDayOfWeek().getValue() - 1))) != 0;
                if (dayMatches && stopTime(candidate, startLocal, stopLocal, vdrZone).isAfter(now)) {
                    runDate = candidate;
                    break;
                }
            }
        }

        timerModel.setDay(selectedDate.atStartOfDay(vdrZone).toEpochSecond());
        timerModel.setStartTime(ZonedDateTime.of(runDate, startLocal, vdrZone).toEpochSecond());
        timerModel.setStopTime(stopTime(runDate, startLocal, stopLocal, vdrZone).toEpochSecond());
    }

    private boolean isValidTime(String value) {
        return compiledTimerPattern.matcher(value.trim()).matches();
    }

    private void setStop(TimerModel timerModel, String value) {
        Matcher stopMatch = compiledTimerPattern.matcher(value.trim());
        if (stopMatch.matches()) {
            timerModel.setStop(parseHhmm(stopMatch));
        }
    }

    private String getStop(TimerModel timerModel) {
        return GuiFormat.hhmm(timerModel.getStop());
    }

    private void setStart(TimerModel timerModel, String value) {
        Matcher startMatch = compiledTimerPattern.matcher(value.trim());
        if (startMatch.matches()) {
            timerModel.setStart(parseHhmm(startMatch));
        }
    }

    private String getStart(TimerModel timerModel) {
        return GuiFormat.hhmm(timerModel.getStart());
    }

    private void setDay(TimerModel timerModel, LocalDate localDate) {
        selectedDate = localDate;
    }

    private LocalDate getDay(TimerModel timerModel) {
        return GuiFormat.timerDate(timerModel, vdrZones.getForDisplay(timerModel.getVdr()));
    }

    private void setDays(TimerModel timerModel, Set<String> values) {
        int weekdays = 0;
        for (int i = 0; i < I18n.DAY_KEYS.size(); i++) {
            if (values.contains(I18n.DAY_KEYS.get(i))) {
                weekdays |= 1 << i;
            }
        }

        timerModel.setWeekdays(weekdays);
    }

    private Set<String> getDays(TimerModel timerModel) {
        Set<String> result = new HashSet<>();
        for (int i = 0; i < I18n.DAY_KEYS.size(); i++) {
            if ((timerModel.getWeekdays() & (1 << i)) != 0) {
                result.add(I18n.DAY_KEYS.get(i));
            }
        }

        return result;
    }
}
