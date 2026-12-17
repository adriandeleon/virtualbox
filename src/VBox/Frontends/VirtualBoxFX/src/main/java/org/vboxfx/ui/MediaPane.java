package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableCell;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import atlantafx.base.theme.Styles;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;
import org.vboxfx.api.MediaList;
import org.vboxfx.api.MediumInfo;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.ToolsCheck;

/**
 * The Media tab: registered hard disks, optical and floppy images, like the
 * Qt Virtual Media Manager. Differencing disks made by snapshots are shown
 * under their parent. A medium can be removed only once nothing uses it;
 * Release detaches it from the current state of every machine first.
 */
final class MediaPane extends ToolsWindow.ToolPane
{
    private static final long MB = 1024L * 1024;
    private static final long GB = 1024 * MB;

    private enum Kind
    {
        HARD_DISK("HardDisk", "Hard Disks", Material2OutlinedMZ.STORAGE, "Disk images", "*.vdi", "*.vmdk", "*.vhd",
                  "*.vhdx", "*.hdd", "*.qed", "*.qcow", "*.qcow2"),
        OPTICAL("DVD", "Optical Disks", Material2OutlinedAL.ALBUM, "Optical disk images", "*.iso", "*.dmg", "*.cdr"),
        FLOPPY("Floppy", "Floppy Disks", Material2OutlinedMZ.SAVE, "Floppy images", "*.img", "*.ima", "*.dsk", "*.flp",
               "*.vfd");

        final String deviceType;
        final String title;
        final Ikon icon;
        final FileChooser.ExtensionFilter filter;

        Kind(String deviceType, String title, Ikon icon, String filterName, String... patterns)
        {
            this.deviceType = deviceType;
            this.title = title;
            this.icon = icon;
            this.filter = new FileChooser.ExtensionFilter(filterName, patterns);
        }
    }

    private final VBoxClient client;
    private final ToolsWindow.Runner runner;
    private MediaList media = new MediaList(List.of(), List.of(), List.of());
    private Kind kind = Kind.HARD_DISK;

    private final ToggleGroup kinds = new ToggleGroup();
    private final TreeTableView<MediumInfo> table = new TreeTableView<>();
    private final TreeTableColumn<MediumInfo, String> sizeColumn = column("Virtual Size", 110,
                                                                          m -> size(m.logicalSize()));
    private final TreeTableColumn<MediumInfo, String> actualColumn = column("Actual Size", 110, m -> size(m.size()));
    private final GridPane details = ToolsWindow.grid();

    private final Button addBtn = button("Add…", Material2OutlinedAL.ADD, this::add);
    private final Button createBtn = button("Create…", Material2OutlinedMZ.NOTE_ADD, this::create);
    private final Button resizeBtn = button("Resize…", Material2OutlinedMZ.OPEN_IN_FULL, this::resize);
    private final Button releaseBtn = button("Release…", Material2OutlinedAL.LINK_OFF, this::release);
    private final Button removeBtn = button("Remove…", Material2OutlinedAL.DELETE, this::remove);

    MediaPane(VBoxClient client, ToolsWindow.Runner runner)
    {
        this.client = client;
        this.runner = runner;

        HBox kindBox = new HBox();
        Kind[] all = Kind.values();
        for (int i = 0; i < all.length; i++)
        {
            Kind k = all[i];
            ToggleButton t = new ToggleButton(k.title, Icons.of(k.icon));
            t.setUserData(k);
            t.setToggleGroup(kinds);
            t.getStyleClass().add(i == 0 ? Styles.LEFT_PILL : i == all.length - 1 ? Styles.RIGHT_PILL
                                                                                 : Styles.CENTER_PILL);
            kindBox.getChildren().add(t);
        }
        kinds.selectToggle(kinds.getToggles().getFirst());
        kinds.selectedToggleProperty().addListener((o, was, now) ->
        {
            if (now == null)
            {
                kinds.selectToggle(was); /* Pills always keep one selected. */
                return;
            }
            kind = (Kind) now.getUserData();
            show(null);
        });
        Button refreshBtn = button("Refresh", Material2OutlinedMZ.REFRESH, this::refresh);
        HBox kindRow = new HBox(kindBox);
        kindRow.setPadding(new Insets(0, 12, 10, 12));
        setTop(new VBox(ToolsWindow.toolbar(addBtn, createBtn, resizeBtn, releaseBtn, removeBtn, null, refreshBtn),
                        kindRow));

        TreeTableColumn<MediumInfo, MediumInfo> name = new TreeTableColumn<>("Name");
        name.setPrefWidth(280);
        name.setCellValueFactory(cd -> new ReadOnlyObjectWrapper<>(cd.getValue().getValue()));
        name.setCellFactory(c -> new TreeTableCell<>()
        {
            @Override
            protected void updateItem(MediumInfo m, boolean empty)
            {
                super.updateItem(m, empty);
                setText(empty || m == null ? null : m.name());
                setGraphic(empty || m == null ? null
                           : Icons.of(inaccessible(m) ? Material2OutlinedMZ.WARNING : kind.icon));
            }
        });
        table.getColumns().add(name);
        table.getColumns().add(sizeColumn);
        table.getColumns().add(actualColumn);
        table.getColumns().add(column("Attached To", 300, m -> m.attachedTo().isEmpty()
                                                              ? "—" : String.join(", ", m.attachedTo())));
        table.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setShowRoot(false);
        table.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> updateDetails());

        details.setPadding(new Insets(12));
        SplitPane split = new SplitPane(table, details);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.68);
        setMargin(split, new Insets(0, 12, 12, 12));
        setCenter(split);
        updateDetails();
    }

    @Override
    CompletableFuture<Void> refresh()
    {
        String selected = selected().map(MediumInfo::id).orElse(null);
        table.setPlaceholder(SettingsDialog.muted("Reading…"));
        return ToolsWindow.onFx(client.media(), (list, t) ->
        {
            if (t != null)
            {
                media = new MediaList(List.of(), List.of(), List.of());
                show(null);
                Label l = ToolsWindow.problem("Could not read the media: " + ManagerView.describe(t));
                table.setPlaceholder(l);
                return;
            }
            media = list;
            show(selected);
        });
    }

    /** Shows the current kind's media, selecting the one with id if it is there. */
    private void show(String id)
    {
        for (var toggle : kinds.getToggles())
        {
            Kind k = (Kind) toggle.getUserData();
            ((ToggleButton) toggle).setText(k.title + " (" + list(k).size() + ")");
        }
        boolean disks = kind == Kind.HARD_DISK;
        sizeColumn.setText(disks ? "Virtual Size" : "Size");
        actualColumn.setVisible(disks);
        table.setPlaceholder(SettingsDialog.muted(disks ? "No hard disks. Create one, or add an existing disk file."
                                                        : "None registered. Add an image file to use it in machines."));
        TreeItem<MediumInfo> root = new TreeItem<>();
        TreeItem<MediumInfo> select = null;
        for (MediumInfo m : list(kind))
        {
            TreeItem<MediumInfo> item = item(m);
            root.getChildren().add(item);
            select = select != null ? select : find(item, id);
        }
        table.setRoot(root);
        if (select != null)
            table.getSelectionModel().select(select);
        else if (!root.getChildren().isEmpty())
            table.getSelectionModel().select(0);
        updateDetails();
    }

    private List<MediumInfo> list(Kind k)
    {
        return switch (k)
        {
            case HARD_DISK -> media.hardDisks();
            case OPTICAL -> media.opticalDisks();
            case FLOPPY -> media.floppyDisks();
        };
    }

    private static TreeItem<MediumInfo> item(MediumInfo m)
    {
        TreeItem<MediumInfo> item = new TreeItem<>(m);
        for (MediumInfo c : m.children())
            item.getChildren().add(item(c));
        item.setExpanded(true);
        return item;
    }

    private static TreeItem<MediumInfo> find(TreeItem<MediumInfo> item, String id)
    {
        if (id == null)
            return null;
        if (item.getValue().id().equals(id))
            return item;
        for (TreeItem<MediumInfo> c : item.getChildren())
        {
            TreeItem<MediumInfo> found = find(c, id);
            if (found != null)
                return found;
        }
        return null;
    }

    private Optional<MediumInfo> selected()
    {
        TreeItem<MediumInfo> item = table.getSelectionModel().getSelectedItem();
        return Optional.ofNullable(item == null ? null : item.getValue());
    }

    private void updateDetails()
    {
        Optional<MediumInfo> sel = selected();
        boolean disks = kind == Kind.HARD_DISK;
        createBtn.setDisable(!disks);
        resizeBtn.setDisable(!(disks && sel.isPresent() && !inaccessible(sel.get())));
        releaseBtn.setDisable(!(sel.isPresent() && sel.get().attachedNow()));
        removeBtn.setDisable(!(sel.isPresent() && !sel.get().inUse()));

        details.getChildren().clear();
        if (sel.isEmpty())
            return;
        MediumInfo m = sel.get();
        int row = 0;
        ToolsWindow.row(details, row++, "Location", value(m.location()));
        String type = m.type() + " · " + m.format() + (m.readOnly() ? " · read-only" : "");
        ToolsWindow.row(details, row++, "Type", value(type));
        ToolsWindow.row(details, row++, "Attached to", value(m.attachedTo().isEmpty()
                                                             ? "Not attached" : String.join(", ", m.attachedTo())));
        ToolsWindow.row(details, row++, "UUID", value(m.id()));
        if (!m.lastError().isEmpty())
            ToolsWindow.row(details, row, "Error", ToolsWindow.problem(m.lastError()));
    }

    /** A value that can be selected and copied. */
    private static TextField value(String text)
    {
        TextField f = new TextField(text);
        f.setEditable(false);
        f.getStyleClass().add("tools-value");
        return f;
    }

    /* ------------------------------------------------------------------ */
    /* Actions                                                            */
    /* ------------------------------------------------------------------ */

    private void add()
    {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Add " + kind.title);
        chooser.getExtensionFilters().addAll(kind.filter, new FileChooser.ExtensionFilter("All files", "*"));
        chooser.setInitialDirectory(initialFolder());
        File file = chooser.showOpenDialog(window());
        if (file != null)
            after(runner.run("Adding " + file.getName(), p -> client.addMedium(file.getPath(), kind.deviceType)));
    }

    /** What the Create Hard Disk dialog gives back. */
    record NewDisk(String path, long bytes, boolean fixed) {}

    private void create()
    {
        createDialog().showAndWait()
                      .ifPresent(d -> after(runner.run("Creating " + new File(d.path()).getName(),
                                                       p -> client.createDisk(d.path(), d.bytes(), d.fixed(), p))));
    }

    Dialog<NewDisk> createDialog()
    {
        TextField path = new TextField(freeName(initialFolder()).getPath());
        Button browse = new Button("Browse…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        browse.setOnAction(e ->
        {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("New Hard Disk");
            chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("VirtualBox (VDI)", "*.vdi"),
                                                 new FileChooser.ExtensionFilter("VMware (VMDK)", "*.vmdk"),
                                                 new FileChooser.ExtensionFilter("Hyper-V (VHD)", "*.vhd"));
            File current = new File(path.getText());
            if (current.getParentFile() != null && current.getParentFile().isDirectory())
                chooser.setInitialDirectory(current.getParentFile());
            chooser.setInitialFileName(current.getName());
            File f = chooser.showSaveDialog(window());
            if (f != null)
                path.setText(f.getPath());
        });
        HBox.setHgrow(path, Priority.ALWAYS);
        Spinner<Integer> size = SettingsDialog.intSpinner(1, 64 * 1024, 20, 1);
        CheckBox fixed = new CheckBox("Pre-allocate the full size");
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "File", new HBox(8, path, browse));
        ToolsWindow.row(g, 1, "Size", new HBox(10, size, SettingsDialog.muted("GB")));
        ToolsWindow.row(g, 2, "", new VBox(4, fixed, ToolsWindow.note(
                "Pre-allocated disks take longer to create and use their full size at once.")));
        ToolsWindow.row(g, 3, "", ToolsWindow.note(
                "The format follows the extension: .vdi (VirtualBox), .vmdk (VMware), .vhd (Hyper-V)."));
        return ToolsWindow.form(window(), "Create Hard Disk", Material2OutlinedMZ.NOTE_ADD, "Create", g,
                                () -> ToolsCheck.newDisk(path.getText(), size.getValue() * 1024L,
                                                         exists(path.getText())),
                                () -> new NewDisk(path.getText().strip(), size.getValue() * GB, fixed.isSelected()),
                                path.textProperty(), size.valueProperty());
    }

    private void resize()
    {
        MediumInfo m = selected().orElseThrow();
        Spinner<Integer> size = SettingsDialog.intSpinner(1, 64 * 1024, m.logicalSize() / GB + 1, 1);
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Disk", new Label(m.name()));
        ToolsWindow.row(g, 1, "Now", new Label(size(m.logicalSize())));
        ToolsWindow.row(g, 2, "New size", new HBox(10, size, SettingsDialog.muted("GB")));
        ToolsWindow.row(g, 3, "", ToolsWindow.note(
                "Disks only grow. The guest sees the new space as unpartitioned; extend its partition "
                + "from inside the guest."));
        ToolsWindow.form(window(), "Resize Hard Disk", Material2OutlinedMZ.OPEN_IN_FULL, "Resize", g,
                         () -> ToolsCheck.resize(m.logicalSize(), size.getValue() * GB),
                         () -> size.getValue() * GB, size.valueProperty())
                   .showAndWait()
                   .ifPresent(bytes -> after(runner.run("Resizing " + m.name() + " to " + size(bytes),
                                                        p -> client.resizeMedium(m.id(), bytes, p))));
    }

    private void release()
    {
        MediumInfo m = selected().orElseThrow();
        List<String> now = m.attachedTo().stream().filter(n -> !n.endsWith(" (snapshot)")).toList();
        String how = kind == Kind.HARD_DISK ? "detached from" : "ejected from";
        if (ToolsWindow.confirm(window(), Material2OutlinedAL.LINK_OFF, "Release", "Release " + m.name() + "?",
                                "It will be " + how + " " + String.join(", ", now) + ". "
                                + "Snapshots that use it keep it.", "Release"))
            after(runner.run("Releasing " + m.name(), p -> client.releaseMedium(m.id(), m.deviceType())));
    }

    private void remove()
    {
        MediumInfo m = selected().orElseThrow();
        if (kind != Kind.HARD_DISK)
        {
            if (ToolsWindow.confirm(window(), Material2OutlinedAL.DELETE, "Remove", "Remove " + m.name() + "?",
                                    "It is taken off the list. The file stays where it is:\n" + m.location(),
                                    "Remove"))
                after(runner.run("Removing " + m.name(), p -> client.removeMedium(m.id(), m.deviceType(), false, p)));
            return;
        }
        ButtonType delete = new ButtonType("Delete File", ButtonBar.ButtonData.OTHER);
        ButtonType keep = new ButtonType("Keep File", ButtonBar.ButtonData.OK_DONE);
        Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                            "Remove it from the list only, or delete its file too? Deleting cannot be undone.\n"
                            + m.location(), delete, keep, ButtonType.CANCEL);
        a.initOwner(window());
        a.setTitle("Remove");
        a.setHeaderText("Remove " + m.name() + "?");
        a.setGraphic(Icons.of(Material2OutlinedAL.DELETE_FOREVER, 40));
        a.getDialogPane().lookupButton(delete).getStyleClass().add(Styles.DANGER);
        a.showAndWait().filter(b -> b != ButtonType.CANCEL).ifPresent(b ->
        {
            boolean deleteFile = b == delete;
            after(runner.run((deleteFile ? "Deleting " : "Removing ") + m.name(),
                             p -> client.removeMedium(m.id(), m.deviceType(), deleteFile, p)));
        });
    }

    /** Reads the list again once an operation ends, whether it worked or not. */
    private void after(CompletableFuture<?> operation)
    {
        operation.whenComplete((v, t) -> Platform.runLater(this::refresh));
    }

    private File initialFolder()
    {
        File folder = selected().map(m -> new File(m.location()).getParentFile()).orElse(null);
        return folder != null && folder.isDirectory() ? folder : new File(System.getProperty("user.home"));
    }

    private static File freeName(File folder)
    {
        File f = new File(folder, "NewDisk.vdi");
        for (int i = 2; f.exists(); i++)
            f = new File(folder, "NewDisk-" + i + ".vdi");
        return f;
    }

    private static boolean exists(String path)
    {
        try
        {
            return !path.isBlank() && Files.exists(Path.of(path.strip()));
        }
        catch (InvalidPathException e)
        {
            return false;
        }
    }

    private static boolean inaccessible(MediumInfo m)
    {
        return m.state().equals("Inaccessible");
    }

    private Window window()
    {
        return getScene().getWindow();
    }

    /** Sizes as the Qt GUI shows them: 2.00 GB, 512.00 MB. */
    static String size(long bytes)
    {
        String[] units = { "B", "KB", "MB", "GB", "TB" };
        double v = bytes;
        int u = 0;
        while (v >= 1024 && u < units.length - 1)
        {
            v /= 1024;
            u++;
        }
        return u == 0 ? bytes + " B" : String.format(Locale.ROOT, "%.2f %s", v, units[u]);
    }

    private static Button button(String text, Ikon icon, Runnable action)
    {
        Button b = new Button(text, Icons.of(icon));
        b.getStyleClass().add(Styles.FLAT);
        b.setOnAction(e -> action.run());
        return b;
    }

    private static TreeTableColumn<MediumInfo, String> column(String title, double width,
                                                              java.util.function.Function<MediumInfo, String> value)
    {
        TreeTableColumn<MediumInfo, String> c = new TreeTableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(cd -> new ReadOnlyStringWrapper(value.apply(cd.getValue().getValue())));
        return c;
    }
}
