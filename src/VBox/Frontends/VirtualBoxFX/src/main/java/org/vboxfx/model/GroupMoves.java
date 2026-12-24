package org.vboxfx.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out the new IMachine::groups lists for a drag and drop in the
 * machine tree, before anything is sent to Main. A machine can be in several
 * groups (IMachine::groups); a move replaces the group it was dragged from,
 * a copy adds the target. Moving a group moves every machine in it and in
 * its subgroups.
 */
public final class GroupMoves
{
    private static final Pattern NEW_GROUP = Pattern.compile("New Group (\\d{1,6})", Pattern.CASE_INSENSITIVE);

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

    /** New group lists after renaming group "path" (with its subgroups) to newName. */
    public static Map<String, List<String>> renameGroup(Map<String, List<String>> groups, String path, String newName)
    {
        String parent = path.substring(0, Math.max(path.lastIndexOf('/'), 0));
        String target = (parent.isEmpty() ? "" : parent) + "/" + newName;
        return mapGroups(groups, g -> rebase(g, path, target));
    }

    /**
     * New group lists after Ungroup on "path": its machines and subgroups move
     * one level up, into the group that held it.
     */
    public static Map<String, List<String>> ungroup(Map<String, List<String>> groups, String path)
    {
        int slash = path.lastIndexOf('/');
        String parent = slash <= 0 ? "/" : path.substring(0, slash);
        return mapGroups(groups, g ->
        {
            if (g.equals(path))
                return parent;
            if (g.startsWith(path + "/"))
                return (parent.equals("/") ? "" : parent) + g.substring(path.length());
            return g;
        });
    }

    /**
     * Why newName cannot replace the last part of group path, in words, or null.
     * Besides Main's rules, refuses the name of another group beside it: the
     * two would merge, which a rename should not do silently.
     */
    public static String renameProblem(String path, String newName, Set<String> siblingNames, Set<String> machineNames)
    {
        String problem = nameProblem(newName, machineNames);
        if (problem != null)
            return problem;
        String old = path.substring(path.lastIndexOf('/') + 1);
        if (!newName.equals(old) && siblingNames.contains(newName))
            return "There is already a group called " + newName + " here.";
        return null;
    }

    private static Map<String, List<String>> mapGroups(Map<String, List<String>> groups,
                                                       java.util.function.UnaryOperator<String> map)
    {
        Map<String, List<String>> changed = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : groups.entrySet())
        {
            Set<String> after = new LinkedHashSet<>();
            for (String g : e.getValue())
                after.add(map.apply(g));
            List<String> list = List.copyOf(after);
            if (!list.equals(e.getValue()))
                changed.put(e.getKey(), list);
        }
        return changed;
    }

    /**
     * The name for a group made by dropping a machine on another: "New Group 1",
     * or one above the highest such number beside it, as the Qt manager names them.
     */
    public static String newGroupName(Set<String> siblingNames, Set<String> machineNames)
    {
        int n = 1;
        for (String s : siblingNames)
        {
            Matcher m = NEW_GROUP.matcher(s);
            if (m.matches())
                n = Math.max(n, Integer.parseInt(m.group(1)) + 1);
        }
        while (nameProblem("New Group " + n, machineNames) != null)
            n++;
        return "New Group " + n;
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
