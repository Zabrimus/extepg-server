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
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.router.Route;
import extepg.dao.GuiDao;
import extepg.jobs.WakeOnLan;
import extepg.model.VdrInfoModel;
import jakarta.enterprise.inject.spi.CDI;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Alle VDRs, die sich schon einmal beim Server angemeldet haben (Tabelle vdrs), mit Plugin-Version.
 */
@Route(layout = MainLayout.class)
public class VdrGridView extends Div {

    /**
     * Ab wann ein VDR als nicht erreichbar gilt. Das Plugin meldet sich höchstens alle 10 Minuten, der Server schreibt
     * last_seen aber nur alle 5 Minuten fort (update_vdr); darunter wäre ein laufender VDR zeitweise "offline".
     */
    private static final Duration ONLINE_LIMIT = Duration.ofMinutes(20);

    private final DateTimeFormatter timeFormat = I18n.formatter("format.datetime");
    private final DateTimeFormatter shortTimeFormat = I18n.formatter("format.datetime.short");

    private final GuiDao guiDao;
    private final WakeOnLan wakeOnLan;
    private final Grid<VdrInfoModel> grid;
    private final ListDataProvider<VdrInfoModel> dataProvider;

    public VdrGridView() {
        guiDao = CDI.current().select(GuiDao.class).get();
        wakeOnLan = CDI.current().select(WakeOnLan.class).get();

        grid = new Grid<>(VdrInfoModel.class, false);

        grid.addColumn(VdrInfoModel::name)
                .setHeader("VDR")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(v -> v.name().toUpperCase()));

        grid.addColumn(LitRenderer
                        .<VdrInfoModel>of("<vaadin-icon icon='${item.icon}' style='width: 1em; height: 1em; margin-inline-end: 0.3em'>"
                                + "</vaadin-icon>"
                                + "<span>${item.text}</span>")
                        .withProperty("icon", v -> isOnline(v) ? "vaadin:check-circle" : "vaadin:close-circle")
                        .withProperty("text", v -> I18n.t(isOnline(v) ? "vdrs.online" : "vdrs.offline")))
                .setHeader(I18n.t("vdrs.status"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(this::isOnline));

        grid.addColumn(this::formatLastSeen)
                .setHeader(I18n.t("vdrs.lastseen"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparingLong(VdrInfoModel::lastSeen));

        grid.addColumn(v -> v.pluginVersion() != null ? v.pluginVersion() : I18n.t("vdrs.pluginversion.unknown"))
                .setHeader(I18n.t("vdrs.pluginversion"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(VdrInfoModel::pluginVersion,
                        Comparator.nullsFirst(Comparator.naturalOrder())));

        grid.addColumn(v -> v.host() + ":" + v.port())
                .setHeader(I18n.t("vdrs.address"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(v -> v.mac() != null ? v.mac() : "-")
                .setHeader(I18n.t("vdrs.mac"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(this::formatWol)
                .setHeader(I18n.t("vdrs.wol"))
                .setTooltipGenerator(this::wolTooltip)
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addComponentColumn(v -> {
                    HorizontalLayout actions = new HorizontalLayout(wakeButton(v), deleteButton(v));
                    actions.setSpacing(false);
                    actions.getStyle().set("gap", "var(--vaadin-gap-xs)");
                    return actions;
                })
                .setHeader(I18n.t("field.action"))
                .setAutoWidth(true).setFlexGrow(0);

        grid.addColumn(VdrInfoModel::tz)
                .setHeader(I18n.t("vdrs.timezone"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(v -> formatMargin(v.marginStart()) + " / " + formatMargin(v.marginStop()))
                .setHeader(I18n.t("vdrs.margins"))
                .setAutoWidth(true).setFlexGrow(1);

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);

        dataProvider = new ListDataProvider<>(GuiLoad.orEmpty(guiDao::getVdrInfos));
        grid.setDataProvider(dataProvider);

        Button refreshButton = new Button(I18n.t("button.refresh"), VaadinIcon.REFRESH.create());
        refreshButton.addClickListener(e -> refresh());

        HorizontalLayout toolbar = new HorizontalLayout(refreshButton);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        VerticalLayout layout = new VerticalLayout(toolbar, grid);
        layout.setSizeFull();

        grid.setSizeFull();
        setSizeFull();
        add(layout);
    }

    private boolean isOnline(VdrInfoModel vdr) {
        return Instant.ofEpochSecond(vdr.lastSeen()).isAfter(Instant.now().minus(ONLINE_LIMIT));
    }

    // in der Zeitzone des VDR, wie die übrigen Zeitangaben der GUI
    private String formatLastSeen(VdrInfoModel vdr) {
        return timeFormat.format(Instant.ofEpochSecond(vdr.lastSeen()).atZone(zone(vdr)));
    }

    private static ZoneId zone(VdrInfoModel vdr) {
        try {
            return vdr.tz() != null ? ZoneId.of(vdr.tz()) : ZoneId.systemDefault();
        } catch (DateTimeException e) {
            return ZoneId.systemDefault();
        }
    }

    // Wake-on-LAN: ausgeschaltet / keine MAC / bereit / letzter Weckversuch (vdrs.wol_*), dazu ein Hinweis, wenn das
    // Plugin WOL an der Netzwerkkarte als aus oder nicht unterstützt meldet (vdrs.wol_state)
    private String formatWol(VdrInfoModel vdr) {
        if (vdr.mac() == null) {
            return I18n.t("vdrs.wol.nomac");
        }

        String text;
        // ein Weckversuch (automatisch oder manuell) steht auch da, wenn das automatische Wecken aus ist
        if (vdr.wolAttemptAt() != null) {
            String time = shortTimeFormat.format(Instant.ofEpochSecond(vdr.wolAttemptAt()).atZone(zone(vdr)));
            String detail = vdr.wolTimers() != null
                    ? I18n.t("vdrs.wol.timers", vdr.wolTimers())
                    : I18n.t("vdrs.wol.manual");
            text = I18n.t(vdr.wolError() == null ? "vdrs.wol.woken" : "vdrs.wol.failed", time, detail);
        } else {
            text = I18n.t(wakeOnLan.isEnabled() ? "vdrs.wol.ready" : "vdrs.wol.disabled");
        }

        String card = cardState(vdr);
        return card == null ? text : I18n.t("vdrs.wol.withcard", text, I18n.t(card));
    }

    // Schlüssel für den Hinweis zur Netzwerkkarte, null wenn sie wecken kann oder der Zustand unbekannt ist
    private static String cardState(VdrInfoModel vdr) {
        if ("off".equals(vdr.wolState())) {
            return "vdrs.wol.card.off";
        }
        if ("unsupported".equals(vdr.wolState())) {
            return "vdrs.wol.card.unsupported";
        }
        return null;
    }

    private String wolTooltip(VdrInfoModel vdr) {
        if (vdr.mac() == null) {
            return I18n.t("vdrs.wol.nomac.tooltip");
        }

        String tooltip = vdr.wolError() != null ? vdr.wolError()
                : I18n.t(wakeOnLan.isEnabled() ? "vdrs.wol.ready.tooltip" : "vdrs.wol.disabled.tooltip");
        String card = cardState(vdr);
        return card == null ? tooltip : I18n.t(card + ".tooltip") + " " + tooltip;
    }

    private Button wakeButton(VdrInfoModel vdr) {
        Button button = new Button(I18n.t("vdrs.wol.wake"), VaadinIcon.POWER_OFF.create());
        button.addThemeVariants(ButtonVariant.SMALL);
        button.setEnabled(vdr.mac() != null);
        button.setTooltipText(I18n.t(vdr.mac() != null ? "vdrs.wol.wake.tooltip" : "vdrs.wol.nomac.tooltip"));
        button.addClickListener(e -> {
            try {
                String error = wakeOnLan.wakeNow(vdr.name());
                if (error == null) {
                    Notification.show(I18n.t("vdrs.wol.wake.sent", vdr.name()), 3000, Notification.Position.BOTTOM_START);
                } else {
                    Notification.show(I18n.t("vdrs.wol.wake.error", vdr.name(), error), 5000, Notification.Position.MIDDLE);
                }
            } catch (IllegalStateException err) {
                I18n.showError(err);
            }
            refresh();
        });
        return button;
    }

    private Button deleteButton(VdrInfoModel vdr) {
        Button button = new Button(VaadinIcon.TRASH.create());
        button.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.ERROR, ButtonVariant.TERTIARY);
        button.setTooltipText(I18n.t("vdrs.delete.tooltip"));
        button.setAriaLabel(I18n.t("vdrs.delete.tooltip"));
        button.addClickListener(e -> confirmDelete(vdr));
        return button;
    }

    private void confirmDelete(VdrInfoModel vdr) {
        GuiDao.VdrDeleteInfo info;
        try {
            info = guiDao.getVdrDeleteInfo(vdr.name());
        } catch (IllegalStateException err) {
            I18n.showError(err);
            return;
        }
        if (info == null) {
            // inzwischen von jemand anderem gelöscht
            refresh();
            return;
        }

        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader(I18n.t("vdrs.delete.header", vdr.name()));
        if (!info.searchTimers().isEmpty()) {
            // Suchtimer legen Timer für diesen VDR an: erst dort einen anderen VDR wählen
            dialog.setText(I18n.t("vdrs.delete.searchtimer", vdr.name(), String.join(", ", info.searchTimers())));
            dialog.setConfirmText(I18n.t("button.close"));
            dialog.open();
            return;
        }

        String text = I18n.t("vdrs.delete.text", vdr.name(), info.timers(), info.duplicates(), info.channels());
        if (isOnline(vdr)) {
            text += " " + I18n.t("vdrs.delete.online");
        }
        dialog.setText(text);
        dialog.setCancelable(true);
        dialog.setCancelText(I18n.t("button.cancel"));
        dialog.setConfirmText(I18n.t("button.delete"));
        dialog.setConfirmButtonTheme("error primary");
        dialog.addConfirmListener(e -> {
            try {
                guiDao.deleteVdr(vdr.name());
                Notification.show(I18n.t("vdrs.deleted", vdr.name()), 3000, Notification.Position.BOTTOM_START);
            } catch (IllegalStateException err) {
                I18n.showError(err);
            }
            refresh();
        });
        dialog.open();
    }

    private static String formatMargin(Integer minutes) {
        return minutes != null ? minutes.toString() : "-";
    }

    private void refresh() {
        GuiLoad.refresh(guiDao::getVdrInfos, (List<VdrInfoModel> values) -> {
            Collection<VdrInfoModel> items = dataProvider.getItems();
            items.clear();
            items.addAll(values);
            dataProvider.refreshAll();
            // neue oder längere VDR-Namen: Spaltenbreiten (setAutoWidth) neu berechnen
            grid.recalculateColumnWidths();
        });
    }
}
