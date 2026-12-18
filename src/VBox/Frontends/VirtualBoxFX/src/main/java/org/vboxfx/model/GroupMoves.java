package org.vboxfx.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Works out the new IMachine::groups lists for a drag and drop in the
 * machine tree, before anything is sent to Main. A machine can be in several
 * groups (IMachine::groups); a move replaces the group it was dragged from,
 * a copy adds the target. Moving a group moves every machine in it and in
 * its subgroups.
 */
public final class GroupMoves
{
    private GroupMoves() {}

    /**
     * New group lists after moving (or copying) machine id from group "from" to group "to".
     *
     * @param groups each machine's current groups
     * @return only the machines whose groups change; empty when nothing changes
     */
    public static Map<String, List<String>> moveMachine(Map<String, List<String>> groups, String id, String from,
                                                         String to, boolean copy)
    {
        List<String> before = groups.get(id);
        if (before == null || from.equals(to))
            return Map.of();
        Set<String> after = new LinkedHashSet<>();
        for (String g : before)
            after.add(!copy && g.equals(from) ? to : g);
        after.add(to);
        List<String> list = List.copyOf(after);
        return list.equals(before) ? Map.of() : Map.of(id, list);
    }

    /**
     * New group lists after moving group "path" (with its subgroups) into group "toParent".
     *
     * @throws IllegalArgumentException when a group would go inside itself
     */
    public static Map<String, List<String>> moveGroup(Map<String, List<String>> groups, String path, String toParent)
    {
        if (toParent.equals(path) || toParent.startsWith(path + "/"))
            throw new IllegalArgumentException("A group cannot go inside itself.");
        String target = movedPath(path, toParent);
        if (target.equals(path))
            return Map.of();
        Map<String, List<String>> changed = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : groups.entrySet())
        {
            Set<String> after = new LinkedHashSet<>();
            for (String g : e.getValue())
                after.add(rebase(g, path, target));
            List<String> list = List.copyOf(after);
            if (!list.equals(e.getValue()))
                changed.put(e.getKey(), list);
        }
        return changed;
    }

    /** Where group "path" ends up when moved into "toParent". */
    public static String movedPath(String path, String toParent)
    {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return toParent.equals("/") ? "/" + name : toParent + "/" + name;
    }

    /** g with its leading "from" replaced by "to", if g is from or inside it. */
    public static String rebase(String g, String from, String to)
    {
        if (g.equals(from))
            return to;
        if (g.startsWith(from + "/"))
            return to + g.substring(from.length());
        return g;
    }

    /**
     * Why Main would refuse name as a group name, in words, or null if it is fine.
     * Follows VirtualBox::i_validateMachineGroup: the name must survive
     * sanitiseMachineFilename unchanged, and a machine's first group must not
     * share its name with a machine.
     */
    public static String nameProblem(String name, Set<String> machineNames)
    {
        if (name.isEmpty())
            return "Enter a name for the group.";
        if (name.contains("/"))
            return "A group name cannot contain \"/\".";
        List<String> bad = new ArrayList<>();
        name.codePoints().filter(c -> !allowed(c)).distinct()
            .forEach(c -> bad.add(new String(Character.toChars(c))));
        if (!bad.isEmpty())
            return "A group name cannot contain " + String.join(" ", bad.stream().map(s -> "\"" + s + "\"").toList())
                   + ". Use letters, digits, spaces, ( ) - . and _.";
        if (name.startsWith(".") || name.startsWith("-"))
            return "A group name cannot start with \".\" or \"-\".";
        if (name.endsWith("."))
            return "A group name cannot end with \".\".";
        if (name.startsWith(" ") || name.endsWith(" "))
            return "A group name cannot start or end with a space.";
        if (machineNames.contains(name))
            return "There is a machine called " + name + "; a group cannot have the same name.";
        return null;
    }

    /** sanitiseMachineFilename's set: space ( ) - . 0-9 A-Z a-z _ and U+00A0..U+D7AF. */
    private static boolean allowed(int c)
    {
        return c == ' ' || c == '(' || c == ')' || c == '-' || c == '.' || c == '_'
               || (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
               || (c >= 0xa0 && c <= 0xd7af);
    }
}
