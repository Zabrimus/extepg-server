package extepg.gui;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import extepg.VDRTrigger;
import extepg.dao.GuiDao;
import jakarta.enterprise.inject.spi.CDI;
import extepg.model.EpgActionVdr;
import extepg.model.EpgModel;
import extepg.model.SearchTimerModel;
import extepg.model.TimerModel;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ShowEpgDialog extends Dialog {

    private static final String headerTemplate = """
            <div>
                <div>
                    <div class="epg_header_title">%s</div>
                    <div class="epg_header_shorttext">%s</div>
                    <div class="epg_header_time">%s %s - %s%s</div>
                </div>
            </div>
            """;

    private static final String bodyTemplate = """
            <div>
                <div class="epg_body_text">%s</div>
            </div>
            """;

    public ShowEpgDialog(EpgModel epg) {
        createDialog(epg, null);
    }

    /**
     * Mit Leiste für Timer, Suchtimer und Umschalttimer (Programmübersicht): vdr ist der vorgeschlagene VDR, onChange
     * läuft nach dem Schließen eines Timer- oder Suchtimerdialogs und nach dem Anlegen oder Löschen eines
     * Umschalttimers.
     */
    public ShowEpgDialog(EpgModel epg, GuiDao dao, String vdr, Runnable onChange) {
        createDialog(epg, createTimerBar(epg, dao, vdr, onChange));
    }

    private static HorizontalLayout createTimerBar(EpgModel epg, GuiDao dao, String preferredVdr, Runnable onChange) {
        List<EpgActionVdr> loaded;
        try {
            loaded = dao.getEpgActionVdrs(epg.getChannelId(), epg.getStartTime());
        } catch (IllegalStateException e) {
            I18n.showError(e);
            loaded = List.of();
        }
        Map<String, EpgActionVdr> actionVdrs = new LinkedHashMap<>();
        loaded.forEach(v -> actionVdrs.put(v.name(), v));

        ComboBox<String> vdrSelect = new ComboBox<>();
        vdrSelect.setItems(actionVdrs.keySet());
        vdrSelect.setPlaceholder(I18n.t("epg.timer.vdr"));
        vdrSelect.setAriaLabel(I18n.t("epg.timer.vdr"));
        vdrSelect.setTooltipText(I18n.t(actionVdrs.isEmpty() ? "epg.timer.vdr.none" : "epg.timer.vdr.tip"));
        vdrSelect.setWidth("12em");
        if (actionVdrs.containsKey(preferredVdr)) {
            vdrSelect.setValue(preferredVdr);
        } else if (!actionVdrs.isEmpty()) {
            vdrSelect.setValue(actionVdrs.keySet().iterator().next());
        }

        Button timerButton = new Button(I18n.t("epg.timer.create"),
                e -> createTimer(epg, dao, vdrSelect.getValue(), onChange));
        timerButton.setTooltipText(I18n.t("epg.timer.create.tip"));

        Button searchTimerButton = new Button(I18n.t("epg.searchtimer.create"),
                e -> createSearchTimer(epg, dao, vdrSelect.getValue(), onChange));
        searchTimerButton.setTooltipText(I18n.t("epg.searchtimer.create.tip"));
        searchTimerButton.setVisible(epg.isSeries());

        Button switchButton = new Button();
        // auch zu einer laufenden Sendung lässt sich umschalten, nur nicht zu einer beendeten
        long end = epg.getStopTime() != null ? epg.getStopTime() : epg.getStartTime();
        boolean ended = end <= Instant.now().getEpochSecond();

        Runnable updateButtons = () -> {
            EpgActionVdr vdr = actionVdrs.get(vdrSelect.getValue());
            boolean timers = vdr != null && vdr.timers();
            timerButton.setEnabled(timers);
            searchTimerButton.setEnabled(timers);

            boolean exists = vdr != null && vdr.switchTimerId() != null;
            switchButton.setText(I18n.t(exists ? "epg.switch.delete" : "epg.switch.create"));
            switchButton.setEnabled(vdr != null && vdr.switchTimers() && (exists || !ended));
            switchButton.setTooltipText(I18n.t(vdr != null && !vdr.switchTimers() ? "epg.switch.unsupported"
                    : exists ? "epg.switch.delete.tip" : ended ? "epg.switch.ended" : "epg.switch.create.tip"));
        };

        switchButton.addClickListener(e -> {
            EpgActionVdr vdr = actionVdrs.get(vdrSelect.getValue());
            if (vdr == null) {
                return;
            }
            EpgActionVdr changed = toggleSwitchTimer(epg, dao, vdr);
            if (changed != null) {
                actionVdrs.put(changed.name(), changed);
                updateButtons.run();
                if (onChange != null) {
                    onChange.run();
                }
            }
        });

        vdrSelect.addValueChangeListener(e -> updateButtons.run());
        updateButtons.run();

        HorizontalLayout bar = new HorizontalLayout(vdrSelect, timerButton, searchTimerButton, switchButton);
        bar.setAlignItems(FlexComponent.Alignment.BASELINE);
        bar.setWrap(true);
        bar.addClassName("epg-timer-bar");
        return bar;
    }

    /**
     * Legt den Umschalttimer des VDR für die Sendung an oder löscht ihn.
     *
     * @return der VDR mit dem neuen Stand, null wenn nichts geändert wurde
     */
    private static EpgActionVdr toggleSwitchTimer(EpgModel epg, GuiDao dao, EpgActionVdr vdr) {
        try {
            if (vdr.switchTimerId() != null) {
                dao.deleteSwitchTimers(List.of(vdr.switchTimerId()));
                triggerSwitchTimers(vdr.name());
                Notification.show(I18n.t("epg.switch.deleted"));
                return new EpgActionVdr(vdr.name(), vdr.timers(), vdr.switchTimers(), null);
            }

            Integer id = dao.addSwitchTimer(vdr.name(), epg.getChannelId(), epg.getStartTime());
            if (id == null) {
                Notification.show(I18n.t("epg.switch.notpossible"), 5000, Notification.Position.MIDDLE);
                return null;
            }
            triggerSwitchTimers(vdr.name());
            Notification.show(I18n.t("epg.switch.created", vdr.name()));
            return new EpgActionVdr(vdr.name(), vdr.timers(), vdr.switchTimers(), id);
        } catch (IllegalStateException e) {
            I18n.showError(e);
            return null;
        }
    }

    // der VDR holt seine Umschalttimer sofort ab, statt erst beim nächsten Abruf (alle 30 Sekunden)
    private static void triggerSwitchTimers(String vdr) {
        CDI.current().select(VDRTrigger.class).get().triggerSwitchTimers(List.of(vdr));
    }

    private static void createTimer(EpgModel epg, GuiDao dao, String vdr, Runnable onChange) {
        TimerModel timer;
        try {
            timer = dao.getEpgTimerProposal(epg.getChannelId(), epg.getStartTime(), vdr);
        } catch (IllegalStateException e) {
            I18n.showError(e);
            return;
        }

        if (timer == null) {
            Notification.show(I18n.t("epgview.gone"), 5000, Notification.Position.MIDDLE);
            return;
        }

        whenClosed(new EditTimerDialog(dao, timer, true), onChange);
    }

    private static void createSearchTimer(EpgModel epg, GuiDao dao, String vdr, Runnable onChange) {
        SearchTimerModel searchTimer = new SearchTimerModel();
        searchTimer.setName(epg.getTitle());
        searchTimer.setVdrName(vdr);
        searchTimer.setTitle(epg.getTitle());
        searchTimer.setTitleType(SearchTimerSummary.TYPE_EXACT);
        searchTimer.setIncludedChannelIds(List.of(epg.getChannelId()));
        searchTimer.setEnabled(true);
        searchTimer.setActive(true);
        searchTimer.setPriority(50);
        searchTimer.setLifetime(50);

        // Folgen unterscheiden: Staffel/Folge, wenn bekannt, sonst der Kurztext
        searchTimer.setCheckDupsTitle(true);
        if (epg.getSeason() != null && epg.getEpisode() != null) {
            searchTimer.setCheckDupsSeason(true);
            searchTimer.setCheckDupsEpisode(true);
        } else {
            searchTimer.setCheckDupsShortText(true);
        }

        whenClosed(EditSearchTimerDialog.prefilled(dao, searchTimer), onChange);
    }

    private static void whenClosed(Dialog dialog, Runnable onChange) {
        if (onChange != null) {
            dialog.addOpenedChangeListener(e -> {
                if (!e.isOpened()) {
                    onChange.run();
                }
            });
        }
    }

    private static ZoneId toZone(String tz) {
        if (tz == null || tz.isBlank()) {
            return ZoneId.systemDefault();
        }

        try {
            return ZoneId.of(tz);
        } catch (DateTimeException e) {
            return ZoneId.systemDefault();
        }
    }

    private static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }

        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private void createDialog(EpgModel epg, HorizontalLayout timerBar) {
        setModality(ModalityMode.STRICT);
        setCloseOnEsc(true);
        setCloseOnOutsideClick(true);
        setDraggable(true);

        ZoneId zoneId = toZone(epg.getTimeZone());

        DateTimeFormatter dateFormatter = I18n.formatter("format.date.weekday");
        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm");

        Instant start = Instant.ofEpochSecond(epg.getStartTime());
        LocalDateTime localStart = start.atZone(zoneId).toLocalDateTime();
        String formattedStartDate = localStart.format(dateFormatter);
        String formattedStartTime = localStart.format(timeFormatter);

        String formattedStopTime = epg.getStopTime() == null
                ? ""
                : Instant.ofEpochSecond(epg.getStopTime()).atZone(zoneId).toLocalDateTime().format(timeFormatter);

        String header = String.format(headerTemplate,
                escapeHtml(epg.getTitle()),
                escapeHtml(epg.getShortText()),
                formattedStartDate,
                formattedStartTime,
                formattedStopTime,
                epg.getParentalRating() == null ? "" : " · " + escapeHtml(I18n.t("epg.fsk", epg.getParentalRating())));

        String body = String.format(bodyTemplate, escapeHtml(epg.getDescription()).replaceAll("\\n", "<br/>"));

        ComponentRenderer<Html, Void> dialogHeaderRenderer = new ComponentRenderer<>(() ->
                new Html(header)
        );

        Html headerHtml = dialogHeaderRenderer.createComponent(null);
        if (timerBar == null) {
            getHeader().add(headerHtml);
        } else {
            getHeader().add(new Div(timerBar, headerHtml));
        }

        ComponentRenderer<Html, Void> dialogContentRenderer = new ComponentRenderer<>(() ->
                new Html(body)
        );

        add(dialogContentRenderer.createComponent(null));

        setWidth("800px");
        open();
    }
}
