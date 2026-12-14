package extepg.gui;

import com.vaadin.flow.component.combobox.ComboBox;
import extepg.dao.GuiDao;

import java.util.List;
import java.util.function.Consumer;

/**
 * Auswahl eines VDR als Filter für die Timer- und Suchtimerliste. Leer bedeutet: alle VDRs.
 */
final class VdrFilter {

    private VdrFilter() {
    }

    static ComboBox<String> create(GuiDao dao, String current, Consumer<String> onChange) {
        ComboBox<String> box = new ComboBox<>();
        box.setItems(vdrs(dao, current));
        box.setPlaceholder(I18n.t("filter.vdr.all"));
        box.setTooltipText(I18n.t("filter.vdr.tip"));
        box.setClearButtonVisible(true);
        box.setWidth("14em");
        // Auswahlliste breiter als das Feld, damit lange VDR-Namen nicht umbrechen
        box.setOverlayWidth("22em");
        // im vollen Header nicht zusammenschieben lassen
        box.getStyle().set("flex-shrink", "0");
        box.setValue(current);
        box.addValueChangeListener(e -> onChange.accept(e.getValue()));

        return box;
    }

    private static List<String> vdrs(GuiDao dao, String current) {
        List<String> vdrs;
        try {
            vdrs = dao.getVdrs();
        } catch (IllegalStateException e) {
            vdrs = List.of();
        }

        // gewählter VDR bleibt auswählbar, auch wenn er (gerade) nicht mehr in der Liste ist
        if (current != null && !vdrs.contains(current)) {
            vdrs = new java.util.ArrayList<>(vdrs);
            vdrs.add(current);
        }

        return vdrs;
    }
}
