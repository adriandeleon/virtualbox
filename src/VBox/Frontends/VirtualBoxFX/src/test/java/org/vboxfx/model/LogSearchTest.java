package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class LogSearchTest
{
    @Test
    void splitsLinesOfEveryKind()
    {
        assertEquals(List.of("a", "b", "c", ""), LogSearch.lines("a\nb\r\nc\r\n\n"));
        assertEquals(List.of("a", "b"), LogSearch.lines("a\rb"));
        assertEquals(List.of(), LogSearch.lines(""));
    }

    @Test
    void findsAndStepsThroughMatches()
    {
        List<String> lines = List.of("VMM: start", "GUI: ok", "vmm: ERROR", "done");
        List<Integer> m = LogSearch.matches(lines, "VMM", false);
        assertEquals(List.of(0, 2), m);
        assertEquals(List.of(0), LogSearch.matches(lines, "VMM", true));
        assertEquals(List.of(), LogSearch.matches(lines, "", false));
        assertEquals(2, LogSearch.step(m, 0, true));
        assertEquals(0, LogSearch.step(m, 2, true));   /* Wraps around. */
        assertEquals(2, LogSearch.step(m, 0, false));  /* Wraps back. */
        assertEquals(0, LogSearch.step(m, -1, true));
        assertEquals(-1, LogSearch.step(List.of(), 0, true));
        assertEquals("1.5 MB", LogSearch.size(1572864));
    }
}
