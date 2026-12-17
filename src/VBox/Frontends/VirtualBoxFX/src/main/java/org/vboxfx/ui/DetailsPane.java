package org.vboxfx.ui;

import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import atlantafx.base.theme.Styles;

import org.vboxfx.model.VmItem;

/** Right-hand pane: read-only details of the selected machine, kept live via its properties. */
final class DetailsPane extends StackPane
{
    private final InvalidationListener rebuild = o -> rebuild();
    private VmItem current;

    DetailsPane()
    {
        getStyleClass().add("details-pane");
        show(null);
    }

    void show(VmItem item)
    {
        if (current != null)
            unwatch(current);
        current = item;
        if (current != null)
            watch(current);
        rebuild();
    }

    private void watch(VmItem i)
    {
        i.nameProperty().addListener(rebuild);
        i.stateProperty().addListener(rebuild);
        i.sessionStateProperty().addListener(rebuild);
        i.osTypeIdProperty().addListener(rebuild);
        i.memoryMbProperty().addListener(rebuild);
        i.cpuCountProperty().addListener(rebuild);
        i.groupsProperty().addListener(rebuild);
        i.descriptionProperty().addListener(rebuild);
    }

    private void unwatch(VmItem i)
    {
        i.nameProperty().removeListener(rebuild);
        i.stateProperty().removeListener(rebuild);
        i.sessionStateProperty().removeListener(rebuild);
        i.osTypeIdProperty().removeListener(rebuild);
        i.memoryMbProperty().removeListener(rebuild);
        i.cpuCountProperty().removeListener(rebuild);
        i.groupsProperty().removeListener(rebuild);
        i.descriptionProperty().removeListener(rebuild);
    }

    private void rebuild()
    {
        if (current == null)
        {
            Label hint = new Label("Select a virtual machine");
            hint.getStyleClass().addAll(Styles.TITLE_4, Styles.TEXT_MUTED);
            getChildren().setAll(hint);
            return;
        }

        Label title = new Label(current.nameProperty().get());
        title.getStyleClass().add(Styles.TITLE_2);

        Label state = new Label(current.stateProperty().get().label());
        state.getStyleClass().addAll("state-chip", current.stateProperty().get().kind().name().toLowerCase());

        GridPane grid = new GridPane();
        grid.setHgap(24);
        grid.setVgap(10);
        ColumnConstraints keys = new ColumnConstraints();
        keys.setMinWidth(120);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().setAll(keys, values);

        int row = 0;
        if (!current.accessibleProperty().get())
        {
            addRow(grid, row++, "Error", current.accessErrorProperty().get());
        }
        else
        {
            addRow(grid, row++, "Guest OS", current.osTypeIdProperty().get());
            addRow(grid, row++, "Memory", current.memoryMbProperty().get() + " MB");
            addRow(grid, row++, "Processors", Long.toString(current.cpuCountProperty().get()));
            String groups = current.groupLabel();
            addRow(grid, row++, "Group", groups.isEmpty() ? "—" : groups);
            addRow(grid, row++, "Session", current.sessionStateProperty().get());
            String desc = current.descriptionProperty().get();
            if (desc != null && !desc.isBlank())
                addRow(grid, row++, "Description", desc);
        }
        addRow(grid, row++, "Settings file", current.settingsFileProperty().get());
        addRow(grid, row, "UUID", current.id());

        VBox box = new VBox(12, title, state, grid);
        box.setPadding(new Insets(24));
        box.setFillWidth(true);
        getChildren().setAll(box);
        StackPane.setAlignment(box, javafx.geometry.Pos.TOP_LEFT);
    }

    private static void addRow(GridPane grid, int row, String key, String value)
    {
        Label k = new Label(key);
        k.getStyleClass().add(Styles.TEXT_MUTED);
        Label v = new Label(value == null ? "" : value);
        v.setWrapText(true);
        grid.addRow(row, k, v);
    }
}
