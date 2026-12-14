package extepg.gui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import extepg.dao.GuiDao;
import extepg.json.Mapper;
import extepg.model.SearchTimerModel;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.eventbus.MessageConsumer;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

@Route(layout = MainLayout.class)
public class SearchTimerGridView extends Div {

    private final GuiDao timerDao;
    private final Grid<SearchTimerModel> grid;
    private final ListDataProvider<SearchTimerModel> dataProvider;
    private final GuiLoad.Sequence refreshSequence = new GuiLoad.Sequence();
    @Inject
    EventBus bus;
    private List<String> searchWords = List.of();
    private String vdrFilter;
    private MessageConsumer<Object> consumer;

    public SearchTimerGridView() {
        timerDao = CDI.current().select(GuiDao.class).get();

        grid = new Grid<>(SearchTimerModel.class, false);

        grid.addColumn(LitRenderer
                        .<SearchTimerModel>of("<vaadin-checkbox ?checked='${item.enabled}' title='${item.tip}'"
                                + " @change='${e => setEnabled(e.target.checked)}'></vaadin-checkbox>")
                        .withProperty("enabled", SearchTimerModel::isEnabled)
                        .withProperty("tip", t -> I18n.t(t.isEnabled() ? "searchtimer.enabled.on.tip" : "searchtimer.enabled.off.tip"))
                        .withFunction("setEnabled", (t, args) -> setEnabled(t, args.get(0).asBoolean())))
                .setHeader(I18n.t("searchtimer.col.enabled"))
                .setPartNameGenerator(a -> "searchtimer-grid-enabled")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(SearchTimerModel::isEnabled);

        // Flag "aktiv" der Timer, die der Suchtimer im VDR anlegt
        grid.addColumn(LitRenderer
                        .<SearchTimerModel>of("<vaadin-checkbox ?checked='${item.active}' title='${item.tip}'"
                                + " @change='${e => setActive(e.target.checked)}'></vaadin-checkbox>")
                        .withProperty("active", SearchTimerModel::isActive)
                        .withProperty("tip", t -> I18n.t(t.isActive() ? "searchtimer.active.on.tip" : "searchtimer.active.off.tip"))
                        .withFunction("setActive", (t, args) -> setActive(t, args.get(0).asBoolean())))
                .setHeader(I18n.t("searchtimer.col.active"))
                .setPartNameGenerator(a -> "searchtimer-grid-active")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(SearchTimerModel::isActive);

        grid.addColumn(SearchTimerModel::getName)
                .setHeader("Name")
                .setPartNameGenerator(a -> "searchtimer-grid-name")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(LitRenderer
                        .<SearchTimerModel>of("<span class='clamp-3' title='${item.summary}'>${item.summary}</span>")
                        .withProperty("summary", t -> SearchTimerSummary.of(t, this::channelLabel)))
                .setHeader(I18n.t("searchtimer.col.criteria"))
                .setPartNameGenerator(a -> "searchtimer-grid-summary")
                .setFlexGrow(1);

        grid.addColumn(SearchTimerModel::getHits)
                .setHeader(I18n.t("searchtimer.col.hits"))
                .setPartNameGenerator(a -> "searchtimer-grid-hits")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(SearchTimerModel::getVdrName)
                .setHeader("VDR")
                .setPartNameGenerator(a -> "searchtimer-grid-vdr")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(createSearchTimerActionRenderer()).setFrozenToEnd(true)
                .setAutoWidth(true).setFlexGrow(0);

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);
        grid.addThemeVariants(GridVariant.WRAP_CELL_CONTENT);

        dataProvider = new ListDataProvider<>(GuiLoad.orEmpty(timerDao::readAllSearchTimer));
        grid.setDataProvider(dataProvider);

        add(grid);
        grid.setSizeFull();
        setSizeFull();
    }

    private Renderer<SearchTimerModel> createSearchTimerActionRenderer() {
        return LitRenderer.<SearchTimerModel>of(
                        "<vaadin-button @click=\"${handleEdit}\" theme=\"tertiary\" title=\"" + I18n.t("searchtimer.action.edit") + "\">" +
                                "<vaadin-icon icon=\"vaadin:edit\"></vaadin-icon>" +
                                "</vaadin-button>" +
                                "<vaadin-button @click=\"${handleTest}\" theme=\"tertiary\" title=\"" + I18n.t("searchtimer.action.test") + "\">" +
                                "<vaadin-icon icon=\"vaadin:play\"></vaadin-icon>" +
                                "</vaadin-button>" +
                                "<vaadin-button @click=\"${handleDelete}\" theme=\"tertiary\" title=\"" + I18n.t("searchtimer.action.delete") + "\">" +
                                "<vaadin-icon icon=\"vaadin:trash\"></vaadin-icon>" +
                                "</vaadin-button>"
                )
                .withFunction("handleEdit", timer -> new EditSearchTimerDialog(timerDao, timer))
                .withFunction("handleTest", timer -> new DryRunView(Mapper.toJson(timer)).open())
                .withFunction("handleDelete", this::confirmDelete);
    }

    // mehrere Suchwörter: jedes muss irgendwo im Suchtimer vorkommen
    private void setSearchText(String text) {
        searchWords = text == null || text.isBlank() ? List.of()
                : Arrays.stream(text.trim().toLowerCase(Locale.ROOT).split("\\s+")).toList();
        applyFilter();
    }

    private void setVdrFilter(String vdr) {
        vdrFilter = vdr;
        applyFilter();
    }

    private void applyFilter() {
        if (vdrFilter == null && searchWords.isEmpty()) {
            dataProvider.clearFilters();
        } else {
            dataProvider.setFilter(this::matchesSearch);
        }
    }

    // VDR-Auswahl, dann Name, Suchkriterien (wie in der Spalte angezeigt) und VDR
    private boolean matchesSearch(SearchTimerModel t) {
        if (vdrFilter != null && !vdrFilter.equals(t.getVdrName())) {
            return false;
        }

        String text = String.join("\n",
                        StringUtils.defaultString(t.getName()),
                        SearchTimerSummary.of(t, this::channelLabel),
                        StringUtils.defaultString(t.getVdrName()))
                .toLowerCase(Locale.ROOT);

        return searchWords.stream().allMatch(text::contains);
    }

    private String channelLabel(String channelId) {
        try {
            return timerDao.getChannelNamesById().getOrDefault(channelId, channelId);
        } catch (IllegalStateException e) {
            return channelId;
        }
    }

    private void setEnabled(SearchTimerModel timer, boolean enabled) {
        try {
            timerDao.setSearchTimerEnabled(timer.getId(), enabled);
        } catch (IllegalStateException err) {
            I18n.showError(err);
            dataProvider.refreshItem(timer);
        }
    }

    private void setActive(SearchTimerModel timer, boolean active) {
        try {
            timerDao.setSearchTimerActive(timer.getId(), active);
        } catch (IllegalStateException err) {
            I18n.showError(err);
            dataProvider.refreshItem(timer);
        }
    }

    private void confirmDelete(SearchTimerModel timer) {
        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader(I18n.t("searchtimer.delete.header"));
        dialog.setText(I18n.t("searchtimer.delete.text", timer.getName()));
        dialog.setCancelable(true);
        dialog.setCancelText(I18n.t("button.cancel"));
        dialog.setConfirmText(I18n.t("button.delete"));
        dialog.addConfirmListener(e -> {
            try {
                timerDao.deleteSearchTimer(timer.getId());
            } catch (IllegalStateException err) {
                I18n.showError(err);
            }
        });

        dialog.open();
    }

    // add buttons to navbar
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);

        MainLayout mainLayout = MainLayout.getInstance();

        if (mainLayout != null) {
            Button button = new Button(I18n.t("searchtimer.new"));
            button.addClickListener(s -> {
                new EditSearchTimerDialog(timerDao);
            });

            mainLayout.getNavigation().add(button);

            TextField search = new TextField();
            search.setPlaceholder(I18n.t("searchtimer.search"));
            search.setTooltipText(I18n.t("searchtimer.search.tip"));
            search.setPrefixComponent(VaadinIcon.SEARCH.create());
            search.setClearButtonVisible(true);
            search.setValueChangeMode(ValueChangeMode.LAZY);
            search.setWidth("14em");
            search.setValue(String.join(" ", searchWords));
            search.addValueChangeListener(e -> setSearchText(e.getValue()));
            mainLayout.getNavigation().add(search);

            mainLayout.getNavigation().add(VdrFilter.create(timerDao, vdrFilter, this::setVdrFilter));
        }

        UI ui = UI.getCurrent();
        consumer = bus.consumer("SearchTimerUpdate", t -> Thread.ofVirtual().start(() -> {
            GuiLoad.refreshInBackground(ui, refreshSequence, timerDao::readAllSearchTimer, timers -> {
                Collection<SearchTimerModel> values = dataProvider.getItems();
                values.clear();
                values.addAll(timers);

                grid.getDataProvider().refreshAll();
            });
        }));
    }

    // remove buttons from navbar
    protected void onDetach(DetachEvent detachEvent) {
        consumer.unregister();

        MainLayout mainLayout = MainLayout.getInstance();
        if (mainLayout != null) {
            mainLayout.clearNavigation();
        }

        super.onDetach(detachEvent);
    }
}
