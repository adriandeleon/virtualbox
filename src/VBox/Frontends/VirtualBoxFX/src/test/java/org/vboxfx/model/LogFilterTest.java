package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class LogFilterTest
{
    private static final List<String> LINES = List.of("log opened 10:00", "NAT: link up", "PGM: pool [drm] 5",
                                                      "nat: error on PGM", "");

    @Test
    void keepsLinesWithAnyOrAllTerms()
    {
        assertEquals(List.of(0, 1, 2, 3, 4), LogFilter.apply(LINES, List.of(), true));
        assertEquals(List.of(1, 2, 3), LogFilter.apply(LINES, List.of("NAT", "PGM"), false));
        assertEquals(List.of(3), LogFilter.apply(LINES, List.of("NAT", "PGM"), true));
        assertEquals(List.of(1, 3), LogFilter.apply(LINES, List.of("^nat:.*(up|error)"), false));
        /* Not a valid expression: plain text. */
        assertEquals(List.of(2), LogFilter.apply(LINES, List.of("[drm"), false));
    }

    @Test
    void bookmarksStayWithTheirLog()
    {
        LogBookmarks b = new LogBookmarks();
        assertTrue(b.toggle(LINES, 3));
        assertTrue(b.toggle(LINES, 1));
        assertEquals(List.of(1, 3), b.lines());
        assertFalse(b.toggle(LINES, 3));
        b.toggle(LINES, 2);

        List<String> grown = new ArrayList<>(LINES);
        grown.add("more");
        b.keepFor(grown);
        assertEquals(List.of(1, 2), b.lines());

        grown.set(2, "changed");
        b.keepFor(grown);
        assertEquals(List.of(1), b.lines());

        /* The same line 1, but another run's log. */
        grown.set(0, "log opened 11:00");
        b.keepFor(grown);
        assertEquals(List.of(), b.lines());
        b.keepFor(List.of());
    }
}
