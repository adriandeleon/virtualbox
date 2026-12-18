package org.vboxfx.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.AbstractList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;

import org.vboxfx.VBoxFxApp;
import org.vboxfx.api.LogFile;
import org.vboxfx.api.LogText;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.LogSearch;

/**
 * Machine > Show Log: one machine's log files (VBox.log, its older copies
 * and VBoxHardening.log) read through Main, as the Qt log viewer does. Lines
 * are shown in a list, so even a large log scrolls smoothly; find steps
 * through matching lines, or shows only them.
 */
final class LogViewer extends Stage
{
    /** At most this much of a log is shown; the Qt viewer stops at 256 MB, too much for a list of lines. */
    static final long LIMIT = 64L << 20;

    private static final PseudoClass MATCH = PseudoClass.getPseudoClass("match");

    private final VBoxClient client;
    private final String machineId;
    private final ComboBox<LogFile> files = new ComboBox<>();
    private final ListView<Integer> view = new ListView<>();
    private final CustomTextField find = new CustomTextField();
    private final Label count = new Label();
    private final Button previous = new Button(null, Icons.of(Material2OutlinedAL.KEYBOARD_ARROW_UP));
    private final Button next = new Button(null, Icons.of(Material2OutlinedAL.KEYBOARD_ARROW_DOWN));
    private final CheckBox matchCase = new CheckBox("Match case");
    private final CheckBox onlyMatching = new CheckBox("Only matching lines");
    private final Button reload = new Button(null, Icons.of(Material2OutlinedMZ.REFRESH));
    private final Button saveCopy = new Button("Save a Copy…", Icons.of(Material2OutlinedMZ.SAVE_ALT));
    private final Label status = new Label();

    private LogText text;
    private List<String> lines = List.of();
    private List<Integer> matches = List.of();
    private boolean loading;

    LogViewer(Window owner, VBoxClient client, String machineId, String machineName, ObservableValue<Boolean> dark)
    {
        this.client = client;
        this.machineId = machineId;
        initOwner(owner);
        setTitle(machineName + " — Logs");

        files.setConverter(new StringConverter<>()
        {
            @Override
            public String toString(LogFile f)
            {
                if (f == null)
                    return "";
                return f.index() == 0 ? f.name() + " (latest)" : f.name();
            }

            @Override public LogFile fromString(String s) { return null; }
        });
        files.valueProperty().addListener((o, was, now) ->
        {
            if (now != null && !loading)
                load(now, false);
        });

        find.setPromptText("Find");
        find.setPrefColumnCount(16);
        find.setLeft(Icons.of(Material2OutlinedMZ.SEARCH));
        find.textProperty().addListener((o, was, now) -> search(true));
        find.setOnKeyPressed(e ->
        {
            if (e.getCode() == KeyCode.ENTER)
            {
                step(!e.isShiftDown());
                e.consume();
            }
            else if (e.getCode() == KeyCode.ESCAPE && !find.getText().isEmpty())
            {
                find.clear();
                e.consume();
            }
        });
        matchCase.selectedProperty().addListener((o, was, now) -> search(true));
        onlyMatching.selectedProperty().addListener((o, was, now) -> showLines());
        previous.setOnAction(e -> step(false));
        next.setOnAction(e -> step(true));
        for (Button b : new Button[] { previous, next })
            b.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT);
        reload.getStyleClass().add(Styles.BUTTON_ICON);
        reload.setTooltip(new javafx.scene.control.Tooltip("Read the logs again"));
        previous.setTooltip(new javafx.scene.control.Tooltip("Previous match (Shift+Enter)"));
        next.setTooltip(new javafx.scene.control.Tooltip("Next match (Enter)"));
        reload.setOnAction(e -> reload());
        saveCopy.setOnAction(e -> saveCopy());
        count.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        count.setMinWidth(90);

        view.getStyleClass().add("log-view");
        view.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        view.setCellFactory(v -> new LineCell());
        view.setOnKeyPressed(e ->
        {
            if (KeyCombination.keyCombination("Shortcut+C").match(e))
                copySelection();
        });

        HBox findBox = new HBox(4, find, previous, next, count);
        findBox.setAlignment(Pos.CENTER_LEFT);
        HBox bar = ToolsWindow.toolbar(files, reload, null, findBox, matchCase, onlyMatching, saveCopy);
        bar.setSpacing(10);
        /* Keep every control whole; the spring after Reload gives way instead. */
        bar.getChildren().forEach(n ->
        {
            if (n instanceof javafx.scene.layout.Region r && !(n.getClass() == javafx.scene.layout.Region.class))
                r.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        });
        status.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        status.setMaxWidth(Double.MAX_VALUE);
        HBox statusBar = new HBox(status);
        statusBar.getStyleClass().add("tools-status");

        BorderPane root = new BorderPane(view);
        root.setTop(bar);
        root.setBottom(statusBar);
        Scene scene = new Scene(root, 1180, 720);
        scene.getStylesheets().add(Objects.requireNonNull(VBoxFxApp.class.getResource("app.css")).toExternalForm());
        scene.setOnKeyPressed(e ->
        {
            if (KeyCombination.keyCombination("Shortcut+F").match(e))
            {
                find.requestFocus();
                find.selectAll();
            }
            else if (e.getCode() == KeyCode.F3)
                step(!e.isShiftDown());
            else if (e.getCode() == KeyCode.ESCAPE)
                hide();
        });
        setScene(scene);
        dark.subscribe(d -> HeaderBar.setSystemColorScheme(this, d ? ColorScheme.DARK : ColorScheme.LIGHT));
    }

    /** Lists the log files again and shows the latest; the future completes once it is shown. */
    CompletableFuture<Void> reload()
    {
        LogFile current = files.getValue();
        setBusy("Reading the list of logs…");
        return ToolsWindow.onFx(client.logFiles(machineId), (list, t) ->
        {
            if (t != null)
            {
                fail("Could not list the logs: " + ManagerView.describe(t));
                return;
            }
            loading = true;
            files.getItems().setAll(list);
            LogFile keep = current == null ? null
                                           : list.stream().filter(f -> f.index() == current.index()).findFirst()
                                                 .orElse(null);
            files.setValue(keep != null ? keep : list.isEmpty() ? null : list.get(0));
            loading = false;
        }).thenCompose(v ->
        {
            if (files.getValue() == null)
            {
                if (files.getItems().isEmpty() && text == null)
                    empty();
                return CompletableFuture.completedFuture(null);
            }
            return load(files.getValue(), current != null);
        });
    }

    /** Shows the given file of the list; used by DevCapture. */
    CompletableFuture<Void> showFile(int index)
    {
        LogFile f = files.getItems().stream().filter(x -> x.index() == index).findFirst().orElse(null);
        if (f == null)
            return CompletableFuture.completedFuture(null);
        loading = true;
        files.setValue(f);
        loading = false;
        return load(f, false);
    }

    void findText(String query)
    {
        find.setText(query);
    }

    void setOnlyMatching(boolean only)
    {
        onlyMatching.setSelected(only);
    }

    List<Integer> matches()
    {
        return matches;
    }

    List<String> lines()
    {
        return lines;
    }

    /* ------------------------------------------------------------------ */

    private CompletableFuture<Void> load(LogFile f, boolean keepPosition)
    {
        int firstShown = keepPosition ? firstVisibleLine() : -1;
        setBusy("Reading " + f.name() + "…");
        return ToolsWindow.onFx(client.readLog(machineId, f, LIMIT), (t, err) ->
        {
            if (err != null)
            {
                fail("Could not read " + f.name() + ": " + ManagerView.describe(err));
                return;
            }
            text = t;
            lines = LogSearch.lines(t.text());
            setControlsDisabled(false);
            search(false);
            showLines();
            if (firstShown >= 0)
                view.scrollTo(Math.min(firstShown, view.getItems().size() - 1));
            String size = LogSearch.size(t.totalBytes());
            status.setText(String.format("%,d lines · %s · %s", lines.size(), size, f.path())
                           + (t.truncated() ? "  ·  Showing the first " + LogSearch.size(t.bytes())
                                              + "; open the file for the rest." : ""));
        });
    }

    private void showLines()
    {
        if (onlyMatching.isSelected() && !find.getText().isEmpty())
            view.setItems(FXCollections.observableArrayList(matches));
        else
            view.setItems(FXCollections.observableList(new Range(lines.size())));
        view.refresh();
    }

    private void search(boolean jump)
    {
        matches = LogSearch.matches(lines, find.getText(), matchCase.isSelected());
        if (onlyMatching.isSelected())
            showLines();
        else
            view.refresh();
        if (find.getText().isEmpty())
            count.setText("");
        else if (matches.isEmpty())
            count.setText("No matches");
        else
            count.setText(matches.size() == 1 ? "1 match" : String.format("%,d matches", matches.size()));
        previous.setDisable(matches.isEmpty());
        next.setDisable(matches.isEmpty());
        if (jump && !matches.isEmpty())
            select(LogSearch.step(matches, selectedLine() - 1, true));
    }

    private void step(boolean forward)
    {
        if (matches.isEmpty())
            return;
        int from = selectedLine();
        select(LogSearch.step(matches, from < 0 && !forward ? Integer.MAX_VALUE : from, forward));
    }

    private void select(int line)
    {
        int row = view.getItems().indexOf(line);
        if (row < 0)
            return;
        view.getSelectionModel().clearAndSelect(row);
        view.scrollTo(Math.max(0, row - 5));
        count.setText(String.format("%,d of %,d", matches.indexOf(line) + 1, matches.size()));
    }

    private int selectedLine()
    {
        Integer i = view.getSelectionModel().getSelectedItem();
        return i == null ? -1 : i;
    }

    private int firstVisibleLine()
    {
        return view.getItems().isEmpty() ? -1 : Math.max(0, view.getSelectionModel().getSelectedIndex());
    }

    private void copySelection()
    {
        String copied = view.getSelectionModel().getSelectedItems().stream().sorted()
                            .map(lines::get).collect(Collectors.joining("\n"));
        if (copied.isEmpty())
            return;
        ClipboardContent c = new ClipboardContent();
        c.putString(copied);
        Clipboard.getSystemClipboard().setContent(c);
    }

    private void saveCopy()
    {
        if (text == null)
            return;
        FileChooser c = new FileChooser();
        c.setTitle("Save a Copy of " + text.file().name());
        c.setInitialFileName(getTitle().replace(" — Logs", "") + "-" + text.file().name());
        File chosen = c.showSaveDialog(this);
        if (chosen == null)
            return;
        String body = text.text();
        CompletableFuture.runAsync(() ->
        {
            try
            {
                Files.writeString(chosen.toPath(), body, StandardCharsets.UTF_8);
            }
            catch (IOException e)
            {
                throw new java.io.UncheckedIOException(e);
            }
        }).whenComplete((v, t) -> Platform.runLater(() -> status.setText(
                t == null ? "Saved a copy to " + chosen
                          : "Could not save " + chosen + ": " + ManagerView.describe(t))));
    }

    private void setBusy(String what)
    {
        status.setText(what);
        setControlsDisabled(true);
    }

    private void fail(String what)
    {
        Label l = ToolsWindow.problem(what);
        l.setMaxWidth(640);
        view.setItems(FXCollections.observableArrayList());
        view.setPlaceholder(l);
        status.setText("");
        reload.setDisable(false);
    }

    private void empty()
    {
        Label l = new Label("This machine has no logs yet. VirtualBox writes one each time the machine starts.",
                            Icons.of(Material2OutlinedAL.DESCRIPTION, 32));
        l.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        l.setWrapText(true);
        l.setMaxWidth(420);
        l.getStyleClass().addAll(Styles.TEXT_MUTED, "empty-state");
        view.setItems(FXCollections.observableArrayList());
        view.setPlaceholder(new VBox(l));
        ((VBox) view.getPlaceholder()).setAlignment(Pos.CENTER);
        status.setText("No logs");
        setControlsDisabled(true);
        reload.setDisable(false);
    }

    private void setControlsDisabled(boolean off)
    {
        for (var n : List.of(files, find, matchCase, onlyMatching, reload, saveCopy))
            n.setDisable(off);
        previous.setDisable(off || matches.isEmpty());
        next.setDisable(off || matches.isEmpty());
    }

    /** 0..size-1 without a list of boxed numbers. */
    private static final class Range extends AbstractList<Integer>
    {
        private final int size;

        Range(int size)
        {
            this.size = size;
        }

        @Override public Integer get(int i) { return i; }
        @Override public int size() { return size; }
        @Override public int indexOf(Object o) { return o instanceof Integer i && i >= 0 && i < size ? i : -1; }
    }

    /** A line with its number; lines with a match are tinted. */
    private final class LineCell extends ListCell<Integer>
    {
        private final Label number = new Label();

        LineCell()
        {
            number.getStyleClass().add("log-line-number");
            setGraphicTextGap(12);
        }

        @Override
        protected void updateItem(Integer line, boolean empty)
        {
            super.updateItem(line, empty);
            if (empty || line == null || line >= lines.size())
            {
                setText(null);
                setGraphic(null);
                pseudoClassStateChanged(MATCH, false);
                return;
            }
            number.setText(String.valueOf(line + 1));
            setGraphic(number);
            setText(lines.get(line));
            /* Showing only matches, every row would be tinted: tint only when they are among the rest. */
            pseudoClassStateChanged(MATCH, !find.getText().isEmpty() && !onlyMatching.isSelected()
                                           && java.util.Collections.binarySearch(matches, line) >= 0);
        }
    }
}
