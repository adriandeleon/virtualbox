package org.vboxfx.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A desktop shortcut that starts a machine, as the Qt manager's Machine >
 * Create Shortcut on Desktop writes it on Linux and the other X11 hosts
 * (UIDesktopServices_nix.cpp): a desktop entry named after the machine that
 * runs VirtualBoxVM with --comment and --startvm. Unlike Qt this quotes
 * the name and UUID as the Desktop Entry Specification wants, so a name with
 * a quote or a dollar sign still starts the machine.
 */
public final class DesktopShortcut
{
    private DesktopShortcut() {}

    /**
     * The desktop folder as QStandardPaths finds it: XDG_DESKTOP_DIR from
     * user-dirs.dirs in XDG_CONFIG_HOME (default ~/.config), with $HOME
     * expanded, else ~/Desktop. readLines gives a file's lines, or null if it
     * cannot be read.
     */
    public static Path desktopFolder(Map<String, String> env, Path home, Function<Path, List<String>> readLines)
    {
        String config = env.getOrDefault("XDG_CONFIG_HOME", "");
        Path dirs = (config.isBlank() ? home.resolve(".config") : Path.of(config)).resolve("user-dirs.dirs");
        List<String> lines = readLines.apply(dirs);
        for (String line : lines == null ? List.<String>of() : lines)
        {
            String l = line.strip();
            if (!l.startsWith("XDG_DESKTOP_DIR="))
                continue;
            String value = l.substring("XDG_DESKTOP_DIR=".length()).strip();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\""))
                value = value.substring(1, value.length() - 1);
            if (value.startsWith("$HOME"))
                value = home + value.substring("$HOME".length());
            /* A desktop that is the home folder itself is what XDG uses for "none". */
            if (value.startsWith("/") && !Path.of(value).normalize().equals(home.normalize()))
                return Path.of(value);
        }
        return home.resolve("Desktop");
    }

    /** The shortcut's file name: the machine's name, which has no slash in VirtualBox, and .desktop. */
    public static String fileName(String name, int copy)
    {
        String base = name.replace('/', '-').strip();
        return (copy <= 1 ? base : base + " (" + copy + ")") + ".desktop";
    }

    /**
     * Where to write the shortcut in folder: name.desktop, or "name (N)" when
     * that file is another machine's shortcut or not one of these.
     * existing gives a file's text, or null when there is no such file.
     */
    public static Path target(Path folder, String name, String uuid, Function<Path, String> existing)
    {
        for (int copy = 1; ; copy++)
        {
            Path p = folder.resolve(fileName(name, copy));
            String text = existing.apply(p);
            if (text == null || isShortcutFor(text, uuid))
                return p;
        }
    }

    /** Whether text is a desktop entry that starts the machine with uuid. */
    static boolean isShortcutFor(String text, String uuid)
    {
        return text.lines().map(String::strip).anyMatch(l -> l.startsWith("Exec=")
                                                             && l.contains("--startvm " + quote(uuid)));
    }

    /** The desktop entry; runner is VirtualBoxVM's full path. */
    public static String entry(String name, String uuid, String runner)
    {
        return "[Desktop Entry]\n"
               + "Version=1.0\n"
               + "Type=Application\n"
               + "Name=" + value(name) + "\n"
               + "Comment=" + value("Starts the VirtualBox machine " + name) + "\n"
               + "Exec=" + value(quote(runner) + " --comment " + quote(name) + " --startvm " + quote(uuid)) + "\n"
               + "Icon=virtualbox-vbox\n"
               + "Terminal=false\n";
    }

    /**
     * One argument of Exec: in double quotes, with the characters the shell
     * would see escaped, and % doubled, which Exec keeps for its field codes.
     */
    static String quote(String argument)
    {
        StringBuilder b = new StringBuilder("\"");
        for (char c : argument.toCharArray())
        {
            if (c == '"' || c == '`' || c == '$' || c == '\\')
                b.append('\\');
            b.append(c == '%' ? "%%" : String.valueOf(c));
        }
        return b.append('"').toString();
    }

    /** A string value of a desktop entry: a backslash doubled, and line breaks and tabs escaped. */
    static String value(String s)
    {
        return s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    /** Whether this host can have such a shortcut: the X11 and Wayland desktops, not Windows or macOS. */
    public static boolean supported(String osName)
    {
        String os = osName.toLowerCase(java.util.Locale.ROOT);
        return !os.contains("win") && !os.contains("mac");
    }

    /** VirtualBoxVM in the VirtualBox folder, with its full path and no "..", if it can be run. */
    public static Path runner(Path vboxHome, Predicate<Path> executable)
    {
        Path p = vboxHome.resolve("VirtualBoxVM").toAbsolutePath().normalize();
        return executable.test(p) ? p : null;
    }
}
