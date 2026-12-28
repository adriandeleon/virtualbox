package org.vboxfx.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The host key combination, as the Qt GUI stores it in
 * GUI/Input/HostKeyCombination: up to three of the host's own key codes
 * (X11 key symbols, Windows virtual keys, macOS key codes), separated by
 * commas, or "0" for none. See UINativeHotKey and UIHostCombo there.
 */
public final class HostKey
{
    /** UIHostCombo::m_iMaxComboSize. */
    public static final int MAX_KEYS = 3;

    private static final Pattern FORMAT = Pattern.compile("0|[1-9]\\d{0,8}(,[1-9]\\d{0,8}){0,2}");

    public enum Host
    {
        X11("65508"), WINDOWS("163"), MAC("55");

        /** What the Qt GUI uses when nothing valid is stored: right Ctrl, or left Command on a Mac. */
        private final String fallback;

        Host(String fallback)
        {
            this.fallback = fallback;
        }

        public static Host of(String osName)
        {
            String os = osName.toLowerCase(Locale.ROOT);
            return os.startsWith("windows") ? WINDOWS : os.startsWith("mac") ? MAC : X11;
        }

        public static Host current()
        {
            return of(System.getProperty("os.name", ""));
        }
    }

    private HostKey() {}

    /** The key codes of a stored combination in order; the host's default if it is not valid; empty for none. */
    public static List<Integer> parse(Host host, String raw)
    {
        String s = raw == null ? "" : raw;
        if (s.equals("0"))
            return List.of();
        if (!FORMAT.matcher(s).matches())
            return parse(host, host.fallback);
        TreeSet<Integer> codes = new TreeSet<>();
        for (String c : s.split(","))
            codes.add(Integer.parseInt(c));
        return codes.stream().allMatch(c -> valid(host, c)) ? List.copyOf(codes) : parse(host, host.fallback);
    }

    /** As the Qt editor writes it: in the order of the codes, "0" for none. */
    public static String format(List<Integer> codes)
    {
        return codes.isEmpty() ? "0" : codes.stream().distinct().sorted().map(String::valueOf)
                                            .collect(Collectors.joining(","));
    }

    /** "Right Ctrl", "Left Ctrl + Left Alt", or "None". */
    public static String describe(Host host, List<Integer> codes)
    {
        return codes.isEmpty() ? "None" : codes.stream().map(c -> name(host, c)).collect(Collectors.joining(" + "));
    }

    /** UINativeHotKey::isValidKey. */
    public static boolean valid(Host host, int code)
    {
        return switch (host)
        {
            /* Modifiers, function keys, the miscellaneous function keys but Insert, and Scroll Lock. */
            case X11 -> (code >= 0xffe1 && code <= 0xffee) || (code >= 0xfe01 && code <= 0xfe13)
                        || code == 0xff7e || code == 0xff7f
                        || (code >= 0xffbe && code <= 0xffe0)
                        || (code >= 0xff60 && code <= 0xff6b && code != 0xff63)
                        || code == 0xff14;
            case WINDOWS -> (code >= 0x10 && code <= 0x14 && code != 0x13) || (code >= 0xa0 && code <= 0xa5)
                            || (code >= 0x70 && code <= 0x87)
                            || code == 0x90 || code == 0x91 || code == 0x5b || code == 0x5c || code == 0x5d
                            || code == 0x2a;
            case MAC -> code >= 54 && code <= 62 && code != 57;
        };
    }

    /** The name the Qt GUI shows, or the code for a key not listed here. */
    public static String name(Host host, int code)
    {
        for (Map<Integer, String> group : choices(host).values())
            if (group.containsKey(code))
                return group.get(code);
        return "Key " + code;
    }

    /** The keys to choose from, by group; the first group is the usual ones. */
    public static Map<String, Map<Integer, String>> choices(Host host)
    {
        Map<Integer, String> usual = new LinkedHashMap<>(), other = new LinkedHashMap<>();
        Map<Integer, String> function = new LinkedHashMap<>();
        switch (host)
        {
            case X11 ->
            {
                usual.put(0xffe4, "Right Ctrl");
                usual.put(0xffe3, "Left Ctrl");
                usual.put(0xffea, "Right Alt");
                usual.put(0xffe9, "Left Alt");
                usual.put(0xfe03, "Alt Gr");
                usual.put(0xffe2, "Right Shift");
                usual.put(0xffe1, "Left Shift");
                usual.put(0xffec, "Right WinKey");
                usual.put(0xffeb, "Left WinKey");
                usual.put(0xff67, "Menu key");
                other.put(0xffe5, "Caps Lock");
                other.put(0xff14, "Scroll Lock");
                other.put(0xff7f, "Num Lock");
                other.put(0xff61, "Print Screen");
                functionKeys(function, 0xffbe);
            }
            case WINDOWS ->
            {
                usual.put(0xa3, "Right Ctrl");
                usual.put(0xa2, "Left Ctrl");
                usual.put(0xa5, "Right Alt");
                usual.put(0xa4, "Left Alt");
                usual.put(0xa1, "Right Shift");
                usual.put(0xa0, "Left Shift");
                usual.put(0x5c, "Right Windows");
                usual.put(0x5b, "Left Windows");
                usual.put(0x5d, "Menu key");
                other.put(0x14, "Caps Lock");
                other.put(0x91, "Scroll Lock");
                other.put(0x90, "Num Lock");
                functionKeys(function, 0x70);
            }
            case MAC ->
            {
                usual.put(55, "Left ⌘");
                usual.put(54, "Right ⌘");
                usual.put(59, "Left ⌃");
                usual.put(62, "Right ⌃");
                usual.put(58, "Left ⌥");
                usual.put(61, "Right ⌥");
                usual.put(56, "Left ⇧");
                usual.put(60, "Right ⇧");
            }
        }
        Map<String, Map<Integer, String>> out = new LinkedHashMap<>();
        out.put("Usual keys", usual);
        if (!other.isEmpty())
            out.put("Lock and other keys", other);
        if (!function.isEmpty())
            out.put("Function keys", function);
        return out;
    }

    private static void functionKeys(Map<Integer, String> out, int f1)
    {
        IntStream.rangeClosed(1, 12).forEach(n -> out.put(f1 + n - 1, "F" + n));
    }

    /** codes with one key more. */
    public static List<Integer> with(List<Integer> codes, int code)
    {
        List<Integer> out = new ArrayList<>(codes);
        if (!out.contains(code))
            out.add(code);
        out.sort(null);
        return out;
    }
}
