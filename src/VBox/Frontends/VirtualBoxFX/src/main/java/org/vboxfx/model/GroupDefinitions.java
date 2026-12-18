package org.vboxfx.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads and updates the Qt manager's group layout, so both managers show the
 * same order and open/closed groups.
 *
 * Format (see UIChooserAbstractModel / UIExtraDataManager in the Qt GUI):
 * global extradata key "GUI/GroupDefinitions" + group path ("/" for the root,
 * "/Lab/Linux" for a subgroup) holds a comma separated, ordered list of the
 * group's children:
 *   "go=Name" / "g=Name"  local subgroup, opened / closed
 *   "m=uuid"              machine
 *   "p=..", "a=..", ...   cloud providers/profiles and anything else: kept as is
 * "GUI/LastItemSelected" holds "m=uuid" or "g=/group/path".
 */
public final class GroupDefinitions
{
    public static final String KEY_PREFIX = "GUI/GroupDefinitions";
    public static final String LAST_ITEM_KEY = "GUI/LastItemSelected";

    private static final Pattern ENTRY = Pattern.compile("^([a-z])([a-z]*)=(.*)$");

    /** One child of a group, in display order, as the tree currently shows it. */
    public record Child(boolean group, String nameOrId, boolean opened) {}

    private final Map<String, List<String>> lists = new HashMap<>();

    private GroupDefinitions() {}

    public static GroupDefinitions empty()
    {
        return new GroupDefinitions();
    }

    /** Builds from extradata key/value pairs; keys not starting with KEY_PREFIX are ignored. */
    public static GroupDefinitions parse(Map<String, String> extraData)
    {
        GroupDefinitions d = new GroupDefinitions();
        for (Map.Entry<String, String> e : extraData.entrySet())
        {
            if (!e.getKey().startsWith(KEY_PREFIX) || e.getValue() == null)
                continue;
            String path = e.getKey().substring(KEY_PREFIX.length());
            List<String> entries = new ArrayList<>();
            for (String s : e.getValue().split("[;,]"))
                if (!s.isEmpty())
                    entries.add(s);
            d.lists.put(path, entries);
        }
        return d;
    }

    /** Position of subgroup name within parent, or -1 if the definitions do not mention it. */
    public int groupPosition(String parentPath, String name)
    {
        List<String> entries = lists.getOrDefault(parentPath, List.of());
        for (int i = 0; i < entries.size(); i++)
        {
            Matcher m = ENTRY.matcher(entries.get(i));
            if (m.matches() && "g".equals(m.group(1)) && m.group(3).equals(name))
                return i;
        }
        return -1;
    }

    /** Position of machine uuid within group, or -1 if the definitions do not mention it. */
    public int machinePosition(String groupPath, String uuid)
    {
        List<String> entries = lists.getOrDefault(groupPath, List.of());
        for (int i = 0; i < entries.size(); i++)
        {
            Matcher m = ENTRY.matcher(entries.get(i));
            if (m.matches() && "m".equals(m.group(1)) && m.group(3).equalsIgnoreCase(uuid))
                return i;
        }
        return -1;
    }

    /** Whether the subgroup is stored as opened, or null if the definitions do not mention it. */
    public Boolean isOpened(String parentPath, String name)
    {
        for (String entry : lists.getOrDefault(parentPath, List.of()))
        {
            Matcher m = ENTRY.matcher(entry);
            if (m.matches() && "g".equals(m.group(1)) && m.group(3).equals(name))
                return m.group(2).contains("o");
        }
        return null;
    }

    /**
     * Merges the tree as shown into the stored definitions and returns only the
     * extradata values that change. Existing entries keep their order and any
     * entry this app does not understand is kept; group entries get their
     * opened flag updated; children not yet listed are appended.
     *
     * @param tree group path -> children in display order
     */
    public Map<String, String> changedValues(Map<String, List<Child>> tree)
    {
        Map<String, String> changed = new LinkedHashMap<>();
        for (Map.Entry<String, List<Child>> e : tree.entrySet())
        {
            String path = e.getKey();
            List<String> before = lists.getOrDefault(path, List.of());
            List<String> after = new ArrayList<>(before.size());
            Map<String, Child> groups = new HashMap<>();
            for (Child c : e.getValue())
                if (c.group())
                    groups.put(c.nameOrId(), c);

            for (String entry : before)
            {
                Matcher m = ENTRY.matcher(entry);
                if (m.matches() && "g".equals(m.group(1)) && groups.containsKey(m.group(3)))
                {
                    String options = m.group(2).replace("o", "") + (groups.get(m.group(3)).opened() ? "o" : "");
                    after.add("g" + sortOptions(options) + "=" + m.group(3));
                }
                else
                    after.add(entry);
            }
            for (Child c : e.getValue())
            {
                boolean listed = c.group() ? indexOfGroup(after, c.nameOrId()) >= 0
                                           : indexOfMachine(after, c.nameOrId()) >= 0;
                if (!listed)
                    after.add(c.group() ? "g" + (c.opened() ? "o" : "") + "=" + c.nameOrId() : "m=" + c.nameOrId());
            }
            if (!after.equals(before))
            {
                changed.put(KEY_PREFIX + path, String.join(",", after));
                lists.put(path, after);
            }
        }
        return changed;
    }

    /**
     * Puts child into group path just before "before" (at the end when before
     * is null or not there), for a drop in the tree. The group's list is first
     * brought in line with what the tree shows, so the drop lands where it was
     * aimed even among children the definitions did not list yet.
     *
     * @param current the group's children as the tree shows them now
     * @return the extradata values that change
     */
    public Map<String, String> placeBefore(String path, List<Child> current, Child child, Child before)
    {
        Map<String, String> changed = new LinkedHashMap<>(changedValues(Map.of(path, current)));
        List<String> after = new ArrayList<>(lists.getOrDefault(path, List.of()));
        int at = indexOf(after, child);
        if (at >= 0)
            after.remove(at);
        int pos = before == null ? -1 : indexOf(after, before);
        String entry = child.group() ? "g" + (child.opened() ? "o" : "") + "=" + child.nameOrId()
                                     : "m=" + child.nameOrId();
        after.add(pos < 0 ? after.size() : pos, entry);
        store(path, after, changed);
        return changed;
    }

    /** Takes child out of group path's list, after it was moved elsewhere; returns the values that change. */
    public Map<String, String> remove(String path, Child child)
    {
        Map<String, String> changed = new LinkedHashMap<>();
        List<String> after = new ArrayList<>(lists.getOrDefault(path, List.of()));
        int at = indexOf(after, child);
        if (at < 0)
            return changed;
        after.remove(at);
        store(path, after, changed);
        return changed;
    }

    /**
     * Moves the stored layout of group "from" and its subgroups to "to", so a
     * moved group keeps its order and open/closed subgroups. Entries already
     * stored under the target (when groups merge) come first.
     *
     * @return the extradata values that change; an emptied key has the value ""
     */
    public Map<String, String> moveGroup(String from, String to)
    {
        Map<String, String> changed = new LinkedHashMap<>();
        for (String path : List.copyOf(lists.keySet()))
        {
            if (!path.equals(from) && !path.startsWith(from + "/"))
                continue;
            String target = to + path.substring(from.length());
            List<String> merged = new ArrayList<>(lists.getOrDefault(target, List.of()));
            for (String e : lists.get(path))
                if (!merged.contains(e))
                    merged.add(e);
            lists.remove(path);
            changed.put(KEY_PREFIX + path, "");
            store(target, merged, changed);
        }
        return changed;
    }

    private void store(String path, List<String> entries, Map<String, String> changed)
    {
        lists.put(path, entries);
        changed.put(KEY_PREFIX + path, String.join(",", entries));
    }

    private static int indexOf(List<String> entries, Child c)
    {
        return c.group() ? indexOfGroup(entries, c.nameOrId()) : indexOfMachine(entries, c.nameOrId());
    }

    /** "m=uuid" for a machine, "g=/path" for a group: the Qt LastItemSelected format. */
    public static String itemDefinition(boolean group, String pathOrId)
    {
        return (group ? "g=" : "m=") + pathOrId;
    }

    private static String sortOptions(String options)
    {
        char[] c = options.toCharArray();
        java.util.Arrays.sort(c);
        return new String(c);
    }

    private static int indexOfGroup(List<String> entries, String name)
    {
        for (int i = 0; i < entries.size(); i++)
        {
            Matcher m = ENTRY.matcher(entries.get(i));
            if (m.matches() && "g".equals(m.group(1)) && m.group(3).equals(name))
                return i;
        }
        return -1;
    }

    private static int indexOfMachine(List<String> entries, String uuid)
    {
        for (int i = 0; i < entries.size(); i++)
        {
            Matcher m = ENTRY.matcher(entries.get(i));
            if (m.matches() && "m".equals(m.group(1)) && m.group(3).equalsIgnoreCase(uuid))
                return i;
        }
        return -1;
    }
}
