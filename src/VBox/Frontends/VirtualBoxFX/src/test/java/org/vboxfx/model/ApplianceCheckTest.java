package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ApplianceCheckTest
{
    @Test
    void machineName()
    {
        assertTrue(ApplianceCheck.machineName("Debian Clone", Set.of("Debian")).isEmpty());
        assertEquals(List.of("Give the machine a name."), ApplianceCheck.machineName("  ", Set.of()));
        assertEquals(List.of("A machine name cannot contain / or \\."), ApplianceCheck.machineName("a/b", Set.of()));
        assertEquals(List.of("Another machine is already called Debian."),
                     ApplianceCheck.machineName(" Debian ", Set.of("Debian")));
    }

    @Test
    void export()
    {
        assertTrue(ApplianceCheck.export("/tmp/a.ova", 1, false).isEmpty());
        assertTrue(ApplianceCheck.export("/tmp/a.OVF", 2, false).isEmpty());
        assertEquals(List.of("Choose at least one machine to export.", "Choose where to save the appliance."),
                     ApplianceCheck.export("", 0, false));
        assertEquals(List.of("The file needs a full path, starting with /."), ApplianceCheck.export("a.ova", 1, false));
        assertEquals(List.of("The file name must end in .ova (one file) or .ovf (disks in separate files)."),
                     ApplianceCheck.export("/tmp/a.zip", 1, false));
        assertEquals(List.of("A file with this name already exists; choose another name."),
                     ApplianceCheck.export("/tmp/a.ova", 1, true));
    }

    @Test
    void importedMachine()
    {
        assertTrue(ApplianceCheck.importedMachine("Machine 1", "Web", Set.of("Db"), 1024, 2).isEmpty());
        assertEquals(List.of("Machine 1: Another machine is already called Db.",
                             "Machine 1: memory must be at least 4 MB.",
                             "Machine 1: it needs at least one processor."),
                     ApplianceCheck.importedMachine("Machine 1", "Db", Set.of("Db"), 0, -1));
    }

    @Test
    void duplicates()
    {
        assertEquals(Set.of("a"), ApplianceCheck.duplicates(List.of("a", "b", " a")));
        assertTrue(ApplianceCheck.duplicates(List.of("a", "b")).isEmpty());
    }
}
