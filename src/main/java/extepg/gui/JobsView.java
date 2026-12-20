package extepg.gui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.shared.Registration;
import extepg.jobs.Episodes;
import extepg.jobs.Grabber;
import extepg.jobs.JobSettings;
import jakarta.enterprise.inject.spi.CDI;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.LongConsumer;

/**
 * Interne Grabber und Eplist-Import: ein- und ausschalten, Wartezeit einstellen, sofort starten.
 */
@Route(value = "jobs", layout = MainLayout.class)
public class JobsView extends Div {

    private static final int POLL_INTERVAL_MS = 5000;

    private final DateTimeFormatter timeFormat = I18n.formatter("format.datetime");

    private final Grabber grabber;
    private final Episodes episodes;
    private final JobSettings settings;

    private final List<GrabberSection> grabberSections;
    private final EplistSection eplistSection;
    private Registration pollRegistration;

    public JobsView() {
        grabber = CDI.current().select(Grabber.class).get();
        episodes = CDI.current().select(Episodes.class).get();
        settings = CDI.current().select(JobSettings.class).get();

        grabberSections = List.of(new GrabberSection(JobSettings.MAGENTATV), new GrabberSection(JobSettings.SAMPLE1));
        eplistSection = new EplistSection();

        Button refreshButton = new Button(I18n.t("button.refresh"), VaadinIcon.REFRESH.create());
        refreshButton.addClickListener(e -> refresh());

        Paragraph hint = new Paragraph(I18n.t("jobs.hint"));
        hint.getStyle().set("margin", "0");

        VerticalLayout layout = new VerticalLayout(refreshButton, hint);
        grabberSections.forEach(layout::add);
        layout.add(eplistSection);

        setSizeFull();
        add(layout);
        refresh();
    }

    @Override
    protected void onAttach(AttachEvent event) {
        // Status (läuft, letzter Lauf, ...) aktuell halten, solange die View offen ist
        UI ui = event.getUI();
        ui.setPollInterval(POLL_INTERVAL_MS);
        pollRegistration = ui.addPollListener(e -> refresh());
    }

    @Override
    protected void onDetach(DetachEvent event) {
        if (pollRegistration != null) {
            pollRegistration.remove();
            pollRegistration = null;
        }
        event.getUI().setPollInterval(-1);
    }

    private void refresh() {
        try {
            List<Grabber.Status> states = grabber.status();
            for (GrabberSection section : grabberSections) {
                states.stream().filter(s -> s.name().equals(section.name)).findFirst().ifPresent(section::update);
            }
            eplistSection.update(episodes.status());
        } catch (IllegalStateException e) {
            I18n.showError(e);
        }
    }

    private String formatTime(long epochMillis) {
        return timeFormat.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    private static IntegerField waitTimeField(String label, long min, long max, LongConsumer save) {
        IntegerField field = new IntegerField(label);
        field.setMin((int) min);
        field.setMax((int) max);
        field.setStepButtonsVisible(true);
        field.setHelperText(I18n.t("jobs.waittime.range", min, max));
        field.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Integer value = e.getValue();
            if (value == null || value < min || value > max) {
                field.setErrorMessage(I18n.t("jobs.waittime.invalid"));
                field.setInvalid(true);
                return;
            }
            field.setInvalid(false);
            try {
                save.accept(value);
                Notification.show(I18n.t("jobs.saved"), 2000, Notification.Position.BOTTOM_START);
            } catch (IllegalStateException err) {
                I18n.showError(err);
            }
        });
        return field;
    }

    private static Button resetButton() {
        Button button = new Button(I18n.t("jobs.reset"), VaadinIcon.ROTATE_LEFT.create());
        button.setTooltipText(I18n.t("jobs.reset.tooltip"));
        return button;
    }

    /**
     * Rückfrage vor dem Zurücksetzen; text nennt die Werte aus der Datei
     */
    private static void confirmReset(String text, boolean disables, Runnable reset) {
        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader(I18n.t("jobs.reset.header"));
        dialog.setText(disables ? text + " " + I18n.t("jobs.disable.text") : text);
        dialog.setCancelable(true);
        dialog.setCancelText(I18n.t("button.cancel"));
        dialog.setConfirmText(I18n.t("jobs.reset"));
        if (disables) {
            dialog.setConfirmButtonTheme("error primary");
        }
        dialog.addConfirmListener(e -> {
            try {
                reset.run();
                Notification.show(I18n.t("jobs.reset.done"), 2000, Notification.Position.BOTTOM_START);
            } catch (IllegalStateException err) {
                I18n.showError(err);
            }
        });
        dialog.open();
    }

    private static Span stateLine(String labelKey, Span value) {
        Span line = new Span(new Span(I18n.t(labelKey) + ": "), value);
        line.getStyle().set("display", "block");
        return line;
    }

    private static Div section() {
        Div div = new Div();
        div.setWidthFull();
        div.getStyle()
                .set("border", "1px solid var(--vaadin-border-color-secondary)")
                .set("border-radius", "var(--vaadin-radius-m)")
                .set("padding", "var(--vaadin-padding-m)")
                .set("box-sizing", "border-box");
        return div;
    }

    private final class GrabberSection extends Div {
        private final String name;
        private final Checkbox enabled = new Checkbox(I18n.t("jobs.enabled"));
        private final IntegerField waitTime;
        private final Button start = new Button(I18n.t("jobs.start"), VaadinIcon.PLAY.create());
        private final Button reset = resetButton();
        private final Span state = new Span();
        private final Span lastRun = new Span();
        private final Span nextRun = new Span();
        private boolean waitTimeLoaded;
        private boolean confirming;

        GrabberSection(String name) {
            this.name = name;

            waitTime = waitTimeField(I18n.t("jobs.waittime.hours"), JobSettings.GRABBER_MIN_WAIT_HOURS,
                    JobSettings.GRABBER_MAX_WAIT_HOURS, hours -> grabber.setWaitHours(name, hours));

            enabled.addValueChangeListener(e -> {
                if (!e.isFromClient()) {
                    return;
                }
                if (e.getValue()) {
                    applyEnabled(true);
                } else {
                    confirmDisable();
                }
            });

            start.addClickListener(e -> {
                if (grabber.startNow(name)) {
                    Notification.show(I18n.t("jobs.started", name), 3000, Notification.Position.BOTTOM_START);
                } else {
                    Notification.show(I18n.t("jobs.notstarted", name), 3000, Notification.Position.BOTTOM_START);
                }
                refresh();
            });

            reset.addClickListener(e -> {
                boolean enabledInFile = settings.isGrabberEnabledInFile(name);
                String text = I18n.t("jobs.reset.grabber.text",
                        I18n.t(enabledInFile ? "jobs.reset.yes" : "jobs.reset.no"),
                        settings.grabberWaitHoursInFile(name));
                confirmReset(text, enabled.getValue() && !enabledInFile, () -> {
                    grabber.resetToFile(name);
                    waitTimeLoaded = false;
                    waitTime.setInvalid(false);
                    refresh();
                });
            });

            HorizontalLayout controls = new HorizontalLayout(enabled, waitTime, start, reset);
            controls.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
            controls.setWrap(true);

            Div div = section();
            div.add(new H3(I18n.t("jobs.grabber.title", name)), controls,
                    stateLine("jobs.state", state), stateLine("jobs.lastrun", lastRun), stateLine("jobs.nextrun", nextRun));
            add(div);
            setWidthFull();
        }

        private void confirmDisable() {
            ConfirmDialog dialog = new ConfirmDialog();
            dialog.setHeader(I18n.t("jobs.disable.header", name));
            dialog.setText(I18n.t("jobs.disable.text"));
            dialog.setCancelable(true);
            dialog.setCancelText(I18n.t("button.cancel"));
            dialog.setConfirmText(I18n.t("jobs.disable.confirm"));
            dialog.setConfirmButtonTheme("error primary");
            dialog.addConfirmListener(e -> {
                confirming = false;
                applyEnabled(false);
            });
            dialog.addCancelListener(e -> {
                confirming = false;
                enabled.setValue(true);
            });
            confirming = true;
            dialog.open();
        }

        private void applyEnabled(boolean value) {
            try {
                grabber.setEnabled(name, value);
                Notification.show(I18n.t("jobs.saved"), 2000, Notification.Position.BOTTOM_START);
            } catch (IllegalStateException err) {
                enabled.setValue(!value);
                I18n.showError(err);
            }
            refresh();
        }

        void update(Grabber.Status status) {
            if (!confirming) {
                enabled.setValue(status.enabled());
            }
            // nur einmal: das Polling soll keine gerade getippte Eingabe überschreiben
            if (!waitTimeLoaded) {
                waitTime.setValue((int) status.waitHours());
                waitTimeLoaded = true;
            }
            start.setEnabled(status.enabled() && !status.running() && !status.queued());
            reset.setEnabled(status.overridden());

            String stateKey;
            if (status.running()) {
                stateKey = "jobs.state.running";
            } else if (status.queued()) {
                stateKey = "jobs.state.queued";
            } else if (!status.enabled()) {
                stateKey = "jobs.state.disabled";
            } else {
                stateKey = "jobs.state.idle";
            }
            state.setText(I18n.t(stateKey));
            lastRun.setText(status.lastRun() > 0 ? formatTime(status.lastRun() * 1000) : I18n.t("jobs.never"));
            nextRun.setText(status.enabled() ? formatTime(status.nextRun() * 1000) : "-");
        }
    }

    private final class EplistSection extends Div {
        private final IntegerField waitTime;
        private final Button start = new Button(I18n.t("jobs.start"), VaadinIcon.PLAY.create());
        private final Span state = new Span();
        private final Span lastRun = new Span();
        private final Span nextRun = new Span();
        private final Span archive = new Span();
        private final Button reset = resetButton();
        private boolean waitTimeLoaded;

        EplistSection() {
            waitTime = waitTimeField(I18n.t("jobs.waittime.days"), JobSettings.EPLIST_MIN_WAIT_DAYS,
                    JobSettings.EPLIST_MAX_WAIT_DAYS, episodes::setWaitDays);

            start.addClickListener(e -> {
                String title = I18n.t("jobs.eplist.title");
                if (episodes.startNow()) {
                    Notification.show(I18n.t("jobs.started", title), 3000, Notification.Position.BOTTOM_START);
                } else {
                    Notification.show(I18n.t("jobs.notstarted", title), 3000, Notification.Position.BOTTOM_START);
                }
                refresh();
            });

            reset.addClickListener(e -> confirmReset(
                    I18n.t("jobs.reset.eplist.text", settings.eplistWaitDaysInFile()), false, () -> {
                        episodes.resetToFile();
                        waitTimeLoaded = false;
                        waitTime.setInvalid(false);
                        refresh();
                    }));

            HorizontalLayout controls = new HorizontalLayout(waitTime, start, reset);
            controls.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
            controls.setWrap(true);

            Div div = section();
            div.add(new H3(I18n.t("jobs.eplist.title")), controls,
                    stateLine("jobs.state", state), stateLine("jobs.lastrun", lastRun),
                    stateLine("jobs.nextrun", nextRun), stateLine("jobs.archive", archive));
            add(div);
            setWidthFull();
        }

        void update(Episodes.Status status) {
            if (!waitTimeLoaded) {
                waitTime.setValue((int) status.waitDays());
                waitTimeLoaded = true;
            }
            start.setEnabled(!status.running() && !status.queued());
            reset.setEnabled(status.overridden());

            String stateKey;
            if (status.running()) {
                stateKey = "jobs.state.running";
            } else if (status.queued()) {
                stateKey = "jobs.state.queued";
            } else if (status.lastRunFailed()) {
                stateKey = "jobs.state.failed";
            } else {
                stateKey = "jobs.state.idle";
            }
            state.setText(I18n.t(stateKey));
            lastRun.setText(status.lastRun() > 0 ? formatTime(status.lastRun()) : I18n.t("jobs.lastrun.sincestart"));
            nextRun.setText(formatTime(status.nextRun()));
            archive.setText(status.archiveDate() > 0 ? formatTime(status.archiveDate()) : I18n.t("jobs.never"));
        }
    }
}
