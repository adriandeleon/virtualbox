package org.vboxfx.model;

import java.util.List;

/** How to show a folder in the host's file manager. */
public final class FolderCommand
{
    private FolderCommand() {}

    /**
     * The command that shows where file is. Windows and macOS can select the
     * file; elsewhere its folder opens, as in the Qt manager.
     *
     * @param os the os.name system property
     */
    public static List<String> forFile(String os, String file)
    {
        if (os.startsWith("Windows"))
            return List.of("explorer.exe", "/select,", file);
        if (os.startsWith("Mac"))
            return List.of("open", "-R", file);
        int slash = file.lastIndexOf('/');
        return List.of("xdg-open", slash > 0 ? file.substring(0, slash) : "/");
    }

    /** Whether the command's exit code says if it worked; Explorer's is 1 even then. */
    public static boolean hasExitCode(String os)
    {
        return !os.startsWith("Windows");
    }
}
