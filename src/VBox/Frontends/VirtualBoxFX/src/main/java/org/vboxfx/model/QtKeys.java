package org.vboxfx.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyCombination.ModifierValue;
import javafx.scene.input.KeyEvent;

/**
 * Key sequences in Qt's "portable text", such as "Ctrl+Shift+T" or "PgUp",
 * to and from JavaFX. In it "Ctrl" is the Command key on a Mac and "Meta"
 * the Control key, as with JavaFX's Shortcut.
 */
public final class QtKeys
{
    /** The keys the Qt shortcut editor accepts (UIHotKeyEditor::approvedKeyPressed), but the comma: see record(). */
    private static final Map<String, KeyCode> KEYS = keys();

    /** Other spellings QKeySequence reads. */
    private static final Map<String, String> ALIASES = Map.of(
            "insert", "Ins", "delete", "Del", "page up", "PgUp", "page down", "PgDown", "print screen", "Print",
            "bksp", "Backspace", "spacebar", "Space");

    private static final List<String> MODIFIERS = List.of("Meta", "Ctrl", "Alt", "Shift");

    private static final boolean MAC = HostKey.Host.current() == HostKey.Host.MAC;

    private QtKeys() {}

    /** The sequence as Qt writes it, so equal ones compare equal; one with an unknown key is returned as it is. */
    public static String normalize(String sequence)
    {
        String s = sequence == null ? "" : sequence.strip();
        if (s.isEmpty() || s.equalsIgnoreCase("None"))
            return "";
        String key = key(s);
        String head = s.substring(0, s.length() - key.length());
        List<String> given = new ArrayList<>();
        for (String m : head.split("\\+"))
        {
            if (m.isBlank())
                continue;
            String known = MODIFIERS.stream().filter(m.strip()::equalsIgnoreCase).findFirst().orElse(null);
            if (known == null)
                return s;
            given.add(known);
        }
        String name = ALIASES.getOrDefault(key.toLowerCase(Locale.ROOT), key);
        name = KEYS.keySet().stream().filter(name::equalsIgnoreCase).findFirst().orElse(name);
        StringBuilder out = new StringBuilder();
        for (String m : MODIFIERS)
            if (given.contains(m))
                out.append(m).append('+');
        return out.append(name).toString();
    }

    /** The JavaFX combination for a sequence, or null for none or a key JavaFX does not know. */
    public static KeyCombination combination(String sequence)
    {
        String s = normalize(sequence);
        if (s.isEmpty())
            return null;
        String key = key(s);
        KeyCode code = KEYS.get(key);
        if (code == null)
            return null;
        List<String> mods = List.of(s.substring(0, s.length() - key.length()).split("\\+"));
        ModifierValue ctrl = value(mods.contains("Ctrl")), meta = value(mods.contains("Meta"));
        return new KeyCodeCombination(code, value(mods.contains("Shift")), MAC ? meta : ctrl,
                                      value(mods.contains("Alt")), MAC ? ctrl : meta, ModifierValue.UP);
    }

    /**
     * The sequence for a pressed key, or null while only a modifier is down or
     * for a key the Qt editor does not accept. The comma is refused as well:
     * the Qt GUI separates the stored shortcuts with it and would lose it.
     *
     * @param modifiers false for a machine window's shortcuts, which are one
     *                  key pressed with the host key
     */
    public static String record(KeyEvent e, boolean modifiers)
    {
        KeyCode code = e.getCode();
        String name = KEYS.entrySet().stream().filter(k -> k.getValue() == code).map(Map.Entry::getKey).findFirst()
                          .orElse(null);
        if (name == null)
            return null;
        if (!modifiers)
            return name;
        StringBuilder out = new StringBuilder();
        if (MAC ? e.isControlDown() : e.isMetaDown())
            out.append("Meta+");
        if (e.isShortcutDown())
            out.append("Ctrl+");
        if (e.isAltDown())
            out.append("Alt+");
        if (e.isShiftDown())
            out.append("Shift+");
        return out.append(name).toString();
    }

    /** Whether a manager shortcut could be typed as text, such as "A" or "Shift+A": it would fire while typing. */
    public static boolean isTyping(String sequence)
    {
        String s = normalize(sequence);
        String key = key(s);
        String head = s.substring(0, s.length() - key.length());
        return !s.isEmpty() && (head.isEmpty() || head.equals("Shift+"))
               && (key.length() == 1 || key.equals("Space") || key.equals("Backspace") || key.equals("Del")
                   || key.equals("Home") || key.equals("End"));
    }

    /** The last key of a sequence; "+" itself for "Ctrl++". */
    private static String key(String s)
    {
        if (s.endsWith("+"))
            return s.isEmpty() ? "" : "+";
        return s.substring(s.lastIndexOf('+') + 1);
    }

    private static ModifierValue value(boolean down)
    {
        return down ? ModifierValue.DOWN : ModifierValue.UP;
    }

    private static Map<String, KeyCode> keys()
    {
        Map<String, KeyCode> m = new LinkedHashMap<>();
        for (char c = 'A'; c <= 'Z'; c++)
            m.put(String.valueOf(c), KeyCode.valueOf(String.valueOf(c)));
        for (char c = '0'; c <= '9'; c++)
            m.put(String.valueOf(c), KeyCode.valueOf("DIGIT" + c));
        for (int i = 1; i <= 24; i++)
            m.put("F" + i, KeyCode.valueOf("F" + i));
        m.put("Space", KeyCode.SPACE);
        m.put("Backspace", KeyCode.BACK_SPACE);
        m.put("Ins", KeyCode.INSERT);
        m.put("Del", KeyCode.DELETE);
        m.put("Pause", KeyCode.PAUSE);
        m.put("Print", KeyCode.PRINTSCREEN);
        m.put("Home", KeyCode.HOME);
        m.put("End", KeyCode.END);
        m.put("PgUp", KeyCode.PAGE_UP);
        m.put("PgDown", KeyCode.PAGE_DOWN);
        m.put("`", KeyCode.BACK_QUOTE);
        m.put("-", KeyCode.MINUS);
        m.put("=", KeyCode.EQUALS);
        m.put("+", KeyCode.PLUS);
        m.put("[", KeyCode.OPEN_BRACKET);
        m.put("]", KeyCode.CLOSE_BRACKET);
        m.put("\\", KeyCode.BACK_SLASH);
        m.put(";", KeyCode.SEMICOLON);
        m.put("'", KeyCode.QUOTE);
        m.put(".", KeyCode.PERIOD);
        m.put("/", KeyCode.SLASH);
        return m;
    }
}
