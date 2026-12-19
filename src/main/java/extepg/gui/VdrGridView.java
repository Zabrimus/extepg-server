package extepg.gui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.router.Route;
import extepg.dao.GuiDao;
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

    private final GuiDao guiDao;
    private final Grid<VdrInfoModel> grid;
    private final ListDataProvider<VdrInfoModel> dataProvider;

    public VdrGridView() {
        guiDao = CDI.current().select(GuiDao.class).get();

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
        ZoneId zone;
        try {
            zone = vdr.tz() != null ? ZoneId.of(vdr.tz()) : ZoneId.systemDefault();
        } catch (DateTimeException e) {
            zone = ZoneId.systemDefault();
        }
        return timeFormat.format(Instant.ofEpochSecond(vdr.lastSeen()).atZone(zone));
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
