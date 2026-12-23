package extepg.gui;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import extepg.model.EpgModel;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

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
        createDialog(epg);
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

    private void createDialog(EpgModel epg) {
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

        getHeader().add(dialogHeaderRenderer.createComponent(null));

        ComponentRenderer<Html, Void> dialogContentRenderer = new ComponentRenderer<>(() ->
                new Html(body)
        );

        add(dialogContentRenderer.createComponent(null));

        setWidth("800px");
        open();
    }
}
