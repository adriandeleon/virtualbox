package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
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
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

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
import org.vboxfx.api.GlobalPreferences;
import org.vboxfx.api.NewVmSpec;
import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.MediumChoice;
import org.vboxfx.api.MediumLockedException;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.api.RecordingState;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.api.SnapshotInfo;
import org.vboxfx.api.VBoxApiException;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.api.VmEvent;
import org.vboxfx.api.UpdateCheck;
import org.vboxfx.api.VmState;
import org.vboxfx.api.WindowSettings;
import org.vboxfx.model.ActivityColumn;
import org.vboxfx.model.FolderCommand;
import org.vboxfx.model.FileKind;
import org.vboxfx.model.DetailsLayout;
import org.vboxfx.model.DesktopShortcut;
import org.vboxfx.model.GroupDefinitions;
import org.vboxfx.model.GroupDefinitions.Child;
import org.vboxfx.model.GroupMoves;
import org.vboxfx.model.InstallProgress;
import org.vboxfx.model.LogViewerOptions;
import org.vboxfx.model.MachineAction;
import org.vboxfx.model.Operation;
import org.vboxfx.model.PreferencesCheck;
import org.vboxfx.model.QtKeys;
import org.vboxfx.model.QuickEdit;
import org.vboxfx.model.Shortcuts;
import org.vboxfx.model.SnapshotSummary;
import org.vboxfx.model.VmItem;
import org.vboxfx.model.VmListModel;

/** The manager window's content: toolbar, group tree, details/snapshots, Activity panel, status bar. */
public final class ManagerView extends BorderPane
{
    private static final String PREF_DARK = "dark";

    private final VmListModel model = new VmListModel();
    private final MachineTree tree = new MachineTree(model);
    private final atlantafx.base.controls.CustomTextField search = new atlantafx.base.controls.CustomTextField();
    private final DetailsPane details;
    private final SnapshotsPane snapshots;
    private final ActivityPane vmActivity;
    private final Tab vmActivityTab;
    private final OperationsPane operations = new OperationsPane();
    private final Set<String> busy = new HashSet<>();

    private final Button newBtn = new Button("New…");
    /** Start, or Show once the machine runs, as in the Qt manager; its arrow has the other ways to start. */
    private final SplitMenuButton startBtn = new SplitMenuButton();
    private final Button acpiBtn = new Button("Shut Down");
    private final Button saveBtn = new Button("Save State");
    private final Button powerOffBtn = new Button("Power Off");
    /* In the menus only. */
    private final Button headlessBtn = new Button("Start Headless");
    private final Button detachableBtn = new Button("Start Detachable");
    private final Button pauseBtn = new Button("Pause");
    private final Button resetBtn = new Button("Reset…");
    private final Button discardBtn = new Button("Discard Saved State…");
    private final Button moveBtn = new Button("Move…");
    private final Button folderBtn = new Button("Show in File Manager");
    private final Button settingsBtn = new Button("Settings…");
    private final Button removeBtn = new Button("Remove…");
    private final Button refreshBtn = new Button();
    private final MenuButton toolsBtn = new MenuButton("Tools");
    private ToolsWindow tools;
    /** Log windows by the ids of their machines, joined by commas. */
    private final Map<String, LogViewer> logViewers = new HashMap<>();
    private LogViewer serviceLog;
    private LogViewer installLog;
    /** The log windows' View options (GUI/LogViewerOptions), read once, saved when changed. */
    private final ObjectProperty<LogViewerOptions> logOptions = new SimpleObjectProperty<>(LogViewerOptions.DEFAULT);
    private CompletableFuture<Void> logOptionsRead;
    /** The Qt manager's shortcuts, by action ID; the menus and the log windows follow them. */
    private final ObjectProperty<Map<String, String>> shortcuts =
            new SimpleObjectProperty<>(Shortcuts.read(Shortcuts.Pool.MANAGER, ""));
    private String vboxHome = "";
    private final ToggleButton darkToggle = new ToggleButton();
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
        headlessBtn.setGraphic(Icons.of(Material2OutlinedMZ.VISIBILITY_OFF));
        detachableBtn.setGraphic(Icons.of(Material2OutlinedMZ.OPEN_IN_NEW));
        startBtn.getItems().setAll(startItems());
        acpiBtn.setGraphic(Icons.of(Material2OutlinedMZ.POWER_SETTINGS_NEW));
        saveBtn.setGraphic(Icons.of(Material2OutlinedMZ.SAVE));
        powerOffBtn.setGraphic(Icons.of(Material2OutlinedMZ.POWER_OFF));
        removeBtn.setGraphic(Icons.of(Material2OutlinedAL.DELETE));
        settingsBtn.setGraphic(Icons.of(Material2OutlinedMZ.SETTINGS));
        refreshBtn.setGraphic(Icons.of(Material2OutlinedMZ.REFRESH));
        refreshBtn.setTooltip(new javafx.scene.control.Tooltip("Refresh (F5)"));
        refreshBtn.setAccessibleText("Refresh");
        toolsBtn.setGraphic(Icons.of(Material2OutlinedAL.BUILD));
        toolsBtn.getItems().setAll(toolItems(false));
        toolsBtn.getStyleClass().addAll(Styles.FLAT, "tools-button");
        darkToggle.setGraphic(Icons.of(Material2OutlinedMZ.NIGHTS_STAY));
        darkToggle.setTooltip(new javafx.scene.control.Tooltip("Dark theme"));
        darkToggle.setAccessibleText("Dark theme");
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
            @Override public void clone(VmItem vm, SnapshotInfo s) { cloneVm(vm, s); }
            @Override public void edit(VmItem vm, SnapshotInfo s, String name, String description)
            {
                run("Changing snapshot " + s.name(), vm,
                    p -> client.editSnapshot(vm.id(), s.id(), name, description));
            }
        });
        PaneKeys.install(snapshots, shortcuts, snapshots.keyedButtons());

        details = new DetailsPane(() -> client, new DetailsPane.Actions()
        {
            @Override public void openSettings(VmItem vm, String page)
            {
                if (!settingsBtn.isDisabled())
                    ManagerView.this.openSettings(vm, page);
            }
            @Override public void quickEdit(VmItem vm, QuickEdit edit, double x, double y)
            {
                if (edit.kind() == QuickEdit.Kind.LOCATION ? !moveBtn.isDisabled() : !settingsBtn.isDisabled())
                    ManagerView.this.quickEdit(vm, edit, x, y);
            }
            @Override public void store(String key, String value) { storeDetails(key, value); }
            @Override public void select(VmItem vm)
            {
                tree.select(GroupDefinitions.itemDefinition(false, vm.id()));
            }
        });

        vmActivity = new ActivityPane(() -> client);

        tree.setMinWidth(250);
        tree.selectionVersionProperty().subscribe(v -> onSelection());
        tree.setContextMenu(buildContextMenu());
        tree.setOnMachineActivated(startBtn::fire);
        tree.setOnAddMachine(this::addMachine);
        tree.setDropHandler(new MachineTree.DropHandler()
        {
            @Override public boolean canDrag(Object item) { return canMove(item); }
            @Override public void drop(MachineTree.Drop d) { ManagerView.this.drop(d); }
        });
        Label none = new Label("No virtual machines yet", Icons.of(Material2OutlinedAL.COMPUTER, 48));
        none.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        none.getStyleClass().addAll(Styles.TITLE_4, Styles.TEXT_MUTED, "empty-state");
        Button createFirst = new Button("Create one…");
        createFirst.getStyleClass().add(Styles.ACCENT);
        createFirst.setOnAction(e -> newVm());
        javafx.scene.layout.VBox emptyBox = new javafx.scene.layout.VBox(12, none, createFirst);
        emptyBox.setAlignment(Pos.CENTER);
        Label noMatch = new Label("No machine matches", Icons.of(Material2OutlinedMZ.SEARCH_OFF, 32));
        noMatch.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        noMatch.getStyleClass().addAll(Styles.TEXT_MUTED, "empty-state");
        noMatch.setMouseTransparent(true);
        StackPane treeHolder = new StackPane(tree, emptyBox, noMatch);
        emptyBox.visibleProperty().bind(javafx.beans.binding.Bindings.isEmpty(model.items())
                                                                     .and(serverLabel.textProperty().isNotEqualTo("Connecting to VBoxSVC…")));
        noMatch.visibleProperty().bind(tree.shownMachinesProperty().isEqualTo(0)
                                           .and(search.textProperty().isNotEmpty())
                                           .and(javafx.beans.binding.Bindings.isNotEmpty(model.items())));
        javafx.scene.layout.VBox treeColumn = new javafx.scene.layout.VBox(searchBar(), treeHolder);
        javafx.scene.layout.VBox.setVgrow(treeHolder, javafx.scene.layout.Priority.ALWAYS);

        Tab detailsTab = new Tab("Details", details);
        detailsTab.setGraphic(Icons.of(Material2OutlinedAL.INFO));
        detailsTab.selectedProperty().subscribe(details::setTabSelected);
        Tab snapshotsTab = new Tab("Snapshots", snapshots);
        snapshotsTab.setGraphic(Icons.of(Material2OutlinedMZ.PHOTO_CAMERA));
        vmActivityTab = new Tab("VM Activity", vmActivity);
        vmActivityTab.setGraphic(Icons.of(Material2OutlinedMZ.SHOW_CHART));
        vmActivityTab.selectedProperty().subscribe(vmActivity::setTabSelected);
        TabPane tabs = new TabPane(detailsTab, snapshotsTab, vmActivityTab);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.TABS_CLASSIC);

        SplitPane split = new SplitPane(treeColumn, tabs);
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
        startBtn.setOnAction(e ->
        {
            if (ableTo(MachineAction.START).isEmpty())
                act(MachineAction.SHOW, this::showWindow);
            else
                act(MachineAction.START, vm -> start(vm, "gui"));
        });
        headlessBtn.setOnAction(e -> act(MachineAction.START, vm -> start(vm, "headless")));
        detachableBtn.setOnAction(e -> act(MachineAction.START, vm -> start(vm, "separate")));
        pauseBtn.setOnAction(e ->
        {
            if (ableTo(MachineAction.PAUSE).isEmpty())
                act(MachineAction.RESUME, vm -> run("Resuming " + vm.nameProperty().get(), vm,
                                                    p -> client.resume(vm.id())));
            else
                act(MachineAction.PAUSE, vm -> run("Pausing " + vm.nameProperty().get(), vm,
                                                   p -> client.pause(vm.id())));
        });
        resetBtn.setOnAction(e -> act(MachineAction.RESET, vm -> run("Resetting " + vm.nameProperty().get(), vm,
                                                                     p -> client.reset(vm.id()))));
        discardBtn.setOnAction(e -> act(MachineAction.DISCARD,
                vm -> run("Discarding the saved state of " + vm.nameProperty().get(), vm,
                          p -> client.discardSavedState(vm.id()))));
        moveBtn.setOnAction(e -> withMachine(this::moveVm));
        folderBtn.setOnAction(e -> withMachine(this::showInFileManager));
        acpiBtn.setOnAction(e -> act(MachineAction.SHUT_DOWN,
                vm -> run("Sending ACPI shutdown to " + vm.nameProperty().get(), vm,
                          p -> client.acpiShutdown(vm.id()))));
        saveBtn.setOnAction(e -> act(MachineAction.SAVE, vm -> run("Saving state of " + vm.nameProperty().get(), vm,
                                                                   p -> client.saveState(vm.id(), p))));
        powerOffBtn.setOnAction(e -> act(MachineAction.POWER_OFF,
                vm -> run("Powering off " + vm.nameProperty().get(), vm, p -> client.powerOff(vm.id(), p))));
        removeBtn.setOnAction(e -> removeMachines());
        settingsBtn.setOnAction(e -> withMachine(this::openSettings));
        refreshBtn.setOnAction(e -> reload());

        updateActions();
        updateActivityLabel();
    }

    /** Connects to VBoxSVC and loads the tree. The future completes once it is shown. */
    public CompletableFuture<Void> connect(String vboxHome)
    {
        this.vboxHome = vboxHome == null ? "" : vboxHome;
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
                    details.setLayout(DetailsLayout.parse(extra.get(DetailsLayout.KEY)));
                    details.setInterval(DetailsLayout.interval(extra.get(DetailsLayout.INTERVAL_KEY)));
                    vmActivity.setShowExits(ActivityColumn.isOn(extra.get(ActivityColumn.SHOW_EXITS_KEY)));
                    shortcuts.set(Shortcuts.read(Shortcuts.Pool.MANAGER,
                                                 extra.get(GlobalPreferences.KEY_MANAGER_SHORTCUTS)));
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
                if (!s.state().canShow())
                    vmActivity.forget(s.machineId());
                refetch(s.machineId());
            }
            case VmEvent.SessionChanged s -> model.setSessionState(s.machineId(), s.sessionState());
            case VmEvent.Registered r ->
            {
                if (r.registered())
                    refetch(r.machineId());
                else
                {
                    model.remove(r.machineId());
                    /* Also a window that shows it among other machines. */
                    logViewers.entrySet().removeIf(w ->
                    {
                        boolean gone = List.of(w.getKey().split(",")).contains(r.machineId());
                        if (gone)
                            w.getValue().close();
                        return gone;
                    });
                }
            }
            case VmEvent.DataChanged d -> refetch(d.machineId());
            case VmEvent.ExtraDataChanged x ->
            {
                /* The Qt manager rewrites the group layout when it exits: follow it. */
                if (x.key().startsWith(GroupDefinitions.KEY_PREFIX) && client != null)
                    client.globalExtraData(GroupDefinitions.KEY_PREFIX)
                          .thenAcceptAsync(m -> tree.setDefinitions(GroupDefinitions.parse(m)), Platform::runLater);
                if (x.machineId().isEmpty() && x.key().equals(DetailsLayout.KEY))
                    details.setLayout(DetailsLayout.parse(x.value()));
                if (x.machineId().isEmpty() && x.key().equals(DetailsLayout.INTERVAL_KEY))
                    details.setInterval(DetailsLayout.interval(x.value()));
                if (WindowSettings.KEYS.contains(x.key()))
                    details.windowSettingsChanged(x.machineId());
                if (x.machineId().isEmpty() && x.key().equals(ActivityColumn.SHOW_EXITS_KEY))
                    vmActivity.setShowExits(ActivityColumn.isOn(x.value()));
                if (x.machineId().isEmpty() && x.key().equals(GlobalPreferences.KEY_MANAGER_SHORTCUTS))
                    shortcuts.set(Shortcuts.read(Shortcuts.Pool.MANAGER, x.value()));
            }
        }
        updateActions();
    }

    private void onSelection()
    {
        VmItem vm = tree.selectedMachine();
        MachineTree.GroupNode group = tree.selectedGroup();
        List<VmItem> machines = tree.selectedMachines();
        if (vm != null || machines.isEmpty())
            details.show(vm);
        else if (group != null)
            details.showSeveral(group.name(), Icons.of(Material2OutlinedAL.FOLDER_OPEN, 36), machines);
        else
            details.showSeveral(machines.size() == 1 ? machines.get(0).nameProperty().get()
                                                     : machines.size() + " machines selected",
                                Icons.of(Material2OutlinedMZ.SELECT_ALL, 36), machines);
        snapshots.show(vm);
        vmActivity.show(vm);
        updateActions();
    }

    /** From Tools > VM Activity: selects the machine and shows its own VM Activity tab. */
    private void showActivity(VmItem vm)
    {
        tree.select(GroupDefinitions.itemDefinition(false, vm.id()));
        vmActivityTab.getTabPane().getSelectionModel().select(vmActivityTab);
        if (getScene().getWindow() instanceof javafx.stage.Stage s)
        {
            s.setIconified(false);
            s.toFront();
            s.requestFocus();
        }
    }

    /** Keeps how the details are shown, where the Qt manager keeps it too. */
    private void storeDetails(String key, String value)
    {
        if (client != null)
            client.setGlobalExtraData(Map.of(key, value)).whenComplete((v, t) ->
            {
                if (t != null)
                    Platform.runLater(() -> operations.start("Saving how the details are shown").fail(describe(t)));
            });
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

    private void start(VmItem vm, String frontend)
    {
        run("Starting " + vm.nameProperty().get(), vm, p -> client.start(vm.id(), frontend, p));
    }

    /** Brings the machine's window to the front; one started headless gets a separate window. */
    CompletableFuture<Void> showWindow(VmItem vm)
    {
        return run("Showing " + vm.nameProperty().get(), vm, p -> client.show(vm.id(), p).thenAcceptAsync(window ->
        {
            if (window != 0 && !WindowActivator.activate(window))
                throw new IllegalStateException("The machine has a window, but this desktop does not let "
                                                + "VirtualBoxFX bring it to the front.");
        }));
    }

    /** The selected machines that can take action now; a busy one cannot. */
    private List<VmItem> ableTo(MachineAction action)
    {
        return tree.selectedMachines().stream().filter(vm -> canDo(action, vm)).toList();
    }

    private boolean canDo(MachineAction action, VmItem vm)
    {
        return client != null && !busy.contains(vm.id()) && action.appliesTo(vm);
    }

    /**
     * Runs one for each selected machine that can take action, after asking
     * if it should (see MachineAction.asks). Each is an operation of its own,
     * so one that fails does not stop the others.
     */
    private void act(MachineAction action, Consumer<VmItem> one)
    {
        List<VmItem> vms = ableTo(action);
        if (vms.isEmpty())
            return;
        if (action.asks(tree.selectedMachine() == null, vms.size())
            && question(action, vms, tree.selectedMachines().size()).showAndWait()
                       .filter(b -> b != ButtonType.CANCEL).isEmpty())
            return;
        stillAbleTo(action, vms).forEach(one);
    }

    /** Those of vms that can still take action: they may have changed, or gone, while a question was open. */
    private List<VmItem> stillAbleTo(MachineAction action, List<VmItem> vms)
    {
        return vms.stream().filter(vm -> model.get(vm.id()) == vm && canDo(action, vm)).toList();
    }

    private static List<String> names(List<VmItem> vms)
    {
        return vms.stream().map(vm -> vm.nameProperty().get()).toList();
    }

    /** The question before action on vms, when "selected" machines are selected. */
    private Alert question(MachineAction action, List<VmItem> vms, int selected)
    {
        boolean many = vms.size() > 1;
        Ikon icon = switch (action)
        {
            case RESET -> Material2OutlinedMZ.REPLAY;
            case DISCARD -> Material2OutlinedAL.DELETE_FOREVER;
            case SHUT_DOWN -> Material2OutlinedMZ.POWER_SETTINGS_NEW;
            case POWER_OFF -> Material2OutlinedMZ.POWER_OFF;
            default -> Material2OutlinedMZ.PLAY_ARROW;
        };
        String text = switch (action)
        {
            case RESET -> "This is like the reset button of a real computer: programs in the guest lose any work "
                          + "that is not saved.";
            case DISCARD -> (many ? "The machines will be powered off, as if their power had been cut when they were "
                                    + "saved" : "The machine will be powered off, as if its power had been cut when "
                                                + "it was saved")
                            + ": programs in the guest lose any work that is not saved. This cannot be undone.";
            case SHUT_DOWN -> "This is like a short press of the power button: the guest OS shuts down, or asks what "
                              + "to do, as it is set up.";
            case POWER_OFF -> "This is like pulling the plug: programs in the guest lose any work that is not saved.";
            default -> "They start at the same time and use up to "
                       + MachineTree.formatMemory(vms.stream().mapToLong(vm -> vm.memoryMbProperty().get()).sum())
                       + " of memory together.";
        };
        String listed = MachineAction.listed(names(vms), selected);
        return question(icon, action == MachineAction.DISCARD ? action.label()
                              : action.label() + (many ? " Virtual Machines" : " Virtual Machine"),
                        action.question(names(vms)),
                        listed.isEmpty() ? text : text + "\n\n" + listed,
                        action == MachineAction.DISCARD ? "Discard" : action.label(),
                        action == MachineAction.RESET || action == MachineAction.DISCARD
                        || action == MachineAction.POWER_OFF);
    }

    /** Adds an existing machine from its settings file, starting beside the selected machine as the Qt manager does. */
    private void addMachine()
    {
        if (client == null)
            return;
        VmItem vm = tree.selectedMachine();
        String file = vm == null ? "" : vm.settingsFileProperty().get();
        CompletableFuture<String> folder = file.isEmpty() ? client.defaultMachineFolder()
                : CompletableFuture.completedFuture(new File(file).getParentFile().getParent());
        folder.thenAcceptAsync(f ->
        {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Add Machine");
            setInitialFolder(chooser::setInitialDirectory, f);
            chooser.getExtensionFilters().addAll(
                    new javafx.stage.FileChooser.ExtensionFilter("Virtual machines (VBOX, XML)", "*.vbox", "*.xml"),
                    new javafx.stage.FileChooser.ExtensionFilter("All files", "*"));
            File chosen = chooser.showOpenDialog(getScene().getWindow());
            if (chosen != null)
                addMachine(chosen.getPath());
        }, Platform::runLater);
    }

    CompletableFuture<Void> addMachine(String path)
    {
        return run("Adding " + new File(path).getName(), null, p -> client.addMachine(path)).thenAccept(this::showNew);
    }

    /**
     * Opens the files given on the command line or by a file manager, one
     * after another, as the Qt manager does (see FileKind). Call it on the FX
     * thread once connected.
     */
    public void openFiles(List<String> paths)
    {
        CompletableFuture<Void> previous = CompletableFuture.completedFuture(null);
        for (String path : paths)
            /* handle: a file that fails has said so and does not stop the next. */
            previous = previous.handleAsync((v, t) -> openFile(new File(path).getAbsoluteFile()), Platform::runLater)
                               .thenCompose(f -> f);
    }

    /**
     * Opens files dropped anywhere on the manager's window, as the Qt manager
     * does. Those of a kind it does not open are passed over, and a drag
     * without any other is not accepted, which the pointer shows.
     */
    public void openFilesDroppedOn(Scene scene)
    {
        scene.setOnDragOver(e ->
        {
            if (client != null && !hasDialog() && !openable(e.getDragboard()).isEmpty())
            {
                /* Not MOVE: whoever is dragging could delete its files then. */
                e.acceptTransferModes(TransferMode.COPY, TransferMode.LINK);
                e.consume();
            }
        });
        scene.setOnDragDropped(e ->
        {
            List<String> paths = openable(e.getDragboard());
            e.setDropCompleted(!paths.isEmpty());
            e.consume();
            openFiles(paths); /* Its questions come after this event: they would keep the drag waiting. */
        });
    }

    private static List<String> openable(Dragboard board)
    {
        return board.getFiles().stream().filter(f -> f.isFile() && FileKind.of(f.getName()) != FileKind.OTHER)
                    .map(File::getPath).toList();
    }

    /** Whether a dialog keeps the manager's window from being used. */
    private boolean hasDialog()
    {
        return Window.getWindows().stream().anyMatch(w -> w instanceof Stage s && s.getModality() != Modality.NONE);
    }

    /** Completes when the file's questions are answered; what they started can go on. */
    private CompletableFuture<Void> openFile(File file)
    {
        CompletableFuture<Void> done = CompletableFuture.completedFuture(null);
        if (!file.isFile())
        {
            errorAlert("Could not open " + file.getName(),
                       new IllegalArgumentException("There is no file " + file + ".")).showAndWait();
            return done;
        }
        switch (FileKind.of(file.getName()))
        {
            case MACHINE -> openMachineFile(file);
            case APPLIANCE -> { return importAppliance(file); }
            case EXTENSION_PACK ->
            {
                return openTools(ToolsWindow.EXTENSION_PACKS)
                        .thenComposeAsync(window -> window.extPacks().install(file.getPath()), Platform::runLater);
            }
            case ISO -> { return newVm(file.getPath()); }
            case OTHER -> errorAlert("Could not open " + file.getName(), new IllegalArgumentException(
                    "VirtualBoxFX opens machines (.vbox, .xml), appliances (.ova, .ovf), extension packs "
                    + "(.vbox-extpack) and installer images (.iso).")).showAndWait();
        }
        return done;
    }

    /** A machine in the list is shown when it runs, else started; another is added. */
    private void openMachineFile(File file)
    {
        VmItem vm = model.items().stream()
                         .filter(i -> isSameFile(file, i.settingsFileProperty().get())).findFirst().orElse(null);
        if (vm == null)
        {
            addMachine(file.getPath());
            return;
        }
        tree.select(GroupDefinitions.itemDefinition(false, vm.id()));
        if (canDo(MachineAction.SHOW, vm))
            showWindow(vm);
        else if (canDo(MachineAction.START, vm))
            start(vm, "gui");
        else
            errorAlert("Could not start " + vm.nameProperty().get(), new IllegalStateException(
                    "The machine cannot be started or shown in its present state.")).showAndWait();
    }

    private static boolean isSameFile(File file, String other)
    {
        try
        {
            return !other.isEmpty() && Files.isSameFile(file.toPath(), Path.of(other));
        }
        catch (java.io.IOException e)
        {
            return false; /* The other machine's file is gone or out of reach. */
        }
    }

    private void moveVm(VmItem vm)
    {
        client.defaultMachineFolder().thenAcceptAsync(f ->
        {
            javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
            chooser.setTitle("Move \"" + vm.nameProperty().get() + "\" into a Folder");
            setInitialFolder(chooser::setInitialDirectory, f);
            File folder = chooser.showDialog(getScene().getWindow());
            if (folder != null)
                moveVm(vm, folder.getPath());
        }, Platform::runLater);
    }

    CompletableFuture<Void> moveVm(VmItem vm, String folder)
    {
        return run("Moving " + vm.nameProperty().get() + " to " + folder, vm,
                   p -> client.moveMachine(vm.id(), folder, p))
                .thenRun(() -> refetch(vm.id()));
    }

    /** A file chooser fails to open when its first folder does not exist. */
    private static void setInitialFolder(java.util.function.Consumer<File> chooser, String folder)
    {
        if (folder != null && new File(folder).isDirectory())
            chooser.accept(new File(folder));
    }

    private void showInFileManager(VmItem vm)
    {
        String os = System.getProperty("os.name", "");
        String file = vm.settingsFileProperty().get();
        run("Showing the folder of " + vm.nameProperty().get(), null, p ->
        {
            try
            {
                Process process = new ProcessBuilder(FolderCommand.forFile(os, file))
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
                /* Some file managers keep the command waiting until their window is closed. */
                return process.onExit().thenApply(Process::exitValue).completeOnTimeout(0, 5, TimeUnit.SECONDS)
                              .thenAccept(code ->
                              {
                                  if (code != 0 && FolderCommand.hasExitCode(os))
                                      throw new IllegalStateException("The file manager could not be opened (exit code "
                                                                      + code + ").");
                              });
            }
            catch (java.io.IOException e)
            {
                return CompletableFuture.failedFuture(e);
            }
        });
    }

    /** Machine > Create Shortcut on Desktop, for each chosen machine; each says in Activity where it went. */
    private void createShortcuts()
    {
        for (VmItem vm : tree.selectedMachines())
        {
            Operation op = operations.start("Creating a desktop shortcut for " + vm.nameProperty().get());
            try
            {
                java.nio.file.Path file = writeShortcut(vm);
                op.messageProperty().set("Created " + file + ".");
                op.succeed();
            }
            catch (java.io.IOException | RuntimeException e)
            {
                op.fail(describe(e));
                activityToggle.setSelected(true);
            }
        }
    }

    private static java.nio.file.Path writeShortcut(VmItem vm) throws java.io.IOException
    {
        java.nio.file.Path home = java.nio.file.Path.of(System.getProperty("user.home"));
        java.nio.file.Path folder = DesktopShortcut.desktopFolder(System.getenv(), home, p ->
        {
            try
            {
                return java.nio.file.Files.readAllLines(p);
            }
            catch (java.io.IOException | RuntimeException e)
            {
                return null;
            }
        });
        if (!java.nio.file.Files.isDirectory(folder))
            throw new IllegalStateException("There is no desktop folder " + folder + ".");
        String vboxHome = System.getProperty("vbox.home", "");
        java.nio.file.Path runner = vboxHome.isEmpty() ? null
                : DesktopShortcut.runner(java.nio.file.Path.of(vboxHome), java.nio.file.Files::isExecutable);
        if (runner == null)
            throw new IllegalStateException("VirtualBoxVM, which the shortcut would start, is not in " + vboxHome
                                            + ".");
        String name = vm.nameProperty().get();
        java.nio.file.Path file = DesktopShortcut.target(folder, name, vm.id(), p ->
        {
            try
            {
                return java.nio.file.Files.isRegularFile(p) ? java.nio.file.Files.readString(p) : null;
            }
            catch (java.io.IOException | RuntimeException e)
            {
                /* Unreadable: not ours to overwrite. */
                return "";
            }
        });
        java.nio.file.Files.writeString(file, DesktopShortcut.entry(name, vm.id(), runner.toString()));
        /* Desktops start an entry on the desktop only if it can be run, as Qt also sets. */
        java.util.Set<java.nio.file.attribute.PosixFilePermission> perms =
                new java.util.HashSet<>(java.nio.file.Files.getPosixFilePermissions(file));
        perms.add(java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE);
        java.nio.file.Files.setPosixFilePermissions(file, perms);
        return file;
    }

    private void newVm()
    {
        if (client != null)
            newVm("");
    }

    /** New VM, with an installer ISO filled in unless iso is "". Completes once the dialog is closed. */
    private CompletableFuture<Void> newVm(String iso)
    {
        return prepareNewVmDialog().thenAccept(dialog ->
                {
                    dialog.setIso(iso);
                    dialog.showAndWait().ifPresent(this::create);
                })
                .exceptionally(t ->
                {
                    Platform.runLater(() -> showError("Could not read the guest OS types", t));
                    return null;
                });
    }

    /** Creates what the New VM dialog asked for; package-private for DevCapture. */
    void create(NewVmSpec spec)
    {
        run(spec.unattended() == null ? "Creating " + spec.name() : "Preparing to install " + spec.name(),
            null, p -> client.createVm(spec, p))
                .thenAccept(id -> client.machine(id).thenAcceptAsync(info ->
                {
                    model.upsert(info);
                    tree.select(GroupDefinitions.itemDefinition(false, id));
                    /* As the Qt manager does: an unattended installation starts at once. */
                    if (spec.unattended() != null)
                        run("Starting " + spec.name(), model.get(id),
                            p -> client.start(id, spec.unattended().headless() ? "headless" : "gui", p))
                                .thenRun(() -> Platform.runLater(() ->
                                {
                                    if (spec.unattended().installAdditions())
                                        followInstallation(id, spec.name());
                                }));
                }, Platform::runLater));
    }

    /**
     * An Activity entry for an unattended installation that ends when the
     * Guest Additions start in the new system (see InstallProgress); it
     * looks every 15 seconds until then, while this window is open.
     */
    private void followInstallation(String id, String name)
    {
        Operation op = operations.start("Installing the OS on " + name);
        long started = System.currentTimeMillis();
        op.messageProperty().set(InstallProgress.step(VmState.RUNNING, "", 0).message());
        javafx.animation.Timeline poll = new javafx.animation.Timeline();
        poll.getKeyFrames().add(new javafx.animation.KeyFrame(javafx.util.Duration.millis(InstallProgress.POLL_MS), e ->
        {
            VmItem vm = model.get(id);
            if (client == null || vm == null)
            {
                poll.stop();
                op.fail(InstallProgress.step(null, "", 0).message());
                return;
            }
            client.additionsRunLevel(id).whenComplete((level, t) -> Platform.runLater(() ->
            {
                if (op.statusProperty().get() != Operation.Status.RUNNING)
                    return;
                VmItem now = model.get(id);
                InstallProgress.Step s = InstallProgress.step(now == null ? null : now.stateProperty().get(),
                                                              t == null ? level : "",
                                                              System.currentTimeMillis() - started);
                op.messageProperty().set(s.message());
                if (!s.finished())
                    return;
                poll.stop();
                if (s.failed())
                    op.fail(s.message());
                else
                    op.succeed();
            }));
        }));
        poll.setCycleCount(javafx.animation.Animation.INDEFINITE);
        poll.play();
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
        cloneVm(vm, null);
    }

    /** Clones vm's snapshot, or its current state when snapshot is null. */
    private void cloneVm(VmItem vm, SnapshotInfo snapshot)
    {
        if (!vm.accessibleProperty().get())
            return;
        String from = snapshot == null ? "" : " (snapshot " + snapshot.name() + ")";
        prepareCloneDialog(vm, snapshot).thenAccept(dialog -> dialog.showAndWait().ifPresent(spec ->
                run("Cloning " + vm.nameProperty().get() + from + " as " + spec.name(), vm,
                    p -> client.cloneVm(spec, p))
                        .thenAccept(this::showNew)));
    }

    CompletableFuture<Dialog<CloneSpec>> prepareCloneDialog(VmItem vm)
    {
        return prepareCloneDialog(vm, null);
    }

    CompletableFuture<Dialog<CloneSpec>> prepareCloneDialog(VmItem vm, SnapshotInfo snapshot)
    {
        return client.defaultMachineFolder().thenApplyAsync(
                folder -> CloneDialog.create(getScene().getWindow(), vm, snapshot, folder, machineNames()),
                Platform::runLater);
    }

    /** Selects the snapshot named name in the Snapshots tab, for DevCapture; null if there is none. */
    SnapshotInfo selectSnapshot(String name)
    {
        return snapshots.select(name) ? snapshots.selected() : null;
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
        return ExportDialog.create(getScene().getWindow(), machines, tree.selectedMachines());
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
        if (file != null)
            importAppliance(file);
    }

    /** Reads the appliance and asks what to import; completes once the dialog is closed. */
    private CompletableFuture<Void> importAppliance(File file)
    {
        String name = file.getName();
        return prepareImportDialog(file.getPath(), "Reading " + name).thenAccept(prepared ->
        {
            /* As Qt: a signature Main cannot verify is shown first, and the user may stop there. */
            if (!ImportDialog.acceptSignature(getScene().getWindow(), prepared.certificate()))
            {
                client.discardAppliance(prepared.token());
                return;
            }
            prepared.dialog().showAndWait().ifPresent(choice ->
                    run("Importing " + name, null,
                        p -> client.importAppliance(prepared.token(), choice.systems(), choice.macs(),
                                                    choice.toVdi(), p))
                            .thenAccept(ids -> ids.forEach(this::showNew)));
        });
    }

    /**
     * A read appliance, its dialog and its signature (null when unsigned);
     * closing the dialog without importing releases the appliance.
     */
    record PreparedImport(String token, Dialog<ImportDialog.Choice> dialog, ApplianceInfo.Certificate certificate) {}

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
                    return new PreparedImport(info.token(), d, info.certificate());
                }, Platform::runLater);
    }

    private void openSettings(VmItem vm)
    {
        openSettings(vm, null);
    }

    /** Opens the settings, on a page of them if page is not null. */
    private void openSettings(VmItem vm, String page)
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
            if (page != null)
                dialog.showSection(page);
            MachineSettings before = dialog.original();
            dialog.showAndWait().filter(after -> !after.equals(before))
                  .ifPresent(after -> saveSettings(vm, before, after, dialog.access()));
        }));
    }

    /** Changes one value from the Details tab, with the editor at x, y on the screen. */
    private void quickEdit(VmItem vm, QuickEdit edit, double x, double y)
    {
        if (edit.kind() == QuickEdit.Kind.LOCATION)
        {
            moveVm(vm);
            return;
        }
        prepareQuickEdit(vm, edit).whenComplete((editor, t) -> Platform.runLater(() ->
        {
            if (t == null)
            {
                editor.show(x, y);
                return;
            }
            operations.start("Changing " + vm.nameProperty().get()).fail(describe(t));
            activityToggle.setSelected(true);
        }));
    }

    /** Reads what the edit needs from VBoxSVC; completes on the FX thread, and fails if it cannot be done now. */
    CompletableFuture<QuickEditor> prepareQuickEdit(VmItem vm, QuickEdit edit)
    {
        String id = vm.id();
        CompletableFuture<SettingsOptions> options = client.settingsOptions(id);
        CompletableFuture<MachineSettings> settings = client.machineSettings(id);
        CompletableFuture<List<OsTypeInfo>> types = edit.kind() == QuickEdit.Kind.OS_TYPE
                ? client.guestOsTypes() : CompletableFuture.completedFuture(List.of());
        CompletableFuture<List<MediumChoice>> media = settings.thenCompose(s ->
        {
            MachineSettings.Attachment a = edit.attachment(s);
            return a == null ? CompletableFuture.completedFuture(List.of()) : client.mediumChoices(a.type());
        });
        return CompletableFuture.allOf(options, types, media).thenApplyAsync(v ->
        {
            SettingsOptions o = options.join();
            if (!edit.allowedIn(o.access()))
                throw new VBoxApiException(o.accessNote().isEmpty() ? "The machine's state does not allow this now."
                                                                    : o.accessNote(), 0, null);
            MachineSettings before = settings.join();
            return new QuickEditor(getScene().getWindow(), edit,
                                   new QuickEditor.Input(before, o, types.join(), media.join(), otherNames(id)),
                                   after -> saveSettings(vm, before, after, o.access()));
        }, Platform::runLater);
    }

    private Set<String> otherNames(String id)
    {
        return model.items().stream().filter(i -> !i.id().equals(id)).map(i -> i.nameProperty().get())
                    .collect(Collectors.toSet());
    }

    /**
     * Saves the Settings dialog's changes in the Activity panel, then rereads
     * the machine. access is what the dialog was opened with. A change of
     * disk encryption follows as an operation of its own, once the rest is
     * saved (so new disks are encrypted too): it rewrites every disk.
     */
    CompletableFuture<Void> saveSettings(VmItem vm, MachineSettings before, MachineSettings after,
                                         SettingsOptions.Access access)
    {
        String name = vm.nameProperty().get();
        MachineSettings.DiskEncryption e0 = before.encryption(), e1 = after.encryption();
        CompletableFuture<Void> saved = run("Saving the settings of " + name, vm,
                                            p -> applySettings(vm, before, after, access, Set.of()));
        if (!e0.changedBy(e1))
            return saved.thenRun(() -> refetch(vm.id()));
        String title = !e1.enabled() ? "Decrypting the disks of " + name
                       : e0.enabled() ? "Encrypting the disks of " + name + " anew"
                       : "Encrypting the disks of " + name;
        return saved.thenComposeAsync(v -> run(title, vm, p -> client.changeEncryption(vm.id(), e0, e1, p)),
                                      Platform::runLater)
                    .whenComplete((v, t) -> refetch(vm.id()));
    }

    /** Saves the settings; asks whether to force each disc the guest has locked, as the Qt GUI does. */
    private CompletableFuture<Void> applySettings(VmItem vm, MachineSettings before, MachineSettings after,
                                                  SettingsOptions.Access access, Set<String> force)
    {
        return client.applySettings(vm.id(), before, after, access, force).exceptionallyCompose(t ->
        {
            Throwable cause = t instanceof CompletionException && t.getCause() != null ? t.getCause() : t;
            if (!(cause instanceof MediumLockedException locked) || force.contains(locked.drive()))
                return CompletableFuture.failedFuture(t);
            return CompletableFuture.supplyAsync(() -> forceMediumAlert(vm, locked).showAndWait()
                                                           .filter(b -> b != ButtonType.CANCEL).isPresent(),
                                                 Platform::runLater)
                                    .thenCompose(yes ->
                                    {
                                        if (!yes)
                                            return CompletableFuture.failedFuture(t);
                                        Set<String> more = new HashSet<>(force);
                                        more.add(locked.drive());
                                        return applySettings(vm, before, after, access, more);
                                    });
        });
    }

    /** Asks whether to change a disc the guest has locked; package-private for DevCapture. */
    Alert forceMediumAlert(VmItem vm, MediumLockedException locked)
    {
        ButtonType go = new ButtonType("Force", ButtonBar.ButtonData.OK_DONE);
        Alert ask = new Alert(Alert.AlertType.CONFIRMATION, "", go, ButtonType.CANCEL);
        ask.initOwner(getScene().getWindow());
        ask.setTitle("Disc Locked");
        ask.setHeaderText("Change the disc in \"" + vm.nameProperty().get() + "\" anyway?");
        ask.setContentText(locked.getMessage() + "\n\nForce takes the disc out as if by hand: programs in the guest "
                           + "that are reading it may fail. It is safer to eject the disc in the guest first. With "
                           + "Cancel, none of the settings are saved.");
        ask.getDialogPane().lookupButton(go).getStyleClass().add(Styles.DANGER);
        ask.setGraphic(dialogIcon(Material2OutlinedAL.ALBUM, Styles.DANGER));
        return ask;
    }

    /**
     * Keeps a menu's recording item in step with the machine. The manager
     * gets no event when recording starts or stops (the machine's console
     * sends it, not VBoxSVC), so this asks each time the menu opens.
     */
    private void updateRecordItem(MenuItem item)
    {
        VmItem vm = tree.selectedMachine();
        item.setText("Start Recording");
        item.setOnAction(null);
        item.setDisable(true);
        if (vm == null || client == null || busy.contains(vm.id()) || !vm.accessibleProperty().get())
            return;
        VmState state = vm.stateProperty().get();
        if (state != VmState.RUNNING && state != VmState.PAUSED)
            return;
        client.recordingState(vm.id()).thenAcceptAsync(r ->
        {
            if (tree.selectedMachine() != vm)
                return;
            item.setText(r.recording() ? "Stop Recording" : "Start Recording");
            item.setOnAction(e -> toggleRecording(vm, r));
            item.setDisable(busy.contains(vm.id()));
        }, Platform::runLater);
    }

    private void toggleRecording(VmItem vm, RecordingState now)
    {
        List<String> old = now.recording() ? List.of()
                                           : now.files().stream().filter(f -> new File(f).exists()).toList();
        if (!old.isEmpty())
        {
            ButtonType replace = new ButtonType("Replace", ButtonBar.ButtonData.OK_DONE);
            Alert ask = new Alert(Alert.AlertType.CONFIRMATION, "", replace, ButtonType.CANCEL);
            ask.initOwner(getScene().getWindow());
            ask.setTitle("Start Recording");
            ask.setHeaderText("Replace the earlier recording?");
            ask.setContentText(String.join("\n", old) + "\n\nRecording overwrites this. To keep it, move it away or "
                               + "choose another file in Settings, Display, Recording.");
            ask.getDialogPane().lookupButton(replace).getStyleClass().add(Styles.DANGER);
            ask.setGraphic(dialogIcon(Material2OutlinedMZ.VIDEOCAM, Styles.DANGER));
            if (ask.showAndWait().filter(b -> b == replace).isEmpty())
                return;
        }
        String name = vm.nameProperty().get();
        run(now.recording() ? "Stopping the recording of " + name
                            : "Starting to record " + name + " to " + String.join(", ", now.files()),
            vm, p -> client.record(vm.id(), !now.recording()));
    }

    /** The machine called name, or null; used by DevCapture. */
    VmItem machineNamed(String name)
    {
        return model.items().stream().filter(i -> i.nameProperty().get().equals(name)).findFirst().orElse(null);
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
            SettingsDialog d = new SettingsDialog(getScene().getWindow(), settings.join(), options.join(),
                                                  types.join(), otherNames(id));
            d.setMediaSource(type -> client.mediumChoices(type, id));
            return d;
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
                         return new NewVmDialog(getScene().getWindow(), e.getKey(), e.getValue(), names,
                                                client::detectIso);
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

    /** Removes the selected machines; a group's only once they are selected themselves, as in the Qt manager. */
    private void removeMachines()
    {
        List<VmItem> vms = ableTo(MachineAction.REMOVE);
        if (vms.isEmpty() || !tree.onlyMachines())
            return;
        boolean many = vms.size() > 1;
        ButtonType deleteAll = new ButtonType("Delete All Files", ButtonBar.ButtonData.OTHER);
        ButtonType removeOnly = new ButtonType("Remove Only", ButtonBar.ButtonData.OK_DONE);
        Alert ask = new Alert(Alert.AlertType.CONFIRMATION, "", deleteAll, removeOnly, ButtonType.CANCEL);
        ask.initOwner(getScene().getWindow());
        ask.setTitle(many ? "Remove Virtual Machines" : "Remove Virtual Machine");
        ask.setHeaderText(MachineAction.REMOVE.question(names(vms)));
        String listed = MachineAction.listed(names(vms), tree.selectedMachines().size());
        ask.setContentText((many ? "Remove Only takes them off the list and keeps their files, so you can add them back "
                                   + "later.\n\nDelete All Files also deletes their settings, logs, snapshots and "
                                   + "virtual hard disks. ISO images in their own folders go too; "
                                 : "Remove Only takes it off the list and keeps its files, so you can add it back "
                                   + "later.\n\nDelete All Files also deletes its settings, logs, snapshots and "
                                   + "virtual hard disks. ISO images in its own folder go too; ")
                           + "images elsewhere are kept. This cannot be undone."
                           + (listed.isEmpty() ? "" : "\n\n" + listed));
        ask.getDialogPane().lookupButton(deleteAll).getStyleClass().add(Styles.DANGER);
        ask.setGraphic(dialogIcon(Material2OutlinedAL.DELETE_FOREVER, Styles.DANGER));
        ask.showAndWait().filter(b -> b != ButtonType.CANCEL).ifPresent(b ->
        {
            boolean delete = b == deleteAll;
            for (VmItem vm : stillAbleTo(MachineAction.REMOVE, vms))
                run((delete ? "Deleting " : "Removing ") + vm.nameProperty().get(), vm,
                    p -> client.removeVm(vm.id(), delete, p));
        });
    }

    private void takeSnapshot(VmItem vm)
    {
        askSnapshot(vm).ifPresent(t -> run("Taking snapshot of " + vm.nameProperty().get(), vm,
                                           p -> client.takeSnapshot(vm.id(), t[0], t[1], p)));
    }

    /** The Take Snapshot dialog: the name and description chosen, or empty if cancelled. */
    private java.util.Optional<String[]> askSnapshot(VmItem vm)
    {
        List<String> names = snapshots.names(vm);
        TextField name = new TextField(names.isEmpty() && vm.snapshotCountProperty().get() > 0
                                       ? "Snapshot " + (vm.snapshotCountProperty().get() + 1)
                                       : SnapshotSummary.nextName(names));
        TextArea description = new TextArea();
        description.setPrefRowCount(3);
        description.setPromptText("Optional");
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(12, 16, 4, 16));
        Label nameLabel = new Label("Name");
        Label descriptionLabel = new Label("Description");
        /* The text area would otherwise take the labels' room and leave them as "...". */
        for (Label l : List.of(nameLabel, descriptionLabel))
            l.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        grid.addRow(0, nameLabel, name);
        grid.addRow(1, descriptionLabel, description);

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
        return dialog.showAndWait().filter(b -> b == take)
                     .map(b -> new String[] { name.getText().trim(), description.getText() });
    }

    /**
     * Restores a snapshot. With changes since the last snapshot, the Qt GUI
     * offers to take a snapshot of the current state first (unticked), so
     * does this; ticked, the Take Snapshot dialog comes next.
     */
    private void restoreSnapshot(VmItem vm, SnapshotInfo s)
    {
        boolean modified = vm.currentStateModifiedProperty().get();
        CheckBox keep = new CheckBox("Take a snapshot of the current state first");
        ButtonType ok = new ButtonType("Restore", ButtonBar.ButtonData.OK_DONE);
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, "", ok, ButtonType.CANCEL);
        a.setGraphic(dialogIcon(Material2OutlinedMZ.SETTINGS_BACKUP_RESTORE, Styles.ACCENT));
        a.initOwner(getScene().getWindow());
        a.setTitle("Restore Snapshot");
        a.setHeaderText("Restore \"" + s.name() + "\"?");
        Label text = new Label(modified ? "The changes made since the last snapshot will be lost, unless a snapshot "
                                          + "of the current state is taken first."
                                        : "The machine returns to the state it had when this snapshot was taken.");
        text.setWrapText(true);
        a.getDialogPane().setContent(modified ? new VBox(12, text, keep) : text);
        if (a.showAndWait().filter(b -> b == ok).isEmpty())
            return;
        if (!keep.isSelected())
        {
            run("Restoring " + s.name(), vm, p -> client.restoreSnapshot(vm.id(), s.id(), p));
            return;
        }
        askSnapshot(vm).ifPresent(t -> run("Taking snapshot of " + vm.nameProperty().get() + ", then restoring "
                                           + s.name(), vm,
                                           p -> client.takeSnapshot(vm.id(), t[0], t[1], p)
                                                      .thenCompose(v -> client.restoreSnapshot(vm.id(), s.id(), p))));
    }

    private void deleteSnapshot(VmItem vm, SnapshotInfo s)
    {
        if (confirm(Material2OutlinedAL.DELETE_FOREVER, "Delete Snapshot", "Delete \"" + s.name() + "\"?",
                    "The snapshot's saved state goes away; its disk changes are merged. This cannot be undone.",
                    "Delete"))
            run("Deleting snapshot " + s.name(), vm, p -> client.deleteSnapshot(vm.id(), s.id(), p));
    }

    /* ------------------------------------------------------------------ */
    /* Preferences                                                        */
    /* ------------------------------------------------------------------ */

    private void openPreferences()
    {
        if (client == null)
            return;
        preparePreferencesDialog().thenAccept(d -> d.showAndWait().ifPresent(after ->
        {
            GlobalPreferences before = d.original();
            if (!after.equals(before))
                run("Saving preferences", null, p -> client.savePreferences(before, after));
        })).exceptionally(t ->
        {
            Platform.runLater(() -> showError("Could not read the preferences", t));
            return null;
        });
    }

    /** Reads the preferences and makes the dialog, on the FX thread; used by DevCapture too. */
    CompletableFuture<PreferencesDialog> preparePreferencesDialog()
    {
        return client.preferences().thenApplyAsync(prefs ->
                new PreferencesDialog(getScene().getWindow(), prefs, PreferencesCheck.languageIds(nlsFolder()),
                                      maxScale(), autoCaptureDefault()), Platform::runLater);
    }

    /** Where the Qt translations are: beside the binaries in a build, the shared folder in a Linux package. */
    private Path nlsFolder()
    {
        Path own = Path.of(vboxHome, "nls");
        return Files.isDirectory(own) ? own : Path.of("/usr/share/virtualbox/nls");
    }

    /** The Qt scale factor editor's limit: 100% plus 100% per device pixel of the densest screen. */
    static int maxScale()
    {
        double dpr = javafx.stage.Screen.getScreens().stream().mapToDouble(javafx.stage.Screen::getOutputScaleX)
                                        .max().orElse(1);
        return (int) Math.ceil(100 + 100 * dpr);
    }

    /**
     * What the Qt GUI does when auto-capture was never set: off in Linux
     * debug builds, on otherwise. The build type is not in the API, so a
     * debug output folder ("out/linux.amd64/debug/bin") is taken as the sign.
     */
    private boolean autoCaptureDefault()
    {
        boolean linux = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("linux");
        return !(linux && vboxHome.replace('\\', '/').contains("/debug/"));
    }

    /* ------------------------------------------------------------------ */
    /* Logs                                                               */
    /* ------------------------------------------------------------------ */

    /** The selected machines whose logs can be shown: all of them, if only accessible machines are selected. */
    private List<VmItem> logMachines()
    {
        List<VmItem> vms = tree.selectedMachines();
        if (client == null || !tree.onlyMachines() || vms.isEmpty()
            || !vms.stream().allMatch(vm -> vm.accessibleProperty().get()))
            return List.of();
        return vms;
    }

    private void showLogs()
    {
        List<VmItem> vms = logMachines();
        if (!vms.isEmpty())
            openLog(vms);
    }

    CompletableFuture<LogViewer> openLog(VmItem vm)
    {
        return openLog(List.of(vm));
    }

    /**
     * Shows the log window of these machines, reading their logs again: one
     * window per machine, or per set of machines shown together as the Qt
     * manager's Logs tool shows the selected ones.
     */
    CompletableFuture<LogViewer> openLog(List<VmItem> vms)
    {
        javafx.stage.Window owner = getScene().getWindow();
        String key = String.join(",", vms.stream().map(VmItem::id).toList());
        return readLogOptions().thenCompose(x ->
        {
            LogViewer v = logViewers.get(key);
            if (v == null || v.getOwner() != owner)
            {
                if (v != null)
                    v.close();
                v = new LogViewer(owner, vms.stream().map(vm -> LogViewer.Source.ofMachine(
                                          client, vm.id(), vm.nameProperty().get())).toList(),
                                  this::keysFor, darkProperty(), logOptions);
                logViewers.put(key, v);
            }
            return show(v);
        });
    }

    /**
     * Reads the log windows' options once; from then on a change in any log
     * window is saved in the global extra data, where the Qt viewer reads it.
     */
    private CompletableFuture<Void> readLogOptions()
    {
        if (logOptionsRead != null)
            return logOptionsRead;
        logOptionsRead = ToolsWindow.onFx(client.globalExtraData(LogViewerOptions.KEY), (m, t) ->
        {
            if (t == null)
                logOptions.set(LogViewerOptions.parse(m.get(LogViewerOptions.KEY)));
            logOptions.addListener((o, was, now) ->
            {
                if (client != null)
                    client.setGlobalExtraData(Map.of(LogViewerOptions.KEY, now.format())).whenComplete((v, e) ->
                    {
                        if (e != null)
                            Platform.runLater(() -> operations.start("Saving the log windows' options")
                                                              .fail(describe(e)));
                    });
            });
        });
        return logOptionsRead;
    }

    /** Help > VBoxSVC Log: the service's own logs, in the same kind of window. */
    CompletableFuture<LogViewer> openServiceLog()
    {
        if (client == null)
            return CompletableFuture.failedFuture(new IllegalStateException("Not connected"));
        javafx.stage.Window owner = getScene().getWindow();
        if (serviceLog == null || serviceLog.getOwner() != owner)
        {
            if (serviceLog != null)
                serviceLog.close();
            serviceLog = new LogViewer(owner, List.of(LogViewer.Source.ofService(client)), this::keysFor,
                                       darkProperty(), logOptions);
        }
        return readLogOptions().thenCompose(x -> show(serviceLog));
    }

    /** Help > Installation Logs: what VirtualBox's Linux installer and kernel module setup wrote. */
    CompletableFuture<LogViewer> openInstallationLogs()
    {
        if (client == null)
            return CompletableFuture.failedFuture(new IllegalStateException("Not connected"));
        javafx.stage.Window owner = getScene().getWindow();
        if (installLog == null || installLog.getOwner() != owner)
        {
            if (installLog != null)
                installLog.close();
            installLog = new LogViewer(owner, List.of(LogViewer.Source.ofInstallation(client)), this::keysFor,
                                       darkProperty(), logOptions);
        }
        return readLogOptions().thenCompose(x -> show(installLog));
    }

    private static CompletableFuture<LogViewer> show(LogViewer viewer)
    {
        viewer.show();
        viewer.toFront();
        return viewer.reload().thenApply(x -> viewer);
    }

    /* ------------------------------------------------------------------ */
    /* Groups                                                             */
    /* ------------------------------------------------------------------ */

    /**
     * Whether a machine, or every machine in a group, can change groups now.
     * Main only allows it while a machine is not running, and the Qt manager
     * does not let such rows be dragged either.
     */
    private boolean canMove(Object item)
    {
        if (client == null)
            return false;
        List<VmItem> vms = item instanceof VmItem vm ? List.of(vm)
                                                     : tree.machinesUnder(((MachineTree.GroupNode) item).path());
        return !vms.isEmpty() && vms.stream().allMatch(vm -> !busy.contains(vm.id()) && vm.accessibleProperty().get()
                                                             && vm.stateProperty().get().canStart());
    }

    private void fillMoveMenu(Menu menu)
    {
        menu.getItems().clear();
        List<MachineTree.Row> rows = tree.rowsToMove();
        List<VmItem> vms = tree.selectedMachines();
        boolean ok = tree.onlyMachines() && vms.stream().allMatch(this::canMove);
        menu.setDisable(!ok);
        if (!ok)
            return;
        for (String path : tree.groupPaths())
        {
            MenuItem i = new MenuItem(groupLabel(path));
            i.setDisable(vms.stream().allMatch(vm -> vm.groupPaths().contains(path)));
            i.setOnAction(e -> drop(new MachineTree.Drop(rows, path, null, null, false)));
            menu.getItems().add(i);
        }
        MenuItem newGroup = new MenuItem("New Group…", Icons.of(Material2OutlinedAL.CREATE_NEW_FOLDER));
        newGroup.setOnAction(e -> newGroup(rows));
        menu.getItems().addAll(new SeparatorMenuItem(), newGroup);
    }

    private static String childPath(String parent, String name)
    {
        return parent.equals("/") ? "/" + name : parent + "/" + name;
    }

    /** The names of the groups right in group parent. */
    private Set<String> subgroupNames(String parent)
    {
        return tree.groupPaths().stream().filter(p -> !p.equals("/") && MachineTree.parentOf(p).equals(parent))
                   .map(p -> p.substring(p.lastIndexOf('/') + 1)).collect(Collectors.toSet());
    }

    private static String groupLabel(String path)
    {
        return path.equals("/") ? "Top Level" : path.substring(1);
    }

    /** Asks for a name, then moves the machines into a new group beside the (first) one, which they are shown in. */
    private void newGroup(List<MachineTree.Row> rows)
    {
        String parent = rows.get(0).from();
        String what = rows.size() == 1 ? ((VmItem) rows.get(0).item()).nameProperty().get() + " moves"
                                       : rows.size() + " machines move";
        TextField name = new TextField();
        name.setPromptText("Lab");
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Name", name);
        ToolsWindow.row(g, 1, "", ToolsWindow.note("The group is made in " + groupLabel(parent) + ", and "
                                                   + what + " into it."));
        Dialog<String> d = ToolsWindow.form(getScene().getWindow(), "New Group", Material2OutlinedAL.CREATE_NEW_FOLDER,
                "Create", g,
                () ->
                {
                    String problem = GroupMoves.nameProblem(name.getText().strip(), machineNames());
                    return problem == null ? List.of() : List.of(problem);
                },
                () -> name.getText().strip(), name.textProperty());
        Platform.runLater(name::requestFocus);
        d.showAndWait().ifPresent(n -> drop(new MachineTree.Drop(rows, childPath(parent, n), null, null, false)));
    }

    /* ------------------------------------------------------------------ */
    /* Search, rename, ungroup, sort                                      */
    /* ------------------------------------------------------------------ */

    private javafx.scene.Node searchBar()
    {
        search.setPromptText("Search machines");
        search.setLeft(Icons.of(Material2OutlinedMZ.SEARCH));
        Button clear = new Button(null, Icons.of(Material2OutlinedAL.CLOSE));
        clear.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT, Styles.SMALL);
        clear.setCursor(javafx.scene.Cursor.DEFAULT);
        clear.setOnAction(e -> search.clear());
        clear.visibleProperty().bind(search.textProperty().isNotEmpty());
        clear.setTooltip(new javafx.scene.control.Tooltip("Show all machines (Esc)"));
        search.setRight(clear);
        search.setTooltip(new javafx.scene.control.Tooltip(
                "Finds machines by name, OS type, state or group; every word must match"));
        search.textProperty().subscribe(q -> tree.setFilter(q));
        search.setOnKeyPressed(e ->
        {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE)
            {
                search.clear();
                tree.requestFocus();
                e.consume();
            }
            else if (e.getCode() == javafx.scene.input.KeyCode.ENTER || e.getCode() == javafx.scene.input.KeyCode.DOWN)
            {
                if (tree.selectedMachine() == null)
                    tree.selectFirstMachine();
                tree.requestFocus();
                e.consume();
            }
        });
        HBox bar = new HBox(search);
        HBox.setHgrow(search, javafx.scene.layout.Priority.ALWAYS);
        bar.setPadding(new Insets(6, 6, 6, 6));
        bar.getStyleClass().add("search-bar");
        return bar;
    }

    /** Ctrl+F: to the search field, with what is there selected. */
    private void focusSearch()
    {
        search.requestFocus();
        search.selectAll();
    }

    /** The group a Group menu action is about: the selected group, or for Sort the selected machine's group. */
    private MachineTree.GroupNode selectedGroupNode()
    {
        return tree.selectedGroup();
    }

    private String sortTarget()
    {
        MachineTree.GroupNode g = tree.selectedGroup();
        if (g != null)
            return g.path();
        return tree.onlyMachines() ? tree.selectedParentGroup() : null;
    }

    private Map<String, List<String>> currentGroups()
    {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        for (VmItem vm : model.items())
            groups.put(vm.id(), vm.groupPaths());
        return groups;
    }

    /** Asks for the group's new name; Main's rules and the names beside it are checked as it is typed. */
    private void renameGroup(MachineTree.GroupNode g)
    {
        String parent = MachineTree.parentOf(g.path());
        Set<String> siblings = subgroupNames(parent);
        TextField name = new TextField(g.name());
        GridPane grid = ToolsWindow.grid();
        ToolsWindow.row(grid, 0, "Name", name);
        ToolsWindow.row(grid, 1, "", ToolsWindow.note("Every machine in " + groupLabel(g.path())
                                                      + " and its subgroups is saved with the new name."));
        Dialog<String> d = ToolsWindow.form(getScene().getWindow(), "Rename Group", Material2OutlinedAL.EDIT,
                "Rename", grid,
                () ->
                {
                    String problem = GroupMoves.renameProblem(g.path(), name.getText().strip(), siblings,
                                                              machineNames());
                    return problem == null ? List.of() : List.of(problem);
                },
                () -> name.getText().strip(), name.textProperty());
        Platform.runLater(() -> { name.requestFocus(); name.selectAll(); });
        d.showAndWait().filter(n -> !n.equals(g.name())).ifPresent(n -> renameGroup(g.path(), n));
    }

    /** Renames group path to newName; package-private for DevCapture. */
    CompletableFuture<Void> renameGroup(String path, String newName)
    {
        String parent = MachineTree.parentOf(path);
        String oldName = path.substring(path.lastIndexOf('/') + 1);
        Map<String, List<String>> changes = GroupMoves.renameGroup(currentGroups(), path, newName);
        GroupDefinitions defs = tree.definitions();
        Map<String, String> layout = defs.renameGroup(parent, tree.layoutOf(parent), oldName, newName);
        String target = childPath(parent, newName);
        return applyGroupChange("Renaming group " + oldName + " to " + newName, layout, changes,
                                GroupDefinitions.itemDefinition(true, target));
    }

    /** Ungroup: the group's machines and subgroups move up into its parent, where it was. */
    CompletableFuture<Void> ungroup(String path)
    {
        String parent = MachineTree.parentOf(path);
        String name = path.substring(path.lastIndexOf('/') + 1);
        Map<String, List<String>> changes = GroupMoves.ungroup(currentGroups(), path);
        GroupDefinitions defs = tree.definitions();
        Map<String, String> layout = defs.ungroup(parent, tree.layoutOf(parent), name, tree.layoutOf(path));
        return applyGroupChange("Ungrouping " + name, layout, changes, null);
    }

    /** Sorts group path's subgroups, then its machines, by name; only the stored order changes. */
    CompletableFuture<Void> sortGroup(String path)
    {
        Map<String, String> names = new HashMap<>();
        for (VmItem vm : model.items())
            names.put(vm.id().toLowerCase(), vm.nameProperty().get());
        GroupDefinitions defs = tree.definitions();
        Map<String, String> layout = defs.sort(path, tree.layoutOf(path), id -> names.get(id.toLowerCase()));
        return applyGroupChange("Sorting " + groupLabel(path), layout, Map.of(), null);
    }

    /**
     * Shows a new layout at once and stores it (GUI/GroupDefinitions*), then
     * saves each machine whose groups change, in the Activity panel. On a
     * failure the tree is read again, to show where the machines really are.
     *
     * @param select an item definition to select once the machines moved, or null
     */
    private CompletableFuture<Void> applyGroupChange(String title, Map<String, String> layout,
                                                     Map<String, List<String>> changes, String select)
    {
        tree.setDefinitions(tree.definitions()); /* A change of order shows at once. */
        CompletableFuture<Void> saveLayout = client.setGlobalExtraData(layout);
        if (changes.isEmpty())
            return saveLayout;
        return run(title, null, p -> saveLayout.thenCompose(v -> client.setGroups(changes, p)).thenCompose(v ->
                {
                    /* Read the machines here, as the events about them may come later than select needs them. */
                    List<CompletableFuture<Void>> read = changes.keySet().stream()
                            .map(id -> client.machine(id).thenAcceptAsync(model::upsert, Platform::runLater)).toList();
                    return CompletableFuture.allOf(read.toArray(CompletableFuture[]::new));
                }))
                .whenComplete((v, t) -> Platform.runLater(() ->
                {
                    if (t != null)
                        reload();
                    else if (select != null)
                        tree.select(select);
                }));
    }

    /**
     * Carries out a drop or a Move to Group: the new order is stored at once
     * (GUI/GroupDefinitions, as the Qt manager keeps it), then each machine
     * that changes group is saved in the Activity panel.
     */
    CompletableFuture<Void> drop(MachineTree.Drop d)
    {
        Map<String, List<String>> before = currentGroups();
        Map<String, List<String>> groups = new LinkedHashMap<>(before);
        GroupDefinitions defs = tree.definitions();
        Map<String, String> layout = new LinkedHashMap<>();
        List<MachineTree.Row> rows = new ArrayList<>(d.rows());
        String to = d.to();
        if (d.with() != null)
        {
            to = childPath(d.to(), GroupMoves.newGroupName(subgroupNames(d.to()), machineNames()));
            rows.add(0, new MachineTree.Row(d.with(), d.to(), false));
        }
        if (!to.equals("/") && !tree.groupPaths().contains(to))
        {
            String parent = MachineTree.parentOf(to);
            layout.putAll(defs.placeBefore(parent, tree.layoutOf(parent),
                                           new Child(true, to.substring(to.lastIndexOf('/') + 1), true), null));
        }
        for (MachineTree.Row row : rows)
        {
            /* The machine that others are dropped on always moves into the new group, as in the Qt manager. */
            boolean copy = d.copy() && row.item() != d.with();
            Child child;
            if (row.item() instanceof VmItem vm)
            {
                groups.putAll(GroupMoves.moveMachine(groups, vm.id(), row.from(), to, copy));
                child = new Child(false, vm.id(), false);
            }
            else
            {
                MachineTree.GroupNode g = (MachineTree.GroupNode) row.item();
                try
                {
                    groups.putAll(GroupMoves.moveGroup(groups, g.path(), to));
                }
                catch (IllegalArgumentException e)
                {
                    return CompletableFuture.failedFuture(e);
                }
                child = new Child(true, g.name(), row.expanded());
                String target = GroupMoves.movedPath(g.path(), to);
                if (!target.equals(g.path()))
                    layout.putAll(defs.moveGroup(g.path(), target));
            }
            if (!copy && !row.from().equals(to))
                layout.putAll(defs.remove(row.from(), child));
            layout.putAll(defs.placeBefore(to, tree.layoutOf(to), child, d.before()));
        }
        Map<String, List<String>> changes = new LinkedHashMap<>(groups);
        changes.entrySet().removeIf(e -> e.getValue().equals(before.get(e.getKey())));
        String what = rows.size() > 1 ? rows.size() + " machines"
                      : rows.get(0).item() instanceof VmItem vm ? vm.nameProperty().get()
                      : "group " + ((MachineTree.GroupNode) rows.get(0).item()).name();
        String title = (d.copy() ? "Adding " : "Moving ") + what + " to " + groupLabel(to);
        return applyGroupChange(title, layout, changes,
                                d.with() == null ? null : GroupDefinitions.itemDefinition(true, to));
    }

    /** For DevCapture: one of search:TEXT, rename:/PATH=NAME, ungroup:/PATH, sort:/PATH. */
    CompletableFuture<Void> groupOpForCapture(String op)
    {
        String arg = op.substring(op.indexOf(':') + 1);
        return switch (op.substring(0, op.indexOf(':')))
        {
            case "search" ->
            {
                search.setText(arg);
                yield CompletableFuture.completedFuture(null);
            }
            case "rename" -> renameGroup(arg.substring(0, arg.indexOf('=')), arg.substring(arg.indexOf('=') + 1));
            case "ungroup" -> ungroup(arg);
            case "sort" -> sortGroup(arg);
            default -> CompletableFuture.failedFuture(new IllegalArgumentException(op));
        };
    }

    /** For DevCapture: presses the button of one machine action, or runs move:FOLDER or add:FILE. */
    void machineOpForCapture(String op)
    {
        String arg = op.substring(op.indexOf(':') + 1);
        switch (op.substring(0, op.length() - (arg.equals(op) ? 0 : arg.length() + 1)))
        {
            case "start", "show" -> startBtn.fire();
            case "headless" -> headlessBtn.fire();
            case "detachable" -> detachableBtn.fire();
            case "pause", "resume" -> pauseBtn.fire();
            case "reset" -> resetBtn.fire();
            case "discard" -> discardBtn.fire();
            case "save" -> saveBtn.fire();
            case "poweroff" -> powerOffBtn.fire();
            case "folder" -> folderBtn.fire();
            case "move" -> moveVm(tree.selectedMachine(), arg);
            case "add" -> addMachine(arg);
            /* Machines by name and groups by path, separated by commas. */
            case "select" -> tree.selectAll(java.util.Arrays.stream(arg.split(",")).map(n -> n.startsWith("/")
                    ? GroupDefinitions.itemDefinition(true, n)
                    : GroupDefinitions.itemDefinition(false, machineNamed(n).id())).toList());
            case "details" -> System.out.println("vboxfx: layout " + details.opForCapture(arg));
            /* edit:KIND, or edit:DRIVE/CONTROLLER/PORT/DEVICE and edit:NETWORK/SLOT. */
            case "edit" ->
            {
                String[] p = arg.split("/");
                QuickEdit.Kind kind = QuickEdit.Kind.valueOf(p[0]);
                details.clickForCapture(p.length == 4 ? new QuickEdit(kind, p[1], Integer.parseInt(p[2]),
                                                                      Integer.parseInt(p[3]))
                                        : new QuickEdit(kind, "", p.length == 2 ? Integer.parseInt(p[1]) : 0, 0));
            }
            case "tab" -> selectTab(Integer.parseInt(arg));
            case "activity" -> System.out.println("vboxfx: activity " + vmActivity.stateForCapture());
            case "preview" -> System.out.println("vboxfx: preview " + details.previewForCapture());
            default -> throw new IllegalArgumentException(op);
        }
    }

    /** For DevCapture: selects vm and opens its context menu. */
    void selectForCapture(VmItem vm)
    {
        tree.select(GroupDefinitions.itemDefinition(false, vm.id()));
    }

    void showContextMenuForCapture()
    {
        tree.getContextMenu().show(tree, javafx.geometry.Side.BOTTOM, 40, -400);
    }

    boolean idleForCapture()
    {
        return operations.runningCount() == 0;
    }

    /** For DevCapture: moves the machine called name into group "to", at the end, as a drop there would. */
    CompletableFuture<Void> moveForCapture(String name, String to)
    {
        VmItem vm = model.items().stream().filter(i -> i.nameProperty().get().equals(name)).findFirst().orElse(null);
        if (vm == null)
            return CompletableFuture.failedFuture(new IllegalArgumentException("No machine called " + name));
        return drop(new MachineTree.Drop(List.of(new MachineTree.Row(vm, vm.groupPaths().get(0), false)), to, null,
                                         null, false));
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
        withKeys(quitItem, "Exit");
        quitItem.setOnAction(e -> quit.run());
        /* The Qt manager's shortcuts, by its action IDs. */
        MenuItem importItem = new MenuItem("Import Appliance…", Icons.of(Material2OutlinedMZ.UNARCHIVE));
        withKeys(importItem, "ImportAppliance");
        importItem.setOnAction(e -> importAppliance());
        importItem.disableProperty().bind(newBtn.disableProperty());
        MenuItem exportItem = new MenuItem("Export Appliance…", Icons.of(Material2OutlinedAL.FILE_UPLOAD));
        withKeys(exportItem, "ExportAppliance");
        exportItem.setOnAction(e -> exportAppliance());
        exportItem.disableProperty().bind(newBtn.disableProperty());
        MenuItem prefsItem = new MenuItem("Preferences…", Icons.of(Material2OutlinedMZ.TUNE));
        withKeys(prefsItem, "Preferences");
        prefsItem.setOnAction(e -> openPreferences());
        prefsItem.disableProperty().bind(newBtn.disableProperty());
        MenuItem addItem = new MenuItem("Add Machine…", Icons.of(Material2OutlinedAL.LIBRARY_ADD));
        withKeys(addItem, "AddVM");
        addItem.setOnAction(e -> addMachine());
        addItem.disableProperty().bind(newBtn.disableProperty());
        Menu file = new Menu("File", null,
                             item("New Machine…", Material2OutlinedAL.ADD_CIRCLE_OUTLINE, "NewVM", newBtn),
                             addItem,
                             new SeparatorMenuItem(),
                             importItem, exportItem,
                             new SeparatorMenuItem(),
                             prefsItem,
                             new SeparatorMenuItem(),
                             withKeys(item("Refresh", Material2OutlinedMZ.REFRESH, null, refreshBtn), "", "F5"),
                             new SeparatorMenuItem(),
                             quitItem);

        MenuItem snapshot = new MenuItem("Take Snapshot…", Icons.of(Material2OutlinedAL.ADD_A_PHOTO));
        snapshot.setOnAction(e -> withMachine(this::takeSnapshot));
        MenuItem clone = new MenuItem("Clone…", Icons.of(Material2OutlinedAL.CONTENT_COPY));
        withKeys(clone, "CloneVM");
        clone.setOnAction(e -> withMachine(this::cloneVm));
        MenuItem showLog = new MenuItem("Show Log…", Icons.of(Material2OutlinedAL.ARTICLE));
        withKeys(showLog, "ToolsMachineLogViewer");
        showLog.setOnAction(e -> showLogs());
        Menu moveTo = new Menu("Move to Group", Icons.of(Material2OutlinedAL.FOLDER));
        MenuItem record = new MenuItem("Start Recording", Icons.of(Material2OutlinedMZ.VIDEOCAM));
        MenuItem shortcut = new MenuItem("Create Shortcut on Desktop",
                                         Icons.of(Material2OutlinedAL.ADD_TO_HOME_SCREEN));
        withKeys(shortcut, "CreateVMAlias");
        shortcut.setOnAction(e -> createShortcuts());
        /* Qt writes .lnk files on Windows and aliases on macOS, which this does not do yet. */
        shortcut.setVisible(DesktopShortcut.supported(System.getProperty("os.name", "")));
        Menu machine = new Menu("Machine", null,
                                withKeys(startItem(), "StartVMNormal"),
                                withKeys(startItems().get(0), "StartVMHeadless"),
                                withKeys(startItems().get(1), "StartVMDetachable"),
                                new SeparatorMenuItem(),
                                withKeys(pauseItem(), "PauseVM"),
                                item("Reset…", Material2OutlinedMZ.REPLAY, "ResetVM", resetBtn),
                                item("Shut Down", Material2OutlinedMZ.POWER_SETTINGS_NEW, "ACPIShutdownVM", acpiBtn),
                                item("Save State", Material2OutlinedMZ.SAVE, "SaveVM", saveBtn),
                                item("Power Off", Material2OutlinedMZ.POWER_OFF, "PowerOffVM", powerOffBtn),
                                item("Discard Saved State…", Material2OutlinedAL.DELETE_SWEEP, "DiscardVM", discardBtn),
                                new SeparatorMenuItem(),
                                item("Settings…", Material2OutlinedMZ.SETTINGS, "SettingsVM", settingsBtn),
                                clone,
                                item("Move…", Material2OutlinedMZ.SUBDIRECTORY_ARROW_RIGHT, "MoveVM", moveBtn),
                                snapshot,
                                record,
                                moveTo,
                                new SeparatorMenuItem(),
                                showLog,
                                item("Show in File Manager", Material2OutlinedAL.FOLDER_OPEN, "ShowVMInFileManager",
                                     folderBtn),
                                shortcut,
                                new SeparatorMenuItem(),
                                item("Remove…", Material2OutlinedAL.DELETE, "RemoveVM", removeBtn));
        machine.setOnShowing(e ->
        {
            VmItem vm = tree.selectedMachine();
            snapshot.setDisable(!(vm != null && client != null && !busy.contains(vm.id())
                                  && vm.accessibleProperty().get()));
            clone.setDisable(snapshot.isDisable());
            showLog.setDisable(logMachines().isEmpty());
            shortcut.setDisable(!tree.onlyMachines() || tree.selectedMachines().isEmpty());
            updateRecordItem(record);
            fillMoveMenu(moveTo);
        });

        MenuItem renameItem = new MenuItem("Rename Group…", Icons.of(Material2OutlinedAL.EDIT));
        withKeys(renameItem, "RenameVMGroup", "F2");
        renameItem.setOnAction(e -> { if (selectedGroupNode() != null) renameGroup(selectedGroupNode()); });
        MenuItem ungroupItem = new MenuItem("Ungroup", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        ungroupItem.setOnAction(e -> { if (selectedGroupNode() != null) ungroup(selectedGroupNode().path()); });
        MenuItem sortItem = new MenuItem("Sort", Icons.of(Material2OutlinedMZ.SORT_BY_ALPHA));
        sortItem.setOnAction(e -> { if (sortTarget() != null) sortGroup(sortTarget()); });
        MenuItem searchItem = new MenuItem("Search", Icons.of(Material2OutlinedMZ.SEARCH));
        withKeys(searchItem, "SearchVM");
        searchItem.setOnAction(e -> focusSearch());
        Menu groupMenu = new Menu("Group", null, renameItem, ungroupItem, new SeparatorMenuItem(), sortItem,
                                  searchItem);
        groupMenu.setOnShowing(e -> updateGroupItems(renameItem, ungroupItem, sortItem));
        /* Accelerators fire without the menu being shown: check again there. */
        updateGroupItems(renameItem, ungroupItem, sortItem);
        tree.selectionVersionProperty().subscribe(v -> updateGroupItems(renameItem, ungroupItem, sortItem));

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
        MenuItem service = new MenuItem("VBoxSVC Log…", Icons.of(Material2OutlinedAL.ARTICLE));
        service.setOnAction(e -> openServiceLog());
        service.disableProperty().bind(newBtn.disableProperty());
        MenuItem installation = new MenuItem("Installation Logs…", Icons.of(Material2OutlinedAL.ARTICLE));
        installation.setOnAction(e -> openInstallationLogs());
        installation.disableProperty().bind(newBtn.disableProperty());
        MenuItem update = new MenuItem("Check for Updates…", Icons.of(Material2OutlinedMZ.UPDATE));
        update.setOnAction(e -> checkForUpdates());
        update.disableProperty().bind(newBtn.disableProperty());
        Menu help = new Menu("Help", null, service, installation, new SeparatorMenuItem(), withKeys(update, "Update"),
                             withKeys(about, "About"));

        MenuBar bar = new MenuBar(file, machine, groupMenu, toolsMenu, view, help);
        bar.getStyleClass().add("app-menu-bar");
        return bar;
    }

    /** The Tools entries, for the toolbar button and the menu (an item can be in one place only). */
    private List<MenuItem> toolItems(boolean accelerators)
    {
        /* shortcut: the Qt manager's action ID for the same tool. */
        record Entry(String text, Ikon icon, String shortcut, String tab) {}
        List<Entry> entries = List.of(new Entry("Media…", Material2OutlinedMZ.STORAGE, "VirtualMediaManager",
                                                ToolsWindow.MEDIA),
                                      new Entry("Networks…", Material2OutlinedAL.DEVICE_HUB, "HostNetworkManager",
                                                ToolsWindow.NETWORKS),
                                      new Entry("Extension Packs…", Material2OutlinedAL.EXTENSION, "ExtensionPackManager",
                                                ToolsWindow.EXTENSION_PACKS),
                                      new Entry("VM Activity Overview…", Material2OutlinedMZ.SHOW_CHART,
                                                "ToolsGlobalVMActivityOverview",
                                                ToolsWindow.ACTIVITY));
        return entries.stream().map(e ->
        {
            MenuItem item = new MenuItem(e.text(), Icons.of(e.icon()));
            if (accelerators)
                withKeys(item, e.shortcut());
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
            tools = new ToolsWindow(owner, client, this::runTool, darkProperty(), model.items(), this::showActivity,
                                    shortcuts);
        }
        ToolsWindow window = tools;
        return window.showTab(tab).thenApply(v -> window);
    }

    private <T> CompletableFuture<T> runTool(String title, Function<DoubleConsumer, CompletableFuture<T>> work)
    {
        return run(title, null, work);
    }

    /** Gives a menu item the keys set for a Qt manager action, now and whenever they change. */
    private MenuItem withKeys(MenuItem item, String shortcut)
    {
        return withKeys(item, shortcut, "");
    }

    /** The same, with keys of this manager's own for when none are set and no other action uses them. */
    private MenuItem withKeys(MenuItem item, String shortcut, String own)
    {
        item.acceleratorProperty().bind(shortcuts.map(keys ->
        {
            String k = keys.getOrDefault(shortcut, "");
            return keyCombination(!k.isEmpty() || isUsed(keys, own) ? k : own);
        }));
        return item;
    }

    private static boolean isUsed(Map<String, String> shortcuts, String keys)
    {
        return Shortcuts.actions(Shortcuts.Pool.MANAGER).stream()
                        .anyMatch(a -> a.scope().isEmpty() && keys.equals(shortcuts.get(a.id())));
    }

    /** The keys for a Qt manager action, or null; for the log windows. */
    private KeyCombination keysFor(String shortcut)
    {
        return keyCombination(shortcuts.get().getOrDefault(shortcut, ""));
    }

    /** Keys that are typed as text are left out: a menu would take them from the search field. */
    private static KeyCombination keyCombination(String keys)
    {
        return QtKeys.isTyping(keys) ? null : QtKeys.combination(keys);
    }

    /**
     * A menu item that fires source and is enabled exactly when source is.
     *
     * @param shortcut the Qt manager's action ID to take the keys from, or null
     */
    private MenuItem item(String text, Ikon icon, String shortcut, ButtonBase source)
    {
        MenuItem item = new MenuItem(text, Icons.of(icon));
        if (shortcut != null)
            withKeys(item, shortcut);
        item.setOnAction(e -> source.fire());
        item.disableProperty().bind(source.disableProperty());
        return item;
    }

    /** The same for a button whose text and icon follow the machine's state. */
    private MenuItem liveItem(ButtonBase source, Ikon off, Ikon on, String onText)
    {
        MenuItem item = item(source.getText(), off, null, source);
        item.textProperty().bind(source.textProperty());
        source.textProperty().subscribe(t -> item.setGraphic(Icons.of(t.equals(onText) ? on : off)));
        return item;
    }

    private MenuItem startItem()
    {
        return liveItem(startBtn, Material2OutlinedMZ.PLAY_ARROW, Material2OutlinedMZ.OPEN_IN_BROWSER, "Show");
    }

    private MenuItem pauseItem()
    {
        return liveItem(pauseBtn, Material2OutlinedMZ.PAUSE, Material2OutlinedMZ.PLAY_CIRCLE_OUTLINE, "Resume");
    }

    /** The other ways to start, for the toolbar button and the menus. */
    private List<MenuItem> startItems()
    {
        return List.of(item("Start Headless", Material2OutlinedMZ.VISIBILITY_OFF, null, headlessBtn),
                       item("Start Detachable", Material2OutlinedMZ.OPEN_IN_NEW, null, detachableBtn));
    }

    /** Help > Check for Updates: the check runs in Activity, and its answer comes in a dialog, as in Qt. */
    private void checkForUpdates()
    {
        if (client == null)
            return;
        run("Checking for a new version of VirtualBox", null, p -> client.checkForUpdates(p))
                .thenAccept(r -> Platform.runLater(() -> showUpdate(r)));
    }

    private void showUpdate(UpdateCheck r)
    {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.initOwner(getScene().getWindow());
        a.setTitle("Check for Updates");
        if (!r.available())
        {
            a.setHeaderText(r.state().equals("NotAvailable") ? "Nothing to update" : "No answer");
            a.setContentText(r.state().equals("NotAvailable")
                             ? "You are already running the most recent version of VirtualBox."
                             : "The update server's answer could not be read (" + r.state() + ").");
            a.showAndWait();
            return;
        }
        a.setHeaderText("New version found");
        a.setGraphic(dialogIcon(Material2OutlinedMZ.UPDATE, Styles.ACCENT));
        Label text = new Label("VirtualBox " + r.version() + " has been released. You can download it here:");
        text.setWrapText(true);
        javafx.scene.control.Hyperlink link = new javafx.scene.control.Hyperlink(r.downloadUrl());
        link.setOnAction(e ->
        {
            try
            {
                new ProcessBuilder(FolderCommand.forUrl(System.getProperty("os.name", ""), r.downloadUrl()))
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            }
            catch (java.io.IOException ex)
            {
                operations.start("Opening " + r.downloadUrl()).fail(describe(ex));
            }
        });
        a.getDialogPane().setContent(new VBox(6, text, link));
        a.showAndWait();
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

    /**
     * Rename and Ungroup need a group whose machines can all change groups now
     * (Main refuses running ones; the Qt manager disables these then too).
     * Sort only changes the stored order, so it is always possible. None of
     * them while searching: the tree does not show the whole group then.
     */
    private void updateGroupItems(MenuItem rename, MenuItem ungroup, MenuItem sort)
    {
        MachineTree.GroupNode g = selectedGroupNode();
        boolean editable = g != null && client != null && !tree.isFiltered() && canMove(g);
        rename.setDisable(!editable);
        ungroup.setDisable(!editable);
        sort.setDisable(client == null || tree.isFiltered() || sortTarget() == null);
    }

    private ContextMenu buildContextMenu()
    {
        MenuItem start = startItem();
        MenuItem headless = startItems().get(0);
        MenuItem detachable = startItems().get(1);
        MenuItem pause = pauseItem();
        MenuItem reset = item("Reset…", Material2OutlinedMZ.REPLAY, null, resetBtn);
        MenuItem discard = item("Discard Saved State…", Material2OutlinedAL.DELETE_SWEEP, null, discardBtn);
        MenuItem move = item("Move…", Material2OutlinedMZ.SUBDIRECTORY_ARROW_RIGHT, null, moveBtn);
        MenuItem folder = item("Show in File Manager", Material2OutlinedAL.FOLDER_OPEN, null, folderBtn);
        MenuItem snapshot = new MenuItem("Take Snapshot…", Icons.of(Material2OutlinedAL.ADD_A_PHOTO));
        snapshot.setOnAction(e -> withMachine(this::takeSnapshot));
        MenuItem settings = new MenuItem("Settings…", Icons.of(Material2OutlinedMZ.SETTINGS));
        settings.setOnAction(e -> settingsBtn.fire());
        MenuItem clone = new MenuItem("Clone…", Icons.of(Material2OutlinedAL.CONTENT_COPY));
        clone.setOnAction(e -> withMachine(this::cloneVm));
        MenuItem remove = new MenuItem("Remove…", Icons.of(Material2OutlinedAL.DELETE));
        remove.setOnAction(e -> removeBtn.fire());
        MenuItem showLog = new MenuItem("Show Log…", Icons.of(Material2OutlinedAL.ARTICLE));
        showLog.setOnAction(e -> showLogs());
        Menu moveTo = new Menu("Move to Group", Icons.of(Material2OutlinedAL.FOLDER));
        MenuItem renameItem = new MenuItem("Rename Group…", Icons.of(Material2OutlinedAL.EDIT));
        renameItem.setOnAction(e -> { if (selectedGroupNode() != null) renameGroup(selectedGroupNode()); });
        MenuItem ungroupItem = new MenuItem("Ungroup", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        ungroupItem.setOnAction(e -> { if (selectedGroupNode() != null) ungroup(selectedGroupNode().path()); });
        MenuItem sortItem = new MenuItem("Sort", Icons.of(Material2OutlinedMZ.SORT_BY_ALPHA));
        sortItem.setOnAction(e -> { if (sortTarget() != null) sortGroup(sortTarget()); });
        MenuItem record = new MenuItem("Start Recording", Icons.of(Material2OutlinedMZ.VIDEOCAM));
        MenuItem shutDown = item("Shut Down", Material2OutlinedMZ.POWER_SETTINGS_NEW, null, acpiBtn);
        MenuItem save = item("Save State", Material2OutlinedMZ.SAVE, null, saveBtn);
        MenuItem powerOff = item("Power Off", Material2OutlinedMZ.POWER_OFF, null, powerOffBtn);
        List<MenuItem> oneMachineItems = List.of(settings, clone, move, snapshot, record, folder);
        List<MenuItem> machineItems = List.of(moveTo, showLog, remove);
        List<MenuItem> groupItems = List.of(renameItem, ungroupItem);
        List<MenuItem> severalItems = List.of(shutDown, save, powerOff);
        ContextMenu menu = new ContextMenu(start, headless, detachable, pause, reset, shutDown, save, powerOff, discard,
                                          new SeparatorMenuItem(), settings, clone, move, snapshot, record,
                                          moveTo, new SeparatorMenuItem(), showLog, folder,
                                          new SeparatorMenuItem(), remove,
                                          renameItem, ungroupItem, new SeparatorMenuItem(), sortItem);
        menu.setOnShowing(e ->
        {
            /*
             * A group gets the Group menu's items, machines the Machine menu's, and Sort for their group. For a
             * group or several machines, only what can be done with all of them.
             */
            VmItem vm = tree.selectedMachine();
            oneMachineItems.forEach(i -> i.setVisible(vm != null));
            machineItems.forEach(i -> i.setVisible(tree.onlyMachines()));
            groupItems.forEach(i -> i.setVisible(selectedGroupNode() != null));
            updateGroupItems(renameItem, ungroupItem, sortItem);
            boolean usable = vm != null && client != null && !busy.contains(vm.id());
            /* Only what applies now, or this menu gets too long; the Machine menu has them all. */
            List<VmState> states = tree.selectedMachines().stream().map(i -> i.stateProperty().get()).toList();
            headless.setVisible(states.stream().anyMatch(VmState::canStart));
            detachable.setVisible(headless.isVisible());
            pause.setVisible(states.stream().anyMatch(VmState::canShow));
            reset.setVisible(pause.isVisible());
            severalItems.forEach(i -> i.setVisible(vm == null && pause.isVisible()));
            discard.setVisible(states.stream().anyMatch(VmState::hasSavedState));
            hideExtraSeparators(menu);
            snapshot.setDisable(!(usable && vm.accessibleProperty().get()));
            clone.setDisable(snapshot.isDisable());
            settings.setDisable(settingsBtn.isDisabled());
            remove.setDisable(removeBtn.isDisabled());
            showLog.setDisable(logMachines().isEmpty());
            updateRecordItem(record);
            fillMoveMenu(moveTo);
        });
        return menu;
    }

    /** Shows a menu's separators only between items that are shown. */
    private static void hideExtraSeparators(ContextMenu menu)
    {
        SeparatorMenuItem last = null;
        boolean any = false;
        for (MenuItem i : menu.getItems())
        {
            if (i instanceof SeparatorMenuItem sep)
            {
                sep.setVisible(false);
                last = any ? sep : null;
            }
            else if (i.isVisible())
            {
                if (last != null)
                    last.setVisible(true);
                last = null;
                any = true;
            }
        }
    }

    /** Offers what one of the selected machines can do, as the Qt manager does; some things only for a single one. */
    private void updateActions()
    {
        VmItem vm = tree.selectedMachine();
        List<VmItem> vms = tree.selectedMachines();
        boolean connected = client != null;
        boolean accessible = vm != null && connected && !busy.contains(vm.id()) && vm.accessibleProperty().get();
        newBtn.setDisable(!connected);
        boolean startable = !ableTo(MachineAction.START).isEmpty();
        boolean show = vms.stream().anyMatch(MachineAction.SHOW::appliesTo)
                       && vms.stream().noneMatch(MachineAction.START::appliesTo);
        startBtn.setText(show ? "Show" : "Start");
        startBtn.setGraphic(Icons.of(show ? Material2OutlinedMZ.OPEN_IN_BROWSER : Material2OutlinedMZ.PLAY_ARROW));
        startBtn.setDisable(ableTo(show ? MachineAction.SHOW : MachineAction.START).isEmpty());
        headlessBtn.setDisable(!startable);
        detachableBtn.setDisable(!startable);
        boolean paused = vms.stream().anyMatch(MachineAction.RESUME::appliesTo)
                         && vms.stream().noneMatch(MachineAction.PAUSE::appliesTo);
        pauseBtn.setText(paused ? "Resume" : "Pause");
        pauseBtn.setGraphic(Icons.of(paused ? Material2OutlinedMZ.PLAY_CIRCLE_OUTLINE : Material2OutlinedMZ.PAUSE));
        pauseBtn.setDisable(ableTo(paused ? MachineAction.RESUME : MachineAction.PAUSE).isEmpty());
        resetBtn.setDisable(ableTo(MachineAction.RESET).isEmpty());
        discardBtn.setDisable(ableTo(MachineAction.DISCARD).isEmpty());
        moveBtn.setDisable(!(accessible && startable));
        folderBtn.setDisable(!accessible);
        acpiBtn.setDisable(ableTo(MachineAction.SHUT_DOWN).isEmpty());
        saveBtn.setDisable(ableTo(MachineAction.SAVE).isEmpty());
        powerOffBtn.setDisable(ableTo(MachineAction.POWER_OFF).isEmpty());
        /* Like the Qt manager: only machines that are not running can be removed, and not a whole group. */
        removeBtn.setDisable(!tree.onlyMachines() || ableTo(MachineAction.REMOVE).isEmpty());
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
        return question(icon, title, header, text, yes, icon == Material2OutlinedAL.DELETE_FOREVER)
                .showAndWait().filter(b -> b != ButtonType.CANCEL).isPresent();
    }

    /** A question answered with yes or Cancel; danger colours its icon for something that loses data. */
    private Alert question(Ikon icon, String title, String header, String text, String yes, boolean danger)
    {
        ButtonType ok = new ButtonType(yes, ButtonBar.ButtonData.OK_DONE);
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, text, ok, ButtonType.CANCEL);
        a.setGraphic(dialogIcon(icon, danger ? Styles.DANGER : Styles.ACCENT));
        a.initOwner(getScene().getWindow());
        a.setTitle(title);
        a.setHeaderText(header);
        return a;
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
        errorAlert(header, t).show();
    }

    private static Alert errorAlert(String header, Throwable t)
    {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("VirtualBoxFX");
        alert.setHeaderText(header);
        alert.setContentText(describe(t));
        return alert;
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
