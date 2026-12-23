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
import extepg.dao.GuiDao;
import extepg.model.EpgModel;
import extepg.model.SearchTimerModel;
import extepg.model.TimerModel;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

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
     * Mit Leiste für Timer und Suchtimer (Programmübersicht): vdr ist der vorgeschlagene VDR, onChange läuft nach dem
     * Schließen eines Timer- oder Suchtimerdialogs.
     */
    public ShowEpgDialog(EpgModel epg, GuiDao dao, String vdr, Runnable onChange) {
        createDialog(epg, createTimerBar(epg, dao, vdr, onChange));
    }

    private static HorizontalLayout createTimerBar(EpgModel epg, GuiDao dao, String preferredVdr, Runnable onChange) {
        List<String> timerVdrs;
        try {
            timerVdrs = dao.getTimerVdrs();
        } catch (IllegalStateException e) {
            I18n.showError(e);
            timerVdrs = List.of();
        }

        ComboBox<String> vdrSelect = new ComboBox<>();
        vdrSelect.setItems(timerVdrs);
        vdrSelect.setPlaceholder(I18n.t("epg.timer.vdr"));
        vdrSelect.setAriaLabel(I18n.t("epg.timer.vdr"));
        vdrSelect.setTooltipText(I18n.t(timerVdrs.isEmpty() ? "epg.timer.vdr.none" : "epg.timer.vdr.tip"));
        vdrSelect.setWidth("12em");
        if (timerVdrs.contains(preferredVdr)) {
            vdrSelect.setValue(preferredVdr);
        } else if (!timerVdrs.isEmpty()) {
            vdrSelect.setValue(timerVdrs.getFirst());
        }

        Button timerButton = new Button(I18n.t("epg.timer.create"),
                e -> createTimer(epg, dao, vdrSelect.getValue(), onChange));
        timerButton.setTooltipText(I18n.t("epg.timer.create.tip"));

        Button searchTimerButton = new Button(I18n.t("epg.searchtimer.create"),
                e -> createSearchTimer(epg, dao, vdrSelect.getValue(), onChange));
        searchTimerButton.setTooltipText(I18n.t("epg.searchtimer.create.tip"));
        searchTimerButton.setVisible(epg.isSeries());

        Runnable updateButtons = () -> {
            boolean selected = vdrSelect.getValue() != null;
            timerButton.setEnabled(selected);
            searchTimerButton.setEnabled(selected);
        };
        vdrSelect.addValueChangeListener(e -> updateButtons.run());
        updateButtons.run();

        HorizontalLayout bar = new HorizontalLayout(vdrSelect, timerButton, searchTimerButton);
        bar.setAlignItems(FlexComponent.Alignment.BASELINE);
        bar.addClassName("epg-timer-bar");
        return bar;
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
