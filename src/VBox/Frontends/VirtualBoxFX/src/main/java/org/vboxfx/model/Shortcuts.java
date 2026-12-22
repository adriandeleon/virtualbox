package org.vboxfx.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * The keyboard shortcuts of the Qt manager and of machine windows. The Qt GUI
 * stores only those that differ from its defaults, as "Action=Keys" entries
 * separated by commas in two global extradata keys (UIShortcutPool); this
 * reads and writes them the same way. The actions and their defaults come
 * from the Qt sources, in shortcuts.txt.
 */
public final class Shortcuts
{
    /** The two lists. A machine window's shortcuts are pressed with the host key. */
    public enum Pool { MANAGER, MACHINE }

    /**
     * @param scope    the window or page the shortcut works in, "" for the whole window
     * @param defaults the keys while nothing is stored, "" for none
     * @param standard Qt's second, fixed keys (the platform's standard ones, such as F5 for
     *                 Refresh), which work as well whatever is stored; "" for none
     */
    public record Action(String id, String scope, String label, String defaults, String standard)
    {
        /** "Clone…", or "Media Manager: Copy…". */
        public String fullName()
        {
            return scope.isEmpty() ? label : scope + ": " + label;
        }
    }

    private static final Map<Pool, List<Action>> ACTIONS = Map.of(
            Pool.MANAGER, load("manager", HostKey.Host.current()),
            Pool.MACHINE, load("machine", HostKey.Host.current()));

    private Shortcuts() {}

    public static List<Action> actions(Pool pool)
    {
        return ACTIONS.get(pool);
    }

    /** The keys of every action, by action ID: what is stored, else the default; "" for none. */
    public static Map<String, String> read(Pool pool, String raw)
    {
        Map<String, String> out = new LinkedHashMap<>();
        actions(pool).forEach(a -> out.put(a.id(), a.defaults()));
        entries(raw).forEach((id, keys) -> out.computeIfPresent(id, (i, old) -> QtKeys.normalize(keys)));
        return out;
    }

    /**
     * The value to store for the given keys. Entries of raw for actions this
     * list does not have, such as the debugger's, are kept as they are.
     */
    public static String write(Pool pool, String raw, Map<String, String> keys)
    {
        Map<String, String> out = new TreeMap<>(entries(raw));
        for (Action a : actions(pool))
        {
            String now = keys.getOrDefault(a.id(), a.defaults());
            if (now.equals(a.defaults()))
                out.remove(a.id());
            else
                out.put(a.id(), now.isEmpty() ? "None" : now);
        }
        List<String> list = new ArrayList<>();
        out.forEach((id, k) -> list.add(id + "=" + k));
        return String.join(",", list);
    }

    /** IDs of actions that share their keys with another one in the same scope. */
    public static Set<String> duplicates(Pool pool, Map<String, String> keys)
    {
        Set<String> out = new LinkedHashSet<>();
        clashes(pool, keys).forEach(group -> group.forEach(a -> out.add(a.id())));
        return out;
    }

    /** What stops the shortcuts from being saved, in words: the Qt GUI refuses keys used twice in a scope. */
    public static List<String> problems(Pool pool, Map<String, String> keys)
    {
        String prefix = pool == Pool.MACHINE ? "Host+" : "";
        return clashes(pool, keys).stream()
                .map(g -> prefix + keys.get(g.get(0).id()) + " is used for both \"" + g.get(0).fullName() + "\" and \""
                          + g.get(1).fullName() + "\".")
                .toList();
    }

    private static List<List<Action>> clashes(Pool pool, Map<String, String> keys)
    {
        Map<String, List<Action>> used = new LinkedHashMap<>();
        for (Action a : actions(pool))
        {
            String k = keys.getOrDefault(a.id(), "");
            if (!k.isEmpty())
                used.computeIfAbsent(a.scope() + ": " + k, x -> new ArrayList<>()).add(a);
        }
        return used.values().stream().filter(l -> l.size() > 1).toList();
    }

    /** The stored entries in order, a later one winning; the Qt GUI reads the old name "Save" as "SaveState". */
    private static Map<String, String> entries(String raw)
    {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null)
            return out;
        for (String entry : raw.split(","))
        {
            int eq = entry.indexOf('=');
            if (eq <= 0)
                continue;
            String id = entry.substring(0, eq);
            out.put(id.equals("Save") ? "SaveState" : id, entry.substring(eq + 1));
        }
        return out;
    }

    static List<Action> load(String pool, HostKey.Host host)
    {
        String name = switch (host) { case X11 -> "x11"; case WINDOWS -> "win"; case MAC -> "mac"; };
        List<Action> out = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(Shortcuts.class.getResourceAsStream("shortcuts.txt")), StandardCharsets.UTF_8)))
        {
            for (String line = in.readLine(); line != null; line = in.readLine())
            {
                String[] f = line.split("\\|", 7);
                if (line.startsWith("#") || f.length != 7 || !f[0].equals(pool))
                    continue;
                if (!(f[2].equals("any") || f[2].equals(name) || (f[2].equals("!mac") && host != HostKey.Host.MAC)))
                    continue;
                /* Qt's default is the standard keys where it has none of its own (UIShortcutPool). */
                out.add(new Action(f[1], f[3], f[6], f[4].isEmpty() ? f[5] : f[4], f[4].isEmpty() ? "" : f[5]));
            }
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
        return List.copyOf(out);
    }
}
