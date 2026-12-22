package org.vboxfx.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.VBox;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;

import org.vboxfx.VBoxFxApp;
import org.vboxfx.api.LogFile;
import org.vboxfx.api.LogText;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.LogBookmarks;
import org.vboxfx.model.LogFilter;
import org.vboxfx.model.LogSearch;
import org.vboxfx.model.LogViewerOptions;

/**
 * Machine > Show Log: a machine's log files (VBox.log, its older copies
 * and VBoxHardening.log) read through Main, as the Qt log viewer does, or
 * those of several machines with a list to switch between them; Help >
 * VBoxSVC Log; and Help > Installation Logs. Lines are shown in a list, so
 * even a large log scrolls smoothly; find steps through matching lines, or
 * shows only them. A filter leaves only the lines with some terms, and lines
 * can be bookmarked until the window's manager exits. The View menu wraps
 * lines, hides their numbers and sets the font size, for every log window
 * (the Qt viewer's GUI/LogViewerOptions).
 */
final class LogViewer extends Stage
{
    /** At most this much of a log is shown; the Qt viewer stops at 256 MB, too much for a list of lines. */
    static final long LIMIT = 64L << 20;

    private static final PseudoClass MATCH = PseudoClass.getPseudoClass("match");
    private static final PseudoClass WRAP = PseudoClass.getPseudoClass("wrap");
    /** Longest part of a line shown in the Bookmarks menu. */
    private static final int BOOKMARK_TEXT = 70;

    /**
     * Whose logs a window shows.
     *
     * @param name  for the window's title
     * @param none  what to say when there are no logs
     * @param files lists them, the latest first
     * @param read  reads one, up to a number of bytes
     */
    record Source(String name, String none, Supplier<CompletableFuture<List<LogFile>>> files,
                  BiFunction<LogFile, Long, CompletableFuture<LogText>> read)
    {
        static Source ofMachine(VBoxClient client, String machineId, String machineName)
        {
            return new Source(machineName, "This machine has no logs yet. VirtualBox writes one each time the machine "
                                           + "starts.",
                              () -> client.logFiles(machineId), (f, limit) -> client.readLog(machineId, f, limit));
        }

        static Source ofService(VBoxClient client)
        {
            return new Source("VBoxSVC", "VBoxSVC has written no logs.", client::serviceLogFiles,
                              client::readServiceLog);
        }

        static Source ofInstallation(VBoxClient client)
        {
            return new Source("Installation", "There are no installation logs in " + VBoxClient.INSTALL_LOG_FOLDER
                                              + ". The Linux installer and its kernel module setup write them there; "
                                              + "packages for other hosts keep none.",
                              client::installLogFiles, client::readServiceLog);
        }
    }

    private final List<Source> sources;
    /** Whose logs are shown now: one of sources. */
    private Source source;
    private final ComboBox<Source> machines = new ComboBox<>();
    private final ObjectProperty<LogViewerOptions> options;
    private final MenuButton viewMenu = new MenuButton(null, Icons.of(Material2OutlinedAL.FORMAT_SIZE));
    /** The line numbers' width for the font size; they are right-aligned in it. */
    private double numberWidth = 68;
    private final Function<String, KeyCombination> keys;
    private final ComboBox<LogFile> files = new ComboBox<>();
    private final ListView<Integer> view = new ListView<>();
    private final CustomTextField find = new CustomTextField();
    private final Label count = new Label();
    private final Button previous = new Button(null, Icons.of(Material2OutlinedAL.KEYBOARD_ARROW_UP));
    private final Button next = new Button(null, Icons.of(Material2OutlinedAL.KEYBOARD_ARROW_DOWN));
    private final CheckBox matchCase = new CheckBox("Match case");
    private final CheckBox onlyMatching = new CheckBox("Only matching lines");
    private final Button reload = new Button(null, Icons.of(Material2OutlinedMZ.REFRESH));
    private final Button saveCopy = new Button(null, Icons.of(Material2OutlinedMZ.SAVE_ALT));
    private final Label status = new Label();

    private final ToggleButton filterToggle = new ToggleButton("Filter", Icons.of(Material2OutlinedAL.FILTER_LIST));
    private final CustomTextField filterTerm = new CustomTextField();
    private final ComboBox<Boolean> filterAll = new ComboBox<>();
    private final FlowPane filterTerms = new FlowPane(6, 6);
    private final Label filterCount = new Label();
    private final List<String> terms = new ArrayList<>();
    /** The lines the filter leaves, or null while it is off or has no terms. */
    private List<Integer> filtered;

    private final MenuButton bookmarkMenu = new MenuButton("Bookmarks", Icons.of(Material2OutlinedAL.BOOKMARK_BORDER));
    /** Bookmarks by source (its place in sources) and file index. */
    private final Map<List<Integer>, LogBookmarks> bookmarks = new HashMap<>();

    private LogText text;
    /** The cells' font, from the options. */
    private String cellStyle = "";
    private List<String> lines = List.of();
    private List<Integer> matches = List.of();
    private boolean loading;

    /**
     * @param sources whose logs it shows, the first at first; a list to choose
     *                from is shown when there are several
     * @param keys    the keys set for a Qt log viewer action, by its ID, or null
     * @param options how lines are shown, shared by every log window; set here when changed
     */
    LogViewer(Window owner, List<Source> sources, Function<String, KeyCombination> keys,
              ObservableValue<Boolean> dark, ObjectProperty<LogViewerOptions> options)
    {
        this.sources = List.copyOf(sources);
        this.source = this.sources.getFirst();
        this.keys = keys;
        this.options = options;
        initOwner(owner);
        setTitle((sources.size() == 1 ? source.name() : sources.size() + " Machines") + " — Logs");

        machines.getItems().setAll(this.sources);
        machines.setValue(source);
        machines.setConverter(new StringConverter<>()
        {
            @Override public String toString(Source s) { return s == null ? "" : s.name(); }
            @Override public Source fromString(String s) { return null; }
        });
        machines.setVisible(sources.size() > 1);
        machines.setManaged(sources.size() > 1);
        machines.valueProperty().addListener((o, was, now) ->
        {
            if (now == null || now == source)
                return;
            source = now;
            text = null;
            loading = true;
            files.getItems().clear();
            files.setValue(null);
            loading = false;
            reload();
        });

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
        find.setPrefColumnCount(10);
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
        saveCopy.getStyleClass().add(Styles.BUTTON_ICON);
        saveCopy.setTooltip(new Tooltip("Save a copy…"));
        reload.setTooltip(new javafx.scene.control.Tooltip("Read the logs again"));
        previous.setTooltip(new javafx.scene.control.Tooltip("Previous match (Shift+Enter)"));
        next.setTooltip(new javafx.scene.control.Tooltip("Next match (Enter)"));
        reload.setOnAction(e -> reload());
        saveCopy.setOnAction(e -> saveCopy());
        count.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        count.setMinWidth(90);
        /* Kept out of the toolbar's width until there is something to count. */
        count.managedProperty().bind(count.textProperty().isNotEmpty());

        view.getStyleClass().add("log-view");
        view.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        view.setCellFactory(v -> new LineCell());
        view.setOnKeyPressed(e ->
        {
            if (KeyCombination.keyCombination("Shortcut+C").match(e))
                copySelection();
        });
        view.setContextMenu(contextMenu());
        bookmarkMenu.setOnShowing(e -> fillBookmarkMenu());
        fillBookmarkMenu();

        HBox findBox = new HBox(4, find, previous, next, count);
        findBox.setAlignment(Pos.CENTER_LEFT);
        fillViewMenu();
        HBox bar = ToolsWindow.toolbar(machines, files, reload, null, findBox, matchCase, onlyMatching, filterToggle,
                                       bookmarkMenu, viewMenu, saveCopy);
        bar.setSpacing(10);
        /* A narrow window shortens the find field, not the buttons' labels. */
        for (var n : bar.getChildren())
            if (n != findBox && n instanceof javafx.scene.layout.Region r)
                r.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        find.setMinWidth(110);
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
        root.setTop(new VBox(bar, filterBar()));
        root.setBottom(statusBar);
        Scene scene = new Scene(root, 1280, 720);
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
            /* Bigger and smaller as in a browser; the Qt viewer has only its spin box. */
            else if (e.isShortcutDown() && (e.getCode() == KeyCode.EQUALS || e.getCode() == KeyCode.PLUS
                                            || e.getCode() == KeyCode.ADD))
                options.set(options.get().withPoints(Math.min(options.get().shownPoints() + 1,
                                                              LogViewerOptions.MAX_POINTS)));
            else if (e.isShortcutDown() && (e.getCode() == KeyCode.MINUS || e.getCode() == KeyCode.SUBTRACT))
                options.set(options.get().withPoints(Math.max(options.get().shownPoints() - 1,
                                                              LogViewerOptions.MIN_POINTS)));
            else if (e.isShortcutDown() && (e.getCode() == KeyCode.DIGIT0 || e.getCode() == KeyCode.NUMPAD0))
                options.set(options.get().withPoints(LogViewerOptions.DEFAULT_POINTS));
            /* Consumed, or the Bookmarks menu's accelerators would do them again. */
            else if (KeyCombination.keyCombination("Shortcut+B").match(e))
            {
                toggleBookmark(selectedLine());
                e.consume();
            }
            else if (e.getCode() == KeyCode.F2)
            {
                stepBookmark(!e.isShiftDown());
                e.consume();
            }
            else if (runShortcut(e))
                e.consume();
            else if (e.getCode() == KeyCode.ESCAPE)
                hide();
        });
        /* The list and the menu buttons take Escape for themselves; only a text field has another use for it. */
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e ->
        {
            if (e.getCode() == KeyCode.ESCAPE && !(scene.getFocusOwner() instanceof TextInputControl))
            {
                hide();
                e.consume();
            }
        });
        setScene(scene);
        dark.subscribe(d -> HeaderBar.setSystemColorScheme(this, d ? ColorScheme.DARK : ColorScheme.LIGHT));
        /* Weakly: the options outlive the window. */
        options.addListener(new javafx.beans.value.WeakChangeListener<>(optionsListener));
        applyOptions(options.get());
    }

    private final javafx.beans.value.ChangeListener<LogViewerOptions> optionsListener =
            (o, was, now) -> applyOptions(now);

    /** Lists the log files again and shows the latest; the future completes once it is shown. */
    CompletableFuture<Void> reload()
    {
        LogFile current = files.getValue();
        setBusy("Reading the list of logs…");
        return ToolsWindow.onFx(source.files().get(), (list, t) ->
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
        return ToolsWindow.onFx(source.read().apply(f, LIMIT), (t, err) ->
        {
            if (err != null)
            {
                fail("Could not read " + f.name() + ": " + ManagerView.describe(err));
                return;
            }
            text = t;
            lines = LogSearch.lines(t.text());
            marks().keepFor(lines);
            setControlsDisabled(false);
            if (!keepPosition)
                view.getSelectionModel().clearSelection();
            applyFilter();
            if (firstShown >= 0)
                view.scrollTo(Math.min(firstShown, view.getItems().size() - 1));
            String size = LogSearch.size(t.totalBytes());
            status.setText(String.format("%,d lines · %s · %s", lines.size(), size, f.path())
                           + (t.truncated() ? "  ·  Showing the first " + LogSearch.size(t.bytes())
                                              + "; open the file for the rest." : ""));
        });
    }

    /** Shows the lines that the filter and "Only matching lines" leave, staying near the selected one. */
    private void showLines()
    {
        int line = selectedLine();
        List<Integer> shown = onlyMatching.isSelected() && !find.getText().isEmpty() ? matches : filtered;
        view.setItems(shown != null ? FXCollections.observableArrayList(shown)
                                    : FXCollections.observableList(new Range(lines.size())));
        view.getSelectionModel().clearSelection();
        if (line >= 0 && !view.getItems().isEmpty())
        {
            int row = java.util.Collections.binarySearch(view.getItems(), line);
            row = Math.min(row >= 0 ? row : -row - 1, view.getItems().size() - 1);
            view.getSelectionModel().clearAndSelect(row);
            view.scrollTo(Math.max(0, row - 5));
        }
        view.refresh();
    }

    private void search(boolean jump)
    {
        matches = LogSearch.matches(lines, find.getText(), matchCase.isSelected());
        if (filtered != null)
        {
            Set<Integer> left = new HashSet<>(filtered);
            matches = matches.stream().filter(left::contains).toList();
        }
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
        if (goTo(line))
            count.setText(String.format("%,d of %,d", matches.indexOf(line) + 1, matches.size()));
    }

    private boolean goTo(int line)
    {
        int row = view.getItems().indexOf(line);
        if (row < 0)
            return false;
        view.getSelectionModel().clearAndSelect(row);
        view.scrollTo(Math.max(0, row - 5));
        return true;
    }

    /** The Qt log viewer's shortcuts for what this window has too; true if e was one. */
    private boolean runShortcut(KeyEvent e)
    {
        Map<String, Runnable> actions = Map.of(
                "ToggleLogFind", () -> { find.requestFocus(); find.selectAll(); },
                "ToggleLogFilter", filterToggle::fire,
                "ToggleLogBookmark", bookmarkMenu::show,
                "RefreshLog", reload::fire,
                "SaveLog", saveCopy::fire);
        for (Map.Entry<String, Runnable> a : actions.entrySet())
        {
            KeyCombination k = keys.apply(a.getKey());
            if (k == null || !k.match(e))
                continue;
            a.getValue().run();
            return true;
        }
        return false;
    }

    /* ------------------------------------------------------------------ */
    /* Filter                                                             */
    /* ------------------------------------------------------------------ */

    private HBox filterBar()
    {
        filterTerm.setPromptText("Show lines with…");
        filterTerm.setPrefColumnCount(16);
        filterTerm.setTooltip(new Tooltip("A word, or a regular expression such as \"error|failed\". "
                                          + "Enter adds it; capitals do not matter."));
        filterTerm.setOnAction(e ->
        {
            addTerm(filterTerm.getText().strip());
            filterTerm.clear();
        });
        filterTerm.setOnKeyPressed(e ->
        {
            if (e.getCode() == KeyCode.ESCAPE)
            {
                if (filterTerm.getText().isEmpty())
                    filterToggle.setSelected(false);
                filterTerm.clear();
                e.consume();
            }
        });
        MenuButton suggestions = new MenuButton("Suggestions");
        suggestions.setTooltip(new Tooltip("Parts of VirtualBox that start their log lines with their name"));
        for (String s : LogFilter.SUGGESTIONS)
        {
            MenuItem item = new MenuItem(s);
            item.setOnAction(e -> addTerm(s));
            suggestions.getItems().add(item);
        }
        filterAll.getItems().setAll(false, true);
        filterAll.setValue(false);
        filterAll.setConverter(new StringConverter<>()
        {
            @Override public String toString(Boolean all) { return all != null && all ? "All terms" : "Any term"; }
            @Override public Boolean fromString(String s) { return null; }
        });
        filterAll.valueProperty().addListener((o, was, now) -> applyFilter());
        filterTerms.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(filterTerms, javafx.scene.layout.Priority.ALWAYS);
        filterCount.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        HBox bar = new HBox(10, filterTerm, suggestions, filterAll, filterTerms, filterCount);
        for (var n : new javafx.scene.layout.Region[] { filterTerm, suggestions, filterAll, filterCount })
            n.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("tools-toolbar");
        bar.visibleProperty().bind(filterToggle.selectedProperty());
        bar.managedProperty().bind(filterToggle.selectedProperty());
        filterToggle.setTooltip(new Tooltip("Show only the lines with some terms"));
        filterToggle.selectedProperty().addListener((o, was, now) ->
        {
            applyFilter();
            if (now)
                filterTerm.requestFocus();
        });
        return bar;
    }

    void addTerm(String term)
    {
        filterToggle.setSelected(true);
        if (term.isEmpty() || terms.contains(term))
            return;
        terms.add(term);
        Button chip = new Button(term, Icons.of(Material2AL.CLOSE, 14));
        chip.setMnemonicParsing(false);
        chip.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        chip.getStyleClass().add("chip");
        chip.setTooltip(new Tooltip("Remove this term"));
        chip.setOnAction(e ->
        {
            terms.remove(term);
            filterTerms.getChildren().remove(chip);
            filterTerm.requestFocus();
            applyFilter();
        });
        filterTerms.getChildren().add(chip);
        applyFilter();
    }

    private void applyFilter()
    {
        filtered = filterToggle.isSelected() && !terms.isEmpty() ? LogFilter.apply(lines, terms, filterAll.getValue())
                                                                 : null;
        filterCount.setText(filtered == null ? "Showing every line"
                                             : String.format("Showing %,d of %,d lines", filtered.size(), lines.size()));
        if (filtered != null && filtered.isEmpty())
            view.setPlaceholder(SettingsDialog.muted("No line has " + (filterAll.getValue() ? "all" : "any")
                                                     + " of the terms."));
        search(false);
        showLines();
    }

    /* ------------------------------------------------------------------ */
    /* Bookmarks                                                          */
    /* ------------------------------------------------------------------ */

    /** The shown file's bookmarks. */
    private LogBookmarks marks()
    {
        return bookmarks.computeIfAbsent(List.of(sources.indexOf(source), text == null ? -1 : text.file().index()),
                                         k -> new LogBookmarks());
    }

    void toggleBookmark(int line)
    {
        if (line < 0 || line >= lines.size())
            return;
        marks().toggle(lines, line);
        view.refresh();
    }

    private void stepBookmark(boolean forward)
    {
        List<Integer> shown = marks().lines().stream().filter(view.getItems()::contains).toList();
        int from = selectedLine();
        if (!shown.isEmpty())
            goTo(LogSearch.step(shown, from < 0 && !forward ? Integer.MAX_VALUE : from, forward));
    }

    private void fillBookmarkMenu()
    {
        int line = selectedLine();
        List<Integer> all = marks().lines();
        String what = marks().contains(line) ? "Remove Bookmark from Line " : "Bookmark Line ";
        MenuItem toggle = new MenuItem(line < 0 ? "Bookmark the Selected Line" : what + (line + 1));
        toggle.setAccelerator(KeyCombination.keyCombination("Shortcut+B"));
        toggle.setDisable(line < 0);
        toggle.setOnAction(e -> toggleBookmark(line));
        MenuItem back = new MenuItem("Previous Bookmark");
        back.setAccelerator(KeyCombination.keyCombination("Shift+F2"));
        back.setOnAction(e -> stepBookmark(false));
        MenuItem forward = new MenuItem("Next Bookmark");
        forward.setAccelerator(KeyCombination.keyCombination("F2"));
        forward.setOnAction(e -> stepBookmark(true));
        MenuItem clear = new MenuItem("Remove All Bookmarks");
        clear.setOnAction(e ->
        {
            marks().clear();
            view.refresh();
        });
        for (MenuItem i : new MenuItem[] { back, forward, clear })
            i.setDisable(all.isEmpty());
        bookmarkMenu.getItems().setAll(toggle, back, forward, new SeparatorMenuItem());
        for (int mark : all)
        {
            boolean shown = view.getItems().contains(mark);
            String l = lines.get(mark).strip();
            MenuItem item = new MenuItem((mark + 1) + ":  " + (l.length() > BOOKMARK_TEXT
                                                               ? l.substring(0, BOOKMARK_TEXT) + "…" : l)
                                         + (shown ? "" : "  (not shown now)"));
            item.setMnemonicParsing(false);
            item.setDisable(!shown);
            item.setOnAction(e -> goTo(mark));
            bookmarkMenu.getItems().add(item);
        }
        if (!all.isEmpty())
            bookmarkMenu.getItems().add(new SeparatorMenuItem());
        bookmarkMenu.getItems().add(clear);
    }

    private ContextMenu contextMenu()
    {
        MenuItem copy = new MenuItem("Copy", Icons.of(Material2OutlinedAL.CONTENT_COPY));
        copy.setOnAction(e -> copySelection());
        MenuItem toggle = new MenuItem("", Icons.of(Material2OutlinedAL.BOOKMARK_BORDER));
        toggle.setOnAction(e -> toggleBookmark(selectedLine()));
        ContextMenu menu = new ContextMenu(copy, toggle);
        menu.setOnShowing(e ->
        {
            int line = selectedLine();
            toggle.setText(line >= 0 && marks().contains(line) ? "Remove Bookmark" : "Add Bookmark");
            toggle.setDisable(line < 0);
            copy.setDisable(line < 0);
        });
        return menu;
    }

    /* ------------------------------------------------------------------ */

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
        c.setInitialFileName(source.name() + "-" + text.file().name());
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
        Label l = new Label(source.none(), Icons.of(Material2OutlinedAL.DESCRIPTION, 32));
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
        for (var n : List.of(files, find, matchCase, onlyMatching, reload, saveCopy, filterToggle, bookmarkMenu))
            n.setDisable(off);
        /* A machine without logs must not keep the others from being chosen. */
        machines.setDisable(false);
        previous.setDisable(off || matches.isEmpty());
        next.setDisable(off || matches.isEmpty());
    }

    /* ------------------------------------------------------------------ */
    /* View options                                                       */
    /* ------------------------------------------------------------------ */

    private void fillViewMenu()
    {
        CheckMenuItem wrap = new CheckMenuItem("Wrap Lines");
        CheckMenuItem numbers = new CheckMenuItem("Show Line Numbers");
        Spinner<Integer> size = SettingsDialog.intSpinner(LogViewerOptions.MIN_POINTS, LogViewerOptions.MAX_POINTS,
                                                          options.get().shownPoints(), 1);
        size.setPrefWidth(80);
        Label sizeLabel = new Label("Font size");
        HBox sizeRow = new HBox(8, sizeLabel, size, SettingsDialog.muted("pt"));
        sizeRow.setAlignment(Pos.CENTER_LEFT);
        CustomMenuItem sizeItem = new CustomMenuItem(sizeRow, false);
        /* A submenu: a list's own popup inside the menu would close the menu. */
        Menu font = new Menu("Font");
        Menu style = new Menu("Font Style");
        MenuItem reset = new MenuItem("Reset to Defaults");
        wrap.setOnAction(e -> options.set(options.get().withWrap(wrap.isSelected())));
        numbers.setOnAction(e -> options.set(options.get().withLineNumbers(numbers.isSelected())));
        size.valueProperty().addListener((o, was, now) ->
        {
            if (now != null && now != options.get().shownPoints())
                options.set(options.get().withPoints(now));
        });
        reset.setOnAction(e -> options.set(LogViewerOptions.reset()));
        viewMenu.setOnShowing(e ->
        {
            LogViewerOptions now = options.get();
            wrap.setSelected(now.wrap());
            numbers.setSelected(now.lineNumbers());
            size.getValueFactory().setValue(now.shownPoints());
            List<String> families = new ArrayList<>(List.of("Monospace"));
            families.addAll(monospacedFamilies());
            /* A family Qt stored that this host lacks is shown too, as the one chosen. */
            if (!families.contains(now.shownFamily()))
                families.add(1, now.shownFamily());
            ToggleGroup group = new ToggleGroup();
            font.getItems().setAll(families.stream().map(f ->
            {
                RadioMenuItem item = new RadioMenuItem(f);
                item.setToggleGroup(group);
                item.setSelected(f.equals(now.shownFamily()));
                item.setOnAction(a -> options.set(options.get().withFamily(f)));
                return (MenuItem) item;
            }).toList());
            fillStyleMenu(style, now);
        });
        viewMenu.setTooltip(new Tooltip("Font, style, text size, wrapping and line numbers, for every log window "
                                        + "(Ctrl+plus and Ctrl+minus for the size)"));
        viewMenu.getItems().setAll(wrap, numbers, font, style, sizeItem, new SeparatorMenuItem(), reset);
    }

    /**
     * The styles the shown family has, by its own names (Oblique in one,
     * Italic in another). The regular one is stored as no style, as when Qt
     * was given none.
     */
    private void fillStyleMenu(Menu menu, LogViewerOptions now)
    {
        String family = cssFamily(now);
        List<String> styles = new ArrayList<>();
        for (FontWeight weight : List.of(FontWeight.NORMAL, FontWeight.BOLD))
            for (FontPosture posture : List.of(FontPosture.REGULAR, FontPosture.ITALIC))
            {
                /* A family without the style gives its nearest one, listed already. */
                String name = javafx.scene.text.Font.font(family, weight, posture, 12).getStyle();
                if (!styles.contains(name))
                    styles.add(name);
            }
        /* A style Qt stored that is not among them (Light, say) is shown too, as the one chosen. */
        String regular = styles.getFirst();
        String shown = now.style().isEmpty() ? regular : now.style();
        if (!styles.contains(shown))
            styles.add(shown);
        ToggleGroup group = new ToggleGroup();
        menu.getItems().setAll(styles.stream().map(s ->
        {
            RadioMenuItem item = new RadioMenuItem(s);
            item.setToggleGroup(group);
            item.setSelected(s.equals(shown));
            item.setOnAction(a -> options.set(options.get().withStyle(s.equals(regular) ? "" : s)));
            return (MenuItem) item;
        }).toList());
    }

    /** The family to draw with; the host's fixed font when none is chosen or this host lacks it. */
    private static String cssFamily(LogViewerOptions o)
    {
        return o.family().isEmpty() || o.family().equalsIgnoreCase("Monospace")
               || !javafx.scene.text.Font.getFamilies().contains(o.family()) ? "monospace" : o.family();
    }

    /**
     * Shows the lines with the options' font, size and wrapping. Unwrapped
     * lines have one height, which keeps a long log quick to scroll; wrapped
     * ones take the height of their text.
     */
    private void applyOptions(LogViewerOptions o)
    {
        double px = o.shownPoints() * 4.0 / 3;
        /* One line and the cell's padding; the theme's own cell size is in em, too tall for a big font. */
        long line = Math.max(22, Math.round(px * 1.17 + 6));
        view.setFixedCellSize(o.wrap() ? -1 : line);
        numberWidth = Math.max(68, Math.round(px * 5.6));
        cellStyle = String.format(java.util.Locale.ROOT, "-fx-font-family: \"%s\"; -fx-font-size: %dpt; "
                                                         + "-fx-font-weight: %s; -fx-font-style: %s; "
                                                         + "-fx-cell-size: %dpx;", cssFamily(o), o.shownPoints(),
                                  o.bold() ? "bold" : "normal", o.italic() ? "italic" : "normal", line);
        view.pseudoClassStateChanged(WRAP, o.wrap());
        view.refresh();
    }

    private static List<String> monospaced;

    /**
     * The host's font families whose narrow and wide letters are as wide,
     * which suits a log: the choice Qt's font dialog offers as fixed fonts.
     * Measured once, as the list of families does not change while running.
     */
    private static List<String> monospacedFamilies()
    {
        if (monospaced == null)
        {
            List<String> out = new ArrayList<>();
            for (String f : javafx.scene.text.Font.getFamilies())
            {
                javafx.scene.text.Font font = javafx.scene.text.Font.font(f, 12);
                /* JavaFX falls back to its default font for a family it cannot load. */
                if (!font.getFamily().equals(f))
                    continue;
                double narrow = width("iiiiiiiiii", font);
                double wide = width("MMMMMMMMMM", font);
                if (narrow > 0 && Math.abs(narrow - wide) < 0.5)
                    out.add(f);
            }
            monospaced = List.copyOf(out);
        }
        return monospaced;
    }

    private static double width(String text, javafx.scene.text.Font font)
    {
        javafx.scene.text.Text t = new javafx.scene.text.Text(text);
        t.setFont(font);
        return t.getLayoutBounds().getWidth();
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
        /*
         * Wrapping, the line is a Text as wide as the list: a wrapping label
         * takes its height before it knows its width. In a Group, as a box
         * would ask the Text for its height at the width it has left.
         */
        private final javafx.scene.text.Text wrapped = new javafx.scene.text.Text();
        private final javafx.scene.Group wrappedGroup = new javafx.scene.Group(wrapped);
        private final HBox wrapBox = new HBox(12);

        LineCell()
        {
            wrapped.getStyleClass().add("log-text");
            wrapped.wrappingWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                    () -> Math.max(120, view.getWidth() - 44
                                        - (options.get().lineNumbers() ? numberWidth + 12 : 0)),
                    view.widthProperty(), options));
            number.getStyleClass().add("log-line-number");
            number.setTooltip(new Tooltip("Click to add or remove a bookmark"));
            number.setOnMouseClicked(e ->
            {
                if (e.getButton() == MouseButton.PRIMARY && !isEmpty())
                    toggleBookmark(getItem());
            });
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
            LogViewerOptions o = options.get();
            setStyle(cellStyle);
            boolean marked = marks().contains(line);
            number.setText(o.lineNumbers() ? String.valueOf(line + 1) : "");
            number.setMinWidth(o.lineNumbers() ? numberWidth : USE_COMPUTED_SIZE);
            number.setGraphic(marked ? Icons.of(Material2AL.BOOKMARK, 12) : null);
            boolean withNumber = o.lineNumbers() || marked;
            if (o.wrap())
            {
                wrapped.setText(lines.get(line));
                wrapped.setStyle(cellStyle);
                if (withNumber)
                    wrapBox.getChildren().setAll(number, wrappedGroup);
                else
                    wrapBox.getChildren().setAll(wrappedGroup);
                setText(null);
                setGraphic(wrapBox);
            }
            else
            {
                wrapBox.getChildren().clear();
                setGraphic(withNumber ? number : null);
                setText(lines.get(line));
            }
            /* Showing only matches, every row would be tinted: tint only when they are among the rest. */
            pseudoClassStateChanged(MATCH, !find.getText().isEmpty() && !onlyMatching.isSelected()
                                           && java.util.Collections.binarySearch(matches, line) >= 0);
        }
    }
}
