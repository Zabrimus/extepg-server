package extepg.gui;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import extepg.model.XmltvChannelModel;

import java.util.ArrayList;
import java.util.List;

public class NumberSelectWithTextField extends HorizontalLayout {

    private final Select<Integer> numberSelect = new Select<>();
    private final TextField textField = new TextField();
    private final Button button = new Button(new Icon(VaadinIcon.MINUS));
    private final XmltvChannelModel xmltvChannelModel;

    public NumberSelectWithTextField(int maxCount, XmltvChannelModel xmltvChannelModel) {
        this.xmltvChannelModel = xmltvChannelModel;

        List<Integer> numbers = new ArrayList<>();
        for (int i = 1; i <= maxCount; i++) {
            numbers.add(i);
        }

        ComponentEventListener<ClickEvent<Button>> test;

        numberSelect.setItems(numbers);
        numberSelect.setSizeUndefined();
        numberSelect.setWidth("4em");
        numberSelect.setValue(xmltvChannelModel.getMerge());

        numberSelect.addValueChangeListener(event -> {
            xmltvChannelModel.setMerge(event.getValue());
        });

        textField.setReadOnly(true);
        textField.setValue(xmltvChannelModel.getDisplayName() + " (" + xmltvChannelModel.getSource() + " / " + xmltvChannelModel.getExtId() + ")");
        textField.setSizeFull();

        setSizeFull();

        add(numberSelect, textField, button);
    }

    public Select<Integer> getNumberSelect() {
        return numberSelect;
    }

    public TextField getTextField() {
        return textField;
    }

    public void setNumberSelectValue(Integer numberValue) {
        numberSelect.setValue(numberValue);
    }

    public void setTextFieldValue(String textValue) {
        textField.setValue(textValue);
    }

    public Integer getNumberSelectedValue() {
        return numberSelect.getValue();
    }

    public XmltvChannelModel getXmltvChannelModel() {
        return xmltvChannelModel;
    }

    public void setEventListener(ComponentEventListener<ClickEvent<Button>> clicker) {
        button.addClickListener(clicker);
    }
}