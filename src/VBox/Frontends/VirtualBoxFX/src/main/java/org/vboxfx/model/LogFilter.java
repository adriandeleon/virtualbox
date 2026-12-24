package org.vboxfx.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** The log viewer's filter: shows only the lines with any, or all, of some terms. */
public final class LogFilter
{
    /** The Qt log viewer's suggestions: parts of VirtualBox that start their log lines with their name. */
    public static final List<String> SUGGESTIONS = List.of("AHCI", "Audio", "CPUM", "GIM", "GUI", "HDA", "HM", "NAT",
                                                           "PGM", "SUP", "VD", "VMM", "VUSB");

    private LogFilter() {}

    /**
     * Indexes of the lines to show, in order; every line when there are no terms.
     * A term is a regular expression that ignores case, as in the Qt viewer. One
     * that is not valid, such as "[drm", is looked for as plain text.
     */
    public static List<Integer> apply(List<String> lines, List<String> terms, boolean all)
    {
        List<Pattern> patterns = terms.stream().filter(t -> !t.isEmpty()).map(LogFilter::pattern).toList();
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++)
        {
            String line = lines.get(i);
            if (patterns.isEmpty()
                || (all ? patterns.stream().allMatch(p -> p.matcher(line).find())
                        : patterns.stream().anyMatch(p -> p.matcher(line).find())))
                out.add(i);
        }
        return out;
    }

    private static Pattern pattern(String term)
    {
        int flags = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        try
        {
            return Pattern.compile(term, flags);
        }
        catch (PatternSyntaxException e)
        {
            return Pattern.compile(term, flags | Pattern.LITERAL);
        }
    }
}
