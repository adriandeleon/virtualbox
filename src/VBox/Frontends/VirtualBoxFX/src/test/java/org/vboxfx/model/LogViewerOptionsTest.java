package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LogViewerOptionsTest
{
    @Test
    void readsWhatQtWrites()
    {
        LogViewerOptions o = LogViewerOptions.parse("DejaVu Sans Mono,Book,14,WrapLines,showLineNumbersDisabled");
        assertEquals("DejaVu Sans Mono", o.family());
        assertEquals("Book", o.style());
        assertEquals(14, o.points());
        assertTrue(o.wrap());
        assertFalse(o.lineNumbers());
        assertEquals("DejaVu Sans Mono,Book,14,WrapLines,showLineNumbersDisabled", o.format());
    }

    @Test
    void missingOrShortValuesKeepTheDefaults()
    {
        assertEquals(LogViewerOptions.DEFAULT, LogViewerOptions.parse(null));
        assertEquals(LogViewerOptions.DEFAULT, LogViewerOptions.parse(""));
        /* Fewer than three entries: the system's fixed font, but the flags still count. */
        LogViewerOptions flags = LogViewerOptions.parse("WrapLines");
        assertTrue(flags.wrap());
        assertEquals(9, flags.points());
        assertEquals("", flags.family());
    }

    @Test
    void aSizeThatIsNoNumberIsNine()
    {
        assertEquals(9, LogViewerOptions.parse("Monospace,noFontStyleName,big").points());
        assertEquals("", LogViewerOptions.parse("Monospace;noFontStyleName;12").style());
        assertEquals(12, LogViewerOptions.parse("Monospace;noFontStyleName;12").points());
    }

    @Test
    void writesAFontEvenWhenNoneWasChosen()
    {
        assertEquals("Monospace,noFontStyleName,9", LogViewerOptions.DEFAULT.format());
        assertEquals("Monospace,noFontStyleName,20,WrapLines",
                     LogViewerOptions.DEFAULT.withPoints(20).withWrap(true).format());
        assertEquals("Monospace,noFontStyleName,9,showLineNumbersDisabled",
                     LogViewerOptions.DEFAULT.withLineNumbers(false).format());
    }

    @Test
    void theShownSizeStaysInQtsRange()
    {
        assertEquals(6, LogViewerOptions.DEFAULT.withPoints(2).shownPoints());
        assertEquals(44, LogViewerOptions.DEFAULT.withPoints(100).shownPoints());
        assertEquals(LogViewerOptions.DEFAULT, LogViewerOptions.reset());
    }
}
