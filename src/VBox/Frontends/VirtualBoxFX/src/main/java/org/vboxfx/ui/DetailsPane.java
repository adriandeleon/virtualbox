package org.vboxfx.ui;

import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.theme.Styles;

import org.vboxfx.model.VmItem;

/** Right-hand pane: read-only details of the selected machine, kept live via its properties. */
final class DetailsPane extends StackPane
{
    private final InvalidationListener rebuild = o -> rebuild();
    private VmItem current;
    private MachineTree.GroupNode group;

    DetailsPane()
    {
        getStyleClass().add("details-pane");
        show(null);
    }

    void showGroup(MachineTree.GroupNode node)
    {
        show(null);
        group = node;
        rebuild();
    }

    void show(VmItem item)
    {
        group = null;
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
        i.revisionProperty().addListener(rebuild);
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
        i.revisionProperty().removeListener(rebuild);
    }

    private void rebuild()
    {
        if (current == null && group != null)
        {
            Label title = new Label(group.name(), Icons.of(Material2OutlinedAL.FOLDER_OPEN, 36));
            title.getStyleClass().addAll(Styles.TITLE_2, "details-title");
            title.setGraphicTextGap(12);
            Label count = new Label(group.machineCount() == 1 ? "1 virtual machine"
                                                              : group.machineCount() + " virtual machines");
            count.getStyleClass().add(Styles.TEXT_MUTED);
            Label path = new Label("Group " + group.path());
            path.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            VBox box = new VBox(8, title, count, path);
            box.setPadding(new Insets(24));
            getChildren().setAll(box);
            StackPane.setAlignment(box, javafx.geometry.Pos.TOP_LEFT);
            return;
        }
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
        /* Big OS icon beside the name and state, like the Qt details header. */
        HBox header = new HBox(16, Icons.os(current.osTypeIdProperty().get(), 56), new VBox(6, title, state));
        header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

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
            addRow(grid, row++, Material2OutlinedAL.ERROR_OUTLINE, "Error", current.accessErrorProperty().get());
        }
        else
        {
            addRow(grid, row++, Material2OutlinedAL.COMPUTER, "Guest OS", current.osTypeIdProperty().get());
            addRow(grid, row++, Material2OutlinedMZ.MEMORY, "Memory",
                   MachineTree.formatMemory(current.memoryMbProperty().get()));
            addRow(grid, row++, Material2OutlinedAL.DEVELOPER_BOARD, "Processors",
                   Long.toString(current.cpuCountProperty().get()));
            String groups = current.groupLabel();
            addRow(grid, row++, Material2OutlinedAL.FOLDER, "Group", groups.isEmpty() ? "—" : groups);
            boolean locked = "Locked".equals(current.sessionStateProperty().get());
            addRow(grid, row++, locked ? Material2OutlinedAL.LOCK : Material2OutlinedAL.LOCK_OPEN, "Session",
                   current.sessionStateProperty().get());
            long snaps = current.snapshotCountProperty().get();
            addRow(grid, row++, Material2OutlinedMZ.PHOTO_CAMERA, "Snapshots", snaps == 0 ? "None"
                   : snaps + " (current: " + current.currentSnapshotNameProperty().get() + ")");
            String desc = current.descriptionProperty().get();
            if (desc != null && !desc.isBlank())
                addRow(grid, row++, Material2OutlinedAL.DESCRIPTION, "Description", desc);
        }
        addRow(grid, row++, Material2OutlinedAL.INSERT_DRIVE_FILE, "Settings file",
               current.settingsFileProperty().get());
        addRow(grid, row, Material2OutlinedAL.FINGERPRINT, "UUID", current.id());

        VBox box = new VBox(18, header, grid);
        box.setPadding(new Insets(24));
        box.setFillWidth(true);
        getChildren().setAll(box);
        StackPane.setAlignment(box, javafx.geometry.Pos.TOP_LEFT);
    }

    private static void addRow(GridPane grid, int row, Ikon icon, String key, String value)
    {
        Label k = new Label(key, Icons.of(icon));
        k.setGraphicTextGap(8);
        k.getStyleClass().addAll(Styles.TEXT_MUTED, "detail-key");
        Label v = new Label(value == null ? "" : value);
        v.setWrapText(true);
        grid.addRow(row, k, v);
    }
}
