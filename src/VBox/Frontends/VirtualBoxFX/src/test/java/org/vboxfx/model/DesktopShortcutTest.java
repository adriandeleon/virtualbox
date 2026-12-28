package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class DesktopShortcutTest
{
    private static final Path HOME = Path.of("/home/ada");

    @Test
    void desktopFolderFollowsUserDirs()
    {
        Path dirs = HOME.resolve(".config/user-dirs.dirs");
        List<String> lines = List.of("# written by xdg-user-dirs-update", "XDG_DESKTOP_DIR=\"$HOME/Schreibtisch\"",
                                     "XDG_DOWNLOAD_DIR=\"$HOME/Downloads\"");
        assertEquals(HOME.resolve("Schreibtisch"),
                     DesktopShortcut.desktopFolder(Map.of(), HOME, p -> p.equals(dirs) ? lines : null));
        /* XDG_CONFIG_HOME moves the file. */
        Path other = Path.of("/etc/ada/user-dirs.dirs");
        assertEquals(Path.of("/data/desk"),
                     DesktopShortcut.desktopFolder(Map.of("XDG_CONFIG_HOME", "/etc/ada"), HOME,
                                                   p -> p.equals(other) ? List.of("XDG_DESKTOP_DIR=\"/data/desk\"")
                                                                        : null));
        /* No file, or the home folder itself (XDG's "no desktop"): ~/Desktop, as QStandardPaths has it. */
        assertEquals(HOME.resolve("Desktop"), DesktopShortcut.desktopFolder(Map.of(), HOME, p -> null));
        assertEquals(HOME.resolve("Desktop"),
                     DesktopShortcut.desktopFolder(Map.of(), HOME, p -> List.of("XDG_DESKTOP_DIR=\"$HOME/\"")));
    }

    @Test
    void entryQuotesTheArguments()
    {
        String e = DesktopShortcut.entry("Win \"11\" $HOME 100%", "8a7e1c02-1111-4222-8333-944455556666",
                                         "/opt/VirtualBox/VirtualBoxVM");
        assertTrue(e.startsWith("[Desktop Entry]\n"));
        assertTrue(e.contains("\nName=Win \"11\" $HOME 100%\n"));
        assertTrue(e.contains("\nType=Application\n"));
        /* In Exec, the shell's characters are escaped, then the backslashes again for the string value. */
        assertTrue(e.contains("\nExec=\"/opt/VirtualBox/VirtualBoxVM\" --comment \"Win \\\\\"11\\\\\" \\\\$HOME "
                              + "100%%\" --startvm \"8a7e1c02-1111-4222-8333-944455556666\"\n"), e);
    }

    @Test
    void anotherMachinesShortcutIsNotOverwritten()
    {
        Path desk = HOME.resolve("Desktop");
        String uuid = "8a7e1c02-1111-4222-8333-944455556666";
        String mine = DesktopShortcut.entry("Lab", uuid, "/opt/VirtualBoxVM");
        String theirs = DesktopShortcut.entry("Lab", "00000000-1111-4222-8333-944455556666", "/opt/VirtualBoxVM");
        assertEquals(desk.resolve("Lab.desktop"), DesktopShortcut.target(desk, "Lab", uuid, p -> null));
        assertEquals(desk.resolve("Lab.desktop"), DesktopShortcut.target(desk, "Lab", uuid, p -> mine));
        assertEquals(desk.resolve("Lab (2).desktop"),
                     DesktopShortcut.target(desk, "Lab", uuid, p -> p.endsWith("Lab.desktop") ? theirs : null));
        /* A file that is not a shortcut at all is not ours either. */
        assertEquals(desk.resolve("Lab (2).desktop"),
                     DesktopShortcut.target(desk, "Lab", uuid, p -> p.endsWith("Lab.desktop") ? "notes" : null));
    }

    @Test
    void onlyOnTheUnixDesktops()
    {
        assertTrue(DesktopShortcut.supported("Linux"));
        assertTrue(DesktopShortcut.supported("FreeBSD"));
        assertFalse(DesktopShortcut.supported("Windows 11"));
        assertFalse(DesktopShortcut.supported("Mac OS X"));
    }
}
