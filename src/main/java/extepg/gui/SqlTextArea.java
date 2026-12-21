package extepg.gui;

import com.vaadin.flow.component.AbstractSinglePropertyField;
import com.vaadin.flow.component.Tag;

/**
 * Einfaches HTML-{@code <textarea>} für SQL. Die Vaadin-TextArea ist nicht im Frontend-Bundle, dieses Element braucht
 * kein JavaScript. Der Wert wird beim Verlassen des Feldes (change) zum Server übertragen.
 */
@Tag("textarea")
class SqlTextArea extends AbstractSinglePropertyField<SqlTextArea, String> {

    SqlTextArea() {
        super("value", "", false);
        setSynchronizedEvent("change");
        getElement().setAttribute("spellcheck", "false");
        getElement().setAttribute("rows", "10");
        getStyle().set("width", "100%")
                .set("box-sizing", "border-box")
                .set("font-family", "monospace")
                .set("font-size", "0.875rem")
                .set("resize", "vertical")
                .set("padding", "0.5rem")
                .set("border-radius", "var(--vaadin-radius-m, 6px)")
                .set("border", "1px solid var(--vaadin-border-color, #ccc)")
                .set("background", "var(--vaadin-background-color, transparent)")
                .set("color", "inherit");
    }

    void setPlaceholder(String placeholder) {
        getElement().setAttribute("placeholder", placeholder);
    }
}
