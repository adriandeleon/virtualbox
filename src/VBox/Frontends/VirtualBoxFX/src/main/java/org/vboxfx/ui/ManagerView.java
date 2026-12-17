package org.vboxfx.ui;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

import atlantafx.base.controls.Spacer;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.Styles;

import org.vboxfx.api.VBoxApiException;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.api.VmEvent;
import org.vboxfx.api.VmState;
import org.vboxfx.model.VmItem;
import org.vboxfx.model.VmListModel;

/** The manager window's content: toolbar, VM list, details and a status bar. */
public final class ManagerView extends BorderPane
{
    private final VmListModel model = new VmListModel();
    private final ListView<VmItem> list = new ListView<>();
    private final DetailsPane details = new DetailsPane();

    private final Button startBtn = new Button("Start");
    private final Button acpiBtn = new Button("Shut Down");
    private final Button saveBtn = new Button("Save State");
    private final Button powerOffBtn = new Button("Power Off");
    private final Button refreshBtn = new Button("Refresh");
    private final ToggleButton darkToggle = new ToggleButton("Dark");

    private final Label serverLabel = new Label("Connecting to VBoxSVC…");
    private final Label opLabel = new Label();
    private final ProgressBar opProgress = new ProgressBar();
    private final Label eventLabel = new Label();
    private long eventCount;
    private boolean busy;

    private VBoxClient client;

    public ManagerView(boolean dark)
    {
        getStyleClass().add("manager-view");

        /* Toolbar buttons are flat in AtlantaFX, so colour the text rather than the fill. */
        startBtn.getStyleClass().addAll(Styles.FLAT, Styles.ACCENT);
        powerOffBtn.getStyleClass().addAll(Styles.FLAT, Styles.DANGER);
        darkToggle.setSelected(dark);
        applyTheme(dark);
        darkToggle.selectedProperty().subscribe(this::applyTheme);

        ToolBar toolbar = new ToolBar(startBtn, acpiBtn, saveBtn, powerOffBtn, new Spacer(), refreshBtn, darkToggle);
        setTop(toolbar);

        SortedList<VmItem> sorted = new SortedList<>(model.items(),
                Comparator.comparing((VmItem i) -> i.nameProperty().get(), String.CASE_INSENSITIVE_ORDER));
        list.setItems(sorted);
        list.setCellFactory(lv -> new VmListCell());
        list.setPlaceholder(placeholder("No virtual machines"));
        list.getSelectionModel().selectedItemProperty().subscribe(item ->
        {
            details.show(item);
            updateActions();
        });
        list.setMinWidth(240);

        SplitPane split = new SplitPane(list, details);
        split.setDividerPositions(0.32);
        setCenter(split);

        opProgress.setPrefWidth(140);
        opProgress.setVisible(false);
        opLabel.getStyleClass().add(Styles.TEXT_SMALL);
        serverLabel.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        eventLabel.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        HBox status = new HBox(12, serverLabel, new Spacer(), opLabel, opProgress, eventLabel);
        status.setAlignment(Pos.CENTER_LEFT);
        status.setPadding(new Insets(4, 10, 4, 10));
        status.getStyleClass().add("status-bar");
        setBottom(status);

        startBtn.setOnAction(e -> runOp("Starting", (id, p) -> client.start(id, "gui", p)));
        acpiBtn.setOnAction(e -> runOp("Sending ACPI shutdown", (id, p) -> client.acpiShutdown(id)));
        saveBtn.setOnAction(e -> runOp("Saving state", (id, p) -> client.saveState(id, p)));
        powerOffBtn.setOnAction(e -> runOp("Powering off", (id, p) -> client.powerOff(id, p)));
        refreshBtn.setOnAction(e -> reload());

        updateActions();
    }

    /** Connects to VBoxSVC and loads the list. The future completes once the list is shown. */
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
                .thenAcceptAsync(vms ->
                {
                    model.replaceAll(vms);
                    if (!list.getItems().isEmpty())
                        list.getSelectionModel().selectFirst();
                }, Platform::runLater)
                .whenComplete((v, t) ->
                {
                    if (t != null)
                        Platform.runLater(() ->
                        {
                            serverLabel.setText("Not connected");
                            list.setPlaceholder(placeholder("Could not connect to VBoxSVC"));
                            showError("Could not connect to VirtualBox", t);
                        });
                });
    }

    public void shutdown()
    {
        if (client != null)
            client.close();
    }

    /* ------------------------------------------------------------------ */

    private void onEvent(VmEvent ev)
    {
        eventCount++;
        eventLabel.setText("events: " + eventCount);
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
        }
        updateActions();
    }

    private void refetch(String id)
    {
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
        String selected = selectedId();
        client.listMachines().thenAcceptAsync(vms ->
        {
            model.replaceAll(vms);
            list.getItems().stream().filter(i -> i.id().equals(selected)).findFirst()
                .ifPresent(i -> list.getSelectionModel().select(i));
        }, Platform::runLater).exceptionally(t ->
        {
            Platform.runLater(() -> showError("Refresh failed", t));
            return null;
        });
    }

    private interface Op { CompletableFuture<Void> run(String id, DoubleConsumer percent); }

    private void runOp(String what, Op op)
    {
        VmItem item = list.getSelectionModel().getSelectedItem();
        if (item == null || client == null || busy)
            return;
        busy = true;
        updateActions();
        opLabel.setText(what + " " + item.nameProperty().get() + "…");
        opProgress.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
        opProgress.setVisible(true);

        DoubleConsumer percent = p -> Platform.runLater(() -> opProgress.setProgress(p));
        op.run(item.id(), percent).whenComplete((v, t) -> Platform.runLater(() ->
        {
            busy = false;
            opLabel.setText("");
            opProgress.setVisible(false);
            if (t != null)
                showError(what + " failed", t);
            updateActions();
        }));
    }

    private void updateActions()
    {
        VmItem item = list.getSelectionModel().getSelectedItem();
        VmState s = item == null ? null : item.stateProperty().get();
        boolean ok = item != null && client != null && !busy && item.accessibleProperty().get();
        startBtn.setDisable(!(ok && s.canStart()));
        acpiBtn.setDisable(!(ok && s == VmState.RUNNING));
        saveBtn.setDisable(!(ok && (s == VmState.RUNNING || s == VmState.PAUSED)));
        powerOffBtn.setDisable(!(ok && s.isOnline()));
        refreshBtn.setDisable(client == null);
    }

    private String selectedId()
    {
        VmItem item = list.getSelectionModel().getSelectedItem();
        return item == null ? null : item.id();
    }

    private void applyTheme(boolean dark)
    {
        Application.setUserAgentStylesheet(dark ? new PrimerDark().getUserAgentStylesheet()
                                                : new PrimerLight().getUserAgentStylesheet());
    }

    private static StackPane placeholder(String text)
    {
        Label l = new Label(text);
        l.getStyleClass().addAll(Styles.TITLE_4, Styles.TEXT_MUTED);
        return new StackPane(l);
    }

    private static void showError(String header, Throwable t)
    {
        Throwable cause = unwrap(t);
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("VirtualBoxFX");
        alert.setHeaderText(header);
        String text = cause.getMessage() != null ? cause.getMessage() : cause.toString();
        if (cause instanceof VBoxApiException e)
            text += String.format("%n%nResult code: 0x%08X", e.resultCode());
        alert.setContentText(text);
        alert.show();
    }

    private static Throwable unwrap(Throwable t)
    {
        Function<Throwable, Boolean> wrapper = x -> x instanceof java.util.concurrent.CompletionException
                                                    || x instanceof java.util.concurrent.ExecutionException;
        while (wrapper.apply(t) && t.getCause() != null)
            t = t.getCause();
        return t;
    }
}
