package extepg.gui;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import extepg.dao.GuiDao;
import extepg.json.Mapper;
import extepg.model.VdrChannelWithMappingsModel;
import extepg.model.XmltvChannelModel;

import java.util.*;
import java.util.stream.Collectors;

public class EditChannelMappingDialog extends Dialog {

    private static final int MAX_MERGE = 10;
    private final GuiDao guiDao;
    private final List<XmltvChannelModel> xmlChannels;
    private final List<Component> selectedMappings = new ArrayList<>();
    private final Binder<XmltvChannelModel> formBinder = new Binder<>(XmltvChannelModel.class);

    private VerticalLayout selectedLayout;
    private TextField filterField;
    private Grid<XmltvChannelModel> grid;
    private ListDataProvider<XmltvChannelModel> dataProvider;

    public EditChannelMappingDialog(GuiDao dao, VdrChannelWithMappingsModel mapping) {
        this.guiDao = dao;

        List<XmltvChannelModel> loaded;
        try {
            loaded = guiDao.getXmltvChannelModel();
        } catch (IllegalStateException e) {
            I18n.showError(e);
            loaded = null;
        }
        xmlChannels = loaded;

        if (xmlChannels != null) {
            createDialog(mapping);
        }
    }

    private static Map<String, Object> channelPayload(VdrChannelWithMappingsModel mapping) {
        Map<String, Object> channel = new LinkedHashMap<>();
        channel.put("channel_name", mapping.getChannelName());
        channel.put("channel_id", mapping.getChannelId());
        channel.put("channel_group", mapping.getChannelGroup());
        channel.put("channel_number", mapping.getChannelNumber());
        return channel;
    }

    private static List<Map<String, Object>> mappingPayload(List<XmltvChannelModel> selected) {
        return selected.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("ext_id", c.getExtId());
            m.put("source", c.getSource());
            m.put("merge", c.getMerge());
            return m;
        }).toList();
    }

    private static boolean isSameChannel(XmltvChannelModel a, XmltvChannelModel b) {
        return a.getExtId() != null && a.getExtId().equalsIgnoreCase(b.getExtId())
                && a.getSource() != null && a.getSource().equalsIgnoreCase(b.getSource());
    }

    private void createDialog(VdrChannelWithMappingsModel mapping) {
        setModality(ModalityMode.STRICT);
        setCloseOnEsc(false);
        setCloseOnOutsideClick(false);
        setDraggable(true);
        setResizable(true);

        HorizontalLayout headerLayout = new HorizontalLayout();
        NativeLabel channelNameLabel = new NativeLabel(mapping.getChannelName() + " - ");
        NativeLabel channelGroupLabel = new NativeLabel(mapping.getChannelGroup() + " - ");
        NativeLabel channelIdLanel = new NativeLabel(mapping.getChannelId());
        headerLayout.add(channelNameLabel, channelGroupLabel, channelIdLanel);

        getHeader().add(headerLayout);

        grid = new Grid<>(XmltvChannelModel.class, false);

        grid.addColumn(
                        LitRenderer.<XmltvChannelModel>of(
                                        "<div><img style='height: auto; width: 48px;' src=${item.imagedata} alt=${item.name}></div>"
                                )
                                .withProperty("imagedata", XmltvChannelModel::getIcon)
                                .withProperty("name", XmltvChannelModel::getDisplayName)
                )
                .setAutoWidth(false)
                .setFlexGrow(0);

        grid.addColumn(XmltvChannelModel::getDisplayName)
                .setHeader(I18n.t("field.channel"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true)
                .setComparator(Comparator.comparing(c -> c.getDisplayName() != null ? c.getDisplayName().toUpperCase() : ""));

        grid.addColumn(XmltvChannelModel::getSource)
                .setHeader(I18n.t("field.source"))
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true)
                .setComparator(Comparator.comparing(c -> c.getSource() != null ? c.getSource().toUpperCase() : ""));

        grid.addColumn(XmltvChannelModel::getExtId)
                .setHeader("Ext-Id")
                .setAutoWidth(true).setFlexGrow(1)
                .setSortable(true)
                .setComparator(Comparator.comparing(c -> c.getExtId() != null ? c.getExtId().toUpperCase() : ""));

        grid.addColumn(LitRenderer.<XmltvChannelModel>of(
                                "<vaadin-button theme='tertiary' aria-label='" + I18n.t("channelmapping.assign") + "' @click='${add}'>"
                                        + "<vaadin-icon icon='vaadin:plus'></vaadin-icon></vaadin-button>")
                        .withFunction("add", this::addMapping))
                .setFrozenToEnd(true)
                .setAutoWidth(true)
                .setFlexGrow(0);

        grid.addThemeVariants(GridVariant.COLUMN_BORDERS);
        grid.addThemeVariants(GridVariant.ROW_STRIPES);
        grid.addThemeVariants(GridVariant.WRAP_CELL_CONTENT);

        dataProvider = new ListDataProvider<>(xmlChannels);
        grid.setDataProvider(dataProvider);

        filterField = new TextField();
        filterField.setPlaceholder(I18n.t("channel.filter"));
        filterField.setClearButtonVisible(true);
        filterField.setValueChangeMode(ValueChangeMode.EAGER);
        filterField.addValueChangeListener(e -> applyFilter(e.getValue()));

        if (mapping.getXmltv() != null) {
            mapping.getXmltv().forEach(s -> {
                Optional<XmltvChannelModel> ma = xmlChannels.stream().filter(f -> f.getExtId().equalsIgnoreCase(s.getExtId()) && f.getSource().equalsIgnoreCase(s.getSource())).findFirst();

                XmltvChannelModel selected;
                if (ma.isPresent()) {
                    selected = Mapper.copy(ma.get(), XmltvChannelModel.class);
                } else {
                    selected = new XmltvChannelModel();
                    selected.setExtId(s.getExtId());
                    selected.setSource(s.getSource());
                    selected.setDisplayName(I18n.t("channelmapping.notdelivered",
                            s.getDisplayName() != null ? s.getDisplayName() : s.getExtId()));
                }
                selected.setMerge(s.getMerge() != null ? s.getMerge() : 0);
                NumberSelectWithTextField ns = new NumberSelectWithTextField(MAX_MERGE, selected);
                ns.setEventListener(removeSelected(ns));
                selectedMappings.add(ns);
            });
        }

        selectedLayout = new VerticalLayout();
        selectedLayout.add(selectedMappings);

        VerticalLayout gridLayout = new VerticalLayout();
        gridLayout.add(filterField, grid);
        add(selectedLayout, gridLayout);

        Button saveButton = new Button(I18n.t("button.save"));
        saveButton.addClickListener(e -> {
            List<Integer> mappingNumbers = selectedMappings.stream()
                    .map(sm -> ((NumberSelectWithTextField) sm).getNumberSelectedValue())
                    .collect(Collectors.toList());

            if (!checkSelectedList(mappingNumbers)) {
                Notification.show(I18n.t("channelmapping.invalidnumbers"));
                return;
            }

            List<XmltvChannelModel> toSave = selectedMappings.stream().map(c -> ((NumberSelectWithTextField) c).getXmltvChannelModel()).toList();

            try {
                guiDao.saveNewChannelMapping(Mapper.toJson(channelPayload(mapping)), Mapper.toJson(mappingPayload(toSave)));
            } catch (IllegalStateException err) {
                I18n.showError(err);
                return;
            }

            close();
        });

        getFooter().add(saveButton);

        Button cancelButton = new Button(I18n.t("button.cancel"), (e) -> close());
        cancelButton.addThemeVariants(ButtonVariant.TERTIARY);
        getFooter().add(cancelButton);

        // setHeight(800, Unit.PIXELS);

        open();
    }

    private boolean checkSelectedList(List<Integer> numbers) {
        if (numbers != null && numbers.isEmpty()) {
            return true;
        }

        return numbers != null
                && numbers.stream().allMatch(Objects::nonNull)
                && numbers.contains(1)
                && new HashSet<>(numbers).size() == numbers.size();
    }

    private ComponentEventListener<ClickEvent<Button>> removeSelected(NumberSelectWithTextField ns) {
        return event -> {
            selectedMappings.remove(ns);
            selectedLayout.removeAll();
            selectedLayout.add(selectedMappings);
        };
    }

    private void applyFilter(String filter) {
        if (filter == null || filter.isBlank()) {
            dataProvider.clearFilters();
        } else {
            String lower = filter.trim().toLowerCase();
            dataProvider.setFilter(channel ->
                    (channel.getDisplayName() != null && channel.getDisplayName().toLowerCase().contains(lower)) ||
                            (channel.getSource() != null && channel.getSource().toLowerCase().contains(lower)) ||
                            (channel.getExtId() != null && channel.getExtId().toLowerCase().contains(lower))
            );
        }
    }

    private void addMapping(XmltvChannelModel item) {
        boolean alreadySelected = selectedMappings.stream()
                .map(sm -> ((NumberSelectWithTextField) sm).getXmltvChannelModel())
                .anyMatch(m -> isSameChannel(m, item));

        if (alreadySelected) {
            Notification.show(I18n.t("channelmapping.alreadyassigned"));
            return;
        }

        Set<Integer> allValues = selectedMappings.stream().map(sm -> ((NumberSelectWithTextField) sm).getNumberSelectedValue()).collect(Collectors.toSet());
        int i = 1;
        do {
            if (!allValues.contains(i)) {
                break;
            } else {
                i += 1;
            }
        } while (i < MAX_MERGE);

        XmltvChannelModel selected = Mapper.copy(item, XmltvChannelModel.class);
        selected.setMerge(i);
        NumberSelectWithTextField ns = new NumberSelectWithTextField(MAX_MERGE, selected);
        ns.setEventListener(removeSelected(ns));

        selectedMappings.add(ns);
        selectedLayout.removeAll();
        selectedLayout.add(selectedMappings);
    }
}
