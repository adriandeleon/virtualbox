package org.vboxfx.model;

import java.util.List;
import java.util.Locale;

/**
 * The machine tree's search: every word of the query must appear, ignoring
 * case, in the machine's name, OS type, state or one of its groups. So
 * "debian running" finds running Debian machines and "lab" the machines in
 * a group called Lab.
 */
public final class MachineFilter
{
    private final List<String> words;

    public MachineFilter(String query)
    {
        words = List.of(query.toLowerCase(Locale.ROOT).trim().split("\\s+")).stream()
                    .filter(w -> !w.isEmpty()).toList();
    }

    /** True when the query has no words: everything is shown. */
    public boolean isEmpty()
    {
        return words.isEmpty();
    }

    public boolean matches(String name, String osTypeId, String state, List<String> groups)
    {
        /* OS type IDs such as "Windows11_64" read better split: "windows11 64". */
        String text = String.join("\n", name, osTypeId, osTypeId.replace('_', ' '), state, String.join("\n", groups))
                            .toLowerCase(Locale.ROOT);
        return words.stream().allMatch(text::contains);
    }
}
