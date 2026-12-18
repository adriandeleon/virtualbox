package org.vboxfx.ui;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.controls.Spacer;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.Styles;

import org.vboxfx.VBoxFxApp;
import org.vboxfx.api.ApplianceInfo;
import org.vboxfx.api.CloneSpec;
import org.vboxfx.api.ExportSpec;
import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.api.SnapshotInfo;
import org.vboxfx.api.VBoxApiException;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.api.VmEvent;
import org.vboxfx.api.VmState;
import org.vboxfx.model.GroupDefinitions;
import org.vboxfx.model.Operation;
import org.vboxfx.model.VmItem;
import org.vboxfx.model.VmListModel;

/** The manager window's content: toolbar, group tree, details/snapshots, Activity panel, status bar. */
public final class ManagerView extends BorderPane
{
    private static final String PREF_DARK = "dark";

    private final VmListModel model = new VmListModel();
    private final MachineTree tree = new MachineTree(model);
    private final DetailsPane details = new DetailsPane();
    private final SnapshotsPane snapshots;
    private final OperationsPane operations = new OperationsPane();
    private final Set<String> busy = new HashSet<>();

    private final Button newBtn = new Button("New…");
    private final Button startBtn = new Button("Start");
    private final Button acpiBtn = new Button("Shut Down");
    private final Button saveBtn = new Button("Save State");
    private final Button powerOffBtn = new Button("Power Off");
    private final Button settingsBtn = new Button("Settings…");
    private final Button removeBtn = new Button("Remove…");
    private final Button refreshBtn = new Button("Refresh");
    private final MenuButton toolsBtn = new MenuButton("Tools");
    private ToolsWindow tools;
    private final ToggleButton darkToggle = new ToggleButton("Dark");
    private final ToggleButton activityToggle = new ToggleButton("Activity");

    private final Label serverLabel = new Label("Connecting to VBoxSVC…");
    private final Label eventLabel = new Label();
    private long eventCount;

    private VBoxClient client;
    private boolean definitionsLoaded;
    private String lastItemStored;

    public ManagerView(boolean dark)
    {
        getStyleClass().add("manager-view");

        newBtn.setGraphic(Icons.of(Material2OutlinedAL.ADD_CIRCLE_OUTLINE));
        startBtn.setGraphic(Icons.of(Material2OutlinedMZ.PLAY_ARROW));
        acpiBtn.setGraphic(Icons.of(Material2OutlinedMZ.POWER_SETTINGS_NEW));
        saveBtn.setGraphic(Icons.of(Material2OutlinedMZ.SAVE));
        powerOffBtn.setGraphic(Icons.of(Material2OutlinedMZ.POWER_OFF));
        removeBtn.setGraphic(Icons.of(Material2OutlinedAL.DELETE));
        settingsBtn.setGraphic(Icons.of(Material2OutlinedMZ.SETTINGS));
        refreshBtn.setGraphic(Icons.of(Material2OutlinedMZ.REFRESH));
        toolsBtn.setGraphic(Icons.of(Material2OutlinedAL.BUILD));
        toolsBtn.getItems().setAll(toolItems(false));
        toolsBtn.getStyleClass().addAll(Styles.FLAT, "tools-button");
        darkToggle.setGraphic(Icons.of(Material2OutlinedMZ.NIGHTS_STAY));
        activityToggle.setGraphic(Icons.of(Material2OutlinedMZ.NOTIFICATIONS));

        /* Toolbar buttons are flat in AtlantaFX, so colour the text rather than the fill. */
        newBtn.getStyleClass().addAll(Styles.FLAT, Styles.ACCENT);
        startBtn.getStyleClass().addAll(Styles.FLAT, Styles.SUCCESS);
        powerOffBtn.getStyleClass().addAll(Styles.FLAT, Styles.DANGER);
        for (Button b : new Button[] { acpiBtn, saveBtn, settingsBtn, removeBtn, refreshBtn })
            b.getStyleClass().add(Styles.FLAT);
        darkToggle.setSelected(dark);
        applyTheme(dark);
        darkToggle.selectedProperty().subscribe(this::applyTheme);
        /* Remember only the user's own changes, not a theme forced with -Dvboxfx.theme. */
        darkToggle.selectedProperty().addListener((o, was, on) ->
                Preferences.userNodeForPackage(VBoxFxApp.class).putBoolean(PREF_DARK, on));
        setTop(new ToolBar(newBtn, new Separator(Orientation.VERTICAL), startBtn, acpiBtn, saveBtn, powerOffBtn,
                           new Separator(Orientation.VERTICAL), settingsBtn, removeBtn,
                           new Separator(Orientation.VERTICAL), toolsBtn, new Spacer(), refreshBtn, darkToggle));

        snapshots = new SnapshotsPane(() -> client, vm -> busy.contains(vm.id()), new SnapshotsPane.Actions()
        {
            @Override public void take(VmItem vm) { takeSnapshot(vm); }
            @Override public void restore(VmItem vm, SnapshotInfo s) { restoreSnapshot(vm, s); }
            @Override public void delete(VmItem vm, SnapshotInfo s) { deleteSnapshot(vm, s); }
        });

        tree.setMinWidth(250);
        tree.getSelectionModel().selectedItemProperty().subscribe(i -> onSelection());
        tree.setContextMenu(buildContextMenu());
        Label none = new Label("No virtual machines yet", Icons.of(Material2OutlinedAL.COMPUTER, 48));
        none.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        none.getStyleClass().addAll(Styles.TITLE_4, Styles.TEXT_MUTED, "empty-state");
        Button createFirst = new Button("Create one…");
        createFirst.getStyleClass().add(Styles.ACCENT);
        createFirst.setOnAction(e -> newVm());
        javafx.scene.layout.VBox emptyBox = new javafx.scene.layout.VBox(12, none, createFirst);
        emptyBox.setAlignment(Pos.CENTER);
        StackPane treeHolder = new StackPane(tree, emptyBox);
        emptyBox.visibleProperty().bind(javafx.beans.binding.Bindings.isEmpty(model.items())
                                                                     .and(serverLabel.textProperty().isNotEqualTo("Connecting to VBoxSVC…")));

        Tab detailsTab = new Tab("Details", details);
        detailsTab.setGraphic(Icons.of(Material2OutlinedAL.INFO));
        Tab snapshotsTab = new Tab("Snapshots", snapshots);
        snapshotsTab.setGraphic(Icons.of(Material2OutlinedMZ.PHOTO_CAMERA));
        TabPane tabs = new TabPane(detailsTab, snapshotsTab);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.TABS_CLASSIC);

        SplitPane split = new SplitPane(treeHolder, tabs);
        split.setDividerPositions(0.3);
        setCenter(split);

        operations.visibleProperty().bind(activityToggle.selectedProperty());
        operations.managedProperty().bind(activityToggle.selectedProperty());
        setRight(operations);
        operations.operations().addListener((ListChangeListener<Operation>) c -> updateActivityLabel());

        activityToggle.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        serverLabel.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        eventLabel.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        HBox status = new HBox(12, serverLabel, new Spacer(), eventLabel, activityToggle);
        status.setAlignment(Pos.CENTER_LEFT);
        status.setPadding(new Insets(2, 6, 2, 10));
        status.getStyleClass().add("status-bar");
        setBottom(status);

        newBtn.setOnAction(e -> newVm());
        startBtn.setOnAction(e -> withMachine(vm -> run("Starting " + vm.nameProperty().get(), vm,
                                                         p -> client.start(vm.id(), "gui", p))));
        acpiBtn.setOnAction(e -> withMachine(vm -> run("Sending ACPI shutdown to " + vm.nameProperty().get(), vm,
                                                        p -> client.acpiShutdown(vm.id()))));
        saveBtn.setOnAction(e -> withMachine(vm -> run("Saving state of " + vm.nameProperty().get(), vm,
                                                        p -> client.saveState(vm.id(), p))));
        powerOffBtn.setOnAction(e -> withMachine(vm -> run("Powering off " + vm.nameProperty().get(), vm,
                                                            p -> client.powerOff(vm.id(), p))));
        removeBtn.setOnAction(e -> withMachine(this::removeVm));
        settingsBtn.setOnAction(e -> withMachine(this::openSettings));
        refreshBtn.setOnAction(e -> reload());

        updateActions();
        updateActivityLabel();
    }

    /** Connects to VBoxSVC and loads the tree. The future completes once it is shown. */
    public CompletableFuture<Void> connect(String vboxHome)
    {
        return VBoxClient.connect(vboxHome, ev -> Platform.runLater(() -> onEvent(ev)))
                .thenCompose(c ->
                {
                    client = c;
                    return c.serverInfo();
                })
                .thenAcceptAsync(info -> serverLabel.setText("VirtualBox " + info.version() + " r" + info.revision()
                                                             + "  ·  API " + info.apiVersion()), Platform::runLater)
                .thenCompose(v -> client.listMachines())
                .thenAcceptAsync(model::replaceAll, Platform::runLater)
                .thenCompose(v -> client.globalExtraData("GUI/"))
                .thenAcceptAsync(extra ->
                {
                    definitionsLoaded = true;
                    tree.setDefinitions(GroupDefinitions.parse(extra));
                    lastItemStored = extra.get(GroupDefinitions.LAST_ITEM_KEY);
                    if (!tree.select(lastItemStored))
                        tree.selectFirstMachine();
                    updateActions();
                }, Platform::runLater)
                .whenComplete((v, t) ->
                {
                    if (t != null)
                        Platform.runLater(() ->
                        {
                            serverLabel.setText("Not connected");
                            showError("Could not connect to VirtualBox", t);
                        });
                });
    }

    /**
     * Saves the group layout and selection the way the Qt manager does when it
     * exits, so the next start of either manager restores them; then disconnects.
     */
    public void shutdown()
    {
        if (client == null)
            return;
        if (definitionsLoaded)
        {
            Map<String, String> changes = new LinkedHashMap<>(tree.definitions().changedValues(tree.currentLayout()));
            String selected = tree.selectedDefinition();
            if (selected != null && !selected.equals(lastItemStored))
                changes.put(GroupDefinitions.LAST_ITEM_KEY, selected);
            if (!changes.isEmpty())
            {
                try
                {
                    client.setGlobalExtraData(changes).get(5, TimeUnit.SECONDS);
                }
                catch (Exception e)
                {
                    System.err.println("Could not save the group layout: " + e);
                }
            }
        }
        client.close();
    }

    /* ------------------------------------------------------------------ */
    /* Events and selection                                               */
    /* ------------------------------------------------------------------ */

    private void onEvent(VmEvent ev)
    {
        eventCount++;
        eventLabel.setText(eventCount + " events");
        if (Boolean.getBoolean("vboxfx.trace"))
            System.out.printf("[%d] %s%n", System.currentTimeMillis(), ev);

        switch (ev)
        {
            case VmEvent.StateChanged s ->
            {
                model.setState(s.machineId(), s.state());
                refetch(s.machineId());
            }
            case VmEvent.SessionChanged s -> model.setSessionState(s.machineId(), s.sessionState());
            case VmEvent.Registered r ->
            {
                if (r.registered())
                    refetch(r.machineId());
                else
                    model.remove(r.machineId());
            }
            case VmEvent.DataChanged d -> refetch(d.machineId());
            case VmEvent.ExtraDataChanged x ->
            {
                /* The Qt manager rewrites the group layout when it exits: follow it. */
                if (x.key().startsWith(GroupDefinitions.KEY_PREFIX) && client != null)
                    client.globalExtraData(GroupDefinitions.KEY_PREFIX)
                          .thenAcceptAsync(m -> tree.setDefinitions(GroupDefinitions.parse(m)), Platform::runLater);
            }
        }
        updateActions();
    }

    private void onSelection()
    {
        VmItem vm = tree.selectedMachine();
        MachineTree.GroupNode group = tree.selectedGroup();
        if (vm != null)
            details.show(vm);
        else if (group != null)
            details.showGroup(group);
        else
            details.show(null);
        snapshots.show(vm);
        updateActions();
    }

    private void refetch(String id)
    {
        if (client == null)
            return;
        client.machine(id).thenAcceptAsync(info ->
        {
            model.upsert(info);
            updateActions();
        }, Platform::runLater).exceptionally(t -> null); /* Machine may be gone already. */
    }

    private void reload()
    {
        if (client == null)
            return;
        client.listMachines().thenAcceptAsync(model::replaceAll, Platform::runLater)
              .exceptionally(t ->
              {
                  Platform.runLater(() -> showError("Refresh failed", t));
                  return null;
              });
    }

    /* ------------------------------------------------------------------ */
    /* Actions                                                            */
    /* ------------------------------------------------------------------ */

    private interface VmAction { void run(VmItem vm); }

    private void withMachine(VmAction action)
    {
        VmItem vm = tree.selectedMachine();
        if (vm != null && client != null && !busy.contains(vm.id()))
            action.run(vm);
    }

    /**
     * Runs work as an operation in the Activity panel. The machine, if any, is
     * marked busy meanwhile; a failure opens the panel instead of a dialog.
     */
    private <T> CompletableFuture<T> run(String title, VmItem vm, Function<DoubleConsumer, CompletableFuture<T>> work)
    {
        Operation op = operations.start(title);
        if (vm != null)
            busy.add(vm.id());
        updateActions();
        DoubleConsumer percent = p -> Platform.runLater(() -> op.progressProperty().set(p));
        CompletableFuture<T> f;
        try
        {
            f = work.apply(percent);
        }
        catch (RuntimeException e)
        {
            f = CompletableFuture.failedFuture(e);
        }
        return f.whenComplete((v, t) -> Platform.runLater(() ->
        {
            if (vm != null)
                busy.remove(vm.id());
            if (t == null)
                op.succeed();
            else
            {
                op.fail(describe(t));
                activityToggle.setSelected(true);
            }
            updateActions();
        }));
    }

    private void newVm()
    {
        if (client == null)
            return;
        prepareNewVmDialog().thenAccept(dialog -> dialog.showAndWait().ifPresent(spec ->
                run("Creating " + spec.name(), null, p -> client.createVm(spec, p))
                        .thenAccept(id -> client.machine(id).thenAcceptAsync(info ->
                        {
                            model.upsert(info);
                            tree.select(GroupDefinitions.itemDefinition(false, id));
                        }, Platform::runLater))))
                .exceptionally(t ->
                {
                    Platform.runLater(() -> showError("Could not read the guest OS types", t));
                    return null;
                });
    }

    /* ------------------------------------------------------------------ */
    /* Clone, export, import                                              */
    /* ------------------------------------------------------------------ */

    private Set<String> machineNames()
    {
        return model.items().stream().map(i -> i.nameProperty().get()).collect(Collectors.toSet());
    }

    /** Selects a machine that was just made, once its details are read. */
    private void showNew(String id)
    {
        client.machine(id).thenAcceptAsync(info ->
        {
            model.upsert(info);
            tree.select(GroupDefinitions.itemDefinition(false, id));
        }, Platform::runLater);
    }

    private void cloneVm(VmItem vm)
    {
        if (!vm.accessibleProperty().get())
            return;
        prepareCloneDialog(vm).thenAccept(dialog -> dialog.showAndWait().ifPresent(spec ->
                run("Cloning " + vm.nameProperty().get() + " as " + spec.name(), vm, p -> client.cloneVm(spec, p))
                        .thenAccept(this::showNew)));
    }

    CompletableFuture<Dialog<CloneSpec>> prepareCloneDialog(VmItem vm)
    {
        return client.defaultMachineFolder().thenApplyAsync(
                folder -> CloneDialog.create(getScene().getWindow(), vm, folder, machineNames()), Platform::runLater);
    }

    private void exportAppliance()
    {
        if (client == null)
            return;
        exportDialog().showAndWait().ifPresent(spec ->
                run("Exporting " + new java.io.File(spec.path()).getName(), null,
                    p -> client.exportAppliance(spec, p)));
    }

    Dialog<ExportSpec> exportDialog()
    {
        List<VmItem> machines = model.items().stream().filter(i -> i.accessibleProperty().get())
                                     .sorted(java.util.Comparator.comparing(i -> i.nameProperty().get(),
                                                                            String.CASE_INSENSITIVE_ORDER))
                                     .toList();
        return ExportDialog.create(getScene().getWindow(), machines, tree.selectedMachine());
    }

    private void importAppliance()
    {
        if (client == null)
            return;
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle("Import Appliance");
        chooser.getExtensionFilters().addAll(
                new javafx.stage.FileChooser.ExtensionFilter("Appliances (OVA, OVF)", "*.ova", "*.ovf"),
                new javafx.stage.FileChooser.ExtensionFilter("All files", "*"));
        java.io.File file = chooser.showOpenDialog(getScene().getWindow());
        if (file == null)
            return;
        String name = file.getName();
        prepareImportDialog(file.getPath(), "Reading " + name).thenAccept(prepared ->
                prepared.dialog().showAndWait().ifPresent(choice ->
                        run("Importing " + name, null,
                            p -> client.importAppliance(prepared.token(), choice.systems(), choice.macs(),
                                                        choice.toVdi(), p))
                                .thenAccept(ids -> ids.forEach(this::showNew))));
    }

    /** A read appliance and its dialog; closing the dialog without importing releases the appliance. */
    record PreparedImport(String token, Dialog<ImportDialog.Choice> dialog) {}

    CompletableFuture<PreparedImport> prepareImportDialog(String path, String title)
    {
        return run(title, null, p -> client.readAppliance(path, p))
                .thenCombine(client.guestOsTypes(), (ApplianceInfo info, List<OsTypeInfo> types) -> Map.entry(info, types))
                .thenApplyAsync(e ->
                {
                    ApplianceInfo info = e.getKey();
                    Dialog<ImportDialog.Choice> d = ImportDialog.create(getScene().getWindow(), info, e.getValue(),
                                                                        machineNames());
                    d.setOnHidden(x ->
                    {
                        if (d.getResult() == null)
                            client.discardAppliance(info.token());
                    });
                    return new PreparedImport(info.token(), d);
                }, Platform::runLater);
    }

    private void openSettings(VmItem vm)
    {
        String name = vm.nameProperty().get();
        prepareSettingsDialog(vm).whenComplete((dialog, t) -> Platform.runLater(() ->
        {
            if (t != null)
            {
                operations.start("Opening the settings of " + name).fail(describe(t));
                activityToggle.setSelected(true);
                return;
            }
            MachineSettings before = dialog.original();
            dialog.showAndWait().filter(after -> !after.equals(before)).ifPresent(after ->
                    run("Saving the settings of " + name, vm, p -> client.applySettings(vm.id(), before, after))
                            .thenRun(() -> refetch(vm.id())));
        }));
    }

    /** Reads what the Settings dialog needs from VBoxSVC; completes on the FX thread. */
    CompletableFuture<SettingsDialog> prepareSettingsDialog(VmItem vm)
    {
        String id = vm.id();
        CompletableFuture<SettingsOptions> options = client.settingsOptions(id);
        CompletableFuture<MachineSettings> settings = client.machineSettings(id);
        CompletableFuture<List<OsTypeInfo>> types = client.guestOsTypes();
        return CompletableFuture.allOf(options, settings, types).thenApplyAsync(v ->
        {
            Set<String> others = model.items().stream().filter(i -> !i.id().equals(id))
                                      .map(i -> i.nameProperty().get()).collect(Collectors.toSet());
            return new SettingsDialog(getScene().getWindow(), settings.join(), options.join(), types.join(), others);
        }, Platform::runLater);
    }

    /** Reads what the dialog needs from VBoxSVC; completes on the FX thread. */
    CompletableFuture<NewVmDialog> prepareNewVmDialog()
    {
        return client.guestOsTypes().thenCombine(client.defaultMachineFolder(), Map::entry)
                     .thenApplyAsync(e ->
                     {
                         Set<String> names = model.items().stream().map(i -> i.nameProperty().get().toLowerCase())
                                                  .collect(Collectors.toSet());
                         return new NewVmDialog(getScene().getWindow(), e.getKey(), e.getValue(), names);
                     }, Platform::runLater);
    }

    /* Hooks for DevCapture (package-private, used only by -Dvboxfx.snapshot). */

    void selectTab(int index)
    {
        ((TabPane) ((SplitPane) getCenter()).getItems().get(1)).getSelectionModel().select(index);
    }

    VmItem selectedMachine()
    {
        return tree.selectedMachine();
    }

    boolean canDemoFailure()
    {
        VmItem vm = tree.selectedMachine();
        return vm != null && vm.accessibleProperty().get() && vm.stateProperty().get().canStart();
    }

    /** Powers off the selected machine even if it is off, to exercise the failure path. */
    CompletableFuture<Void> powerOffSelectedUnchecked()
    {
        VmItem vm = tree.selectedMachine();
        return run("Powering off " + vm.nameProperty().get(), vm, p -> client.powerOff(vm.id(), p));
    }

    private void removeVm(VmItem vm)
    {
        ButtonType deleteAll = new ButtonType("Delete All Files", ButtonBar.ButtonData.OTHER);
        ButtonType removeOnly = new ButtonType("Remove Only", ButtonBar.ButtonData.OK_DONE);
        Alert ask = new Alert(Alert.AlertType.CONFIRMATION, "", deleteAll, removeOnly, ButtonType.CANCEL);
        ask.initOwner(getScene().getWindow());
        ask.setTitle("Remove Virtual Machine");
        ask.setHeaderText("Remove \"" + vm.nameProperty().get() + "\"?");
        ask.setContentText("Remove Only takes it off the list and keeps its files, so you can add it back later.\n\n"
                           + "Delete All Files also deletes its settings, logs, snapshots and virtual hard disks. "
                           + "ISO images in its own folder go too; images elsewhere are kept. "
                           + "This cannot be undone.");
        ask.getDialogPane().lookupButton(deleteAll).getStyleClass().add(Styles.DANGER);
        ask.setGraphic(dialogIcon(Material2OutlinedAL.DELETE_FOREVER, Styles.DANGER));
        ask.showAndWait().filter(b -> b != ButtonType.CANCEL).ifPresent(b ->
        {
            boolean delete = b == deleteAll;
            run((delete ? "Deleting " : "Removing ") + vm.nameProperty().get(), vm,
                p -> client.removeVm(vm.id(), delete, p));
        });
    }

    private void takeSnapshot(VmItem vm)
    {
        TextField name = new TextField("Snapshot " + (vm.snapshotCountProperty().get() + 1));
        TextArea description = new TextArea();
        description.setPrefRowCount(3);
        description.setPromptText("Optional");
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(12, 16, 4, 16));
        grid.addRow(0, new Label("Name"), name);
        grid.addRow(1, new Label("Description"), description);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(getScene().getWindow());
        dialog.setTitle("Take Snapshot");
        dialog.setHeaderText("Take a snapshot of \"" + vm.nameProperty().get() + "\"");
        dialog.setGraphic(dialogIcon(Material2OutlinedAL.ADD_A_PHOTO, Styles.ACCENT));
        dialog.getDialogPane().setContent(grid);
        ButtonType take = new ButtonType("Take", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(take, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(take).disableProperty().bind(name.textProperty().isEmpty());
        dialog.setOnShown(e -> name.selectAll());
        dialog.showAndWait().filter(b -> b == take).ifPresent(b ->
                run("Taking snapshot of " + vm.nameProperty().get(), vm,
                    p -> client.takeSnapshot(vm.id(), name.getText().trim(), description.getText(), p)));
    }

    private void restoreSnapshot(VmItem vm, SnapshotInfo s)
    {
        if (confirm(Material2OutlinedMZ.SETTINGS_BACKUP_RESTORE, "Restore Snapshot", "Restore \"" + s.name() + "\"?",
                    vm.currentStateModifiedProperty().get()
                    ? "Changes made since the last snapshot will be lost."
                    : "The machine returns to the state it had when this snapshot was taken.", "Restore"))
            run("Restoring " + s.name(), vm, p -> client.restoreSnapshot(vm.id(), s.id(), p));
    }

    private void deleteSnapshot(VmItem vm, SnapshotInfo s)
    {
        if (confirm(Material2OutlinedAL.DELETE_FOREVER, "Delete Snapshot", "Delete \"" + s.name() + "\"?",
                    "The snapshot's saved state goes away; its disk changes are merged. This cannot be undone.",
                    "Delete"))
            run("Deleting snapshot " + s.name(), vm, p -> client.deleteSnapshot(vm.id(), s.id(), p));
    }

    /** True while the dark theme is on; the window follows it for its own buttons. */
    public ReadOnlyBooleanProperty darkProperty()
    {
        return darkToggle.selectedProperty();
    }

    /**
     * The application menus. Machine items fire the toolbar buttons and share
     * their enabled state, so the menus and the toolbar never disagree. A new
     * MenuBar is made for every window, see VBoxFxApp.
     *
     * @param titleBarMenus bound to View > Menus in Title Bar
     * @param quit          runs File > Quit
     */
    public MenuBar createMenuBar(BooleanProperty titleBarMenus, Runnable quit)
    {
        MenuItem quitItem = new MenuItem("Quit");
        quitItem.setAccelerator(KeyCombination.keyCombination("Shortcut+Q"));
        quitItem.setOnAction(e -> quit.run());
        /* The Qt manager's shortcuts. */
        MenuItem importItem = new MenuItem("Import Appliance…", Icons.of(Material2OutlinedMZ.UNARCHIVE));
        importItem.setAccelerator(KeyCombination.keyCombination("Shortcut+I"));
        importItem.setOnAction(e -> importAppliance());
        importItem.disableProperty().bind(newBtn.disableProperty());
        MenuItem exportItem = new MenuItem("Export Appliance…", Icons.of(Material2OutlinedAL.FILE_UPLOAD));
        exportItem.setAccelerator(KeyCombination.keyCombination("Shortcut+E"));
        exportItem.setOnAction(e -> exportAppliance());
        exportItem.disableProperty().bind(newBtn.disableProperty());
        Menu file = new Menu("File", null,
                             item("New Machine…", Material2OutlinedAL.ADD_CIRCLE_OUTLINE, "Shortcut+N", newBtn),
                             new SeparatorMenuItem(),
                             importItem, exportItem,
                             new SeparatorMenuItem(),
                             item("Refresh", Material2OutlinedMZ.REFRESH, "F5", refreshBtn),
                             new SeparatorMenuItem(),
                             quitItem);

        MenuItem snapshot = new MenuItem("Take Snapshot…", Icons.of(Material2OutlinedAL.ADD_A_PHOTO));
        snapshot.setOnAction(e -> withMachine(this::takeSnapshot));
        MenuItem clone = new MenuItem("Clone…", Icons.of(Material2OutlinedAL.CONTENT_COPY));
        clone.setAccelerator(KeyCombination.keyCombination("Shortcut+O"));
        clone.setOnAction(e -> withMachine(this::cloneVm));
        Menu machine = new Menu("Machine", null,
                                item("Start", Material2OutlinedMZ.PLAY_ARROW, null, startBtn),
                                item("Shut Down", Material2OutlinedMZ.POWER_SETTINGS_NEW, null, acpiBtn),
                                item("Save State", Material2OutlinedMZ.SAVE, null, saveBtn),
                                item("Power Off", Material2OutlinedMZ.POWER_OFF, null, powerOffBtn),
                                new SeparatorMenuItem(),
                                item("Settings…", Material2OutlinedMZ.SETTINGS, "Shortcut+S", settingsBtn),
                                clone,
                                snapshot,
                                new SeparatorMenuItem(),
                                item("Remove…", Material2OutlinedAL.DELETE, null, removeBtn));
        machine.setOnShowing(e ->
        {
            VmItem vm = tree.selectedMachine();
            snapshot.setDisable(!(vm != null && client != null && !busy.contains(vm.id())
                                  && vm.accessibleProperty().get()));
            clone.setDisable(snapshot.isDisable());
        });

        Menu toolsMenu = new Menu("Tools", null, toolItems(true).toArray(MenuItem[]::new));

        CheckMenuItem dark = new CheckMenuItem("Dark Theme");
        dark.selectedProperty().bindBidirectional(darkToggle.selectedProperty());
        CheckMenuItem activity = new CheckMenuItem("Activity Panel");
        activity.selectedProperty().bindBidirectional(activityToggle.selectedProperty());
        CheckMenuItem inTitleBar = new CheckMenuItem("Menus in Title Bar");
        inTitleBar.selectedProperty().bindBidirectional(titleBarMenus);
        Menu view = new Menu("View", null, dark, activity, new SeparatorMenuItem(), inTitleBar);

        MenuItem about = new MenuItem("About VirtualBoxFX", Icons.of(Material2OutlinedAL.INFO));
        about.setOnAction(e -> showAbout());
        Menu help = new Menu("Help", null, about);

        MenuBar bar = new MenuBar(file, machine, toolsMenu, view, help);
        bar.getStyleClass().add("app-menu-bar");
        return bar;
    }

    /** The Tools entries, for the toolbar button and the menu (an item can be in one place only). */
    private List<MenuItem> toolItems(boolean accelerators)
    {
        record Entry(String text, Ikon icon, String accelerator, String tab) {}
        /* The Qt manager's shortcuts for the same tools. */
        List<Entry> entries = List.of(new Entry("Media…", Material2OutlinedMZ.STORAGE, "Shortcut+D", ToolsWindow.MEDIA),
                                      new Entry("Networks…", Material2OutlinedAL.DEVICE_HUB, "Shortcut+H",
                                                ToolsWindow.NETWORKS),
                                      new Entry("Extension Packs…", Material2OutlinedAL.EXTENSION, "Shortcut+T",
                                                ToolsWindow.EXTENSION_PACKS));
        return entries.stream().map(e ->
        {
            MenuItem item = new MenuItem(e.text(), Icons.of(e.icon()));
            if (accelerators)
                item.setAccelerator(KeyCombination.keyCombination(e.accelerator()));
            item.setOnAction(x -> openTools(e.tab()));
            item.disableProperty().bind(toolsBtn.disableProperty());
            return item;
        }).toList();
    }

    /**
     * Shows the Tools window on a tab. A new window is made when the manager
     * window was replaced (View > Menus in Title Bar), since an owner cannot
     * change.
     */
    CompletableFuture<ToolsWindow> openTools(String tab)
    {
        if (client == null)
            return CompletableFuture.failedFuture(new IllegalStateException("Not connected"));
        javafx.stage.Window owner = getScene().getWindow();
        if (tools == null || tools.getOwner() != owner)
        {
            if (tools != null)
                tools.close();
            tools = new ToolsWindow(owner, client, this::runTool, darkProperty());
        }
        ToolsWindow window = tools;
        return window.showTab(tab).thenApply(v -> window);
    }

    private <T> CompletableFuture<T> runTool(String title, Function<DoubleConsumer, CompletableFuture<T>> work)
    {
        return run(title, null, work);
    }

    /** A menu item that fires source and is enabled exactly when source is. */
    private static MenuItem item(String text, Ikon icon, String accelerator, Button source)
    {
        MenuItem item = new MenuItem(text, Icons.of(icon));
        if (accelerator != null)
            item.setAccelerator(KeyCombination.keyCombination(accelerator));
        item.setOnAction(e -> source.fire());
        item.disableProperty().bind(source.disableProperty());
        return item;
    }

    private void showAbout()
    {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.initOwner(getScene().getWindow());
        a.setTitle("About VirtualBoxFX");
        a.setHeaderText("VirtualBoxFX");
        a.setGraphic(dialogIcon(Material2OutlinedAL.COMPUTER, Styles.ACCENT));
        a.setContentText("A JavaFX virtual machine manager for VirtualBox.\n\n"
                         + serverLabel.getText() + "\n"
                         + "JavaFX " + System.getProperty("javafx.runtime.version") + ", Java " + Runtime.version());
        a.showAndWait();
    }

    private ContextMenu buildContextMenu()
    {
        MenuItem start = new MenuItem("Start", Icons.of(Material2OutlinedMZ.PLAY_ARROW));
        start.setOnAction(e -> startBtn.fire());
        MenuItem snapshot = new MenuItem("Take Snapshot…", Icons.of(Material2OutlinedAL.ADD_A_PHOTO));
        snapshot.setOnAction(e -> withMachine(this::takeSnapshot));
        MenuItem settings = new MenuItem("Settings…", Icons.of(Material2OutlinedMZ.SETTINGS));
        settings.setOnAction(e -> settingsBtn.fire());
        MenuItem clone = new MenuItem("Clone…", Icons.of(Material2OutlinedAL.CONTENT_COPY));
        clone.setOnAction(e -> withMachine(this::cloneVm));
        MenuItem remove = new MenuItem("Remove…", Icons.of(Material2OutlinedAL.DELETE));
        remove.setOnAction(e -> removeBtn.fire());
        ContextMenu menu = new ContextMenu(start, new SeparatorMenuItem(), settings, clone, snapshot,
                                          new SeparatorMenuItem(), remove);
        menu.setOnShowing(e ->
        {
            VmItem vm = tree.selectedMachine();
            boolean usable = vm != null && client != null && !busy.contains(vm.id());
            start.setDisable(startBtn.isDisabled());
            snapshot.setDisable(!(usable && vm.accessibleProperty().get()));
            clone.setDisable(snapshot.isDisable());
            settings.setDisable(settingsBtn.isDisabled());
            remove.setDisable(removeBtn.isDisabled());
        });
        return menu;
    }

    private void updateActions()
    {
        VmItem vm = tree.selectedMachine();
        VmState s = vm == null ? null : vm.stateProperty().get();
        boolean connected = client != null;
        boolean ok = vm != null && connected && !busy.contains(vm.id());
        boolean accessible = ok && vm.accessibleProperty().get();
        newBtn.setDisable(!connected);
        startBtn.setDisable(!(accessible && s.canStart()));
        acpiBtn.setDisable(!(accessible && s == VmState.RUNNING));
        saveBtn.setDisable(!(accessible && (s == VmState.RUNNING || s == VmState.PAUSED)));
        powerOffBtn.setDisable(!(accessible && s.isOnline()));
        /* Like the Qt manager: only machines that are not running can be removed. */
        removeBtn.setDisable(!(ok && (!vm.accessibleProperty().get() || s.canStart())));
        /* Opens read-only, with the reason, when the machine cannot be changed now. */
        settingsBtn.setDisable(!accessible);
        refreshBtn.setDisable(!connected);
        toolsBtn.setDisable(!connected);
        snapshots.updateActions();
    }

    private void updateActivityLabel()
    {
        long running = operations.runningCount();
        activityToggle.setText(running == 0 ? "Activity" : "Activity (" + running + " running)");
    }

    private void applyTheme(boolean dark)
    {
        Application.setUserAgentStylesheet(dark ? new PrimerDark().getUserAgentStylesheet()
                                                : new PrimerLight().getUserAgentStylesheet());
    }

    private boolean confirm(Ikon icon, String title, String header, String text, String yes)
    {
        ButtonType ok = new ButtonType(yes, ButtonBar.ButtonData.OK_DONE);
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, text, ok, ButtonType.CANCEL);
        a.setGraphic(dialogIcon(icon, icon == Material2OutlinedAL.DELETE_FOREVER ? Styles.DANGER : Styles.ACCENT));
        a.initOwner(getScene().getWindow());
        a.setTitle(title);
        a.setHeaderText(header);
        return a.showAndWait().filter(b -> b == ok).isPresent();
    }

    /** Large coloured icon for a dialog header. */
    private static javafx.scene.Node dialogIcon(Ikon icon, String colorClass)
    {
        var node = Icons.of(icon, 40);
        node.getStyleClass().addAll("dialog-icon", colorClass);
        return node;
    }

    private static void showError(String header, Throwable t)
    {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("VirtualBoxFX");
        alert.setHeaderText(header);
        alert.setContentText(describe(t));
        alert.show();
    }

    static String describe(Throwable t)
    {
        while ((t instanceof CompletionException || t instanceof ExecutionException) && t.getCause() != null)
            t = t.getCause();
        String text = t.getMessage() != null ? t.getMessage() : t.toString();
        if (t instanceof VBoxApiException e && e.resultCode() != 0)
            text += String.format(" (0x%08X)", e.resultCode());
        return text;
    }
}
