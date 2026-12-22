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

    @Test
    void storesTheStyleByItsName()
    {
        LogViewerOptions o = LogViewerOptions.parse("DejaVu Sans Mono,noFontStyleName,12,WrapLines");
        LogViewerOptions b = o.withStyle("Bold Oblique");
        assertEquals("DejaVu Sans Mono,Bold Oblique,12,WrapLines", b.format());
        assertEquals(b, LogViewerOptions.parse(b.format()));
        assertTrue(b.bold() && b.italic());
        assertTrue(o.withStyle("Italic").italic() && !o.withStyle("Italic").bold());
        assertFalse(o.withStyle("Book").bold() || o.withStyle("Book").italic());
        assertEquals(o, b.withStyle(""));
        assertEquals("Monospace,Bold,9", LogViewerOptions.DEFAULT.withStyle("Bold").format());
    }

    @Test
    void anotherFamilyDropsTheStyle()
    {
        LogViewerOptions o = LogViewerOptions.parse("DejaVu Sans Mono,Bold,12");
        LogViewerOptions f = o.withFamily("Liberation Mono");
        assertEquals("Liberation Mono,noFontStyleName,12", f.format());
        assertEquals("Liberation Mono", f.shownFamily());
        /* Monospace is the host's fixed font, stored as Qt stores it. */
        LogViewerOptions m = f.withFamily("Monospace");
        assertEquals("", m.family());
        assertEquals("Monospace", m.shownFamily());
        assertEquals("Monospace,noFontStyleName,12", m.format());
        assertEquals(m, m.withFamily("monospace"));
    }
}
