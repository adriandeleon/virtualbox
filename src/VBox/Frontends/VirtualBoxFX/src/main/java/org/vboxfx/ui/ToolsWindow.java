package org.vboxfx.ui;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HeaderBar;
import javafx.stage.Stage;
import javafx.stage.Window;

import atlantafx.base.theme.Styles;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;
import org.vboxfx.VBoxFxApp;
import org.vboxfx.api.ExtPackInfo;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.VmItem;

/**
 * The Tools window: global objects that belong to no single machine. Media
 * (disk images), Networks (NAT networks and host-only interfaces), Extension
 * Packs and VM Activity, one tab each. It is not modal; every change runs as an
 * operation in the manager's Activity panel, and each tab reads its list
 * again whenever it is shown and after each change.
 */
final class ToolsWindow extends Stage
{
    /** Runs work as an operation in the manager's Activity panel. */
    interface Runner
    {
        <T> CompletableFuture<T> run(String title, Function<DoubleConsumer, CompletableFuture<T>> work);
    }

    /** A tab's content. */
    abstract static class ToolPane extends BorderPane
    {
        /** Reads the tab's list again; completes on the FX thread once it is shown. */
        abstract CompletableFuture<Void> refresh();
    }

    static final String MEDIA = "Media";
    static final String NETWORKS = "Networks";
    static final String EXTENSION_PACKS = "Extension Packs";
    static final String ACTIVITY = "VM Activity";

    private final TabPane tabs = new TabPane();
    private final Label status = new Label();
    private final MediaPane media;
    private final NetworksPane networks;
    private final ActivityOverviewPane activity;

    /**
     * @param machines     the manager's, for VM Activity
     * @param openActivity shows a machine's own VM Activity tab in the manager
     */
    ToolsWindow(Window owner, VBoxClient client, Runner managerRunner, ObservableValue<Boolean> dark,
                ObservableList<VmItem> machines, Consumer<VmItem> openActivity,
                ObservableValue<java.util.Map<String, String>> shortcuts)
    {
        initOwner(owner);
        /* Results also show here: the manager's Activity panel may be behind this window. */
        Runner runner = new Runner()
        {
            @Override
            public <T> CompletableFuture<T> run(String title, Function<DoubleConsumer, CompletableFuture<T>> work)
            {
                showStatus(Material2OutlinedAL.HOURGLASS_TOP, title + "…", null);
                return managerRunner.run(title, work).whenComplete((v, t) -> Platform.runLater(() ->
                {
                    if (t == null)
                        showStatus(Material2OutlinedAL.CHECK_CIRCLE, title + ": done", Styles.SUCCESS);
                    else
                        showStatus(Material2OutlinedAL.ERROR_OUTLINE, title + " failed: " + ManagerView.describe(t),
                                   Styles.DANGER);
                }));
            }
        };
        setTitle("Tools — VirtualBoxFX");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        media = new MediaPane(client, runner);
        PaneKeys.install(media, shortcuts, media.keyedButtons());
        networks = new NetworksPane(client, runner);
        PaneKeys.install(networks, shortcuts, networks::keyedButtons);
        activity = new ActivityOverviewPane(client, machines, openActivity, this::showsActivity);
        tabs.getTabs().addAll(tab(MEDIA, Material2OutlinedMZ.STORAGE, media),
                              tab(NETWORKS, Material2OutlinedAL.DEVICE_HUB, networks),
                              tab(EXTENSION_PACKS, Material2OutlinedAL.EXTENSION, new ExtPacksPane(client)),
                              tab(ACTIVITY, Material2OutlinedMZ.SHOW_CHART, activity));
        tabs.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> pane(now).refresh());
        tabs.getStyleClass().add("tools-tabs");

        status.setWrapText(true);
        status.setMaxWidth(Double.MAX_VALUE);
        HBox statusBar = new HBox(status);
        statusBar.getStyleClass().add("tools-status");
        BorderPane root = new BorderPane(tabs);
        root.setBottom(statusBar);
        showStatus(null, "Changes run in the background and are listed in the manager's Activity panel.", null);

        Scene scene = new Scene(root, 980, 660);
        scene.getStylesheets().add(Objects.requireNonNull(VBoxFxApp.class.getResource("app.css")).toExternalForm());
        scene.setOnKeyPressed(e ->
        {
            if (e.getCode() == KeyCode.ESCAPE)
                hide();
        });
        setScene(scene);
        dark.subscribe(d -> HeaderBar.setSystemColorScheme(this, d ? ColorScheme.DARK : ColorScheme.LIGHT));
    }

    /** Shows the window on the named tab and reads that tab's list again. */
    CompletableFuture<Void> showTab(String name)
    {
        Tab tab = tabs.getTabs().stream().filter(t -> t.getText().equals(name)).findFirst().orElseThrow();
        tabs.getSelectionModel().select(tab);
        show();
        toFront();
        return pane(tab).refresh();
    }

    MediaPane media()
    {
        return media;
    }

    NetworksPane networks()
    {
        return networks;
    }

    ActivityOverviewPane activity()
    {
        return activity;
    }

    private boolean showsActivity()
    {
        return tabs.getSelectionModel().getSelectedItem().getContent() == activity;
    }

    private void showStatus(Ikon icon, String text, String styleClass)
    {
        status.setText(text);
        status.setGraphic(icon == null ? null : Icons.of(icon));
        status.getStyleClass().removeAll(Styles.SUCCESS, Styles.DANGER, Styles.TEXT_MUTED);
        status.getStyleClass().add(styleClass == null ? Styles.TEXT_MUTED : styleClass);
    }

    private static Tab tab(String text, Ikon icon, ToolPane pane)
    {
        Tab t = new Tab(text, pane);
        t.setGraphic(Icons.of(icon));
        return t;
    }

    private static ToolPane pane(Tab tab)
    {
        return (ToolPane) tab.getContent();
    }

    /* ------------------------------------------------------------------ */
    /* Helpers shared by the tabs                                         */
    /* ------------------------------------------------------------------ */

    /** A form dialog: OK is disabled while check() reports problems, which are listed in words. */
    static <R> Dialog<R> form(Window owner, String title, Ikon icon, String okText, GridPane grid,
                              Supplier<List<String>> check, Supplier<R> result, Observable... inputs)
    {
        return form(owner, title, icon, okText, grid, check, () -> true, result, inputs);
    }

    /** As above; the OK button also waits for ready, which says nothing (for "nothing changed yet"). */
    static <R> Dialog<R> form(Window owner, String title, Ikon icon, String okText, GridPane grid,
                              Supplier<List<String>> check, java.util.function.BooleanSupplier ready,
                              Supplier<R> result, Observable... inputs)
    {
        Dialog<R> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle(title);
        Label header = new Label(title, Icons.of(icon, 22));
        header.getStyleClass().add(Styles.TITLE_4);
        header.setGraphicTextGap(10);
        ButtonType ok = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);
        VBox problems = new VBox(4);
        problems.setMinHeight(Region.USE_PREF_SIZE);
        VBox content = new VBox(16, header, grid, problems);
        content.setPadding(new Insets(16, 20, 8, 20));
        content.setPrefWidth(560);
        d.getDialogPane().setContent(content);
        Node okButton = d.getDialogPane().lookupButton(ok);
        Runnable revalidate = () ->
        {
            List<String> p = check.get();
            problems.getChildren().setAll(p.stream().map(ToolsWindow::problem).toList());
            okButton.setDisable(!p.isEmpty() || !ready.getAsBoolean());
            if (d.isShowing())
                d.getDialogPane().getScene().getWindow().sizeToScene();
        };
        for (Observable o : inputs)
            o.addListener(x -> revalidate.run());
        revalidate.run();
        d.setResultConverter(b -> b == ok ? result.get() : null);
        return d;
    }

    /** A two-column form grid: labels on the left, controls filling the rest. */
    static GridPane grid()
    {
        GridPane g = new GridPane(12, 12);
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        g.getColumnConstraints().addAll(labels, values);
        return g;
    }

    static void row(GridPane g, int row, String label, Node value)
    {
        if (!label.isEmpty())
        {
            Label l = new Label(label);
            /* Level with the first line of a taller value, such as a list or a group of options. */
            GridPane.setValignment(l, javafx.geometry.VPos.BASELINE);
            g.add(l, 0, row);
        }
        g.add(value, 1, row);
    }

    /** A control followed by its unit, such as a spinner and "MB". */
    static HBox withUnit(Node control, String unit)
    {
        HBox box = new HBox(10, control, SettingsDialog.muted(unit));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** A muted explanation that wraps to the form's width. */
    static Label note(String text)
    {
        Label l = SettingsDialog.muted(text);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }

    static Label problem(String text)
    {
        Label l = new Label(text, Icons.of(Material2OutlinedAL.ERROR_OUTLINE));
        l.setWrapText(true);
        l.getStyleClass().addAll("tools-problem", Styles.DANGER);
        return l;
    }

    /** Asks before a change; true when the user chose yes. */
    static boolean confirm(Window owner, Ikon icon, String title, String header, String text, String yes)
    {
        ButtonType ok = new ButtonType(yes, ButtonBar.ButtonData.OK_DONE);
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, text, ok, ButtonType.CANCEL);
        a.initOwner(owner);
        a.setTitle(title);
        a.setHeaderText(header);
        a.setGraphic(Icons.of(icon, 40));
        return a.showAndWait().filter(b -> b == ok).isPresent();
    }

    /** A toolbar row of buttons, with anything after null pushed to the right. */
    static HBox toolbar(Node... nodes)
    {
        HBox bar = new HBox(6);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("tools-toolbar");
        for (Node n : nodes)
        {
            if (n != null)
            {
                bar.getChildren().add(n);
                continue;
            }
            Region spring = new Region();
            HBox.setHgrow(spring, Priority.ALWAYS);
            bar.getChildren().add(spring);
        }
        return bar;
    }

    /** Runs ui on the FX thread with f's result or failure; the returned future completes after it. */
    static <T> CompletableFuture<Void> onFx(CompletableFuture<T> f, BiConsumer<T, Throwable> ui)
    {
        CompletableFuture<Void> done = new CompletableFuture<>();
        f.whenComplete((v, t) -> Platform.runLater(() ->
        {
            try
            {
                ui.accept(v, t);
            }
            finally
            {
                done.complete(null);
            }
        }));
        return done;
    }

    /** Puts the failure in a table's placeholder, where the list would be. */
    static void showLoadError(TableView<?> table, String what, Throwable t)
    {
        Label l = problem("Could not read the " + what + ": " + ManagerView.describe(t));
        l.setMaxWidth(560);
        table.getItems().clear();
        table.setPlaceholder(l);
    }

    /* ------------------------------------------------------------------ */
    /* Extension packs                                                    */
    /* ------------------------------------------------------------------ */

    /** Installed extension packs; read-only for now. */
    private static final class ExtPacksPane extends ToolPane
    {
        private final VBoxClient client;
        private final TableView<ExtPackInfo> table = new TableView<>();

        ExtPacksPane(VBoxClient client)
        {
            this.client = client;
            table.getColumns().add(SettingsDialog.column("Name", 260, ExtPackInfo::name));
            table.getColumns().add(SettingsDialog.column("Version", 160, e -> e.version() + " r" + e.revision()
                    + (e.edition().isEmpty() ? "" : " (" + e.edition() + ")")));
            table.getColumns().add(SettingsDialog.column("Status", 140, e -> e.usable() ? "Usable" : e.whyUnusable()));
            table.getColumns().add(SettingsDialog.column("Description", 340, ExtPackInfo::description));
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            Label note = SettingsDialog.muted("Installing and removing extension packs needs administrator rights; "
                                              + "use VBoxManage extpack install / uninstall for now.");
            note.setWrapText(true);
            VBox top = new VBox(4, note);
            top.setPadding(new Insets(12, 12, 8, 12));
            setTop(top);
            setMargin(table, new Insets(0, 12, 12, 12));
            setCenter(table);
        }

        @Override
        CompletableFuture<Void> refresh()
        {
            table.setPlaceholder(SettingsDialog.muted("Reading…"));
            return onFx(client.extensionPacks(), (list, t) ->
            {
                if (t != null)
                {
                    showLoadError(table, "extension packs", t);
                    return;
                }
                table.setPlaceholder(SettingsDialog.muted("No extension packs are installed."));
                table.getItems().setAll(list);
            });
        }
    }
}
