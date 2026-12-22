package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.WindowSettings;
import org.vboxfx.api.WindowSettings.Indicator;
import org.vboxfx.api.WindowSettings.Item;
import org.vboxfx.api.WindowSettings.Menu;
import org.vboxfx.model.SettingLabels;

/**
 * The settings' User Interface page. Its Bars tab has how the machine's
 * window opens, what its menu bar and status bar hold, and the mini toolbar,
 * as the Qt settings page (UIMachineSettingsInterface). Its Behaviour tab
 * has the window's extra data that the Qt GUI reads but sets only from its
 * View menu, or not at all: the scale factor, guest screen resizing, mouse
 * capture and what closing the window does. Every change makes a new value().
 */
final class WindowPage extends VBox
{
    private static final DataFormat INDICATOR = new DataFormat("application/x-vboxfx-indicator");
    private static final Map<Indicator, Ikon> ICONS = new EnumMap<>(Map.ofEntries(
            Map.entry(Indicator.HARD_DISKS, Material2OutlinedMZ.STORAGE),
            Map.entry(Indicator.OPTICAL_DISKS, Material2OutlinedAL.ALBUM),
            Map.entry(Indicator.FLOPPY_DISKS, Material2OutlinedMZ.SAVE),
            Map.entry(Indicator.AUDIO, Material2OutlinedMZ.VOLUME_UP),
            Map.entry(Indicator.NETWORK, Material2OutlinedMZ.SETTINGS_ETHERNET),
            Map.entry(Indicator.USB, Material2OutlinedMZ.USB),
            Map.entry(Indicator.SHARED_FOLDERS, Material2OutlinedAL.FOLDER_SHARED),
            Map.entry(Indicator.DISPLAY, Material2OutlinedAL.DESKTOP_WINDOWS),
            Map.entry(Indicator.RECORDING, Material2OutlinedMZ.VIDEOCAM),
            Map.entry(Indicator.FEATURES, Material2OutlinedMZ.MEMORY),
            Map.entry(Indicator.MOUSE, Material2OutlinedMZ.MOUSE),
            Map.entry(Indicator.KEYBOARD, Material2OutlinedAL.KEYBOARD)));

    private final ReadOnlyObjectWrapper<WindowSettings> value;
    /** Put the controls in step with the value. */
    private final List<Runnable> refreshers = new ArrayList<>();
    private final Map<Menu, MenuButton> menus = new EnumMap<>(Menu.class);
    private final Map<Indicator, ToggleButton> indicators = new EnumMap<>(Indicator.class);
    private final FlowPane status = new FlowPane(6, 6);
    private final TabPane tabs = new TabPane();

    /** maxScale is the largest scale factor to offer, in percent. */
    WindowPage(WindowSettings settings, int maxScale)
    {
        super(10);
        value = new ReadOnlyObjectWrapper<>(settings);
        getStyleClass().add("window-page");

        ComboBox<String> state = SettingsDialog.choice(settings.visualStates(), SettingLabels.VISUAL_STATE,
                                                       settings.visualState());
        state.valueProperty().addListener((o, was, now) -> change(w -> w.withVisualState(now)));
        HBox stateRow = new HBox(14, new Label("Visual state"), state);
        stateRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        FlowPane bar = new FlowPane(2, 2);
        bar.getStyleClass().add("window-bar");
        for (Menu m : Menu.values())
            bar.getChildren().add(menuButton(m));
        status.getStyleClass().add("window-bar");
        for (Indicator i : Indicator.values())
            indicators.put(i, indicatorButton(i));
        refreshers.add(() ->
        {
            List<Node> order = value().indicators().stream().map(i -> (Node) indicators.get(i)).toList();
            if (!status.getChildren().equals(order))
                status.getChildren().setAll(order);
        });

        CheckBox menuBar = check("Show the menu bar", WindowSettings::menuBar, WindowSettings::withMenuBar);
        CheckBox statusBar = check("Show the status bar", WindowSettings::statusBar, WindowSettings::withStatusBar);
        CheckBox mini = check("Show the mini toolbar in full-screen and seamless mode", WindowSettings::miniToolbar,
                              WindowSettings::withMiniToolbar);
        CheckBox top = check("At the top of the screen", WindowSettings::miniToolbarAtTop,
                             WindowSettings::withMiniToolbarAtTop);
        VBox bars = new VBox(10, stateRow,
                             part(menuBar, bar, note("Open a menu to choose what it shows in the machine's window.")),
                             part(statusBar, status,
                                  note("Click an indicator to show or hide it, and drag it to another place.")),
                             part(mini, top));
        bars.setPadding(new Insets(12, 0, 0, 0));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(new Tab("Bars", scrolled(bars)),
                              new Tab("Behaviour", scrolled(behaviour(settings, maxScale))));
        getChildren().setAll(tabs);
        refresh();
    }

    /** The page's tabs, for SettingsDialog.showSection. */
    TabPane tabs()
    {
        return tabs;
    }

    private Node behaviour(WindowSettings settings, int maxScale)
    {
        Spinner<Integer> scale = SettingsDialog.intSpinner(100, Math.max(maxScale, settings.scalePercent()),
                                                           settings.scalePercent(), 25);
        scale.setPrefWidth(110);
        refreshers.add(() -> scale.getValueFactory().setValue(value().scalePercent()));
        scale.valueProperty().addListener((o, was, now) ->
        {
            if (now != value().scalePercent())
                change(w -> w.withScalePercent(now));
        });
        String scaleNote = settings.scaleDiffersPerScreen()
                           ? "The machine's screens have different factors now; changing this sets one for all of "
                             + "them."
                           : "This machine's own, which wins over the one in Preferences.";
        HBox scaleRow = new HBox(8, new Label("Scale factor"), scale, new Label("%"));
        scaleRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        CheckBox resize = check("Resize the guest screen with the window", WindowSettings::autoresizeGuest,
                                WindowSettings::withAutoresizeGuest);
        CheckBox mount = check("Turn guest screens on and off as host screens are given to them",
                               WindowSettings::automountGuestScreens, WindowSettings::withAutomountGuestScreens);
        CheckBox fast = check("Draw the scaled screen for speed rather than smoothness", WindowSettings::fastScaling,
                              WindowSettings::withFastScaling);

        ComboBox<String> mouse = SettingsDialog.choice(WindowSettings.MOUSE_CAPTURE_POLICIES,
                                                       SettingLabels.MOUSE_CAPTURE, settings.mouseCapture());
        refreshers.add(() -> mouse.setValue(value().mouseCapture()));
        mouse.valueProperty().addListener((o, was, now) ->
        {
            if (now != null)
                change(w -> w.withMouseCapture(now));
        });
        HBox mouseRow = new HBox(14, new Label("Capture the mouse"), mouse);
        mouseRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        List<String> defaults = new ArrayList<>(List.of(""));
        defaults.addAll(WindowSettings.CLOSE_ACTIONS);
        ComboBox<String> close = SettingsDialog.choice(defaults, SettingLabels.CLOSE_ACTION,
                                                       settings.defaultCloseAction());
        refreshers.add(() -> close.setValue(value().defaultCloseAction()));
        close.valueProperty().addListener((o, was, now) ->
        {
            if (now != null)
                change(w -> w.withDefaultCloseAction(now));
        });
        HBox closeRow = new HBox(14, new Label("Closing the window"), close);
        closeRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        VBox offered = new VBox(6);
        for (String a : WindowSettings.CLOSE_ACTIONS)
            offered.getChildren().add(check(SettingLabels.CLOSE_ACTION.get(a), w -> w.isCloseOffered(a),
                                            (w, on) -> w.withCloseOffered(a, on)));
        offered.setPadding(new Insets(0, 0, 0, 26));

        TextField hook = new TextField(settings.closeHook());
        hook.setPromptText("Nothing: the close dialog or action above");
        HBox.setHgrow(hook, Priority.ALWAYS);
        refreshers.add(() -> hook.setText(value().closeHook()));
        hook.textProperty().addListener((o, was, now) ->
        {
            if (!now.strip().equals(value().closeHook()))
                change(w -> w.withCloseHook(now.strip()));
        });
        Button browse = new Button("Choose…");
        browse.setOnAction(e ->
        {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Program to Run on Closing");
            java.io.File f = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
            if (f != null)
                hook.setText(f.getAbsolutePath());
        });
        Label hookNote = note("");
        Runnable showHook = () ->
        {
            String h = hook.getText().strip();
            hookNote.setText(h.isEmpty() ? "The window then runs this program with the machine's UUID, in place of "
                                           + "the close dialog, and closes nothing itself."
                                         : runnable(h) ? "Runs " + h + " <machine UUID>, in place of the close "
                                                         + "dialog; the program has to close or stop the machine."
                                                       : "There is no program " + h + " on this host; closing the "
                                                         + "window would then do nothing.");
        };
        hook.textProperty().addListener((o, a, b) -> showHook.run());
        showHook.run();
        HBox hookRow = new HBox(8, new Label("On closing, run"), hook, browse);
        hookRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        ComboBox<String> guru = SettingsDialog.choice(WindowSettings.GURU_HANDLERS, SettingLabels.GURU_HANDLER,
                                                      settings.guruHandler());
        refreshers.add(() -> guru.setValue(value().guruHandler()));
        guru.valueProperty().addListener((o, was, now) ->
        {
            if (now != null)
                change(w -> w.withGuruHandler(now));
        });
        HBox guruRow = new HBox(14, new Label("On a guru meditation, the window"), guru);
        guruRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        VBox box = new VBox(10, scaleRow, indent(note(scaleNote)), resize,
                            indent(note("As View > Adjust Window Size and Auto-resize Guest Display; it needs the "
                                        + "Guest Additions.")),
                            mount, indent(note("In full-screen and seamless mode, with more than one screen.")),
                            fast, indent(note("In scaled mode.")),
                            mouseRow,
                            indent(note("When the guest has no mouse integration. With the host key only, a "
                                        + "click captures just the keyboard.")),
                            closeRow,
                            indent(note("Without asking; a stuck machine's window still asks, unless it powers "
                                        + "off.")),
                            new Label("The close dialog offers"), offered,
                            indent(note("Continue in the background only shows for a machine started detachable; "
                                        + "restoring the snapshot only with Power off and a snapshot to restore.")),
                            hookRow, indent(hookNote),
                            guruRow,
                            indent(note("A guru meditation is the machine stopping on an error it cannot go on "
                                        + "from; the window first saves a screenshot to the log folder.")));
        box.setPadding(new Insets(12, 0, 0, 0));
        return box;
    }

    /**
     * A tab's own scrolling: the TabPane works out its height without the
     * page's width, so wrapped notes would not count and the page's own
     * scrolling would stop short of a tab's end.
     */
    private static Node scrolled(Node content)
    {
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("edge-to-edge");
        return scroll;
    }

    /**
     * Whether Qt's QProcess::startDetached would find program: a file that
     * can be run, named with its path or found on PATH.
     */
    static boolean runnable(String program)
    {
        java.io.File f = new java.io.File(program);
        if (program.contains(java.io.File.separator))
            return f.isFile() && f.canExecute();
        String path = System.getenv("PATH");
        for (String dir : (path == null ? "" : path).split(java.io.File.pathSeparator))
            if (!dir.isEmpty() && new java.io.File(dir, program).canExecute())
                return true;
        return false;
    }

    private static Node indent(Node n)
    {
        VBox.setMargin(n, new Insets(-6, 0, 0, 26));
        return n;
    }

    ReadOnlyObjectProperty<WindowSettings> valueProperty()
    {
        return value.getReadOnlyProperty();
    }

    WindowSettings value()
    {
        return value.get();
    }

    private void change(UnaryOperator<WindowSettings> how)
    {
        value.set(how.apply(value()));
        refresh();
    }

    private void refresh()
    {
        refreshers.forEach(Runnable::run);
    }

    private CheckBox check(String text, java.util.function.Predicate<WindowSettings> get,
                           java.util.function.BiFunction<WindowSettings, Boolean, WindowSettings> set)
    {
        CheckBox c = new CheckBox(text);
        refreshers.add(() -> c.setSelected(get.test(value())));
        c.selectedProperty().addListener((o, was, on) -> change(w -> set.apply(w, on)));
        return c;
    }

    /** A switch with what it controls under it, which is disabled while it is off. */
    private static Node part(CheckBox on, Node... under)
    {
        VBox rest = new VBox(6, under);
        rest.setPadding(new Insets(0, 0, 0, 26));
        rest.disableProperty().bind(on.selectedProperty().not());
        VBox box = new VBox(8, on, rest);
        box.setPadding(new Insets(6, 0, 0, 0));
        return box;
    }

    private static Label note(String text)
    {
        Label l = SettingsDialog.muted(text);
        l.setWrapText(true);
        l.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        return l;
    }

    private MenuButton menuButton(Menu m)
    {
        MenuButton b = new MenuButton(m.label());
        b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        b.getItems().add(item("Show this menu", w -> w.isShown(m), (w, on) -> w.withShown(m, on), w -> true));
        b.getItems().add(new SeparatorMenuItem());
        for (Item i : m.items())
            b.getItems().add(item(i.label(), w -> w.isShown(m, i), (w, on) -> w.withShown(m, i, on),
                                  w -> w.isShown(m)));
        refreshers.add(() ->
        {
            boolean shown = value().isShown(m);
            b.setGraphic(shown ? null : Icons.of(Material2OutlinedMZ.VISIBILITY_OFF));
            b.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("left-out"), !shown);
            b.setAccessibleText(m.label() + (shown ? " menu" : " menu, hidden"));
        });
        menus.put(m, b);
        return b;
    }

    /** A menu item with a check box that keeps the menu open, as several are usually changed at once. */
    private MenuItem item(String text, java.util.function.Predicate<WindowSettings> get,
                          java.util.function.BiFunction<WindowSettings, Boolean, WindowSettings> set,
                          java.util.function.Predicate<WindowSettings> enabled)
    {
        CheckBox box = new CheckBox(text);
        box.setMouseTransparent(true); /* The row takes the click, wherever in it that is. */
        box.setFocusTraversable(false);
        CustomMenuItem item = new CustomMenuItem(box, false);
        item.setOnAction(e -> change(w -> set.apply(w, !get.test(w))));
        /* The skin only listens to clicks on the content, so the row passes its own on. */
        box.parentProperty().addListener((o, was, row) ->
        {
            if (row != null)
                row.setOnMouseClicked(e -> item.fire());
        });
        refreshers.add(() ->
        {
            box.setSelected(get.test(value()));
            item.setDisable(!enabled.test(value()));
        });
        return item;
    }

    private ToggleButton indicatorButton(Indicator i)
    {
        ToggleButton b = new ToggleButton(i.label(), Icons.of(ICONS.get(i)));
        b.getStyleClass().add(Styles.SMALL);
        refreshers.add(() -> b.setSelected(value().isShown(i)));
        b.setOnAction(e -> change(w -> w.withShown(i, b.isSelected())));

        MenuItem left = new MenuItem("Move Left", Icons.of(Material2OutlinedAL.ARROW_BACK));
        MenuItem right = new MenuItem("Move Right", Icons.of(Material2OutlinedAL.ARROW_FORWARD));
        left.setOnAction(e -> move(i, value().indicators().indexOf(i) - 1));
        right.setOnAction(e -> move(i, value().indicators().indexOf(i) + 1));
        ContextMenu menu = new ContextMenu(left, right);
        menu.setOnShowing(e ->
        {
            int at = value().indicators().indexOf(i);
            left.setDisable(at == 0);
            right.setDisable(at == indicators.size() - 1);
        });
        b.setContextMenu(menu);

        b.setOnDragDetected(e ->
        {
            var board = b.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent c = new ClipboardContent();
            c.put(INDICATOR, i.name());
            board.setContent(c);
            board.setDragView(b.snapshot(null, null));
            e.consume();
        });
        b.setOnDragOver(e ->
        {
            if (e.getDragboard().hasContent(INDICATOR))
                e.acceptTransferModes(TransferMode.MOVE);
            e.consume();
        });
        b.setOnDragDropped(e ->
        {
            Indicator dragged = Indicator.valueOf((String) e.getDragboard().getContent(INDICATOR));
            List<Indicator> others = new ArrayList<>(value().indicators());
            others.remove(dragged);
            if (dragged != i)
                move(dragged, others.indexOf(i) + (e.getX() > b.getWidth() / 2 ? 1 : 0));
            e.setDropCompleted(true);
            e.consume();
        });
        return b;
    }

    /** Puts i at place at, counted without it. */
    private void move(Indicator i, int at)
    {
        List<Indicator> order = new ArrayList<>(value().indicators());
        order.remove(i);
        order.add(Math.clamp(at, 0, order.size()), i);
        change(w -> w.withIndicators(order));
    }
}
