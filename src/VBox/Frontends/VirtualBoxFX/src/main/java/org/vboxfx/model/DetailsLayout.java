package org.vboxfx.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Which sections the Details tab shows and which of them are open, and how
 * often the preview is updated, both kept in the Qt manager's own extra data
 * so that the two managers agree (UIExtraDataManager).
 *
 * The sections are a comma separated list of the ones shown, "Closed"
 * appended to those folded up: "general,preview,systemClosed". Without the
 * key every section is shown but serialPorts and userInterface.
 */
public final class DetailsLayout
{
    /** In the order they are shown, which is also the Qt manager's. */
    public enum Section
    {
        GENERAL("general", "General", "General"),
        PREVIEW("preview", "Preview", null),
        SYSTEM("system", "System", "System"),
        DISPLAY("display", "Display", "Display"),
        STORAGE("storage", "Storage", "Storage"),
        AUDIO("audio", "Audio", "Audio"),
        NETWORK("network", "Network", "Network"),
        SERIAL_PORTS("serialPorts", "Serial Ports", "Serial Ports"),
        USB("usb", "USB", "USB"),
        SHARED_FOLDERS("sharedFolders", "Shared Folders", "Shared Folders"),
        USER_INTERFACE("userInterface", "User Interface", "User Interface"),
        DESCRIPTION("description", "Description", "General");

        private final String key;
        private final String title;
        private final String settingsPage;

        Section(String key, String title, String settingsPage)
        {
            this.key = key;
            this.title = title;
            this.settingsPage = settingsPage;
        }

        public String title() { return title; }
        /** The Settings page with this section's settings, or null. */
        public String settingsPage() { return settingsPage; }
    }

    public static final String KEY = "GUI/Details/Elements";
    public static final String INTERVAL_KEY = "GUI/Details/Elements/Preview/UpdateInterval";
    /** The preview intervals the Qt manager knows, in milliseconds; 0 is no updates. */
    public static final List<Integer> INTERVALS = List.of(0, 500, 1000, 2000, 5000, 10000);

    private static final String CLOSED = "closed";

    private final Map<Section, Boolean> open;
    private final List<String> unknown;

    private DetailsLayout(Map<Section, Boolean> open, List<String> unknown)
    {
        this.open = open;
        this.unknown = unknown;
    }

    /** Reads KEY's value; null or one that names no section gives the defaults. */
    public static DetailsLayout parse(String value)
    {
        Map<Section, Boolean> open = new EnumMap<>(Section.class);
        List<String> unknown = new ArrayList<>();
        for (String entry : value == null ? new String[0] : value.split("[;,]"))
        {
            String name = entry.strip();
            boolean closed = name.toLowerCase(Locale.ROOT).endsWith(CLOSED);
            String key = closed ? name.substring(0, name.length() - CLOSED.length()) : name;
            Section known = null;
            for (Section s : Section.values())
                if (s.key.equalsIgnoreCase(key))
                    known = s;
            if (known != null)
                open.put(known, !closed);
            else if (!name.isEmpty())
                unknown.add(name);
        }
        if (open.isEmpty() && unknown.isEmpty())
            for (Section s : Section.values())
                if (s != Section.SERIAL_PORTS && s != Section.USER_INTERFACE)
                    open.put(s, true);
        return new DetailsLayout(open, unknown);
    }

    public boolean isShown(Section s)
    {
        return open.containsKey(s);
    }

    public boolean isOpen(Section s)
    {
        return open.getOrDefault(s, false);
    }

    /** The same layout with section s, which is shown, open or folded up. */
    public DetailsLayout withOpen(Section s, boolean isOpen)
    {
        Map<Section, Boolean> m = new EnumMap<>(open);
        m.put(s, isOpen);
        return new DetailsLayout(m, unknown);
    }

    /** The same layout with section s shown (open) or not. */
    public DetailsLayout withShown(Section s, boolean shown)
    {
        Map<Section, Boolean> m = new EnumMap<>(open);
        if (shown)
            m.putIfAbsent(s, true);
        else
            m.remove(s);
        return new DetailsLayout(m, unknown);
    }

    /** Whether s may be hidden: an empty list would mean the defaults, so one section stays. */
    public boolean canHide(Section s)
    {
        return !(open.size() == 1 && open.containsKey(s) && unknown.isEmpty());
    }

    /** KEY's value for this layout. */
    public String value()
    {
        List<String> out = new ArrayList<>();
        open.forEach((s, isOpen) -> out.add(isOpen ? s.key : s.key + "Closed"));
        out.addAll(unknown);
        return String.join(",", out);
    }

    /** INTERVAL_KEY's value in milliseconds, 0 for "disabled"; a second if it says nothing known, as in Qt. */
    public static int interval(String value)
    {
        if ("disabled".equalsIgnoreCase(value))
            return 0;
        for (int ms : INTERVALS)
            if (ms > 0 && String.valueOf(ms).equals(value))
                return ms;
        return 1000;
    }

    public static String intervalValue(int ms)
    {
        return ms == 0 ? "disabled" : String.valueOf(ms);
    }

    public static String intervalLabel(int ms)
    {
        return ms == 0 ? "Off" : "Every " + (ms % 1000 == 0 ? String.valueOf(ms / 1000) : "0.5") + " s";
    }
}
