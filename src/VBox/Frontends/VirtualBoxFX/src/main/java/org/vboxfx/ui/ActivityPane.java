package org.vboxfx.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.controls.Spacer;
import atlantafx.base.theme.Styles;

import org.vboxfx.api.VBoxClient;
import org.vboxfx.api.VmActivity;
import org.vboxfx.api.VmState;
import org.vboxfx.model.ActivityHistory;
import org.vboxfx.model.ActivityMetric;
import org.vboxfx.model.VmItem;

/**
 * The VM Activity tab: what the selected machine uses, as the Qt manager's
 * activity monitor shows it. The machine is asked once a second, but only
 * while the tab can be seen and it runs; the charts of a paused one stand
 * still. What was read of other machines stays for when they are selected again.
 */
final class ActivityPane extends BorderPane
{
    /** Narrower than this, the charts go below their values. */
    private static final double WIDE = 740;

    private final Supplier<VBoxClient> client;
    private final Map<String, ActivityHistory> histories = new HashMap<>();
    private final List<Card> cards = Arrays.stream(ActivityMetric.values()).map(Card::new).toList();
    private final Label status = new Label();
    private final Button export = new Button("Save to File…", Icons.of(Material2OutlinedMZ.SAVE_ALT));
    private final Label hint = new Label();
    private final BorderPane charts = new BorderPane();
    private final Timeline timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> tick()));
    private final InvalidationListener stateChanged = o -> update();
    /** What came of saving to a file, shown in place of the status for a while. */
    private final PauseTransition saved = new PauseTransition(Duration.seconds(10));
    private VmItem vm;
    private boolean selected;
    private boolean asking;

    ActivityPane(Supplier<VBoxClient> client)
    {
        this.client = client;
        getStyleClass().add("activity-pane");
        export.getStyleClass().add(Styles.FLAT);
        export.setMinWidth(USE_PREF_SIZE);
        export.setOnAction(e -> export());
        status.getStyleClass().add(Styles.TEXT_MUTED);
        HBox top = new HBox(12, status, new Spacer(), export);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(8, 16, 4, 24));
        VBox box = new VBox(14);
        box.getChildren().setAll(cards);
        box.setPadding(new Insets(4, 24, 24, 24));
        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("details-scroll");
        charts.setTop(top);
        charts.setCenter(scroll);
        hint.getStyleClass().add(Styles.TEXT_MUTED);
        hint.setWrapText(true);
        hint.setPadding(new Insets(24));
        saved.setOnFinished(e -> draw());
        timer.setCycleCount(Animation.INDEFINITE);
        widthProperty().map(w -> w.doubleValue() >= WIDE).subscribe(wide ->
                Platform.runLater(() -> cards.forEach(c -> c.arrange(wide))));
        setShowExits(false);
        update();
    }

    /** Shows this machine's activity, or a hint for null: nothing or several machines are selected. */
    void show(VmItem item)
    {
        if (vm != null)
        {
            vm.stateProperty().removeListener(stateChanged);
            vm.cpuCountProperty().removeListener(stateChanged);
        }
        vm = item;
        if (vm != null)
        {
            vm.stateProperty().addListener(stateChanged);
            vm.cpuCountProperty().addListener(stateChanged);
        }
        update();
    }

    void setTabSelected(boolean on)
    {
        selected = on;
        update();
    }

    /** Whether VM exits have a chart; the Qt GUI keeps this in its extradata. */
    void setShowExits(boolean on)
    {
        Card c = cards.get(ActivityMetric.EXITS.ordinal());
        c.setVisible(on);
        c.setManaged(on);
    }

    /** Drops what was read of a machine that stopped or is gone. */
    void forget(String id)
    {
        histories.remove(id);
    }

    private void update()
    {
        timer.stop();
        saved.stop();
        if (vm == null)
            hint.setText("Select a single machine to see its activity. "
                         + "Tools > VM Activity Overview shows all that run.");
        else if (!vm.accessibleProperty().get() || !vm.stateProperty().get().canShow())
            hint.setText("The activity appears while the machine runs.");
        else
        {
            setCenter(charts);
            draw();
            if (selected && vm.stateProperty().get() == VmState.RUNNING)
            {
                timer.play();
                tick();
            }
            return;
        }
        setCenter(hint);
        setAlignment(hint, Pos.TOP_LEFT);
    }

    private boolean seen()
    {
        return selected && getScene() != null && getScene().getWindow() instanceof Stage s && s.isShowing()
               && !s.isIconified();
    }

    private void tick()
    {
        if (asking || client.get() == null || !seen())
            return;
        VmItem asked = vm;
        asking = true;
        client.get().activity(List.of(asked.id())).whenCompleteAsync((read, t) ->
        {
            asking = false;
            VmActivity a = read == null ? null : read.get(asked.id());
            /* None: it is starting up or going down. Its state will tell. */
            if (a != null && asked.stateProperty().get().canShow())
                histories.computeIfAbsent(asked.id(), id -> new ActivityHistory()).add(a);
            if (asked == vm)
                draw();
            else if (vm != null && timer.getStatus() == Animation.Status.RUNNING)
                tick(); /* For the machine shown now, without waiting for the next second. */
        }, Platform::runLater);
    }

    private void draw()
    {
        if (vm == null || getCenter() != charts)
            return;
        boolean paused = vm.stateProperty().get().isPaused();
        ActivityHistory history = histories.getOrDefault(vm.id(), new ActivityHistory());
        if (saved.getStatus() != Animation.Status.RUNNING)
            status.setText(paused ? "Paused: the charts go on when the machine does" : "The last two minutes");
        export.setDisable(history.isEmpty());
        for (Card c : cards)
            c.show(history, paused);
    }

    private void export()
    {
        String name = vm.nameProperty().get();
        List<ActivityMetric> shown = cards.stream().filter(Node::isVisible).map(c -> c.metric).toList();
        String text = histories.get(vm.id()).export(shown);
        FileChooser c = new FileChooser();
        c.setTitle("Save the Activity of " + name);
        c.setInitialFileName(name + "-activity-"
                             + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss")) + ".tsv");
        File chosen = c.showSaveDialog(getScene().getWindow());
        if (chosen == null)
            return;
        CompletableFuture.runAsync(() ->
        {
            try
            {
                Files.writeString(chosen.toPath(), text, StandardCharsets.UTF_8);
            }
            catch (IOException e)
            {
                throw new java.io.UncheckedIOException(e);
            }
        }).whenComplete((v, t) -> Platform.runLater(() ->
        {
            status.setText(t == null ? "Saved to " + chosen
                                     : "Could not save " + chosen + ": " + ManagerView.describe(t));
            saved.playFromStart();
        }));
    }

    /** For DevCapture: each chart's number of points and its current values. */
    String stateForCapture()
    {
        if (getCenter() != charts)
            return hint.getText();
        ActivityHistory h = histories.getOrDefault(vm.id(), new ActivityHistory());
        return status.getText() + cards.stream().map(c -> "; " + c.metric.title() + " "
                                                          + h.points(c.metric).size() + " " + c.now.stream().map(Label::getText).toList())
                                       .collect(java.util.stream.Collectors.joining());
    }

    /** One metric: the current values, averages and totals, and the chart beside or below them. */
    private final class Card extends BorderPane
    {
        private final ActivityMetric metric;
        private final Label title = new Label();
        private final List<Label> now = new ArrayList<>(), average = new ArrayList<>(), total = new ArrayList<>();
        private final GridPane values = new GridPane(8, 6);
        private final ActivityChart chart;

        Card(ActivityMetric metric)
        {
            this.metric = metric;
            chart = new ActivityChart(metric);
            getStyleClass().add("activity-card");
            title.getStyleClass().add(Styles.TEXT_BOLD);
            values.getColumnConstraints().setAll(column(92, HPos.LEFT), column(94, HPos.RIGHT), column(94, HPos.RIGHT),
                                                 column(82, HPos.RIGHT));
            values.addRow(0, title, heading("Now"), heading("Average"),
                          heading(metric.isRate() ? "Total" : metric == ActivityMetric.MEMORY ? "Of" : ""));
            for (int i = 0; i < metric.series().size(); i++)
            {
                Label name = new Label(metric.series().get(i).name(), ActivityChart.key(i));
                name.setGraphicTextGap(8);
                now.add(new Label());
                average.add(new Label());
                total.add(new Label());
                values.addRow(i + 1, name, now.get(i), average.get(i), total.get(i));
            }
            values.setMinWidth(USE_PREF_SIZE);
            setCenter(chart);
            arrange(true);
        }

        void arrange(boolean wide)
        {
            setLeft(null);
            setTop(null);
            if (wide)
                setLeft(values);
            else
                setTop(values);
            setMargin(chart, wide ? new Insets(0, 0, 0, 16) : new Insets(10, 0, 0, 0));
        }

        private static ColumnConstraints column(double width, HPos align)
        {
            ColumnConstraints c = new ColumnConstraints(width);
            c.setHalignment(align);
            return c;
        }

        private static Label heading(String text)
        {
            Label l = new Label(text);
            l.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            return l;
        }

        void show(ActivityHistory history, boolean paused)
        {
            List<ActivityHistory.Point> points = history.points(metric);
            VmActivity latest = history.latest();
            boolean known = latest != null && metric.isIn(latest);
            long cpus = vm.cpuCountProperty().get();
            title.setText(metric.title() + (metric == ActivityMetric.CPU && cpus > 1 ? " (" + cpus + ")" : ""));
            for (int i = 0; i < now.size(); i++)
            {
                boolean any = known && !points.isEmpty();
                now.get(i).setText(any && points.getLast().ago() == 0 ? metric.format(points.getLast().values()[i])
                                                                      : "–");
                average.get(i).setText(any ? metric.format(ActivityHistory.average(points, i)) : "–");
                total.get(i).setText(!known ? ""
                                     : metric == ActivityMetric.MEMORY ? metric.total(latest.memoryTotal() * 1024.0)
                                     : metric.isRate() ? metric.total(metric.series().get(i).of().applyAsDouble(latest))
                                     : "");
            }
            double max = metric == ActivityMetric.MEMORY && known ? latest.memoryTotal() * 1024.0
                         : metric.scale(points.stream().flatMapToDouble(p -> Arrays.stream(p.values())).max()
                                              .orElse(0));
            chart.show(points, max, latest == null || known ? ""
                                    : "The guest's memory use needs the Guest Additions running in the guest.");
            chart.setOpacity(paused ? 0.5 : 1);
        }
    }
}
