package extepg.gui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.Layout;
import com.vaadin.flow.server.VaadinSession;
import extepg.i18n.Messages;
import org.eclipse.microprofile.config.ConfigProvider;

import java.util.Locale;

@Layout
public class MainLayout extends AppLayout {
    final HorizontalLayout navigation;
    // zweite Zeile im Header, nur sichtbar, wenn eine Ansicht etwas hineinlegt
    final HorizontalLayout navigationSecondRow;

    public MainLayout() {
        VaadinSession session = VaadinSession.getCurrent();
        if (session != null && !(session.getErrorHandler() instanceof ShutdownAwareErrorHandler)) {
            session.setErrorHandler(new ShutdownAwareErrorHandler());
        }

        DrawerToggle toggle = new DrawerToggle();

        H1 title = new H1("ExtEPG");
        title.getStyle().set("font-size", "1.125rem").set("margin", "0");

        // Server-Version neben dem Titel (quarkus.application.version, beim Release aus dem Tag gesetzt)
        Span version = new Span(serverVersion());
        version.getStyle().set("font-size", "0.75rem").set("opacity", "0.7").set("white-space", "nowrap");
        HorizontalLayout titleBox = new HorizontalLayout(title, version);
        titleBox.setAlignItems(FlexComponent.Alignment.BASELINE);
        titleBox.getStyle().set("gap", "0.4rem").set("flex-shrink", "0");

        SideNav nav = getSideNav();
        nav.getStyle().set("margin", "var(--vaadin-gap-s)");

        Scroller scroller = new Scroller(nav);
        addToDrawer(scroller);

        navigation = new HorizontalLayout();
        navigation.setWidthFull();
        navigation.setJustifyContentMode(FlexComponent.JustifyContentMode.CENTER);
        navigation.setHeight("2.25rem");
        navigation.getStyle().set("gap", "0.5rem");

        navigationSecondRow = new HorizontalLayout();
        navigationSecondRow.setWidthFull();
        navigationSecondRow.setJustifyContentMode(FlexComponent.JustifyContentMode.CENTER);
        navigationSecondRow.setAlignItems(FlexComponent.Alignment.CENTER);
        navigationSecondRow.setHeight("2.25rem");
        navigationSecondRow.getStyle().set("gap", "0.5rem");
        navigationSecondRow.setVisible(false);

        VerticalLayout header = new VerticalLayout(navigation, navigationSecondRow);
        header.setPadding(false);
        header.setSpacing(false);
        header.setWidthFull();
        header.getStyle().set("gap", "0.25rem");

        addToNavbar(toggle, titleBox, header, createLanguageSelect());
    }

    static String serverVersion() {
        return ConfigProvider.getConfig().getOptionalValue("quarkus.application.version", String.class).orElse("");
    }

    private static Select<Locale> createLanguageSelect() {
        Select<Locale> language = new Select<>();
        language.setItems(Messages.LOCALES);
        language.setItemLabelGenerator(l -> l.getDisplayLanguage(l));
        language.setValue(I18n.locale());
        language.setWidth("8em");
        language.getStyle().set("margin-inline-end", "var(--vaadin-gap-s)");
        language.setAriaLabel(I18n.t("nav.language"));
        language.setTooltipText(I18n.t("nav.language"));
        language.addValueChangeListener(e -> {
            if (e.getValue() == null || !e.isFromClient()) {
                return;
            }

            e.getSource().getUI().ifPresent(ui -> ui.getPage().executeJs(
                    "document.cookie = $0; location.reload();",
                    LocaleInitializer.COOKIE + "=" + e.getValue().toLanguageTag()
                            + "; path=/; max-age=31536000; SameSite=Lax"));
        });
        return language;
    }

    public static MainLayout getInstance() {
        return (MainLayout) UI.getCurrent().getChildren()
                .filter(component -> component.getClass() == MainLayout.class).findFirst().orElse(null);
    }

    private SideNav getSideNav() {
        SideNav sideNav = new SideNav();
        sideNav.addItem(
                new SideNavItem(I18n.t("nav.epg"), EpgOverviewView.class, VaadinIcon.TABLE.create()),
                new SideNavItem(I18n.t("nav.timer"), TimerGridView.class, VaadinIcon.DASHBOARD.create()),
                new SideNavItem(I18n.t("nav.searchtimer"), SearchTimerGridView.class, VaadinIcon.SEARCH.create()),
                new SideNavItem(I18n.t("nav.switchtimer"), SwitchTimerGridView.class, VaadinIcon.EXCHANGE.create()),
                new SideNavItem(I18n.t("nav.channelmapping"), ChannelMappingGridView.class, VaadinIcon.LIST.create()),
                new SideNavItem(I18n.t("nav.duplicates"), TimerDuplicateDoneGridView.class, VaadinIcon.COPY.create()),
                new SideNavItem(I18n.t("nav.vdrs"), VdrGridView.class, VaadinIcon.SERVER.create()),
                new SideNavItem(I18n.t("nav.jobs"), JobsView.class, VaadinIcon.DOWNLOAD_ALT.create()),
                new SideNavItem(I18n.t("nav.export"), ExportView.class, VaadinIcon.DOWNLOAD.create()),
                new SideNavItem(I18n.t("nav.diagnosis"), DiagnosisView.class, VaadinIcon.BUG.create()));
        return sideNav;
    }

    public HorizontalLayout getNavigation() {
        return navigation;
    }

    public void addToSecondRow(Component... components) {
        navigationSecondRow.add(components);
        navigationSecondRow.setVisible(true);
    }

    // beim Verlassen einer Ansicht: ihre Bedienelemente aus beiden Header-Zeilen entfernen
    public void clearNavigation() {
        navigation.removeAll();
        navigationSecondRow.removeAll();
        navigationSecondRow.setVisible(false);
    }
}
