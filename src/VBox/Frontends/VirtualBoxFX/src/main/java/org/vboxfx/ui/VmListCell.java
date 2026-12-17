package org.vboxfx.ui;

import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import atlantafx.base.theme.Styles;

import org.vboxfx.model.VmItem;

/** One row of the VM list: a state dot, the name, and "state · group" underneath. */
final class VmListCell extends ListCell<VmItem>
{
    private final Region dot = new Region();
    private final Label name = new Label();
    private final Label detail = new Label();
    private final HBox root;

    VmListCell()
    {
        dot.getStyleClass().add("state-dot");
        name.getStyleClass().add(Styles.TEXT_BOLD);
        detail.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        root = new HBox(dot, new VBox(2, name, detail));
        root.getStyleClass().add("vm-cell");
    }

    @Override
    protected void updateItem(VmItem item, boolean empty)
    {
        super.updateItem(item, empty);
        if (empty || item == null)
        {
            setGraphic(null);
            return;
        }
        name.setText(item.nameProperty().get());
        String group = item.groupLabel();
        detail.setText(item.stateProperty().get().label() + (group.isEmpty() ? "" : "  ·  " + group));
        dot.getStyleClass().setAll("state-dot", item.stateProperty().get().kind().name().toLowerCase());
        setGraphic(root);
    }
}
