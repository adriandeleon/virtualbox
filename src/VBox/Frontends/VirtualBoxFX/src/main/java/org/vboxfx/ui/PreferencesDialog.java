package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.beans.Observable;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.GlobalPreferences;
import org.vboxfx.model.HostKey;
import org.vboxfx.model.PreferencesCheck;
import org.vboxfx.model.PreferencesCheck.MaxSize;
import org.vboxfx.model.PreferencesCheck.SizePolicy;
import org.vboxfx.model.Shortcuts;
import org.vboxfx.model.Shortcuts.Pool;

/**
 * File > Preferences: the Qt manager's global preference pages that this
 * manager can honour. Several of them (language, display, input) are for the
 * Qt VM windows that VBoxSVC starts for a machine, which read the same
 * extradata; the dialog says so on those pages. Only what was changed is
 * written back.
 */
final class PreferencesDialog extends Dialog<GlobalPreferences>
{
    private static final Map<String, String> CHANNELS = Map.of(
            "Stable", "Stable releases",
            "All", "All new releases",
            "WithBetas", "All new releases and pre-releases",
            "WithTesting", "All new releases, pre-releases and test builds");

    private final GlobalPreferences original;
    private final int maxScale;
    private final ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
    private final VBox problems = new VBox(4);

    private final TextField folder = new TextField();
    private final TextField authLibrary = new TextField();

    private final CheckBox checkUpdates = new CheckBox("Check for updates");
    private final ComboBox<Long> period = new ComboBox<>();
    private final ToggleGroup channel = new ToggleGroup();

    private final ListView<String> languages = new ListView<>();

    private final ComboBox<SizePolicy> sizePolicy = new ComboBox<>();
    private final Spinner<Integer> maxWidth;
    private final Spinner<Integer> maxHeight;
    private final Spinner<Integer> scale;
    private final CheckBox hover = new CheckBox("Raise the machine window under the mouse");
    private final CheckBox screenSaver = new CheckBox("Disable the host's screen saver");

    private final CheckBox autoCapture = new CheckBox("Capture the keyboard when a machine window gets the focus");
    private final boolean autoCaptureShown;
    private final HostKeyField hostKey;
    private final ShortcutsEditor machineShortcuts;
    private final ShortcutsEditor managerShortcuts;
    private final Spinner<Integer> fontSize;
    private final ComboBox<String> theme = new ComboBox<>();

    private final ToggleGroup proxy = new ToggleGroup();
    private final TextField proxyUrl = new TextField();
    private final Label proxyWarning = ToolsWindow.note("");

    /**
     * @param languageIds        translations found for the Qt windows
     * @param maxScale           largest scale factor to offer, in percent
     * @param autoCaptureDefault what the Qt GUI does when auto-capture was never set
     */
    PreferencesDialog(Window owner, GlobalPreferences prefs, List<String> languageIds, int maxScale,
                      boolean autoCaptureDefault)
    {
        this.original = prefs;
        this.maxScale = maxScale;
        initOwner(owner);
        setTitle("Preferences");
        setResizable(true);

        folder.setText(prefs.defaultMachineFolder());
        authLibrary.setText(prefs.vrdeAuthLibrary());

        checkUpdates.setSelected(prefs.updateEnabled());
        period.getItems().setAll(PreferencesCheck.UPDATE_PERIODS.keySet());
        if (!period.getItems().contains(prefs.updateFrequency()))
            period.getItems().add(prefs.updateFrequency());
        period.setValue(prefs.updateFrequency());
        period.setConverter(new StringConverter<>()
        {
            @Override public String toString(Long s) { return s == null ? "" : PreferencesCheck.periodLabel(s); }
            @Override public Long fromString(String s) { return null; }
        });

        List<String> ids = new ArrayList<>(List.of("", "C"));
        ids.addAll(languageIds);
        if (!ids.contains(prefs.languageId()))
            ids.add(prefs.languageId());
        languages.setItems(FXCollections.observableArrayList(ids));
        languages.getSelectionModel().select(prefs.languageId());
        languages.setCellFactory(v -> new ListCell<>()
        {
            @Override
            protected void updateItem(String id, boolean empty)
            {
                super.updateItem(id, empty);
                setText(empty || id == null ? null : PreferencesCheck.languageName(id));
            }
        });

        MaxSize size = PreferencesCheck.parseMaxSize(prefs.maxGuestResolution());
        sizePolicy.getItems().setAll(SizePolicy.values());
        sizePolicy.setValue(size.policy());
        sizePolicy.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        maxWidth = SettingsDialog.intSpinner(PreferencesCheck.MIN_WIDTH, PreferencesCheck.MAX_SIZE, size.width(), 8);
        maxHeight = SettingsDialog.intSpinner(PreferencesCheck.MIN_HEIGHT, PreferencesCheck.MAX_SIZE, size.height(), 8);
        maxWidth.setPrefWidth(100);
        maxHeight.setPrefWidth(100);
        scale = SettingsDialog.intSpinner(100, maxScale, PreferencesCheck.scalePercent(prefs.scaleFactors()), 25);
        scale.setPrefWidth(110);
        hover.setSelected(PreferencesCheck.allowed(prefs.activateHoveredWindow()));
        screenSaver.setSelected(PreferencesCheck.allowed(prefs.disableHostScreenSaver()));

        autoCaptureShown = PreferencesCheck.autoCapture(prefs.autoCapture(), autoCaptureDefault);
        autoCapture.setSelected(autoCaptureShown);

        hostKey = new HostKeyField(prefs.hostKey());
        machineShortcuts = new ShortcutsEditor(Pool.MACHINE, prefs.machineShortcuts());
        managerShortcuts = new ShortcutsEditor(Pool.MANAGER, prefs.managerShortcuts());

        fontSize = SettingsDialog.intSpinner(PreferencesCheck.MIN_FONT, PreferencesCheck.MAX_FONT,
                                             PreferencesCheck.fontPercent(prefs.fontScale()), 10);
        fontSize.setPrefWidth(110);
        theme.getItems().setAll("", "Light", "Dark");
        theme.setValue(PreferencesCheck.theme(prefs.colorTheme()));
        theme.setConverter(new StringConverter<>()
        {
            @Override public String toString(String t) { return t == null || t.isEmpty() ? "Same as the host" : t; }
            @Override public String fromString(String s) { return null; }
        });

        proxyUrl.setText(prefs.proxyUrl());
        proxyUrl.setPromptText("proxy.example.com:3128");

        Map<String, Node> pages = new LinkedHashMap<>();
        pages.put("General", generalPage());
        pages.put("Update", updatePage(prefs));
        pages.put("Language", languagePage());
        pages.put("Display", displayPage(prefs));
        pages.put("Input", inputPage(prefs));
        pages.put("Shortcuts", shortcutsPage());
        pages.put("Proxy", proxyPage(prefs));
        Map<String, Ikon> icons = Map.of("General", Material2OutlinedMZ.SETTINGS,
                                         "Update", Material2OutlinedMZ.UPDATE,
                                         "Language", Material2OutlinedAL.LANGUAGE,
                                         "Display", Material2OutlinedAL.DESKTOP_WINDOWS,
                                         "Input", Material2OutlinedAL.KEYBOARD,
                                         "Shortcuts", Material2OutlinedAL.FLASH_ON,
                                         "Proxy", Material2OutlinedMZ.ROUTER);

        ListView<String> sections = new ListView<>(FXCollections.observableArrayList(pages.keySet()));
        sections.getStyleClass().add("settings-sections");
        sections.setPrefWidth(170);
        sections.setCellFactory(v -> new ListCell<>()
        {
            @Override
            protected void updateItem(String item, boolean empty)
            {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setGraphic(empty ? null : Icons.of(icons.get(item)));
                setGraphicTextGap(10);
            }
        });

        StackPane pageHolder = new StackPane();
        pageHolder.setPadding(new Insets(16, 20, 16, 20));
        Label pageTitle = new Label();
        pageTitle.getStyleClass().add(Styles.TITLE_3);
        sections.getSelectionModel().selectedItemProperty().subscribe(s ->
        {
            if (s == null)
                return;
            pageTitle.setText(s);
            ScrollPane scroll = new ScrollPane(pages.get(s));
            scroll.setFitToWidth(true);
            scroll.setFitToHeight(true);
            scroll.getStyleClass().add("edge-to-edge");
            pageHolder.getChildren().setAll(new VBox(14, pageTitle, scroll));
            VBox.setVgrow(scroll, Priority.ALWAYS);
        });
        sections.getSelectionModel().selectFirst();

        BorderPane content = new BorderPane(pageHolder);
        content.setLeft(sections);
        problems.getStyleClass().add("settings-problems");
        content.setBottom(problems);
        getDialogPane().setContent(content);
        getDialogPane().setMinSize(840, 660);
        getDialogPane().setPrefSize(840, 660);
        getDialogPane().getStyleClass().add("settings-dialog");
        getDialogPane().getButtonTypes().setAll(save, ButtonType.CANCEL);

        watch(folder.textProperty(), authLibrary.textProperty(), checkUpdates.selectedProperty(),
              period.valueProperty(), channel.selectedToggleProperty(), languages.getSelectionModel().selectedItemProperty(),
              sizePolicy.valueProperty(), maxWidth.valueProperty(), maxHeight.valueProperty(), scale.valueProperty(),
              hover.selectedProperty(), screenSaver.selectedProperty(), autoCapture.selectedProperty(),
              hostKey.keysProperty(), machineShortcuts.keysProperty(), managerShortcuts.keysProperty(),
              fontSize.valueProperty(), theme.valueProperty(),
              proxy.selectedToggleProperty(), proxyUrl.textProperty());
        revalidate();
        setResultConverter(b -> b == save ? collect() : null);
    }

    /** Shows the named section; used by DevCapture. */
    @SuppressWarnings("unchecked")
    void showSection(String section)
    {
        if (getDialogPane().getContent() instanceof BorderPane b && b.getLeft() instanceof ListView<?> list)
            ((ListView<String>) list).getSelectionModel().select(section);
    }

    GlobalPreferences original()
    {
        return original;
    }

    /**
     * The preferences as the controls show them. Extradata the user did not
     * change keeps its stored spelling, so saving an untouched dialog writes
     * nothing.
     */
    GlobalPreferences collect()
    {
        GlobalPreferences o = original;
        MaxSize size = new MaxSize(sizePolicy.getValue(), maxWidth.getValue(), maxHeight.getValue());
        MaxSize was = PreferencesCheck.parseMaxSize(o.maxGuestResolution());
        boolean sameSize = size.policy() == was.policy()
                           && (size.policy() != SizePolicy.HINT
                               || (size.width() == was.width() && size.height() == was.height()));
        String lang = languages.getSelectionModel().getSelectedItem();
        String channelName = channel.getSelectedToggle() != null ? (String) channel.getSelectedToggle().getUserData()
                                                                 : o.updateChannel();
        String proxyMode = proxy.getSelectedToggle() != null ? (String) proxy.getSelectedToggle().getUserData()
                                                             : o.proxyMode();
        return new GlobalPreferences(
                folder.getText().strip(), authLibrary.getText().strip(),
                o.updateSupported(), checkUpdates.isSelected(),
                period.getValue() != null ? period.getValue() : o.updateFrequency(), channelName, o.lastUpdateCheck(),
                proxyMode, proxyUrl.getText().strip(),
                lang != null ? lang : o.languageId(),
                sameSize ? o.maxGuestResolution() : PreferencesCheck.formatMaxSize(size),
                scale.getValue() == PreferencesCheck.scalePercent(o.scaleFactors())
                        ? o.scaleFactors() : PreferencesCheck.formatScale(scale.getValue()),
                hover.isSelected() == PreferencesCheck.allowed(o.activateHoveredWindow())
                        ? o.activateHoveredWindow() : PreferencesCheck.allowedValue(hover.isSelected()),
                screenSaver.isSelected() == PreferencesCheck.allowed(o.disableHostScreenSaver())
                        ? o.disableHostScreenSaver() : PreferencesCheck.allowedValue(screenSaver.isSelected()),
                autoCapture.isSelected() == autoCaptureShown
                        ? o.autoCapture() : PreferencesCheck.stateValue(autoCapture.isSelected()),
                hostKey.keysProperty().get().equals(HostKey.parse(HostKey.Host.current(), o.hostKey()))
                        ? o.hostKey() : HostKey.format(hostKey.keysProperty().get()),
                shortcuts(Pool.MANAGER, o.managerShortcuts(), managerShortcuts),
                shortcuts(Pool.MACHINE, o.machineShortcuts(), machineShortcuts),
                theme.getValue().equals(PreferencesCheck.theme(o.colorTheme())) ? o.colorTheme() : theme.getValue(),
                fontSize.getValue() == PreferencesCheck.fontPercent(o.fontScale())
                        ? o.fontScale() : String.valueOf(fontSize.getValue()));
    }

    private static String shortcuts(Pool pool, String stored, ShortcutsEditor editor)
    {
        Map<String, String> keys = editor.keysProperty().get();
        return keys.equals(Shortcuts.read(pool, stored)) ? stored : Shortcuts.write(pool, stored, keys);
    }

    private void revalidate()
    {
        boolean hint = sizePolicy.getValue() == SizePolicy.HINT;
        maxWidth.setDisable(!hint);
        maxHeight.setDisable(!hint);
        period.setDisable(!checkUpdates.isSelected() || !original.updateSupported());
        channel.getToggles().forEach(t -> ((RadioButton) t).setDisable(!checkUpdates.isSelected()
                                                                       || !original.updateSupported()));
        boolean manual = proxy.getSelectedToggle() != null && "Manual".equals(proxy.getSelectedToggle().getUserData());
        proxyUrl.setDisable(!manual);
        String warning = manual ? PreferencesCheck.proxyWarning(proxyUrl.getText()) : null;
        proxyWarning.setText(warning == null ? "" : warning);
        proxyWarning.setVisible(warning != null);
        proxyWarning.setManaged(warning != null);

        List<String> found = PreferencesCheck.problems(collect(), PreferencesDialog::notAFolder, maxScale);
        problems.getChildren().setAll(found.stream().map(ToolsWindow::problem).toList());
        problems.setVisible(!found.isEmpty());
        problems.setManaged(!found.isEmpty());
        Node saveButton = getDialogPane().lookupButton(save);
        if (saveButton != null)
            saveButton.setDisable(!found.isEmpty());
    }

    private static boolean notAFolder(String path)
    {
        try
        {
            Path p = Path.of(path);
            return Files.exists(p) && !Files.isDirectory(p);
        }
        catch (InvalidPathException e)
        {
            return false;
        }
    }

    private void watch(Observable... observables)
    {
        for (Observable o : observables)
            o.addListener(x -> revalidate());
    }

    /* ------------------------------------------------------------------ */
    /* Pages                                                              */
    /* ------------------------------------------------------------------ */

    private Node generalPage()
    {
        Button browseFolder = new Button("Browse…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        browseFolder.setOnAction(e ->
        {
            DirectoryChooser c = new DirectoryChooser();
            c.setTitle("Default Machine Folder");
            File start = new File(folder.getText().strip());
            if (start.isDirectory())
                c.setInitialDirectory(start);
            File chosen = c.showDialog(getDialogPane().getScene().getWindow());
            if (chosen != null)
                folder.setText(chosen.getAbsolutePath());
        });
        Button browseLib = new Button("Browse…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        browseLib.setOnAction(e ->
        {
            FileChooser c = new FileChooser();
            c.setTitle("Remote Display Authentication Library");
            c.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("Libraries", "*.so", "*.dylib", "*.dll"),
                                           new FileChooser.ExtensionFilter("All files", "*"));
            File chosen = c.showOpenDialog(getDialogPane().getScene().getWindow());
            if (chosen != null)
                authLibrary.setText(chosen.getAbsolutePath());
        });
        HBox.setHgrow(folder, Priority.ALWAYS);
        HBox.setHgrow(authLibrary, Priority.ALWAYS);
        browseFolder.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        browseLib.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);

        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Default machine folder", new HBox(8, folder, browseFolder));
        ToolsWindow.row(g, 1, "", ToolsWindow.note("New machines, clones and imported appliances go here "
                                                   + "unless you choose another folder."));
        ToolsWindow.row(g, 2, "Authentication library", new HBox(8, authLibrary, browseLib));
        ToolsWindow.row(g, 3, "", ToolsWindow.note("Used by machines whose remote display authentication is "
                                                   + "External. VBoxAuth, the default, checks host accounts."));
        return g;
    }

    private Node updatePage(GlobalPreferences prefs)
    {
        VBox channels = new VBox(8);
        List<String> names = new ArrayList<>(List.of("Stable", "All", "WithBetas"));
        if (!names.contains(prefs.updateChannel()))
            names.add(prefs.updateChannel());
        for (String n : names)
        {
            RadioButton r = new RadioButton(CHANNELS.getOrDefault(n, n));
            r.setUserData(n);
            r.setToggleGroup(channel);
            r.setSelected(n.equals(prefs.updateChannel()));
            channels.getChildren().add(r);
        }
        GridPane g = ToolsWindow.grid();
        if (!prefs.updateSupported())
        {
            ToolsWindow.row(g, 0, "", ToolsWindow.note("This VirtualBox build has no update checker."));
            checkUpdates.setDisable(true);
        }
        ToolsWindow.row(g, 1, "", checkUpdates);
        ToolsWindow.row(g, 2, "How often", period);
        ToolsWindow.row(g, 3, "Tell me about", channels);
        String last = prefs.lastUpdateCheck().isEmpty() ? "Never checked." : "Last checked " + prefs.lastUpdateCheck()
                                                                            + ".";
        ToolsWindow.row(g, 4, "", ToolsWindow.note(last + " VBoxSVC does the checking, for this manager and the "
                                                   + "Qt one alike."));
        return g;
    }

    private Node languagePage()
    {
        languages.setPrefHeight(300);
        VBox box = new VBox(10, ToolsWindow.note("For VirtualBox's own windows, such as the window of a running "
                                                  + "machine; they use it the next time they open. This manager is "
                                                  + "in English only for now."),
                            languages);
        VBox.setVgrow(languages, Priority.ALWAYS);
        return box;
    }

    private Node displayPage(GlobalPreferences prefs)
    {
        sizePolicy.setConverter(new StringConverter<>()
        {
            @Override public String toString(SizePolicy p) { return p == null ? "" : p.toString(); }
            @Override public SizePolicy fromString(String s) { return null; }
        });
        Label times = SettingsDialog.muted("×");
        HBox sizeBox = new HBox(8, sizePolicy, maxWidth, times, maxHeight);
        sizeBox.setAlignment(Pos.CENTER_LEFT);
        GridPane g = ToolsWindow.grid();
        int row = 0;
        ToolsWindow.row(g, row++, "Maximum guest screen size", sizeBox);
        ToolsWindow.row(g, row++, "", ToolsWindow.note("Automatic follows the host's screens. Hint asks the guest "
                                                       + "to stay within a size. None sets no limit."));
        ToolsWindow.row(g, row++, "Scale factor", ToolsWindow.withUnit(scale, "%"));
        String scaleNote = "For machine windows; a machine's own setting wins.";
        if (PreferencesCheck.scaleDiffersPerScreen(prefs.scaleFactors()))
            scaleNote += " Your screens have different factors now; changing this sets one for all of them.";
        ToolsWindow.row(g, row++, "", ToolsWindow.note(scaleNote));
        ToolsWindow.row(g, row++, "", hover);
        ToolsWindow.row(g, row++, "", screenSaver);
        ToolsWindow.row(g, row++, "", ToolsWindow.note("While a machine window is open."));
        ToolsWindow.row(g, row++, "Font size", ToolsWindow.withUnit(fontSize, "%"));
        ToolsWindow.row(g, row++, "Colour theme", theme);
        boolean windows = HostKey.Host.current() == HostKey.Host.WINDOWS;
        theme.setDisable(!windows);
        ToolsWindow.row(g, row, "", ToolsWindow.note((windows ? "" : "VirtualBox's windows follow the desktop's theme; "
                                                      + "a theme can only be chosen on Windows. ")
                                                     + "This manager's own theme is View > Dark Theme."));
        return new VBox(14, g, ToolsWindow.note("These are for the windows of running machines, which are the "
                                                + "Qt VM windows that VBoxSVC opens. The Qt manager uses the "
                                                + "font size and the theme too."));
    }

    private Node inputPage(GlobalPreferences prefs)
    {
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Host key", hostKey);
        ToolsWindow.row(g, 1, "", ToolsWindow.note("In a machine's window, pressing it gives the keyboard and mouse "
                                                   + "back to the host. Together with other keys it runs the "
                                                   + "window's shortcuts. Up to three keys, pressed at once."));
        ToolsWindow.row(g, 2, "Keyboard", autoCapture);
        if (prefs.autoCapture().isEmpty())
            ToolsWindow.row(g, 3, "", ToolsWindow.note("Not set yet: VirtualBox captures by default, except in "
                                                       + "Linux debug builds."));
        return g;
    }

    private Node shortcutsPage()
    {
        Tab machine = new Tab("Machine Window", machineShortcuts);
        Tab manager = new Tab("Manager", new VBox(8, managerShortcuts, ToolsWindow.note(
                "For the Qt manager. This one uses them for the actions it has too.")));
        VBox.setVgrow(managerShortcuts, Priority.ALWAYS);
        TabPane tabs = new TabPane(machine, manager);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.TABS_CLASSIC);
        machineShortcuts.setPadding(new Insets(12, 0, 0, 0));
        managerShortcuts.setPadding(new Insets(12, 0, 0, 0));
        return tabs;
    }

    private Node proxyPage(GlobalPreferences prefs)
    {
        VBox box = new VBox(10);
        for (String[] m : new String[][] { { "System", "Use the host's proxy settings" },
                                           { "NoProxy", "Connect directly" },
                                           { "Manual", "Use this proxy:" } })
        {
            RadioButton r = new RadioButton(m[1]);
            r.setUserData(m[0]);
            r.setToggleGroup(proxy);
            r.setSelected(m[0].equals(prefs.proxyMode()));
            box.getChildren().add(r);
        }
        VBox manual = new VBox(6, proxyUrl, proxyWarning);
        manual.setPadding(new Insets(0, 0, 0, 26));
        box.getChildren().addAll(manual, ToolsWindow.note("For update checks and downloads made by VirtualBox, "
                                                          + "such as Guest Additions and extension packs."));
        return box;
    }
}
