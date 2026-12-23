package extepg.gui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.checkbox.CheckboxGroupVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.details.DetailsVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.data.binder.*;
import com.vaadin.flow.data.validator.RegexpValidator;
import com.vaadin.flow.function.ValueProvider;
import extepg.dao.GuiDao;
import extepg.json.Mapper;
import extepg.model.SearchTimerModel;

import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

public class EditSearchTimerDialog extends Dialog {

    private static final List<String> DUPLICATE_KEYS = List.of("title", "shorttext", "season", "episode");
    private final GuiDao timerDao;
    private final Map<String, String> channelNames;
    private final Set<String> duplicateChannelNames;
    private final List<String> categories;
    private final List<String> vdrs;
    private final SearchTimerModel timer;
    private final Binder<SearchTimerModel> formBinder = new Binder<>(SearchTimerModel.class);
    private final List<Section> sections = new ArrayList<>();

    private List<String> channelGroups;
    private List<String> channelOrder;
    private MultiSelectComboBox<String> includeChannelSelect;
    private MultiSelectComboBox<String> excludeChannelSelect;
    private MultiSelectComboBox<String> includeChannelGroupSelect;
    private MultiSelectComboBox<String> excludeChannelGroupSelect;

    public EditSearchTimerDialog(GuiDao dao) {
        this(dao, new SearchTimerModel(), true, false);
    }

    public EditSearchTimerDialog(GuiDao dao, SearchTimerModel timer) {
        this(dao, timer, false, false);
    }

    /**
     * Neuer Suchtimer, vorbelegt mit den Werten aus template (alle Felder werden übernommen, auch Priorität und
     * Lebensdauer).
     */
    public static EditSearchTimerDialog prefilled(GuiDao dao, SearchTimerModel template) {
        return new EditSearchTimerDialog(dao, template, true, true);
    }

    private EditSearchTimerDialog(GuiDao dao, SearchTimerModel timer, boolean isNewTimer, boolean prefilled) {
        timerDao = dao;
        this.timer = timer;

        Map<String, String> loaded = null;
        List<String> loadedGroups = null;
        List<String> loadedCategories = null;
        List<String> loadedVdrs = null;

        try {
            loaded = timerDao.getChannelNamesById();
            loadedCategories = timerDao.getCategories();
            loadedVdrs = timerDao.getVdrs();
            // Gruppen in der Reihenfolge des VDR des Suchtimers (neuer Suchtimer: der vorausgewählte VDR)
            String vdr = (!isNewTimer || prefilled) && timer.getVdrName() != null ? timer.getVdrName()
                    : loadedVdrs.isEmpty() ? null : loadedVdrs.getFirst();
            loadedGroups = timerDao.getChannelGroups(vdr);
            channelOrder = channelOrder(vdr, loaded);
        } catch (IllegalStateException e) {
            I18n.showError(e);
        }

        boolean complete = loaded != null && loadedGroups != null && loadedCategories != null && loadedVdrs != null;
        channelNames = loaded != null ? loaded : Map.of();
        duplicateChannelNames = findDuplicates(channelNames.values());
        channelGroups = loadedGroups != null ? loadedGroups : List.of();
        categories = loadedCategories != null ? loadedCategories : List.of();
        vdrs = loadedVdrs != null ? loadedVdrs : List.of();

        if (!complete) {
            return;
        }

        createDialog(isNewTimer, prefilled);
    }

    private static void reorder(List<MultiSelectComboBox<String>> selects, List<String> order) {
        for (MultiSelectComboBox<String> select : selects) {
            Set<String> selected = new LinkedHashSet<>(select.getValue());
            List<String> items = new ArrayList<>(order);
            selected.stream().filter(v -> !items.contains(v)).forEach(items::add);
            select.setItems(items);
            select.setValue(selected);
        }
    }

    private static String describeList(Collection<String> values, java.util.function.Function<String, String> label) {
        return SearchTimerSummary.join(values, label, 4);
    }

    private static String joinNonEmpty(String... parts) {
        return Arrays.stream(parts).filter(p -> p != null && !p.isEmpty()).collect(Collectors.joining(", "));
    }

    private static FormLayout newForm() {
        FormLayout form = new FormLayout();
        form.setAutoResponsive(true);
        form.setExpandFields(true);
        form.setColumnWidth("8em");
        form.setWidthFull();
        return form;
    }

    private static String describeDuplicateCheck(Set<String> selected) {
        if (selected == null || selected.isEmpty()) {
            return null;
        }

        return DUPLICATE_KEYS.stream()
                .filter(selected::contains)
                .map(k -> I18n.t("searchtimer.duplicates." + k))
                .collect(Collectors.joining(", "));
    }

    private static TimePicker timePicker(String labelKey) {
        TimePicker picker = new TimePicker(I18n.t(labelKey));
        picker.setLocale(I18n.formatLocale());
        return picker;
    }

    private static Set<String> findDuplicates(Collection<String> names) {
        Set<String> seen = new HashSet<>();

        return names.stream().filter(n -> !seen.add(n)).collect(Collectors.toSet());
    }

    private static Set<String> toSet(List<String> values) {
        return values == null ? new HashSet<>() : new HashSet<>(values);
    }

    private static List<String> toList(Set<String> values) {
        return values == null ? new ArrayList<>() : new ArrayList<>(values);
    }

    private static int normalizeType(int type) {
        return type == SearchTimerSummary.TYPE_CONTAINS || type == SearchTimerSummary.TYPE_REGEXP ? type : SearchTimerSummary.TYPE_EXACT;
    }

    private void createDialog(boolean isNewTimer, boolean prefilled) {
        setModality(ModalityMode.STRICT);
        setCloseOnEsc(false);
        setCloseOnOutsideClick(false);
        setDraggable(true);

        if (isNewTimer) {
            setHeaderTitle(I18n.t("searchtimer.dialog.add"));
        } else {
            setHeaderTitle(I18n.t("searchtimer.dialog.edit"));
        }

        FormLayout commonForm = newForm();

        TextField nameField = new TextField("Name");
        nameField.setRequired(true);
        nameField.setMinLength(1);

        ComboBox<String> vdrComboBox = new ComboBox<>("VDR");
        vdrComboBox.setItems(vdrs);
        vdrComboBox.setRequired(true);
        if (!vdrs.isEmpty()) {
            vdrComboBox.setValue(vdrs.getFirst());
        }

        Checkbox enabledCheckbox = new Checkbox(I18n.t("searchtimer.enabled"), true);
        enabledCheckbox.setTooltipText(I18n.t("searchtimer.enabled.tip"));
        Checkbox activeCheckbox = new Checkbox(I18n.t("searchtimer.active"));
        activeCheckbox.setTooltipText(I18n.t("searchtimer.active.tip"));
        Checkbox vpsCheckbox = new Checkbox("VPS");
        Checkbox onlyVdrCheckbox = new Checkbox(I18n.t("searchtimer.onlyvdr"));

        IntegerField priorityField = new IntegerField(I18n.t("field.priority"));
        priorityField.setValue(50);

        IntegerField lifetimeField = new IntegerField(I18n.t("field.lifetime"));
        lifetimeField.setValue(50);

        FormLayout.FormRow commonFormFirstRow = new FormLayout.FormRow();
        commonFormFirstRow.add(nameField, 2);
        commonFormFirstRow.add(vdrComboBox, 2);
        commonFormFirstRow.add(enabledCheckbox, 1);
        commonFormFirstRow.add(activeCheckbox, 1);
        commonFormFirstRow.add(vpsCheckbox, 1);
        commonFormFirstRow.add(onlyVdrCheckbox, 1);
        commonFormFirstRow.add(priorityField, 1);
        commonFormFirstRow.add(lifetimeField, 1);
        commonForm.add(commonFormFirstRow);

        add(commonForm);

        VerticalLayout sectionLayout = new VerticalLayout();
        sectionLayout.setPadding(false);
        sectionLayout.setSpacing(false);
        sectionLayout.addClassName("search-sections");
        sectionLayout.setWidthFull();
        createSearchSections(sectionLayout);
        createExtendedSections(sectionLayout);
        add(sectionLayout);

        Button testButton = new Button(I18n.t("button.test"), e -> runDryRun());
        getFooter().add(testButton);

        Button saveButton = new Button(I18n.t("button.save"));
        saveButton.addClickListener(e -> {
                    SearchTimerModel toSave = Mapper.copy(timer, SearchTimerModel.class);

                    try {
                        formBinder.writeBean(toSave);
                        timerDao.updateSearchTimer(toSave);
                        close();
                    } catch (ValidationException err) {
                        showValidationErrors(err);
                    } catch (IllegalStateException err) {
                        I18n.showError(err);
                    }
                }
        );

        getFooter().add(saveButton);

        Button cancelButton = new Button(I18n.t("button.cancel"), (e) -> close());
        cancelButton.addThemeVariants(ButtonVariant.TERTIARY);
        getFooter().add(cancelButton);

        // bind form elements to SearchTimerModel
        formBinder.forField(nameField)
                .withValidator(s -> !s.isEmpty(), I18n.t("validation.name.required"))
                .bind(SearchTimerModel::getName, SearchTimerModel::setName);

        formBinder.forField(vdrComboBox)
                .asRequired(I18n.t("validation.vdr.required"))
                .bind(SearchTimerModel::getVdrName, SearchTimerModel::setVdrName);

        formBinder.forField(enabledCheckbox)
                .bind(SearchTimerModel::isEnabled, SearchTimerModel::setEnabled);

        formBinder.forField(activeCheckbox)
                .bind(SearchTimerModel::isActive, SearchTimerModel::setActive);

        formBinder.forField(vpsCheckbox)
                .bind(SearchTimerModel::isVps, SearchTimerModel::setVps);

        formBinder.forField(onlyVdrCheckbox)
                .bind(SearchTimerModel::isOnlyVdr, SearchTimerModel::setOnlyVdr);

        formBinder.forField(priorityField)
                .asRequired(I18n.t("validation.range.required"))
                .withValidator(s -> s >= 0 && s <= 99, I18n.t("validation.range"))
                .bind(SearchTimerModel::getPriority, SearchTimerModel::setPriority);

        formBinder.forField(lifetimeField)
                .asRequired(I18n.t("validation.range.required"))
                .withValidator(s -> s >= 0 && s <= 99, I18n.t("validation.range"))
                .bind(SearchTimerModel::getLifetime, SearchTimerModel::setLifetime);

        // set all bind values
        if (!isNewTimer || prefilled) {
            formBinder.readBean(timer);
        }

        openFilledSections();
        updateSummaries();
        formBinder.addValueChangeListener(e -> updateSummaries());
        vdrComboBox.addValueChangeListener(e -> reloadForVdr(e.getValue()));

        setWidth("min(64em, 95vw)");
        setMaxHeight("95vh");
        open();
    }

    // Kanäle in der Reihenfolge der channels.conf des VDR, danach die Kanäle anderer VDRs alphabetisch
    private List<String> channelOrder(String vdr, Map<String, String> names) {
        List<String> order = new ArrayList<>(timerDao.getVdrChannelIds(vdr));
        Set<String> onVdr = new HashSet<>(order);
        names.entrySet().stream()
                .filter(e -> !onVdr.contains(e.getKey()))
                .sorted(Map.Entry.<String, String>comparingByValue(String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> order.add(e.getKey()));

        order.removeIf(id -> !names.containsKey(id));
        return order;
    }

    // anderer VDR: Kanäle und Gruppen in dessen Reihenfolge, die Auswahl bleibt erhalten
    private void reloadForVdr(String vdr) {
        try {
            channelOrder = channelOrder(vdr, channelNames);
            channelGroups = timerDao.getChannelGroups(vdr);
        } catch (IllegalStateException e) {
            I18n.showError(e);
            return;
        }

        reorder(List.of(includeChannelSelect, excludeChannelSelect), channelOrder);
        reorder(List.of(includeChannelGroupSelect, excludeChannelGroupSelect), channelGroups);
    }

    private void runDryRun() {
        SearchTimerModel toTest = Mapper.copy(timer, SearchTimerModel.class);

        try {
            formBinder.writeBean(toTest);
            new DryRunView(Mapper.toJson(toTest)).open();
        } catch (ValidationException err) {
            showValidationErrors(err);
        }
    }

    private void showValidationErrors(ValidationException err) {
        for (BindingValidationStatus<?> status : err.getFieldValidationErrors()) {
            if (status.getField() instanceof Component field) {
                Details details = field.findAncestor(Details.class);
                if (details != null) {
                    details.setOpened(true);
                }
            }
        }

        Notification.show(I18n.t("validation.check"), 3000, Notification.Position.MIDDLE);
    }

    private Details addSection(VerticalLayout parent, String title, Supplier<String> describe, Component... content) {
        return addSection(parent, title, I18n.t("section.norestriction"), describe, content);
    }

    private Details addSection(VerticalLayout parent, String title, String emptyText, Supplier<String> describe,
                               Component... content) {
        Span titleSpan = new Span(title);
        titleSpan.addClassName("search-section-title");
        Span summary = new Span();
        summary.addClassName("search-section-summary");
        Span header = new Span(titleSpan, summary);
        header.addClassName("search-section-header");

        Details details = new Details(header, content);
        details.addThemeVariants(DetailsVariant.FILLED);
        details.setWidthFull();
        parent.add(details);

        sections.add(new Section(details, summary, describe, emptyText));
        return details;
    }

    private void updateSummaries() {
        for (Section section : sections) {
            String text = section.describe().get();
            section.summary().setText(text == null || text.isEmpty() ? section.emptyText() : text);
        }
    }

    private void openFilledSections() {
        for (Section section : sections) {
            String text = section.describe().get();
            if (text != null && !text.isEmpty()) {
                section.details().setOpened(true);
            }
        }
    }

    private void createSearchSections(VerticalLayout layout) {
        createSearchSection(layout, I18n.t("section.title"),
                new SearchCriterion(SearchTimerModel::getTitle, SearchTimerModel::setTitle,
                        SearchTimerModel::isTitleCase, SearchTimerModel::setTitleCase,
                        SearchTimerModel::getTitleType, SearchTimerModel::setTitleType),
                new SearchCriterion(SearchTimerModel::getExcludeTitle, SearchTimerModel::setExcludeTitle,
                        SearchTimerModel::isExcludeTitleCase, SearchTimerModel::setExcludeTitleCase,
                        SearchTimerModel::getExcludeTitleType, SearchTimerModel::setExcludeTitleType))
                .setOpened(true);

        createSearchSection(layout, I18n.t("section.shorttext"),
                new SearchCriterion(SearchTimerModel::getShortText, SearchTimerModel::setShortText,
                        SearchTimerModel::isShortTextCase, SearchTimerModel::setShortTextCase,
                        SearchTimerModel::getShortTextType, SearchTimerModel::setShortTextType),
                new SearchCriterion(SearchTimerModel::getExcludeShortText, SearchTimerModel::setExcludeShortText,
                        SearchTimerModel::isExcludeShortTextCase, SearchTimerModel::setExcludeShortTextCase,
                        SearchTimerModel::getExcludeShortTextType, SearchTimerModel::setExcludeShortTextType));

        createSearchSection(layout, I18n.t("section.description"),
                new SearchCriterion(SearchTimerModel::getDescription, SearchTimerModel::setDescription,
                        SearchTimerModel::isDescriptionCase, SearchTimerModel::setDescriptionCase,
                        SearchTimerModel::getDescriptionType, SearchTimerModel::setDescriptionType),
                new SearchCriterion(SearchTimerModel::getExcludeDescription, SearchTimerModel::setExcludeDescription,
                        SearchTimerModel::isExcludeDescriptionCase, SearchTimerModel::setExcludeDescriptionCase,
                        SearchTimerModel::getExcludeDescriptionType, SearchTimerModel::setExcludeDescriptionType));
    }

    private Details createSearchSection(VerticalLayout layout, String title, SearchCriterion include, SearchCriterion exclude) {
        SearchRow includeRow = createSearchRow(I18n.t("searchtimer.search.include"), include);
        SearchRow excludeRow = createSearchRow(I18n.t("searchtimer.search.exclude"), exclude);

        FormLayout form = newForm();
        form.add(includeRow.row(), excludeRow.row());

        return addSection(layout, title, () -> SearchTimerSummary.textCriteria(includeRow.describe(), excludeRow.describe()), form);
    }

    private SearchRow createSearchRow(String label, SearchCriterion criterion) {
        TextField text = new TextField(label);
        Checkbox matchCase = new Checkbox(I18n.t("searchtimer.matchcase"));

        Select<Integer> type = new Select<>();
        type.setItems(SearchTimerSummary.TYPE_EXACT, SearchTimerSummary.TYPE_CONTAINS, SearchTimerSummary.TYPE_REGEXP);
        type.setItemLabelGenerator(v -> switch (v) {
            case SearchTimerSummary.TYPE_CONTAINS -> I18n.t("searchtimer.type.contains");
            case SearchTimerSummary.TYPE_REGEXP -> I18n.t("searchtimer.type.regexp");
            default -> I18n.t("searchtimer.type.exact");
        });

        type.setValue(SearchTimerSummary.TYPE_EXACT);

        Binder.Binding<SearchTimerModel, String> textBinding = formBinder.forField(text)
                .withValidator((v, ctx) -> validateRegexp(type.getValue(), v))
                .bind(criterion.text(), criterion.setText());

        type.addValueChangeListener(e -> textBinding.validate());
        formBinder.forField(matchCase).bind(criterion.matchCase(), criterion.setMatchCase());
        formBinder.forField(type).bind(
                m -> normalizeType(criterion.type().applyAsInt(m)),
                (m, v) -> criterion.setType().accept(m, v == null ? SearchTimerSummary.TYPE_EXACT : v));

        FormLayout.FormRow row = new FormLayout.FormRow();
        row.add(text, 3);
        row.add(matchCase, 2);
        row.add(type, 1);
        return new SearchRow(row, text, matchCase, type);
    }

    private void createExtendedSections(VerticalLayout layout) {
        /*
         * Channels
         */
        FormLayout includeChannelForm = newForm();

        // include channels
        includeChannelSelect = new MultiSelectComboBox<>(I18n.t("searchtimer.channels.include"));
        includeChannelSelect.setItems(channelOrder);
        includeChannelSelect.setItemLabelGenerator(this::channelLabel);
        includeChannelSelect.setAutoExpand(MultiSelectComboBox.AutoExpandMode.BOTH);
        includeChannelSelect.setWidthFull();

        FormLayout.FormRow channelFirstRow = new FormLayout.FormRow();
        channelFirstRow.add(includeChannelSelect, 5);

        // exclude channels
        excludeChannelSelect = new MultiSelectComboBox<>(I18n.t("searchtimer.channels.exclude"));
        excludeChannelSelect.setItems(channelOrder);
        excludeChannelSelect.setItemLabelGenerator(this::channelLabel);
        excludeChannelSelect.setAutoExpand(MultiSelectComboBox.AutoExpandMode.BOTH);
        excludeChannelSelect.setWidthFull();

        FormLayout.FormRow channelSecondRow = new FormLayout.FormRow();
        channelSecondRow.add(excludeChannelSelect, 5);

        includeChannelForm.add(channelFirstRow, channelSecondRow);
        addSection(layout, I18n.t("section.channels"), () -> SearchTimerSummary.listCriteria(describeList(includeChannelSelect.getValue(), this::channelLabel),
                describeList(excludeChannelSelect.getValue(), this::channelLabel)), includeChannelForm);

        /*
         * Channel grouos
         */
        FormLayout channelGroupForm = newForm();

        // include channel groups
        includeChannelGroupSelect = new MultiSelectComboBox<>(I18n.t("searchtimer.groups.include"));
        includeChannelGroupSelect.setItems(channelGroups);
        includeChannelGroupSelect.setAutoExpand(MultiSelectComboBox.AutoExpandMode.BOTH);
        includeChannelGroupSelect.setWidthFull();

        FormLayout.FormRow channelGroupFirstRow = new FormLayout.FormRow();
        channelGroupFirstRow.add(includeChannelGroupSelect, 5);

        // exclude channel groups
        excludeChannelGroupSelect = new MultiSelectComboBox<>(I18n.t("searchtimer.groups.exclude"));
        excludeChannelGroupSelect.setItems(channelGroups);
        excludeChannelGroupSelect.setAutoExpand(MultiSelectComboBox.AutoExpandMode.BOTH);

        FormLayout.FormRow channelGroupSecondRow = new FormLayout.FormRow();
        channelGroupSecondRow.add(excludeChannelGroupSelect, 5);

        channelGroupForm.add(channelGroupFirstRow, channelGroupSecondRow);
        addSection(layout, I18n.t("section.channelgroups"), () -> SearchTimerSummary.listCriteria(describeList(includeChannelGroupSelect.getValue(), g -> g),
                describeList(excludeChannelGroupSelect.getValue(), g -> g)), channelGroupForm);

        /*
         *  Categories
         */
        FormLayout categoryForm = newForm();

        // include categories
        MultiSelectComboBox<String> includeCategorySelect = new MultiSelectComboBox<>(I18n.t("searchtimer.categories.include"));
        includeCategorySelect.setItems(categories);
        includeCategorySelect.setAutoExpand(MultiSelectComboBox.AutoExpandMode.BOTH);
        includeCategorySelect.setWidthFull();

        Checkbox includeAllCategoryCheckBox = new Checkbox(I18n.t("searchtimer.categories.includeall"));

        FormLayout.FormRow categoryFirstRow = new FormLayout.FormRow();
        categoryFirstRow.add(includeCategorySelect, 5);

        FormLayout.FormRow categorySecondRow = new FormLayout.FormRow();
        categorySecondRow.add(includeAllCategoryCheckBox, 5);

        // exclude categories
        MultiSelectComboBox<String> excludeCategorySelect = new MultiSelectComboBox<>(I18n.t("searchtimer.categories.exclude"));
        excludeCategorySelect.setItems(categories);
        excludeCategorySelect.setAutoExpand(MultiSelectComboBox.AutoExpandMode.BOTH);

        Checkbox excludeAllCategoryCheckBox = new Checkbox(I18n.t("searchtimer.categories.excludeall"));

        FormLayout.FormRow categoryThirdRow = new FormLayout.FormRow();
        categoryThirdRow.add(excludeCategorySelect, 5);

        FormLayout.FormRow categoryFourthRow = new FormLayout.FormRow();
        categoryFourthRow.add(excludeAllCategoryCheckBox, 5);

        categoryForm.add(categoryFirstRow, categorySecondRow, categoryThirdRow, categoryFourthRow);
        addSection(layout, I18n.t("section.categories"), () -> {
            String include = describeList(includeCategorySelect.getValue(), c -> c);
            String exclude = describeList(excludeCategorySelect.getValue(), c -> c);
            return SearchTimerSummary.listCriteria(
                    include != null && includeAllCategoryCheckBox.getValue() ? I18n.t("summary.exactly", include) : include,
                    exclude != null && excludeAllCategoryCheckBox.getValue() ? I18n.t("summary.exactly", exclude) : exclude);
        }, categoryForm);

        /*
         * Season / Episode and FSK
         */
        TextField season = new TextField(I18n.t("field.season"));
        TextField episode = new TextField(I18n.t("field.episode"));
        IntegerField fsk = new IntegerField(I18n.t("searchtimer.fsk"));
        Checkbox noSeries = new Checkbox(I18n.t("searchtimer.noseries"));
        noSeries.setTooltipText(I18n.t("searchtimer.noseries.tip"));

        // ohne Staffel/Folge widerspricht einer Suche nach Staffel oder Folge
        noSeries.addValueChangeListener(e -> {
            boolean on = Boolean.TRUE.equals(e.getValue());
            if (on) {
                season.clear();
                episode.clear();
            }
            season.setEnabled(!on);
            episode.setEnabled(!on);
        });

        FormLayout seasonEpisodeFskForm = newForm();

        FormLayout.FormRow seasonEpisodeFskFormFirstRow = new FormLayout.FormRow();
        seasonEpisodeFskFormFirstRow.add(season, 1);
        seasonEpisodeFskFormFirstRow.add(episode, 1);
        seasonEpisodeFskFormFirstRow.add(fsk, 1);
        seasonEpisodeFskFormFirstRow.add(noSeries, 2);

        seasonEpisodeFskForm.add(seasonEpisodeFskFormFirstRow);
        addSection(layout, I18n.t("section.seasonepisode"), () -> SearchTimerSummary.seasonEpisodeFsk(
                season.getValue(), episode.getValue(), fsk.getValue(), noSeries.getValue()), seasonEpisodeFskForm);

        /*
         * Tage / Zeit
         */
        TimePicker startTimeFrom = timePicker("searchtimer.start.from");
        startTimeFrom.setStep(Duration.ofMinutes(5));

        TimePicker startTimeTo = timePicker("searchtimer.start.to");
        startTimeTo.setStep(Duration.ofMinutes(5));

        TimePicker endTimeFrom = timePicker("searchtimer.stop.from");
        endTimeFrom.setStep(Duration.ofMinutes(5));

        TimePicker endTimeTo = timePicker("searchtimer.stop.to");
        endTimeTo.setStep(Duration.ofMinutes(5));

        CheckboxGroup<String> dayCheckboxGroup = new CheckboxGroup<>();
        dayCheckboxGroup.setLabel(I18n.t("searchtimer.days"));
        dayCheckboxGroup.setItems(I18n.DAY_KEYS);
        dayCheckboxGroup.setItemLabelGenerator(I18n::dayName);
        dayCheckboxGroup.addThemeVariants(CheckboxGroupVariant.AURA_HORIZONTAL);

        FormLayout dayTimeForm = newForm();

        FormLayout.FormRow dayTimeFormFirstRow = new FormLayout.FormRow();
        dayTimeFormFirstRow.add(startTimeFrom, 1);
        dayTimeFormFirstRow.add(startTimeTo, 1);
        dayTimeFormFirstRow.add(endTimeFrom, 1);
        dayTimeFormFirstRow.add(endTimeTo, 1);

        FormLayout.FormRow dayTimeFormSecondRow = new FormLayout.FormRow();
        dayTimeFormSecondRow.add(dayCheckboxGroup, 5);

        dayTimeForm.add(dayTimeFormFirstRow, dayTimeFormSecondRow);
        addSection(layout, I18n.t("section.daytime"), () -> joinNonEmpty(
                SearchTimerSummary.days(dayCheckboxGroup.getValue()),
                SearchTimerSummary.range(I18n.t("summary.start"), startTimeFrom.getValue(), startTimeTo.getValue()),
                SearchTimerSummary.range(I18n.t("summary.end"), endTimeFrom.getValue(), endTimeTo.getValue())), dayTimeForm);

        /*
         * Duplikatcheck
         */
        CheckboxGroup<String> duolicateCheckboxGroup = new CheckboxGroup<>();
        duolicateCheckboxGroup.setLabel(I18n.t("searchtimer.duplicates.check"));
        duolicateCheckboxGroup.setItems(DUPLICATE_KEYS);
        duolicateCheckboxGroup.setItemLabelGenerator(k -> I18n.t("searchtimer.duplicates." + k));
        duolicateCheckboxGroup.addThemeVariants(CheckboxGroupVariant.AURA_HORIZONTAL);

        FormLayout duplicateForm = newForm();

        FormLayout.FormRow duplicateFormFirstRow = new FormLayout.FormRow();
        duplicateFormFirstRow.add(duolicateCheckboxGroup, 5);

        duplicateForm.add(duplicateFormFirstRow);
        addSection(layout, I18n.t("section.duplicates"), I18n.t("section.nocheck"), () -> describeDuplicateCheck(duolicateCheckboxGroup.getValue()), duplicateForm);

        // bind form elements to SearchTimerModel
        formBinder.forField(season)
                .withValidator(new RegexpValidator(I18n.t("validation.numberrange"), "\\d+-\\d+|\\d+-|-\\d+|\\d+|^$"))
                .bind(SearchTimerModel::getSeason, SearchTimerModel::setSeason);

        formBinder.forField(episode)
                .withValidator(new RegexpValidator(I18n.t("validation.numberrange"), "\\d+-\\d+|\\d+-|-\\d+|\\d+|^$"))
                .bind(SearchTimerModel::getEpisode, SearchTimerModel::setEpisode);

        formBinder.forField(fsk)
                .bind(SearchTimerModel::getFsk, SearchTimerModel::setFsk);

        formBinder.forField(noSeries)
                .bind(SearchTimerModel::isNoSeries, SearchTimerModel::setNoSeries);

        formBinder.forField(startTimeFrom)
                .bind(SearchTimerModel::getTimeFromFrom, SearchTimerModel::setTimeFromFrom);

        formBinder.forField(startTimeTo)
                .bind(SearchTimerModel::getTimeFromTo, SearchTimerModel::setTimeFromTo);

        formBinder.forField(endTimeFrom)
                .bind(SearchTimerModel::getTimeToFrom, SearchTimerModel::setTimeToFrom);

        formBinder.forField(endTimeTo)
                .bind(SearchTimerModel::getTimeToTo, SearchTimerModel::setTimeToTo);

        formBinder.forField(dayCheckboxGroup)
                .bind(this::convertDaysToSet, this::convertSetToDays);

        formBinder.forField(duolicateCheckboxGroup)
                .bind(this::getDuplicateCheck, this::setDuplicateCheck);

        formBinder.forField(includeChannelSelect)
                .bind(m -> toSet(m.getIncludedChannelIds()),
                        (m, sel) -> setChannels(sel, m::setIncludedChannelNames, m::setIncludedChannelIds));

        formBinder.forField(excludeChannelSelect)
                .bind(m -> toSet(m.getExcludedChannelIds()),
                        (m, sel) -> setChannels(sel, m::setExcludedChannelNames, m::setExcludedChannelIds));

        formBinder.forField(includeChannelGroupSelect)
                .bind(m -> toSet(m.getIncludedChannelGroups()), (m, sel) -> m.setIncludedChannelGroups(toList(sel)));

        formBinder.forField(excludeChannelGroupSelect)
                .bind(m -> toSet(m.getExcludedChannelGroups()), (m, sel) -> m.setExcludedChannelGroups(toList(sel)));

        formBinder.forField(includeCategorySelect)
                .bind(m -> toSet(m.getIncludedCategories()), (m, sel) -> m.setIncludedCategories(toList(sel)));

        formBinder.forField(excludeCategorySelect)
                .bind(m -> toSet(m.getExcludedCategories()), (m, sel) -> m.setExcludedCategories(toList(sel)));

        formBinder.forField(includeAllCategoryCheckBox)
                .bind(SearchTimerModel::getIncludedAllCategories, SearchTimerModel::setIncludedAllCategories);

        formBinder.forField(excludeAllCategoryCheckBox)
                .bind(SearchTimerModel::getExcludedAllCategories, SearchTimerModel::setExcludedAllCategories);
    }

    private Set<String> convertDaysToSet(SearchTimerModel t) {
        return t.getDays() == null ? new HashSet<>() : new HashSet<>(t.getDays());
    }

    private void convertSetToDays(SearchTimerModel searchTimerModel, Set<String> selected) {
        searchTimerModel.setDays(I18n.DAY_KEYS.stream().filter(selected::contains).collect(Collectors.toList()));
    }

    private void setDuplicateCheck(SearchTimerModel searchTimerModel, Set<String> selected) {
        searchTimerModel.setCheckDupsTitle(selected.contains("title"));
        searchTimerModel.setCheckDupsShortText(selected.contains("shorttext"));
        searchTimerModel.setCheckDupsSeason(selected.contains("season"));
        searchTimerModel.setCheckDupsEpisode(selected.contains("episode"));
    }

    private Set<String> getDuplicateCheck(SearchTimerModel searchTimerModel) {
        Set<String> selected = new HashSet<>();
        if (searchTimerModel.isCheckDupsTitle()) {
            selected.add("title");
        }

        if (searchTimerModel.isCheckDupsShortText()) {
            selected.add("shorttext");
        }

        if (searchTimerModel.isCheckDupsSeason()) {
            selected.add("season");
        }

        if (searchTimerModel.isCheckDupsEpisode()) {
            selected.add("episode");
        }

        return selected;
    }

    private ValidationResult validateRegexp(Integer searchType, String value) {
        if (searchType == null || searchType != SearchTimerSummary.TYPE_REGEXP || value == null || value.isEmpty()) {
            return ValidationResult.ok();
        }

        try {
            return timerDao.isValidRegexp(value) ? ValidationResult.ok() : ValidationResult.error(I18n.t("validation.regexp.invalid"));
        } catch (IllegalStateException e) {
            return ValidationResult.error(I18n.message(e));
        }
    }

    private String channelLabel(String channelId) {
        String name = channelNames.get(channelId);
        if (name == null) {
            return channelId;
        }

        return duplicateChannelNames.contains(name) ? name + " (" + channelId + ")" : name;
    }

    private void setChannels(Set<String> selectedIds, Consumer<List<String>> setNames, Consumer<List<String>> setIds) {
        List<String> ids = selectedIds == null ? new ArrayList<>() : new ArrayList<>(selectedIds);
        List<String> names = ids.stream().map(id -> channelNames.getOrDefault(id, id)).collect(Collectors.toList());

        setNames.accept(names);
        setIds.accept(ids);
    }

    private record Section(Details details, Span summary, Supplier<String> describe, String emptyText) {
    }

    private record SearchCriterion(ValueProvider<SearchTimerModel, String> text,
                                   Setter<SearchTimerModel, String> setText,
                                   ValueProvider<SearchTimerModel, Boolean> matchCase,
                                   Setter<SearchTimerModel, Boolean> setMatchCase,
                                   ToIntFunction<SearchTimerModel> type, ObjIntConsumer<SearchTimerModel> setType) {
    }

    private record SearchRow(FormLayout.FormRow row, TextField text, Checkbox matchCase, Select<Integer> type) {
        String describe() {
            return SearchTimerSummary.criterion(text.getValue(),
                    type.getValue() == null ? SearchTimerSummary.TYPE_EXACT : type.getValue(),
                    Boolean.TRUE.equals(matchCase.getValue()));
        }
    }
}
