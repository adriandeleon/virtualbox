package org.vboxfx.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How a machine's window looks and behaves: its visual state, menu bar,
 * status bar and mini toolbar, its scale factor, how the guest screen follows
 * it, how the mouse is captured and what closing it does. Main knows nothing
 * of these; the Qt GUI keeps them in the
 * machine's extra data (UIExtraDataManager), falling back to the global extra
 * data, and so does this app.
 *
 * values are those extra data by key, without the empty ones. What this
 * class does not know in a list, such as a menu item of another version,
 * stays in it.
 */
public record WindowSettings(Map<String, String> values)
{
    /** Everything as the Qt GUI has it without any extra data. */
    public static final WindowSettings DEFAULT = new WindowSettings(Map.of());

    private static final String FULLSCREEN = "GUI/Fullscreen";
    private static final String SEAMLESS = "GUI/Seamless";
    private static final String SCALE = "GUI/Scale";
    private static final String RESTRICTED_STATES = "GUI/RestrictedVisualStates";
    private static final String MENU_BAR = "GUI/MenuBar/Enabled";
    private static final String HIDDEN_MENUS = "GUI/RestrictedRuntimeMenus";
    private static final String STATUS_BAR = "GUI/StatusBar/Enabled";
    private static final String HIDDEN_INDICATORS = "GUI/RestrictedStatusBarIndicators";
    private static final String INDICATOR_ORDER = "GUI/StatusBar/IndicatorOrder";
    private static final String MINI_TOOLBAR = "GUI/ShowMiniToolBar";
    private static final String MINI_TOOLBAR_PLACE = "GUI/MiniToolBarAlignment";
    private static final String SCALE_FACTOR = "GUI/ScaleFactor";
    private static final String AUTORESIZE = "GUI/AutoresizeGuest";
    private static final String AUTOMOUNT = "GUI/AutomountGuestScreens";
    private static final String SCALING = "GUI/Scaling/Optimization";
    private static final String MOUSE_CAPTURE = "GUI/MouseCapturePolicy";
    private static final String DEFAULT_CLOSE = "GUI/DefaultCloseAction";
    private static final String RESTRICTED_CLOSE = "GUI/RestrictedCloseActions";
    private static final String CLOSE_HOOK = "GUI/CloseActionHook";
    private static final String GURU = "GUI/GuruMeditationHandler";

    /** The mouse capture policies, by their names in the extra data (MouseCapturePolicy). */
    public static final List<String> MOUSE_CAPTURE_POLICIES = List.of("Default", "HostComboOnly", "Disabled");
    /** What the window does on a guru meditation (GuruMeditationHandlerType): ask, power off, or nothing. */
    public static final List<String> GURU_HANDLERS = List.of("Default", "PowerOff", "Ignore");
    /**
     * The close actions (MachineCloseAction), in the close dialog's order.
     * PowerOffRestoringSnapshot is Power Off with the current snapshot
     * restored, a box under Power Off in the dialog.
     */
    public static final List<String> CLOSE_ACTIONS = List.of("Detach", "SaveState", "Shutdown", "PowerOff",
                                                             "PowerOffRestoringSnapshot");

    private static final String ALL = "All";
    /** The visual states and their keys; a normal window has none. */
    private static final Map<String, String> STATE_KEYS = new LinkedHashMap<>();
    static
    {
        STATE_KEYS.put("Fullscreen", FULLSCREEN);
        STATE_KEYS.put("Seamless", SEAMLESS);
        STATE_KEYS.put("Scale", SCALE);
    }

    /** A menu's item. name is the one in the extra data. */
    public record Item(String name, String label) {}

    /**
     * The menus of the machine's window with the items the Qt GUI offers to
     * hide; more names the others it knows, which "All" stands for too.
     */
    public enum Menu
    {
        APPLICATION("Application", "File", "Application",
                    List.of("About", "NetworkAccessManager", "CheckForUpdates", "Close"),
                    "Preferences", "Preferences…", "ResetWarnings", "Reset All Warnings"),
        MACHINE("Machine", "Machine", "Machine", List.of("GuestProcessControlDialog"),
                "SettingsDialog", "Settings…", "TakeSnapshot", "Take Snapshot…",
                "InformationDialog", "Session Information…", "FileManagerDialog", "File Manager…",
                "Pause", "Pause", "Reset", "Reset", "Detach", "Detach GUI", "SaveState", "Save State",
                "Shutdown", "Shut Down", "PowerOff", "Power Off", "LogDialog", "Show Log…"),
        VIEW("View", "View", "View",
             List.of("MinimizeWindow", "Recording", "RecordingSettings", "MenuBarSettings", "ToggleMenuBar",
                     "StatusBarSettings", "ToggleStatusBar"),
             "Fullscreen", "Full-screen Mode", "Seamless", "Seamless Mode", "Scale", "Scaled Mode",
             "AdjustWindow", "Adjust Window Size", "GuestAutoresize", "Auto-resize Guest Display",
             "TakeScreenshot", "Take Screenshot…", "StartRecording", "Recording", "VRDEServer", "Remote Display",
             "MenuBar", "Menu Bar", "StatusBar", "Status Bar", "Resize", "Virtual Screen Resize",
             "Remap", "Virtual Screen Remap", "Rescale", "Virtual Screen Rescale"),
        INPUT("Input", "Input", "Input",
              List.of("KeyboardSettings", "SoftKeyboard", "TypeCAD", "TypeCABS", "TypeCtrlBreak", "TypeInsert",
                      "TypePrintScreen", "TypeAltPrintScreen", "Mouse", "TypeHostKeyCombo"),
              "Keyboard", "Keyboard", "MouseIntegration", "Mouse Integration"),
        DEVICES("Devices", "Devices", "Devices",
                List.of("HardDrivesSettings", "AudioOutput", "AudioInput", "NetworkSettings", "USBDevicesSettings",
                        "SharedFoldersSettings"),
                "HardDrives", "Hard Disks", "OpticalDevices", "Optical Drives", "FloppyDevices", "Floppy Drives",
                "Audio", "Audio", "Network", "Network", "USBDevices", "USB", "WebCams", "Webcams",
                "SharedFolders", "Shared Folders", "SharedClipboard", "Shared Clipboard",
                "DragAndDrop", "Drag and Drop", "InsertGuestAdditionsDisk", "Insert Guest Additions CD Image…",
                "UpgradeGuestAdditions", "Upgrade Guest Additions…"),
        DEBUG("Debug", "Debug", "Debugger", List.of("GuestControlConsole"),
              "Statistics", "Statistics…", "CommandLine", "Command Line…", "Logging", "Logging"),
        HELP("Help", "Help", "Help", List.of("OnlineDocumentation"),
             "Contents", "Contents…", "WebSite", "VirtualBox Web Site…", "BugTracker", "VirtualBox Bug Tracker…",
             "Forums", "VirtualBox Forums…", "Oracle", "Oracle Web Site…", "About", "About VirtualBox…");

        private final String name;
        private final String label;
        private final String key;
        private final List<Item> items = new ArrayList<>();
        private final List<String> known = new ArrayList<>();

        Menu(String name, String label, String keyPart, List<String> more, String... namesAndLabels)
        {
            this.name = name;
            this.label = label;
            this.key = "GUI/RestrictedRuntime" + keyPart + "MenuActions";
            for (int i = 0; i + 1 < namesAndLabels.length; i += 2)
            {
                items.add(new Item(namesAndLabels[i], namesAndLabels[i + 1]));
                known.add(namesAndLabels[i]);
            }
            known.addAll(more);
        }

        public String label() { return label; }
        public List<Item> items() { return List.copyOf(items); }
    }

    /** The status bar's indicators, in their usual order. */
    public enum Indicator
    {
        HARD_DISKS("HardDisks", "Hard Disks"),
        OPTICAL_DISKS("OpticalDisks", "Optical Disks"),
        FLOPPY_DISKS("FloppyDisks", "Floppy Disks"),
        AUDIO("Audio", "Audio"),
        NETWORK("Network", "Network"),
        USB("USB", "USB"),
        SHARED_FOLDERS("SharedFolders", "Shared Folders"),
        DISPLAY("Display", "Display"),
        RECORDING("Recording", "Recording"),
        FEATURES("Features", "Features"),
        MOUSE("Mouse", "Mouse"),
        KEYBOARD("Keyboard", "Keyboard");

        private final String name;
        private final String label;

        Indicator(String name, String label)
        {
            this.name = name;
            this.label = label;
        }

        public String label() { return label; }

        private static Indicator of(String name)
        {
            for (Indicator i : values())
                if (i.name.equalsIgnoreCase(name))
                    return i;
            return null;
        }
    }

    /** Every key this class reads. */
    public static final List<String> KEYS;
    static
    {
        List<String> keys = new ArrayList<>(List.of(FULLSCREEN, SEAMLESS, SCALE, RESTRICTED_STATES, MENU_BAR,
                                                    HIDDEN_MENUS, STATUS_BAR, HIDDEN_INDICATORS, INDICATOR_ORDER,
                                                    MINI_TOOLBAR, MINI_TOOLBAR_PLACE, SCALE_FACTOR, AUTORESIZE,
                                                    AUTOMOUNT, SCALING, MOUSE_CAPTURE, DEFAULT_CLOSE,
                                                    RESTRICTED_CLOSE, CLOSE_HOOK, GURU));
        for (Menu m : Menu.values())
            keys.add(m.key);
        KEYS = List.copyOf(keys);
    }

    public WindowSettings
    {
        values = Map.copyOf(values);
    }

    /** "Normal", "Fullscreen", "Seamless" or "Scale": how the window opens. */
    public String visualState()
    {
        for (Map.Entry<String, String> e : STATE_KEYS.entrySet())
            if (says(e.getValue(), "true", "yes", "on", "1"))
                return e.getKey();
        return "Normal";
    }

    /** The visual states to choose from: all but those this machine is kept from, and the one it has. */
    public List<String> visualStates()
    {
        List<String> out = new ArrayList<>(List.of("Normal"));
        for (String state : STATE_KEYS.keySet())
            if (!isListed(RESTRICTED_STATES, state) || state.equals(visualState()))
                out.add(state);
        return out;
    }

    public WindowSettings withVisualState(String state)
    {
        if (state.equals(visualState()))
            return this;
        WindowSettings out = this;
        for (Map.Entry<String, String> e : STATE_KEYS.entrySet())
            out = out.with(e.getValue(), e.getKey().equals(state) ? "true" : "");
        return out;
    }

    public boolean menuBar()
    {
        return isOn(MENU_BAR);
    }

    public WindowSettings withMenuBar(boolean on)
    {
        return withOn(MENU_BAR, on);
    }

    public boolean isShown(Menu m)
    {
        return !isListed(HIDDEN_MENUS, m.name);
    }

    public WindowSettings withShown(Menu m, boolean shown)
    {
        return withListed(HIDDEN_MENUS, m.name, !shown,
                          Arrays.stream(Menu.values()).map(x -> x.name).toList());
    }

    public boolean isShown(Menu m, Item i)
    {
        return !isListed(m.key, i.name());
    }

    public WindowSettings withShown(Menu m, Item i, boolean shown)
    {
        return withListed(m.key, i.name(), !shown, m.known);
    }

    public boolean statusBar()
    {
        return isOn(STATUS_BAR);
    }

    public WindowSettings withStatusBar(boolean on)
    {
        return withOn(STATUS_BAR, on);
    }

    public boolean isShown(Indicator i)
    {
        return list(HIDDEN_INDICATORS).stream().noneMatch(i.name::equalsIgnoreCase);
    }

    public WindowSettings withShown(Indicator i, boolean shown)
    {
        return withListed(HIDDEN_INDICATORS, i.name, !shown, indicatorNames(List.of(Indicator.values())));
    }

    /** Every indicator in its order; one the order leaves out goes after the one it usually follows, as in Qt. */
    public List<Indicator> indicators()
    {
        List<Indicator> out = new ArrayList<>();
        for (String name : list(INDICATOR_ORDER))
        {
            Indicator i = Indicator.of(name);
            if (i != null && !out.contains(i))
                out.add(i);
        }
        for (Indicator i : Indicator.values())
        {
            if (out.contains(i))
                continue;
            int at = 0;
            for (int before = i.ordinal() - 1; before >= 0 && at == 0; before--)
                at = out.indexOf(Indicator.values()[before]) + 1;
            out.add(at, i);
        }
        return out;
    }

    public WindowSettings withIndicators(List<Indicator> order)
    {
        if (order.equals(indicators()))
            return this;
        return with(INDICATOR_ORDER, order.equals(List.of(Indicator.values())) ? ""
                                     : String.join(",", indicatorNames(order)));
    }

    /** The toolbar that slides in over a full-screen or seamless window. */
    public boolean miniToolbar()
    {
        return isOn(MINI_TOOLBAR);
    }

    public WindowSettings withMiniToolbar(boolean on)
    {
        return withOn(MINI_TOOLBAR, on);
    }

    public boolean miniToolbarAtTop()
    {
        return says(MINI_TOOLBAR_PLACE, "Top");
    }

    public WindowSettings withMiniToolbarAtTop(boolean top)
    {
        return top == miniToolbarAtTop() ? this : with(MINI_TOOLBAR_PLACE, top ? "Top" : "");
    }

    /**
     * The scale factor of the machine's window in percent, as the Qt GUI
     * reads it: the first screen's, which it also uses for screens the list
     * leaves out; 100 when there is none or it is not a number.
     */
    public int scalePercent()
    {
        List<Double> f = scaleFactors();
        return f.isEmpty() ? 100 : (int) Math.round(f.getFirst() * 100);
    }

    /** True when the screens have different factors, which one value would replace. */
    public boolean scaleDiffersPerScreen()
    {
        return scaleFactors().stream().distinct().count() > 1;
    }

    /** One factor for every screen, written as Qt's QString::number writes it: "1", "1.5", "1.25". */
    public WindowSettings withScalePercent(int percent)
    {
        if (percent == scalePercent() && !scaleDiffersPerScreen())
            return this;
        return with(SCALE_FACTOR, BigDecimal.valueOf(percent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                                            .stripTrailingZeros().toPlainString());
    }

    private List<Double> scaleFactors()
    {
        List<Double> out = new ArrayList<>();
        for (String s : list(SCALE_FACTOR))
        {
            try
            {
                out.add(Double.parseDouble(s.strip()));
            }
            catch (NumberFormatException e)
            {
                out.add(1.0); /* As the Qt GUI does. */
            }
        }
        return out;
    }

    /** Whether the guest screen is resized with the window (View > Auto-resize Guest Display); on unless off. */
    public boolean autoresizeGuest()
    {
        return isOn(AUTORESIZE);
    }

    public WindowSettings withAutoresizeGuest(boolean on)
    {
        return withOn(AUTORESIZE, on);
    }

    /**
     * Whether guest screens are turned on and off as they are given host
     * screens in full-screen and seamless mode; off unless on.
     */
    public boolean automountGuestScreens()
    {
        return says(AUTOMOUNT, "true", "yes", "on", "1");
    }

    public WindowSettings withAutomountGuestScreens(boolean on)
    {
        return on == automountGuestScreens() ? this : with(AUTOMOUNT, on ? "true" : "");
    }

    /** Whether scaled mode draws for speed rather than smoothness ("Performance"). */
    public boolean fastScaling()
    {
        return says(SCALING, "Performance");
    }

    public WindowSettings withFastScaling(boolean on)
    {
        return on == fastScaling() ? this : with(SCALING, on ? "Performance" : "");
    }

    /** One of MOUSE_CAPTURE_POLICIES; Default for anything else, as in Qt. */
    public String mouseCapture()
    {
        return MOUSE_CAPTURE_POLICIES.stream().filter(p -> p.equalsIgnoreCase(value(MOUSE_CAPTURE))).findFirst()
                                     .orElse("Default");
    }

    public WindowSettings withMouseCapture(String policy)
    {
        return policy.equals(mouseCapture()) ? this : with(MOUSE_CAPTURE, policy.equals("Default") ? "" : policy);
    }

    /** What closing the window does without asking: one of CLOSE_ACTIONS, or "" to ask. */
    public String defaultCloseAction()
    {
        return CLOSE_ACTIONS.stream().filter(a -> a.equalsIgnoreCase(value(DEFAULT_CLOSE))).findFirst().orElse("");
    }

    public WindowSettings withDefaultCloseAction(String action)
    {
        return action.equals(defaultCloseAction()) ? this : with(DEFAULT_CLOSE, action);
    }

    /** Whether the close dialog offers the action; Qt reads the names one by one, with no "All". */
    public boolean isCloseOffered(String action)
    {
        return list(RESTRICTED_CLOSE).stream().noneMatch(action::equalsIgnoreCase);
    }

    /** Takes action out of the hidden ones or puts it in; other words in the list stay, as Qt skips them. */
    public WindowSettings withCloseOffered(String action, boolean offered)
    {
        if (offered == isCloseOffered(action))
            return this;
        List<String> out = new ArrayList<>(list(RESTRICTED_CLOSE).stream()
                                                                .filter(s -> !s.equalsIgnoreCase(action)).toList());
        if (!offered)
            out.add(action);
        out.sort(Comparator.comparingInt(s -> CLOSE_ACTIONS.indexOf(s) < 0 ? CLOSE_ACTIONS.size()
                                                                            : CLOSE_ACTIONS.indexOf(s)));
        return with(RESTRICTED_CLOSE, String.join(",", out));
    }

    /**
     * A program the window runs, with the machine's UUID as its one
     * argument, in place of the close dialog and the default close action
     * (UIMachineWindow::closeEvent); "" for none. Qt starts it as it is
     * named, with no shell, and closes nothing itself.
     */
    public String closeHook()
    {
        return value(CLOSE_HOOK);
    }

    public WindowSettings withCloseHook(String program)
    {
        return program.equals(closeHook()) ? this : with(CLOSE_HOOK, program);
    }

    /** One of GURU_HANDLERS; Default (ask) for anything else, as in Qt. */
    public String guruHandler()
    {
        return GURU_HANDLERS.stream().filter(h -> h.equalsIgnoreCase(value(GURU))).findFirst().orElse("Default");
    }

    public WindowSettings withGuruHandler(String handler)
    {
        return handler.equals(guruHandler()) ? this : with(GURU, handler.equals("Default") ? "" : handler);
    }

    /** What to write to turn before into this: values by key, "" to remove one. */
    public Map<String, String> changesFrom(WindowSettings before)
    {
        Map<String, String> out = new LinkedHashMap<>();
        for (String key : KEYS)
            if (!value(key).equals(before.value(key)))
                out.put(key, value(key));
        return out;
    }

    /**
     * A value that means the default, for a machine whose key cannot just be
     * removed because the global extra data says something else; null when
     * there is none: Qt would run any close hook it is given.
     */
    public static String explicitDefault(String key)
    {
        return switch (key)
        {
            case FULLSCREEN, SEAMLESS, SCALE, AUTOMOUNT -> "false";
            case MENU_BAR, STATUS_BAR, MINI_TOOLBAR, AUTORESIZE -> "true";
            case MINI_TOOLBAR_PLACE -> "Bottom";
            case SCALE_FACTOR -> "1";
            case SCALING -> "None";
            case MOUSE_CAPTURE, GURU -> "Default";
            case CLOSE_HOOK -> null;
            /* Any word that is not an action: Qt then asks. */
            case DEFAULT_CLOSE -> "Ask";
            default -> ","; /* A list of nothing. */
        };
    }

    private String value(String key)
    {
        return values.getOrDefault(key, "");
    }

    private WindowSettings with(String key, String value)
    {
        Map<String, String> m = new HashMap<>(values);
        if (value.isEmpty())
            m.remove(key);
        else
            m.put(key, value);
        return new WindowSettings(m);
    }

    private boolean says(String key, String... words)
    {
        for (String w : words)
            if (w.equalsIgnoreCase(value(key)))
                return true;
        return false;
    }

    /** On unless the value says not, which is how the Qt GUI stores the bars. */
    private boolean isOn(String key)
    {
        return !says(key, "false", "no", "off", "0");
    }

    private WindowSettings withOn(String key, boolean on)
    {
        return on == isOn(key) ? this : with(key, on ? "" : "false");
    }

    private List<String> list(String key)
    {
        return Arrays.stream(value(key).split("[;,]")).filter(s -> !s.isEmpty()).toList();
    }

    private boolean isListed(String key, String name)
    {
        return list(key).stream().anyMatch(s -> s.equalsIgnoreCase(name) || s.equalsIgnoreCase(ALL));
    }

    /** Puts name into the list at key or takes it out; known is what "All" stands for, and the order. */
    private WindowSettings withListed(String key, String name, boolean listed, List<String> known)
    {
        Set<String> names = new LinkedHashSet<>();
        for (String s : list(key))
            if (s.equalsIgnoreCase(ALL))
                names.addAll(known);
            else
                names.add(known.stream().filter(s::equalsIgnoreCase).findFirst().orElse(s));
        if (names.contains(name) == listed)
            return this;
        if (listed)
            names.add(name);
        else
            names.remove(name);
        List<String> out = new ArrayList<>(names);
        out.sort(Comparator.comparingInt(s -> known.contains(s) ? known.indexOf(s) : known.size()));
        return with(key, String.join(",", out));
    }

    private static List<String> indicatorNames(List<Indicator> list)
    {
        return list.stream().map(i -> i.name).toList();
    }
}
