package extepg.gui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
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
import extepg.model.VdrChannelWithMappingsModel;
import io.quarkus.logging.Log;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.eventbus.MessageConsumer;
import jakarta.enterprise.inject.spi.CDI;

import java.util.*;
import java.util.stream.Collectors;

@Route(layout = MainLayout.class)
public class ChannelMappingGridView extends Div {

    private final EventBus bus;
    private final GuiDao guiDao;
    private final Grid<VdrChannelWithMappingsModel> grid;
    private final ListDataProvider<VdrChannelWithMappingsModel> dataProvider;
    private final GuiLoad.Sequence refreshSequence = new GuiLoad.Sequence();
    private final TextField filterField;

    private MessageConsumer<Object> consumer;

    public ChannelMappingGridView() {
        bus = CDI.current().select(EventBus.class).get();
        guiDao = CDI.current().select(GuiDao.class).get();

        grid = new Grid<>(VdrChannelWithMappingsModel.class, false);

        grid.addColumn(VdrChannelWithMappingsModel::getChannelNumber)
                .setHeader(I18n.t("field.number"))
                .setWidth("4rem").setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(VdrChannelWithMappingsModel::getChannelNumber));

        grid.addColumn(VdrChannelWithMappingsModel::getChannelGroup)
                .setHeader(I18n.t("field.channelgroup"))
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(c -> c.getChannelGroup() != null ? c.getChannelGroup().toUpperCase() : ""));

        grid.addColumn(VdrChannelWithMappingsModel::getChannelName)
                .setHeader("Name")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(c -> c.getChannelName() != null ? c.getChannelName().toUpperCase() : ""));

        grid.addColumn(VdrChannelWithMappingsModel::getChannelId)
                .setHeader("ID")
                .setAutoWidth(true).setFlexGrow(0)
                .setSortable(true)
                .setComparator(Comparator.comparing(c -> c.getChannelId() != null ? c.getChannelId().toUpperCase() : ""));

        grid.addColumn(LitRenderer.<VdrChannelWithMappingsModel>of(
                                "<div style=\"white-space: pre-line\">${item.mappings}</div>")
                        .withProperty("mappings", ChannelMappingGridView::mappingsText))
                .setHeader(I18n.t("channelmapping.col.mappings"))
                .setFrozenToEnd(true)
                .setAutoWidth(true)
                .setFlexGrow(1);

        grid.addColumn(createChannelActionRenderer())
                .setFrozenToEnd(true)
                .setAutoWidth(true)
                .setFlexGrow(0);

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);

        dataProvider = new ListDataProvider<>(GuiLoad.orEmpty(guiDao::getVdrChannelXmltvMapping));
        grid.setDataProvider(dataProvider);

        filterField = new TextField();
        filterField.setPlaceholder(I18n.t("channelmapping.search"));
        filterField.setTooltipText(I18n.t("channelmapping.search.tip"));
        filterField.setPrefixComponent(VaadinIcon.SEARCH.create());
        filterField.setClearButtonVisible(true);
        filterField.setValueChangeMode(ValueChangeMode.LAZY);
        filterField.setWidth("16em");
        filterField.addValueChangeListener(e -> applyFilter(e.getValue()));

        grid.setSizeFull();
        setSizeFull();
        add(grid);
    }

    // alles, was in den Spalten angezeigt wird
    private static String searchableText(VdrChannelWithMappingsModel channel) {
        return String.join("\n",
                        Objects.toString(channel.getChannelNumber(), ""),
                        Objects.toString(channel.getChannelGroup(), ""),
                        Objects.toString(channel.getChannelName(), ""),
                        Objects.toString(channel.getChannelId(), ""),
                        mappingsText(channel))
                .toLowerCase(Locale.ROOT);
    }

    private static String mappingsText(VdrChannelWithMappingsModel item) {
        if (item.getXmltv() == null || item.getXmltv().isEmpty()) {
            return "";
        }

        return item.getXmltv().stream()
                .sorted(Comparator.comparing(VdrChannelWithMappingsModel.XmltvMapping::getMerge,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(m -> m.getMerge() + ". " + m.getDisplayName() + ",  " + m.getSource() + " (" + m.getExtId() + ")")
                .collect(Collectors.joining("\n"));
    }

    // mehrere Suchwörter: jedes muss irgendwo im Kanal oder seinen Zuordnungen vorkommen
    private void applyFilter(String filter) {
        if (filter == null || filter.isBlank()) {
            dataProvider.clearFilters();
        } else {
            List<String> words = Arrays.stream(filter.trim().toLowerCase(Locale.ROOT).split("\\s+")).toList();
            dataProvider.setFilter(channel -> {
                String text = searchableText(channel);
                return words.stream().allMatch(text::contains);
            });
        }
    }

    private void refresh() {
        GuiLoad.refresh(guiDao::getVdrChannelXmltvMapping, this::setMappings);
    }

    private void setMappings(List<VdrChannelWithMappingsModel> mappings) {
        Collection<VdrChannelWithMappingsModel> items = dataProvider.getItems();
        items.clear();
        items.addAll(mappings);
        dataProvider.refreshAll();
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);

        MainLayout mainLayout = MainLayout.getInstance();
        if (mainLayout != null) {
            Button refreshButton = new Button(I18n.t("button.refresh"), VaadinIcon.REFRESH.create());
            refreshButton.addClickListener(e -> refresh());

            mainLayout.getNavigation().add(filterField, refreshButton);
        }

        UI ui = UI.getCurrent();
        consumer = bus.consumer("ChannelMappingUpdate", t -> Thread.ofVirtual().start(() -> {
            Log.debug("ChannelMappingUpdate received, Refresh mapping list");

            GuiLoad.refreshInBackground(ui, refreshSequence, guiDao::getVdrChannelXmltvMapping, this::setMappings);
        }));
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        consumer.unregister();

        MainLayout mainLayout = MainLayout.getInstance();
        if (mainLayout != null) {
            mainLayout.clearNavigation();
        }

        super.onDetach(detachEvent);
    }

    private Renderer<VdrChannelWithMappingsModel> createChannelActionRenderer() {
        return LitRenderer.<VdrChannelWithMappingsModel>of(
                        "<vaadin-button @click=\"${handleEdit}\" theme=\"tertiary\" title=\"" + I18n.t("channelmapping.action.edit") + "\">" +
                                "<vaadin-icon icon=\"vaadin:edit\"></vaadin-icon>" +
                                "</vaadin-button>"
                )
                .withFunction("handleEdit", channel -> {
                    new EditChannelMappingDialog(guiDao, channel);
                });
    }
}
