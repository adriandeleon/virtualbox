package org.vboxfx.model;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An extension pack's HTML license as plain text, for a pack that has no text one: paragraphs and
 * line breaks become new lines, list items start with a bullet, other tags go, and entities are
 * decoded. Enough for reading; it is not an HTML renderer.
 */
public final class LicenseText
{
    private LicenseText() {}

    private static final Pattern SKIPPED = Pattern.compile("(?is)<(head|style|script)\\b.*?</\\1\\s*>");
    private static final Pattern BREAK = Pattern.compile("(?i)<br\\s*/?>");
    private static final Pattern BLOCK_END = Pattern.compile("(?i)</(p|div|h[1-6]|li|tr|table|ul|ol|pre)\\s*>");
    private static final Pattern BLOCK_START = Pattern.compile("(?i)<(p|div|h[1-6]|tr|table|ul|ol|pre)\\b[^>]*>");
    private static final Pattern ITEM = Pattern.compile("(?i)<li\\b[^>]*>");
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern ENTITY = Pattern.compile("&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);");
    private static final Map<String, String> NAMED = Map.of("amp", "&", "lt", "<", "gt", ">", "quot", "\"",
                                                            "apos", "'", "nbsp", "\u00a0", "copy", "\u00a9",
                                                            "reg", "\u00ae", "trade", "\u2122");

    public static String fromHtml(String html)
    {
        String s = SKIPPED.matcher(html).replaceAll("");
        /* Source line breaks are spaces in HTML. */
        s = s.replaceAll("\\s*\\R\\s*", " ");
        s = BREAK.matcher(s).replaceAll("\n");
        s = ITEM.matcher(s).replaceAll("\n\u2022 ");
        s = BLOCK_START.matcher(s).replaceAll("\n\n");
        s = BLOCK_END.matcher(s).replaceAll("\n\n");
        s = TAG.matcher(s).replaceAll("");
        Matcher m = ENTITY.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find())
            m.appendReplacement(out, Matcher.quoteReplacement(entity(m.group(1), m.group())));
        m.appendTail(out);
        return out.toString().replaceAll("[ \\t]*\\n[ \\t]*", "\n").replaceAll("\\n{3,}", "\n\n")
                  .replaceAll("[ \\t]{2,}", " ").strip();
    }

    private static String entity(String name, String whole)
    {
        try
        {
            if (name.startsWith("#x") || name.startsWith("#X"))
                return Character.toString(Integer.parseInt(name.substring(2), 16));
            if (name.startsWith("#"))
                return Character.toString(Integer.parseInt(name.substring(1)));
        }
        catch (IllegalArgumentException e)
        {
            return whole;
        }
        return NAMED.getOrDefault(name.toLowerCase(java.util.Locale.ROOT), whole);
    }
}
