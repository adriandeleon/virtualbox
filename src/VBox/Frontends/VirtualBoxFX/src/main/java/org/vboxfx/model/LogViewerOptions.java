package org.vboxfx.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * How the log viewer shows a log, kept as the Qt log viewer keeps it in the
 * global extra data GUI/LogViewerOptions (UIExtraDataManager::
 * setLogViweverOptions): the font's family, its style or "noFontStyleName",
 * its size in points, then "WrapLines" when lines wrap and
 * "showLineNumbersDisabled" when the numbers are hidden. Without a font
 * (fewer than three entries) Qt uses the system's fixed font; FX then uses
 * its own monospace font at Qt's default size, 9 points.
 *
 * @param family     the font family, "" for the default fixed font
 * @param style      the font's style name, "" for none
 */
public record LogViewerOptions(String family, String style, int points, boolean wrap, boolean lineNumbers)
{
    public static final String KEY = "GUI/LogViewerOptions";
    /** The Qt viewer's font size limits and default, in points. */
    public static final int MIN_POINTS = 6;
    public static final int MAX_POINTS = 44;
    public static final int DEFAULT_POINTS = 9;
    public static final LogViewerOptions DEFAULT = new LogViewerOptions("", "", DEFAULT_POINTS, false, true);

    private static final String NO_STYLE = "noFontStyleName";
    private static final String WRAP = "WrapLines";
    private static final String NO_NUMBERS = "showLineNumbersDisabled";
    /** Qt's fixed font on Linux, written when FX has chosen none. */
    private static final String DEFAULT_FAMILY = "Monospace";

    /** Reads the extra data as Qt does: the flags anywhere in the list, a size that is not a number as 9. */
    public static LogViewerOptions parse(String raw)
    {
        List<String> data = raw == null ? List.of()
                                        : Arrays.stream(raw.split("[;,]")).filter(s -> !s.isEmpty()).toList();
        boolean wrap = data.contains(WRAP);
        boolean numbers = !data.contains(NO_NUMBERS);
        if (data.size() < 3)
            return new LogViewerOptions("", "", DEFAULT_POINTS, wrap, numbers);
        int points;
        try
        {
            points = Integer.parseInt(data.get(2).strip());
        }
        catch (NumberFormatException e)
        {
            points = DEFAULT_POINTS;
        }
        String style = data.get(1).equals(NO_STYLE) ? "" : data.get(1);
        return new LogViewerOptions(data.get(0), style, points, wrap, numbers);
    }

    /** The extra data's value, as Qt writes it. */
    public String format()
    {
        List<String> out = new ArrayList<>();
        out.add(family.isEmpty() ? DEFAULT_FAMILY : family);
        out.add(style.isEmpty() ? NO_STYLE : style);
        out.add(String.valueOf(points));
        if (wrap)
            out.add(WRAP);
        if (!lineNumbers)
            out.add(NO_NUMBERS);
        return String.join(",", out);
    }

    /** The size the viewer shows, within the Qt viewer's limits. */
    public int shownPoints()
    {
        return Math.clamp(points, MIN_POINTS, MAX_POINTS);
    }

    public LogViewerOptions withPoints(int p)
    {
        return new LogViewerOptions(family, style, p, wrap, lineNumbers);
    }

    /**
     * Another font family, "" or "Monospace" for the host's fixed font. The
     * style is the family's own name (Oblique in one, Italic in another),
     * which another family may not have, so it goes back to the regular one.
     */
    public LogViewerOptions withFamily(String f)
    {
        String family = f.equalsIgnoreCase(DEFAULT_FAMILY) ? "" : f;
        return family.equals(this.family) ? this : new LogViewerOptions(family, "", points, wrap, lineNumbers);
    }

    /** Another of the family's styles by its name, as Qt stores it; "" for the regular one. */
    public LogViewerOptions withStyle(String s)
    {
        return new LogViewerOptions(family, s, points, wrap, lineNumbers);
    }

    /** Whether the style's name says bold ("Bold", "Bold Oblique", "SemiBold"). */
    public boolean bold()
    {
        return isBold(style);
    }

    /** Whether the style's name says italic; some families call it oblique. */
    public boolean italic()
    {
        return isItalic(style);
    }

    public static boolean isBold(String style)
    {
        return style.toLowerCase(Locale.ROOT).contains("bold");
    }

    public static boolean isItalic(String style)
    {
        String s = style.toLowerCase(Locale.ROOT);
        return s.contains("italic") || s.contains("oblique");
    }

    /** The family to show, "Monospace" for the host's fixed font. */
    public String shownFamily()
    {
        return family.isEmpty() ? DEFAULT_FAMILY : family;
    }

    public LogViewerOptions withWrap(boolean on)
    {
        return new LogViewerOptions(family, style, points, on, lineNumbers);
    }

    public LogViewerOptions withLineNumbers(boolean on)
    {
        return new LogViewerOptions(family, style, points, wrap, on);
    }

    /** Qt's Reset to Defaults: line numbers, no wrapping, the fixed font (FX: at 9 points). */
    public static LogViewerOptions reset()
    {
        return DEFAULT;
    }
}
