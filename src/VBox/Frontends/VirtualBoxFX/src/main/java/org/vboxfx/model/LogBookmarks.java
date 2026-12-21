package org.vboxfx.model;

import java.util.List;
import java.util.TreeMap;

/**
 * The bookmarked lines of one log file. VirtualBox renames its logs when a
 * machine starts (VBox.log becomes VBox.log.1), so after reading a file again
 * the marks are only kept while it is still the same log.
 */
public final class LogBookmarks
{
    private final TreeMap<Integer, String> marks = new TreeMap<>();
    private String firstLine = "";

    /** Adds or removes a bookmark on a line; true if the line has one now. */
    public boolean toggle(List<String> lines, int line)
    {
        if (marks.remove(line) != null)
            return false;
        firstLine = lines.get(0);
        marks.put(line, lines.get(line));
        return true;
    }

    public boolean contains(int line)
    {
        return marks.containsKey(line);
    }

    /** The bookmarked lines, in order. */
    public List<Integer> lines()
    {
        return List.copyOf(marks.keySet());
    }

    public void clear()
    {
        marks.clear();
    }

    /** Drops the marks that no longer fit the file's lines: all of them if it is another log. */
    public void keepFor(List<String> lines)
    {
        if (lines.isEmpty() || !lines.get(0).equals(firstLine))
            marks.clear();
        else
            marks.entrySet().removeIf(e -> e.getKey() >= lines.size() || !lines.get(e.getKey()).equals(e.getValue()));
    }
}
