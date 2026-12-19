package org.vboxfx.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Splits a VM log into lines and finds text in them, for the log viewer. */
public final class LogSearch
{
    private LogSearch() {}

    /** The lines of text; "\r\n", "\n" and "\r" all end a line, and a final line break adds no empty line. */
    public static List<String> lines(String text)
    {
        List<String> out = new ArrayList<>();
        int start = 0, n = text.length();
        for (int i = 0; i < n; i++)
        {
            char c = text.charAt(i);
            if (c != '\n' && c != '\r')
                continue;
            out.add(text.substring(start, i));
            if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n')
                i++;
            start = i + 1;
        }
        if (start < n)
            out.add(text.substring(start));
        return out;
    }

    /** Indexes of the lines containing query, ignoring case unless matchCase; none for an empty query. */
    public static List<Integer> matches(List<String> lines, String query, boolean matchCase)
    {
        List<Integer> out = new ArrayList<>();
        if (query.isEmpty())
            return out;
        String q = matchCase ? query : query.toLowerCase(Locale.ROOT);
        for (int i = 0; i < lines.size(); i++)
        {
            String line = matchCase ? lines.get(i) : lines.get(i).toLowerCase(Locale.ROOT);
            if (line.contains(q))
                out.add(i);
        }
        return out;
    }

    /** The match to go to from line "from": the next after it, or the previous before it, wrapping around. */
    public static int step(List<Integer> matches, int from, boolean forward)
    {
        if (matches.isEmpty())
            return -1;
        if (forward)
        {
            for (int m : matches)
                if (m > from)
                    return m;
            return matches.get(0);
        }
        for (int i = matches.size() - 1; i >= 0; i--)
            if (matches.get(i) < from)
                return matches.get(i);
        return matches.get(matches.size() - 1);
    }

    /** "1.5 MB" style size. */
    public static String size(long bytes)
    {
        if (bytes < 1024)
            return bytes + " bytes";
        if (bytes < 1024 * 1024)
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
    }
}
