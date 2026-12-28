package org.vboxfx.model;

import java.util.List;
import java.util.Locale;

/**
 * What the manager does with a file it is given on the command line or by a
 * file manager, by the file's extension, as the Qt manager decides it
 * (UIVirtualBoxManager::sltHandleOpenUrlCall, UIDefs::VBoxFileExts and the like).
 */
public enum FileKind
{
    /** A machine's settings file: started or shown when registered, else added. */
    MACHINE("vbox", "xml"),
    /** An appliance to import. */
    APPLIANCE("ova", "ovf"),
    /** An extension pack to install. */
    EXTENSION_PACK("vbox-extpack"),
    /** An installer image for a new machine. */
    ISO("iso"),
    /** Nothing the manager opens. */
    OTHER;

    private final List<String> extensions;

    FileKind(String... extensions)
    {
        this.extensions = List.of(extensions);
    }

    public static FileKind of(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);
        for (FileKind kind : values())
            if (kind.extensions.stream().anyMatch(e -> lower.endsWith("." + e)))
                return kind;
        return OTHER;
    }
}
