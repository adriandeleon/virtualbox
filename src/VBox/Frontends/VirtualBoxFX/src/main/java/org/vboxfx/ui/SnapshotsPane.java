package org.vboxfx.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToolBar;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.SnapshotInfo;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.VmItem;

/** The selected machine's snapshot tree, with Take / Restore / Delete. */
final class SnapshotsPane extends BorderPane
{
    /** Operations are run by the manager so they show up in the Activity panel. */
    interface Actions
    {
        void take(VmItem vm);
        void restore(VmItem vm, SnapshotInfo snapshot);
        void delete(VmItem vm, SnapshotInfo snapshot);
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
        tree.getSelectionModel().selectedItemProperty().subscribe(i -> updateActions());

        takeBtn.setGraphic(Icons.of(Material2OutlinedAL.ADD_A_PHOTO));
        restoreBtn.setGraphic(Icons.of(Material2OutlinedMZ.SETTINGS_BACKUP_RESTORE));
        deleteBtn.setGraphic(Icons.of(Material2OutlinedAL.DELETE));
        takeBtn.setOnAction(e -> handler.take(current));
        restoreBtn.setOnAction(e -> handler.restore(current, selectedSnapshot()));
        deleteBtn.setOnAction(e -> handler.delete(current, selectedSnapshot()));
        deleteBtn.getStyleClass().add(Styles.DANGER);
        for (Button b : new Button[] { takeBtn, restoreBtn, deleteBtn })
            b.getStyleClass().add(Styles.FLAT);

        setTop(new ToolBar(takeBtn, restoreBtn, deleteBtn));
        setCenter(tree);
        updateActions();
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
    }

    private void reload()
    {
        int gen = ++generation;
        VmItem vm = current;
        if (vm == null || client.get() == null || !vm.accessibleProperty().get())
        {
            tree.setRoot(null);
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
}
