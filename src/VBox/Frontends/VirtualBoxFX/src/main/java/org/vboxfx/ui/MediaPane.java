package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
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
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableCell;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import atlantafx.base.theme.Styles;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;
import org.vboxfx.api.MediaList;
import org.vboxfx.api.MediumInfo;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.DetailsSummary;
import org.vboxfx.model.ToolsCheck;

/**
 * The Media tab: registered hard disks, optical and floppy images, like the
 * Qt Virtual Media Manager. Differencing disks made by snapshots are shown
 * under their parent. A medium can be removed only once nothing uses it;
 * Release detaches it from the current state of every machine first. Any
 * medium can be copied (a disk to VDI, VMDK or VHD, also split into 2 GB
 * files or made bigger; an image byte for byte) and moved; disks can be
 * compacted (VDI and VHD) and resized. Any medium's type and description
 * are edited in the details.
 */
final class MediaPane extends ToolsWindow.ToolPane
{
    private static final long MB = 1024L * 1024;
    private static final long GB = 1024 * MB;

    /** MediumType names as the Qt GUI shows them. */
    private static final java.util.Map<String, String> TYPES = java.util.Map.of(
            "Normal", "Normal", "Immutable", "Immutable", "Writethrough", "Writethrough", "Shareable", "Shareable",
            "MultiAttach", "Multi-attach", "Readonly", "Read-only");
    private static final java.util.Map<String, String> TYPE_NOTES = java.util.Map.of(
            "Normal", "Snapshots record its changes.",
            "Immutable", "Changes are thrown away when the machine powers off.",
            "Writethrough", "Snapshots leave it out: changes are always kept.",
            "Shareable", "Several machines may use it at once.",
            "MultiAttach", "Several machines use it, each with its own changes.",
            "Readonly", "Machines can only read it.");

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
    private final Button copyBtn = button("Copy…", Material2OutlinedAL.CONTENT_COPY, this::copy);
    private final Button moveBtn = button("Move…", Material2OutlinedMZ.MOVE_TO_INBOX, this::move);
    private final Button resizeBtn = button("Resize…", Material2OutlinedMZ.OPEN_IN_FULL, this::resize);
    private final Button compactBtn = button("Compact…", Material2OutlinedMZ.UNFOLD_LESS, this::compact);
    private final Button releaseBtn = button("Release…", Material2OutlinedAL.LINK_OFF, this::release);
    private final Button removeBtn = button("Remove…", Material2OutlinedAL.DELETE, this::remove);
    private final Button refreshBtn;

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
        refreshBtn = button(null, Material2OutlinedMZ.REFRESH, this::refresh);
        refreshBtn.getStyleClass().add(Styles.BUTTON_ICON);
        refreshBtn.setTooltip(new Tooltip("Read the list again"));
        HBox kindRow = new HBox(kindBox);
        kindRow.setPadding(new Insets(0, 12, 10, 12));
        setTop(new VBox(ToolsWindow.toolbar(addBtn, createBtn, copyBtn, moveBtn, resizeBtn, compactBtn, releaseBtn,
                                            removeBtn, null, refreshBtn),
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
        boolean usable = sel.isPresent() && !inaccessible(sel.get());
        createBtn.setDisable(!disks);
        copyBtn.setDisable(!usable);
        moveBtn.setDisable(!usable);
        resizeBtn.setDisable(!(disks && usable));
        compactBtn.setDisable(!(disks && usable && ToolsCheck.canCompact(sel.get().format())));
        releaseBtn.setDisable(!(sel.isPresent() && sel.get().attachedNow()));
        removeBtn.setDisable(!(sel.isPresent() && !sel.get().inUse()));

        details.getChildren().clear();
        if (sel.isEmpty())
            return;
        MediumInfo m = sel.get();
        int row = 0;
        ToolsWindow.row(details, row++, "Location", value(m.location()));
        String format = m.format() + (disks ? m.fixed() ? " · pre-allocated" : " · dynamically allocated" : "")
                        + (m.differencing() ? " · differencing (snapshot)" : "") + (m.readOnly() ? " · read-only" : "");
        ToolsWindow.row(details, row++, "Format", value(format));

        /* Type and description, applied together; the type list says why Main would refuse a choice. */
        ComboBox<String> type = new ComboBox<>();
        type.getItems().setAll(ToolsCheck.mediumTypes(m.deviceType()));
        if (!type.getItems().contains(m.type()))
            type.getItems().add(0, m.type());
        type.setValue(m.type());
        type.setConverter(new StringConverter<>()
        {
            @Override public String toString(String t) { return t == null ? "" : TYPES.getOrDefault(t, t); }
            @Override public String fromString(String t) { return t; }
        });
        type.setDisable(type.getItems().size() < 2 || inaccessible(m));
        TextField description = new TextField(m.description());
        description.setPromptText("None");
        description.setDisable(inaccessible(m));
        Button apply = new Button("Apply", Icons.of(Material2OutlinedAL.CHECK));
        Label why = ToolsWindow.note("");
        why.setWrapText(true);
        Runnable check = () ->
        {
            String problem = type.getValue().equals(m.type()) ? ""
                             : ToolsCheck.typeProblem(m.deviceType(), type.getValue(), m.machineCount(),
                                                      !m.children().isEmpty(), m.fixed(), m.differencing());
            why.setText(problem.isEmpty() ? TYPE_NOTES.getOrDefault(type.getValue(), "") : problem);
            why.getStyleClass().removeAll(Styles.DANGER);
            if (!problem.isEmpty())
                why.getStyleClass().add(Styles.DANGER);
            boolean changed = !type.getValue().equals(m.type()) || !description.getText().equals(m.description());
            apply.setDisable(!changed || !problem.isEmpty());
        };
        type.valueProperty().addListener(o -> check.run());
        description.textProperty().addListener(o -> check.run());
        check.run();
        apply.setOnAction(e -> after(runner.run("Changing " + m.name(),
                                                p -> client.setMediumProperties(m.id(), m.deviceType(),
                                                                                type.getValue(),
                                                                                description.getText()))));
        ToolsWindow.row(details, row++, "Type", new HBox(10, type, why));
        HBox.setHgrow(description, Priority.ALWAYS);
        ToolsWindow.row(details, row++, "Description", new HBox(10, description, apply));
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
    record NewDisk(String path, long bytes, boolean fixed, boolean split) {}

    private void create()
    {
        createDialog().showAndWait()
                      .ifPresent(d -> after(runner.run("Creating " + new File(d.path()).getName(),
                                                       p -> client.createDisk(d.path(), d.bytes(), d.fixed(),
                                                                              d.split(), p))));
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
        CheckBox split = splitBox(path);
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "File", new HBox(8, path, browse));
        ToolsWindow.row(g, 1, "Size", ToolsWindow.withUnit(size, "GB"));
        ToolsWindow.row(g, 2, "", new VBox(4, fixed, ToolsWindow.note(
                "Pre-allocated disks take longer to create and use their full size at once.")));
        ToolsWindow.row(g, 3, "", split);
        ToolsWindow.row(g, 4, "", ToolsWindow.note(
                "The format follows the extension: .vdi (VirtualBox), .vmdk (VMware), .vhd (Hyper-V)."));
        return ToolsWindow.form(window(), "Create Hard Disk", Material2OutlinedMZ.NOTE_ADD, "Create", g,
                                () -> ToolsCheck.newDisk(path.getText(), size.getValue() * 1024L,
                                                         exists(path.getText())),
                                () -> new NewDisk(path.getText().strip(), size.getValue() * GB, fixed.isSelected(),
                                                  split.isSelected() && ToolsCheck.canSplit(path.getText())),
                                path.textProperty(), size.valueProperty());
    }

    /**
     * The "Split into files of up to 2 GB" box, which only a .vmdk path can
     * use (Main's CreateSplit2G); it stays ticked while greyed out, and
     * counts only for a .vmdk.
     */
    private static CheckBox splitBox(TextField path)
    {
        CheckBox split = new CheckBox("Split into files of up to 2 GB (VMDK only)");
        split.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !ToolsCheck.canSplit(path.getText()), path.textProperty()));
        return split;
    }

    /** What the Copy dialog gives back; newSize 0 keeps the disk's size. */
    record DiskCopy(String path, boolean fixed, boolean split, long newSize) {}

    private void copy()
    {
        MediumInfo m = selected().orElseThrow();
        copyDialog(m).showAndWait().ifPresent(c -> after(runner.run(
                "Copying " + m.name() + " to " + new File(c.path()).getName(),
                p -> client.copyMedium(m.id(), m.deviceType(), c.path(), ToolsCheck.formatFor(c.path()), c.fixed(),
                                       c.split(), c.newSize(), p))));
    }

    Dialog<DiskCopy> copyDialog(MediumInfo m)
    {
        boolean disk = m.deviceType().equals("HardDisk");
        File source = new File(m.location());
        String base = source.getName().replaceFirst("\\.[^.]*$", "");
        /* An image keeps its extension when RAW takes it (.iso, .img and the like), as the format stays RAW. */
        List<String> extensions = ToolsCheck.imageExtensions(m.deviceType());
        String own = source.getName().contains(".")
                     ? source.getName().substring(source.getName().lastIndexOf('.')).toLowerCase(java.util.Locale.ROOT)
                     : "";
        String ext = disk ? ".vdi" : extensions.contains(own) ? own : extensions.getFirst();
        File proposed = new File(source.getParentFile(), base + "_copy" + ext);
        for (int i = 2; proposed.exists(); i++)
            proposed = new File(source.getParentFile(), base + "_copy" + i + ext);
        TextField path = new TextField(proposed.getPath());
        Button browse = browseButton(path, "Copy " + m.name() + " to", disk);
        HBox.setHgrow(path, Priority.ALWAYS);
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, disk ? "Disk" : "Image", new Label(m.name() + "  ·  " + size(m.logicalSize())));
        ToolsWindow.row(g, 1, "Copy to", new HBox(8, path, browse));
        String title = disk ? "Copy Hard Disk" : kind == Kind.OPTICAL ? "Copy Optical Disk Image"
                                                                     : "Copy Floppy Disk Image";
        if (!disk)
        {
            ToolsWindow.row(g, 2, "", ToolsWindow.note(
                    "The image is copied byte for byte. The copy gets its own UUID; it is not attached to "
                    + "any machine."));
            return ToolsWindow.form(window(), title, Material2OutlinedAL.CONTENT_COPY, "Copy", g,
                                    () -> ToolsCheck.copyImage(path.getText(), m.location(), exists(path.getText()),
                                                               m.deviceType()),
                                    () -> new DiskCopy(path.getText().strip(), true, false, 0), path.textProperty());
        }
        CheckBox fixed = new CheckBox("Pre-allocate the full size");
        CheckBox split = splitBox(path);
        CheckBox bigger = new CheckBox("Make the copy bigger");
        Spinner<Integer> size = SettingsDialog.intSpinner(1, 64 * 1024, m.logicalSize() / GB + 1, 1);
        HBox sizeRow = ToolsWindow.withUnit(size, "GB");
        sizeRow.disableProperty().bind(bigger.selectedProperty().not());
        ToolsWindow.row(g, 2, "", fixed);
        ToolsWindow.row(g, 3, "", split);
        ToolsWindow.row(g, 4, "", new HBox(12, bigger, sizeRow));
        ToolsWindow.row(g, 5, "", ToolsWindow.note(
                "The format follows the extension: .vdi (VirtualBox), .vmdk (VMware), .vhd (Hyper-V). "
                + (m.differencing() ? "This snapshot image is copied with its parents merged into one disk. " : "")
                + "A bigger copy has the extra space unpartitioned. "
                + "The copy is a new disk with its own UUID; it is not attached to any machine."));
        return ToolsWindow.form(window(), title, Material2OutlinedAL.CONTENT_COPY, "Copy", g,
                                () ->
                                {
                                    List<String> p = new java.util.ArrayList<>(
                                            ToolsCheck.copy(path.getText(), m.location(), exists(path.getText())));
                                    if (bigger.isSelected())
                                        p.addAll(ToolsCheck.copySize(m.logicalSize(), size.getValue() * GB));
                                    return p;
                                },
                                () -> new DiskCopy(path.getText().strip(), fixed.isSelected(),
                                                   split.isSelected() && ToolsCheck.canSplit(path.getText()),
                                                   bigger.isSelected() ? size.getValue() * GB : 0),
                                path.textProperty(), bigger.selectedProperty(), size.valueProperty());
    }

    private void move()
    {
        MediumInfo m = selected().orElseThrow();
        moveDialog(m).showAndWait().ifPresent(to -> after(runner.run(
                "Moving " + m.name() + " to " + new File(to).getParent(),
                p -> client.moveMedium(m.id(), m.deviceType(), to, p))));
    }

    Dialog<String> moveDialog(MediumInfo m)
    {
        TextField path = new TextField(m.location());
        Button browse = browseButton(path, "Move " + m.name() + " to", false);
        HBox.setHgrow(path, Priority.ALWAYS);
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Now", new Label(m.location()));
        ToolsWindow.row(g, 1, "Move to", new HBox(8, path, browse));
        ToolsWindow.row(g, 2, "", ToolsWindow.note(
                "The file is moved or renamed; machines using it keep it. Main refuses while one of them runs."));
        return ToolsWindow.form(window(), "Move " + (kind == Kind.HARD_DISK ? "Hard Disk" : "Image"),
                                Material2OutlinedMZ.MOVE_TO_INBOX, "Move", g,
                                () ->
                                {
                                    /* Unchanged is not a mistake yet: Move just waits for a new path. */
                                    if (path.getText().strip().equals(m.location()))
                                        return List.of();
                                    File to = new File(path.getText().strip());
                                    return ToolsCheck.move(path.getText(), m.location(), exists(path.getText()),
                                                           to.getParentFile() != null
                                                           && to.getParentFile().isDirectory());
                                },
                                () -> !path.getText().strip().equals(m.location()),
                                () -> path.getText().strip(), path.textProperty());
    }

    private void compact()
    {
        MediumInfo m = selected().orElseThrow();
        if (ToolsWindow.confirm(window(), Material2OutlinedMZ.UNFOLD_LESS, "Compact", "Compact " + m.name() + "?",
                                "Blocks the guest filled with zeros are given back to the host, so the file "
                                + "shrinks; its virtual size stays " + size(m.logicalSize()) + ". Zero the free "
                                + "space inside the guest first (zerofree on Linux, sdelete -z on Windows). "
                                + "Main refuses while a running machine uses the disk.", "Compact"))
            after(runner.run("Compacting " + m.name(), p -> client.compactMedium(m.id(), p)));
    }

    /** A Browse button that puts a chosen file (to save, with the disk filters if disks) into path. */
    private Button browseButton(TextField path, String title, boolean diskFormats)
    {
        Button browse = new Button("Browse…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        browse.setOnAction(e ->
        {
            FileChooser chooser = new FileChooser();
            chooser.setTitle(title);
            if (diskFormats)
                chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("VirtualBox (VDI)", "*.vdi"),
                                                     new FileChooser.ExtensionFilter("VMware (VMDK)", "*.vmdk"),
                                                     new FileChooser.ExtensionFilter("Hyper-V (VHD)", "*.vhd"));
            File current = new File(path.getText().strip());
            if (current.getParentFile() != null && current.getParentFile().isDirectory())
                chooser.setInitialDirectory(current.getParentFile());
            chooser.setInitialFileName(current.getName());
            File f = chooser.showSaveDialog(window());
            if (f != null)
                path.setText(f.getPath());
        });
        return browse;
    }

    /** The selected medium; used by DevCapture. */
    Optional<MediumInfo> selectedForCapture()
    {
        return selected();
    }

    private void resize()
    {
        MediumInfo m = selected().orElseThrow();
        Spinner<Integer> size = SettingsDialog.intSpinner(1, 64 * 1024, m.logicalSize() / GB + 1, 1);
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Disk", new Label(m.name()));
        ToolsWindow.row(g, 1, "Now", new Label(size(m.logicalSize())));
        ToolsWindow.row(g, 2, "New size", ToolsWindow.withUnit(size, "GB"));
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
                                + "Snapshots that use it keep it."
                                + (kind == Kind.HARD_DISK ? " A running machine loses it at once: unmount it in the "
                                                            + "guest first." : ""), "Release"))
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

    static String size(long bytes)
    {
        return DetailsSummary.size(bytes);
    }

    private static Button button(String text, Ikon icon, Runnable action)
    {
        Button b = new Button(text, Icons.of(icon));
        b.getStyleClass().add(Styles.FLAT);
        b.setMinWidth(Region.USE_PREF_SIZE); /* Ten buttons: none gives up its label. */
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

    /** The buttons Qt's Media Manager keys work, by action ID, for PaneKeys. */
    java.util.Map<String, Button> keyedButtons()
    {
        return java.util.Map.of("AddMedium", addBtn, "CreateMedium", createBtn, "CopyMedium", copyBtn,
                                "MoveMedium", moveBtn, "RemoveMedium", removeBtn, "ReleaseMedium", releaseBtn,
                                "RefreshMedia", refreshBtn);
    }
}
