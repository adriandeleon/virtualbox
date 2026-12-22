package org.vboxfx.ui;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.SnapshotDetails;
import org.vboxfx.api.SnapshotInfo;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.SnapshotSummary;
import org.vboxfx.model.VmItem;

/**
 * The selected machine's snapshot tree, with Take / Restore / Delete /
 * Clone, and below it the selected snapshot's details as in the Qt GUI:
 * its name and description (editable), when it was taken, the screen saved
 * with it, and its settings with those that differ from now marked.
 */
final class SnapshotsPane extends BorderPane
{
    /** Operations are run by the manager so they show up in the Activity panel. */
    interface Actions
    {
        void take(VmItem vm);
        void restore(VmItem vm, SnapshotInfo snapshot);
        void delete(VmItem vm, SnapshotInfo snapshot);
        /** Clones the snapshot, or the current state when snapshot is null. */
        void clone(VmItem vm, SnapshotInfo snapshot);
        void edit(VmItem vm, SnapshotInfo snapshot, String name, String description);
    }

    /** The "Current State" row under the current snapshot, as in the Qt manager. */
    private record CurrentState(boolean modified, boolean hasSnapshots) {}

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                                                                   .withZone(ZoneId.systemDefault());

    private final Supplier<VBoxClient> client;
    private final Predicate<VmItem> busy;
    private final TreeView<Object> tree = new TreeView<>();
    private final Button takeBtn = new Button("Take…");
    private final Button restoreBtn = new Button("Restore");
    private final Button deleteBtn = new Button("Delete");
    private final Button cloneBtn = new Button("Clone…");
    /* Details */
    private final TextField name = new TextField();
    private final TextArea description = new TextArea();
    private final Label taken = SettingsDialog.muted("");
    private final Label nameProblem = ToolsWindow.problem("");
    private final Button apply = new Button("Apply");
    private final Button reset = new Button("Reset");
    private final ImageView screen = new ImageView();
    private final GridPane settings = new GridPane(14, 4);
    private final Label settingsNote = ToolsWindow.note("");
    private final javafx.scene.control.CheckBox showAll = new javafx.scene.control.CheckBox("Show all settings");
    private java.util.List<SnapshotSummary.Row> rows = java.util.List.of();
    private final VBox detailsBox;
    private final Label noDetails = ToolsWindow.note("Select a snapshot to see its details.");
    private final ScrollPane detailsScroll = new ScrollPane();
    /** The snapshot the details show, as last read. */
    private SnapshotInfo shown;
    private int detailsGeneration;
    private final InvalidationListener reload = o -> reload();
    private final InvalidationListener actions = o -> updateActions();
    private VmItem current;
    private int generation;

    SnapshotsPane(Supplier<VBoxClient> client, Predicate<VmItem> busy, Actions handler)
    {
        this.client = client;
        this.busy = busy;

        tree.setShowRoot(true);
        tree.setCellFactory(tv -> new SnapshotCell());
        tree.getSelectionModel().selectedItemProperty().subscribe(i ->
        {
            updateActions();
            showDetails(selectedSnapshot());
        });

        takeBtn.setGraphic(Icons.of(Material2OutlinedAL.ADD_A_PHOTO));
        restoreBtn.setGraphic(Icons.of(Material2OutlinedMZ.SETTINGS_BACKUP_RESTORE));
        deleteBtn.setGraphic(Icons.of(Material2OutlinedAL.DELETE));
        takeBtn.setOnAction(e -> handler.take(current));
        restoreBtn.setOnAction(e -> handler.restore(current, selectedSnapshot()));
        deleteBtn.setOnAction(e -> handler.delete(current, selectedSnapshot()));
        deleteBtn.getStyleClass().add(Styles.DANGER);
        cloneBtn.setGraphic(Icons.of(Material2OutlinedAL.CONTENT_COPY));
        cloneBtn.setOnAction(e -> handler.clone(current, selectedSnapshot()));
        for (Button b : new Button[] { takeBtn, restoreBtn, deleteBtn, cloneBtn })
            b.getStyleClass().add(Styles.FLAT);

        description.setPrefRowCount(2);
        description.setWrapText(true);
        description.setPromptText("No description");
        apply.getStyleClass().add(Styles.ACCENT);
        apply.setDefaultButton(false);
        apply.setOnAction(e -> handler.edit(current, shown, name.getText().strip(), description.getText()));
        reset.setOnAction(e ->
        {
            name.setText(shown.name());
            description.setText(shown.description());
        });
        name.textProperty().addListener(o -> updateDetailButtons());
        description.textProperty().addListener(o -> updateDetailButtons());
        screen.setPreserveRatio(true);
        screen.setFitWidth(320);

        GridPane form = ToolsWindow.grid();
        ToolsWindow.row(form, 0, "Name", name);
        ToolsWindow.row(form, 1, "Description", description);
        ToolsWindow.row(form, 2, "", nameProblem);
        HBox buttons = new HBox(8, taken, new javafx.scene.layout.Region(), reset, apply);
        HBox.setHgrow(buttons.getChildren().get(1), javafx.scene.layout.Priority.ALWAYS);
        buttons.setAlignment(Pos.CENTER_LEFT);
        ToolsWindow.row(form, 3, "", buttons);
        Label settingsTitle = new Label("Settings in this snapshot");
        settingsTitle.getStyleClass().add(Styles.TEXT_BOLD);
        showAll.selectedProperty().addListener(o -> showRows());
        HBox settingsHead = new HBox(12, settingsTitle, new javafx.scene.layout.Region(), showAll);
        HBox.setHgrow(settingsHead.getChildren().get(1), javafx.scene.layout.Priority.ALWAYS);
        detailsBox = new VBox(12, form, screen, new VBox(4, settingsHead, settingsNote), settings);
        detailsBox.setPadding(new Insets(12, 16, 12, 16));
        detailsScroll.setFitToWidth(true);
        noDetails.setPadding(new Insets(12, 16, 12, 16));

        SplitPane split = new SplitPane(tree, detailsScroll);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.45);
        SplitPane.setResizableWithParent(detailsScroll, true);

        setTop(new ToolBar(takeBtn, restoreBtn, deleteBtn, cloneBtn));
        setCenter(split);
        showDetails(null);
        updateActions();
    }

    /** The names of vm's snapshots, if this pane shows vm; empty otherwise. */
    java.util.List<String> names(VmItem vm)
    {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (vm == current && tree.getRoot() != null)
            collectNames(tree.getRoot(), out);
        return out;
    }

    private static void collectNames(TreeItem<Object> from, java.util.List<String> out)
    {
        if (from.getValue() instanceof SnapshotInfo s)
            out.add(s.name());
        for (TreeItem<Object> c : from.getChildren())
            collectNames(c, out);
    }

    /** The selected snapshot, or null (Current State or nothing). */
    SnapshotInfo selected()
    {
        return selectedSnapshot();
    }

    /** Selects the snapshot named name, for DevCapture; false if there is none. */
    boolean select(String snapshotName)
    {
        TreeItem<Object> item = tree.getRoot() == null ? null : findNamed(tree.getRoot(), snapshotName);
        if (item != null)
            tree.getSelectionModel().select(item);
        return item != null;
    }

    private static TreeItem<Object> findNamed(TreeItem<Object> from, String snapshotName)
    {
        if (from.getValue() instanceof SnapshotInfo s && s.name().equals(snapshotName))
            return from;
        for (TreeItem<Object> c : from.getChildren())
        {
            TreeItem<Object> hit = findNamed(c, snapshotName);
            if (hit != null)
                return hit;
        }
        return null;
    }

    /**
     * Shows a snapshot's details, or the hint when none is selected. The
     * tree is rebuilt after every event; what is being typed for the same
     * snapshot stays, unless it was saved meanwhile.
     */
    private void showDetails(SnapshotInfo s)
    {
        int gen = ++detailsGeneration;
        if (s == null || current == null || client.get() == null)
        {
            shown = null;
            detailsScroll.setContent(noDetails);
            updateDetailButtons();
            return;
        }
        boolean same = shown != null && shown.id().equals(s.id());
        if (!same || name.getText().strip().equals(shown.name()))
            name.setText(s.name());
        if (!same || description.getText().equals(shown.description()))
            description.setText(s.description());
        shown = s;
        String when = TIME.format(Instant.ofEpochMilli(s.timeStampMs()));
        taken.setText(s.online() ? "Taken " + when + ", while running" : "Taken " + when);
        if (!same)
        {
            screen.setImage(null);
            screen.setVisible(false);
            screen.setManaged(false);
            rows = java.util.List.of();
            settings.getChildren().clear();
            settingsNote.setText("Reading…");
        }
        detailsScroll.setContent(detailsBox);
        updateDetailButtons();

        VmItem vm = current;
        client.get().snapshotDetails(vm.id(), s.id()).whenCompleteAsync((d, t) ->
        {
            if (gen != detailsGeneration)
                return; /* Another snapshot or a newer read won. */
            if (t != null)
            {
                rows = java.util.List.of();
                settings.getChildren().clear();
                settingsNote.setText("Could not read this snapshot's settings: " + ManagerView.describe(t));
                return;
            }
            fill(d);
        }, Platform::runLater);
    }

    private void fill(SnapshotDetails d)
    {
        boolean hasScreen = d.screenshotPng() != null;
        screen.setImage(hasScreen ? new Image(new ByteArrayInputStream(d.screenshotPng())) : null);
        screen.setVisible(hasScreen);
        screen.setManaged(hasScreen);

        rows = SnapshotSummary.rows(d.then(), d.now(), d.baseDisks());
        showRows();
    }

    /**
     * The settings that differ from now (marked, with the current value as
     * a tooltip), or all of them with Show all settings.
     */
    private void showRows()
    {
        long changed = rows.stream().filter(SnapshotSummary.Row::changed).count();
        if (rows.isEmpty())
            return;
        settingsNote.setText(changed == 0 ? "The same as the machine's current settings."
                             : changed == 1 ? "One setting differs from the current one; hover it to see it now."
                             : changed + " settings differ from the current ones; hover one to see it now.");
        settings.getChildren().clear();
        String section = null;
        int r = 0;
        for (SnapshotSummary.Row row : rows)
        {
            if (!row.changed() && !showAll.isSelected())
                continue;
            if (!row.section().equals(section))
            {
                section = row.section();
                Label head = new Label(section);
                head.getStyleClass().add(Styles.TEXT_BOLD);
                if (r > 0)
                    head.setPadding(new Insets(8, 0, 0, 0));
                settings.add(head, 0, r++, 2, 1);
            }
            Label key = SettingsDialog.muted(row.label());
            Label value = new Label(row.then());
            if (row.changed())
            {
                value.getStyleClass().addAll(Styles.ACCENT, Styles.TEXT_BOLD);
                value.setText(row.then() + "  •");
                value.setTooltip(new Tooltip("Now: " + row.now()));
            }
            settings.addRow(r++, key, value);
        }
    }

    private void updateDetailButtons()
    {
        boolean edited = shown != null
                         && (!name.getText().strip().equals(shown.name())
                             || !description.getText().equals(shown.description()));
        String problem = shown == null ? null : SnapshotSummary.nameProblem(name.getText());
        nameProblem.setText(problem == null ? "" : problem);
        nameProblem.setVisible(problem != null);
        nameProblem.setManaged(problem != null);
        boolean usable = current != null && current.accessibleProperty().get() && !busy.test(current);
        apply.setDisable(!(edited && problem == null && usable));
        reset.setDisable(!edited);
        name.setDisable(!usable);
        description.setEditable(usable);
    }

    void show(VmItem vm)
    {
        if (current != null)
        {
            current.revisionProperty().removeListener(reload);
            current.stateProperty().removeListener(actions);
        }
        current = vm;
        if (current != null)
        {
            current.revisionProperty().addListener(reload);
            current.stateProperty().addListener(actions);
        }
        noDetails.setText(vm != null ? "Select a snapshot to see its details."
                                     : "Select a single machine to see its snapshots.");
        reload();
    }

    /** Re-evaluates which buttons apply, e.g. after an operation finished. */
    void updateActions()
    {
        boolean usable = current != null && current.accessibleProperty().get() && !busy.test(current);
        SnapshotInfo s = selectedSnapshot();
        takeBtn.setDisable(!usable);
        restoreBtn.setDisable(!(usable && s != null && !current.stateProperty().get().isOnline()));
        deleteBtn.setDisable(!(usable && s != null));
        /* The current state is cloned as Machine > Clone does; it needs no snapshot. */
        cloneBtn.setDisable(!(usable && tree.getSelectionModel().getSelectedItem() != null));
        updateDetailButtons();
    }

    private void reload()
    {
        int gen = ++generation;
        VmItem vm = current;
        if (vm == null || client.get() == null || !vm.accessibleProperty().get())
        {
            tree.setRoot(null);
            showDetails(null);
            updateActions();
            return;
        }
        String selectedId = selectedSnapshot() != null ? selectedSnapshot().id() : null;
        client.get().snapshots(vm.id()).thenAcceptAsync(root ->
        {
            if (gen != generation)
                return; /* A newer reload or another machine won. */
            CurrentState now = new CurrentState(vm.currentStateModifiedProperty().get(), root != null);
            TreeItem<Object> rootItem = root == null ? new TreeItem<>(now) : build(root, now);
            rootItem.setExpanded(true);
            tree.setRoot(rootItem);
            TreeItem<Object> reselect = selectedId != null ? find(rootItem, selectedId) : null;
            tree.getSelectionModel().select(reselect != null ? reselect : find(rootItem, null));
            updateActions();
        }, Platform::runLater);
    }

    private static TreeItem<Object> build(SnapshotInfo s, CurrentState now)
    {
        TreeItem<Object> item = new TreeItem<>(s);
        item.setExpanded(true);
        for (SnapshotInfo c : s.children())
            item.getChildren().add(build(c, now));
        if (s.current())
            item.getChildren().add(new TreeItem<>(now));
        return item;
    }

    /** Finds the snapshot with id, or the Current State row when id is null. */
    private static TreeItem<Object> find(TreeItem<Object> from, String id)
    {
        if (id == null ? from.getValue() instanceof CurrentState
                       : from.getValue() instanceof SnapshotInfo s && s.id().equals(id))
            return from;
        for (TreeItem<Object> c : from.getChildren())
        {
            TreeItem<Object> hit = find(c, id);
            if (hit != null)
                return hit;
        }
        return null;
    }

    private SnapshotInfo selectedSnapshot()
    {
        TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
        return item != null && item.getValue() instanceof SnapshotInfo s ? s : null;
    }

    private static final class SnapshotCell extends TreeCell<Object>
    {
        private final FontIcon icon = Icons.of(Material2OutlinedMZ.PHOTO_CAMERA);
        private final Label name = new Label();
        private final Label detail = new Label();
        private final VBox text = new VBox(1, name, detail);
        private final HBox box = new HBox(10, icon, text);

        SnapshotCell()
        {
            detail.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            box.setPadding(new Insets(3, 0, 3, 0));
            box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            icon.getStyleClass().add("snapshot-icon");
        }

        @Override
        protected void updateItem(Object value, boolean empty)
        {
            super.updateItem(value, empty);
            if (empty || value == null)
            {
                setGraphic(null);
                return;
            }
            name.getStyleClass().removeAll(Styles.TEXT_BOLD, Styles.TEXT_ITALIC);
            if (value instanceof SnapshotInfo s)
            {
                icon.setIconCode(s.online() ? Material2OutlinedMZ.PLAY_CIRCLE_OUTLINE : Material2OutlinedMZ.PHOTO_CAMERA);
                icon.getStyleClass().remove("current");
                name.setText(s.name());
                if (s.current())
                    name.getStyleClass().add(Styles.TEXT_BOLD);
                String when = TIME.format(Instant.ofEpochMilli(s.timeStampMs()));
                detail.setText(s.online() ? when + "  ·  taken while running" : when);
                setGraphic(box);
            }
            else
            {
                CurrentState cs = (CurrentState) value;
                icon.setIconCode(Material2OutlinedAL.LOCATION_ON);
                if (!icon.getStyleClass().contains("current"))
                    icon.getStyleClass().add("current");
                name.setText("Current State");
                name.getStyleClass().add(Styles.TEXT_ITALIC);
                detail.setText(!cs.hasSnapshots() ? "No snapshots yet"
                               : cs.modified() ? "Changed since the last snapshot" : "Same as the last snapshot");
                setGraphic(box);
            }
        }
    }

    /** The buttons Qt's Snapshot Pane keys work, by action ID, for PaneKeys. */
    java.util.Map<String, Button> keyedButtons()
    {
        return java.util.Map.of("TakeSnapshot", takeBtn, "DeleteSnapshot", deleteBtn, "RestoreSnapshot", restoreBtn,
                                "CloneSnapshot", cloneBtn);
    }
}
