package org.vboxfx.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InstallLogFilesTest
{
    @Test
    void findsTheInstallerAndSetupLogsInOrder(@TempDir Path dir) throws IOException
    {
        for (String f : List.of("vbox-setup.log.2", "vbox-install.log", "vbox-setup.log", "vbox-setup.log.10",
                                "vbox-setup.log.bak", "syslog", "vboxadd-setup.log"))
            Files.writeString(dir.resolve(f), "x");
        Files.createDirectory(dir.resolve("vbox-setup.log.1"));
        List<String> names = VBoxClient.installLogFiles(dir.toFile()).stream().map(LogFile::name).toList();
        assertEquals(List.of("vbox-setup.log", "vbox-setup.log.2", "vbox-setup.log.10", "vbox-install.log"), names);
    }

    @Test
    void anEmptyOrMissingFolderHasNone(@TempDir Path dir)
    {
        assertTrue(VBoxClient.installLogFiles(dir.toFile()).isEmpty());
        assertTrue(VBoxClient.installLogFiles(dir.resolve("gone").toFile()).isEmpty());
    }
}
