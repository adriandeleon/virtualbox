package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.HostActivity;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.api.VmActivity;
import org.vboxfx.api.VmState;
import org.vboxfx.model.ActivityColumn;
import org.vboxfx.model.DetailsSummary;
import org.vboxfx.model.VmItem;

/**
 * Tools > VM Activity: the host's load and what each running machine uses, as
 * the Qt manager's VM Activity Overview. Read once a second, only while it can
 * be seen. The hidden columns and whether machines that are not running are
 * listed are kept where the Qt manager keeps them.
 */
final class ActivityOverviewPane extends ToolsWindow.ToolPane
{
    /**
     * A machine takes some 20 ms of the one thread that all calls use: with
     * many of them they are read less often.
     */
    private static final int MS_PER_MACHINE = 50;

    private static final class Row
    {
        final VmItem vm;
        /** Counts up with every reading, for the cells to follow. */
        final IntegerProperty version = new SimpleIntegerProperty();
        VmActivity before, now;

        Row(VmItem vm)
        {
            this.vm = vm;
        }

        void read(VmActivity a)
        {
            before = a == null || now == null || a.restartedSince(now) ? null : now;
            now = a;
            version.set(version.get() + 1);
        }
    }

    private final VBoxClient client;
    private final ObservableList<VmItem> machines;
    private final Consumer<VmItem> open;
    private final BooleanSupplier selected;
    private final Map<VmItem, Row> rows = new HashMap<>();
    private final TableView<Row> table = new TableView<>();
    private final TableColumn<Row, String> name = new TableColumn<>("Machine");
    private final TableColumn<Row, String> state = new TableColumn<>("State");
    private final Map<ActivityColumn, TableColumn<Row, Double>> columns = new LinkedHashMap<>();
    private final Map<ActivityColumn, CheckMenuItem> columnItems = new LinkedHashMap<>();
    private final CheckBox showAll = new CheckBox("Show machines that are not running");
    private final MenuButton columnMenu = new MenuButton("Columns", Icons.of(Material2OutlinedMZ.VIEW_COLUMN));
    private final Button openBtn = new Button("Show VM Activity", Icons.of(Material2OutlinedMZ.SHOW_CHART));
    private final Meter cpu = new Meter("Host CPU", "User", "Kernel");
    private final Meter memory = new Meter("Host memory", "Used");
    private final Meter disk = new Meter("Host file system", "Used");
    private final Timeline timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> tick()));
    private Map<String, String> stored = Map.of();
    private boolean showExits;
    private boolean loading;
    private boolean asking;
    private long lastRead;

    /**
     * @param machines the manager's, with their names and states
     * @param open     shows a machine's VM Activity tab
     * @param selected whether this tab is the one shown
     */
    ActivityOverviewPane(VBoxClient client, ObservableList<VmItem> machines, Consumer<VmItem> open,
                         BooleanSupplier selected)
    {
        this.client = client;
        this.machines = machines;
        this.open = open;
        this.selected = selected;
        getStyleClass().add("activity-pane");

        HBox host = new HBox(12, cpu, memory, disk);
        for (Meter m : List.of(cpu, memory, disk))
            HBox.setHgrow(m, Priority.ALWAYS);
        host.setPadding(new Insets(12, 12, 4, 12));
        showAll.selectedProperty().addListener((o, was, now) ->
        {
            store(ActivityColumn.SHOW_ALL_KEY, now ? "true" : "");
            fillTable();
        });
        openBtn.getStyleClass().add(Styles.FLAT);
        openBtn.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        openBtn.setOnAction(e -> open.accept(table.getSelectionModel().getSelectedItem().vm));
        columnMenu.getStyleClass().add(Styles.FLAT);
        setTop(new VBox(host, ToolsWindow.toolbar(openBtn, columnMenu, null, showAll)));

        name.setPrefWidth(170);
        name.setCellValueFactory(c -> c.getValue().vm.nameProperty());
        state.setPrefWidth(90);
        state.setCellValueFactory(c -> Bindings.createStringBinding(() -> c.getValue().vm.stateProperty().get().label(),
                                                                    c.getValue().vm.stateProperty()));
        for (ActivityColumn c : ActivityColumn.values())
        {
            columns.put(c, column(c));
            CheckMenuItem item = new CheckMenuItem(c.group().equals(c.title()) ? c.title()
                                                                                   : c.group() + ": " + c.title());
            item.setSelected(true);
            item.selectedProperty().addListener((o, was, now) ->
            {
                store(ActivityColumn.HIDDEN_KEY,
                      ActivityColumn.formatHidden(hidden(), stored.getOrDefault(ActivityColumn.HIDDEN_KEY, "")));
                fillColumns();
            });
            columnItems.put(c, item);
            columnMenu.getItems().add(item);
        }
        table.setRowFactory(t ->
        {
            TableRow<Row> row = new TableRow<>();
            row.setOnMouseClicked(e ->
            {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !row.isEmpty())
                    open.accept(row.getItem().vm);
            });
            return row;
        });
        table.getStyleClass().add("activity-table");
        setCenter(table);
        setMargin(table, new Insets(0, 12, 12, 12));
        fillColumns();
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();
    }

    private static TableColumn<Row, Double> column(ActivityColumn c)
    {
        TableColumn<Row, Double> column = new TableColumn<>(c.title());
        column.setPrefWidth(c == ActivityColumn.MEMORY_USED ? 180 : c.group().equals("CPU") ? 66 : 92);
        column.setCellValueFactory(d ->
        {
            Row r = d.getValue();
            return Bindings.createObjectBinding(() -> c.value(r.before, r.now), r.version);
        });
        column.setCellFactory(x -> new TableCell<>()
        {
            {
                setAlignment(Pos.CENTER_RIGHT);
            }

            @Override
            protected void updateItem(Double value, boolean empty)
            {
                super.updateItem(value, empty);
                Row r = empty || getTableRow() == null ? null : getTableRow().getItem();
                setText(r == null ? null : c.text(r.before, r.now));
            }
        });
        return column;
    }

    private Set<ActivityColumn> hidden()
    {
        Set<ActivityColumn> hidden = java.util.EnumSet.noneOf(ActivityColumn.class);
        columnItems.forEach((c, item) ->
        {
            if (!item.isSelected())
                hidden.add(c);
        });
        return hidden;
    }

    /** Puts the columns that are not hidden under a heading for each kind. */
    private void fillColumns()
    {
        if (loading)
            return;
        Map<String, TableColumn<Row, ?>> groups = new LinkedHashMap<>();
        columns.values().forEach(c -> { if (c.getParentColumn() != null) c.getParentColumn().getColumns().remove(c); });
        columnItems.get(ActivityColumn.EXITS).setVisible(showExits);
        columns.forEach((c, column) ->
        {
            if (!columnItems.get(c).isSelected() || c == ActivityColumn.EXITS && !showExits)
                return;
            if (c == ActivityColumn.EXITS)
                groups.put(c.title(), column);
            else
                groups.computeIfAbsent(c.group(), TableColumn<Row, Object>::new).getColumns().add(cast(column));
        });
        List<TableColumn<Row, ?>> all = new ArrayList<>(List.of(name, state));
        all.addAll(groups.values());
        List<TableColumn<Row, ?>> sort = List.copyOf(table.getSortOrder());
        table.getColumns().setAll(all);
        table.getSortOrder().setAll(sort.stream().filter(table.getVisibleLeafColumns()::contains).toList());
    }

    /** A heading's list of columns takes any kind, but says so differently than the table's. */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static TableColumn cast(TableColumn<Row, ?> column)
    {
        return column;
    }

    private void store(String key, String value)
    {
        if (loading)
            return;
        Map<String, String> changed = new HashMap<>(stored);
        changed.put(key, value);
        stored = changed;
        client.setGlobalExtraData(Map.of(key, value));
    }

    @Override
    CompletableFuture<Void> refresh()
    {
        return ToolsWindow.onFx(client.globalExtraData("GUI/VMActivity"), (extra, t) ->
        {
            if (extra != null)
            {
                stored = extra;
                loading = true;
                Set<ActivityColumn> hidden = ActivityColumn.parseHidden(extra.get(ActivityColumn.HIDDEN_KEY));
                columnItems.forEach((c, item) -> item.setSelected(!hidden.contains(c)));
                showAll.setSelected(ActivityColumn.isOn(extra.get(ActivityColumn.SHOW_ALL_KEY)));
                showExits = ActivityColumn.isOn(extra.get(ActivityColumn.SHOW_EXITS_KEY));
                loading = false;
                fillColumns();
            }
            fillTable();
            lastRead = 0;
        }).thenCompose(v -> read());
    }

    private void fillTable()
    {
        List<VmItem> wanted = machines.stream().filter(m -> showAll.isSelected() || m.stateProperty().get().canShow())
                                      .toList();
        rows.keySet().retainAll(wanted);
        boolean same = table.getItems().size() == wanted.size()
                       && table.getItems().stream().allMatch(r -> rows.get(r.vm) == r);
        if (!same)
        {
            Row chosen = table.getSelectionModel().getSelectedItem();
            table.getItems().setAll(wanted.stream().map(m -> rows.computeIfAbsent(m, Row::new)).toList());
            if (chosen != null && table.getItems().contains(chosen))
                table.getSelectionModel().select(chosen);
        }
        table.setPlaceholder(SettingsDialog.muted(machines.isEmpty() ? "There are no virtual machines."
                                                                     : "No virtual machine is running."));
    }

    private boolean seen()
    {
        return selected.getAsBoolean() && getScene() != null && getScene().getWindow() instanceof Stage s
               && s.isShowing() && !s.isIconified();
    }

    private void tick()
    {
        long running = machines.stream().filter(m -> m.stateProperty().get() == VmState.RUNNING).count();
        /* The timer is never quite on time: half a tick less. */
        if (asking || !seen() || (System.nanoTime() - lastRead) / 1e6 < running * MS_PER_MACHINE - 500)
            return;
        fillTable();
        read();
    }

    private CompletableFuture<Void> read()
    {
        asking = true;
        lastRead = System.nanoTime();
        List<String> ids = machines.stream().filter(m -> m.stateProperty().get() == VmState.RUNNING).map(VmItem::id)
                                   .toList();
        return ToolsWindow.onFx(client.activity(ids).thenCombine(client.hostActivity(), Map::entry), (both, t) ->
        {
            asking = false;
            if (both == null)
                return; /* Such as when VBoxSVC went away; the manager says so. */
            /* Dashes for a machine that does not run now, paused ones included. */
            table.getItems().forEach(r -> r.read(both.getKey().get(r.vm.id())));
            if (!table.getSortOrder().isEmpty())
                table.sort();
            showHost(both.getValue());
        });
    }

    private void showHost(HostActivity h)
    {
        if (h.hasCpu())
            cpu.show(Math.round(h.cpuUser() + h.cpuKernel()) + " %",
                     "User " + Math.round(h.cpuUser()) + " %\nKernel " + Math.round(h.cpuKernel()) + " %",
                     h.cpuUser() / 100, h.cpuKernel() / 100);
        long used = h.memoryTotal() - h.memoryFree();
        memory.show(percent(used, h.memoryTotal()), megabytes(used) + " of " + megabytes(h.memoryTotal()),
                    used / (double) h.memoryTotal());
        if (h.hasDisk())
            disk.show(percent(h.diskTotal() - h.diskFree(), h.diskTotal()),
                      megabytes(h.diskTotal() - h.diskFree()) + " of " + megabytes(h.diskTotal()),
                      1 - h.diskFree() / (double) h.diskTotal());
    }

    private static String percent(long part, long whole)
    {
        return Math.round(100.0 * part / whole) + " %";
    }

    private static String megabytes(long mb)
    {
        return DetailsSummary.size(mb << 20);
    }

    /** For DevCapture: the rows as text. */
    String stateForCapture()
    {
        return cpu + " | " + memory + " | " + disk + table.getItems().stream().map(r -> "\n  "
                + r.vm.nameProperty().get() + " " + r.vm.stateProperty().get().label() + " "
                + Arrays.stream(ActivityColumn.values()).map(c -> c.text(r.before, r.now)).toList())
                .collect(java.util.stream.Collectors.joining());
    }

    /** One of the host's figures over a bar that shows its parts. */
    private static final class Meter extends VBox
    {
        private final Label value = new Label("–");
        private final List<Label> texts = new ArrayList<>();
        private final List<Region> parts = new ArrayList<>();
        private double[] shares = {};
        private final Pane track = new Pane()
        {
            @Override
            protected void layoutChildren()
            {
                double x = 0;
                for (int i = 0; i < parts.size(); i++)
                {
                    double share = i < shares.length ? Math.clamp(shares[i], 0, 1) : 0;
                    double w = Math.min(getWidth() * share, getWidth() - x);
                    parts.get(i).setVisible(w > 0.5);
                    parts.get(i).resizeRelocate(x, 0, Math.max(0, w), getHeight());
                    x += w > 0.5 ? w + 2 : 0;
                }
            }
        };

        Meter(String title, String... names)
        {
            super(6);
            getStyleClass().add("machine-card");
            Label heading = new Label(title);
            heading.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            value.getStyleClass().add(Styles.TITLE_3);
            for (int i = 0; i < names.length; i++)
            {
                Region part = new Region();
                part.getStyleClass().addAll("activity-meter-part", "series-" + i);
                part.setManaged(false);
                Tooltip.install(part, new Tooltip(names[i]));
                parts.add(part);
                /* With one part there is nothing to tell apart. */
                Label text = new Label("", names.length > 1 ? ActivityChart.key(i) : null);
                text.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
                texts.add(text);
            }
            track.getStyleClass().add("activity-meter");
            track.getChildren().setAll(parts);
            getChildren().setAll(heading, value, track, new HBox(12, texts.toArray(Label[]::new)));
            setPrefWidth(200);
        }

        /** @param text a line for each part */
        void show(String value, String text, double... shares)
        {
            this.value.setText(value);
            String[] lines = text.split("\n");
            for (int i = 0; i < lines.length; i++)
                texts.get(i).setText(lines[i]);
            this.shares = shares;
            track.requestLayout();
        }

        @Override
        public String toString()
        {
            return value.getText() + " " + texts.stream().map(Label::getText).toList();
        }
    }
}
