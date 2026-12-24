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

    @Test
    void exportNames()
    {
        assertTrue(ApplianceCheck.exportNames(List.of("Web", "Db")).isEmpty());
        assertEquals(List.of("Each machine needs a name in the appliance (Appliance details)."),
                     ApplianceCheck.exportNames(List.of("Web", " ")));
        assertEquals(List.of("Two machines would be called Web in the appliance; give each its own name."),
                     ApplianceCheck.exportNames(List.of("Web", "Web ")));
    }

    @Test
    void targetPathFollowsTheConversionToVdi()
    {
        assertEquals("/vms/a/disk1.vmdk", ApplianceCheck.targetPath(" /vms/a/disk1.vmdk ", false));
        assertEquals("/vms/a/disk1.vdi", ApplianceCheck.targetPath("/vms/a/disk1.vmdk", true));
        /* Raw images keep their format (and name). */
        assertEquals("/vms/a/tools.iso", ApplianceCheck.targetPath("/vms/a/tools.iso", true));
        assertEquals("/vms/a/boot.IMG", ApplianceCheck.targetPath("/vms/a/boot.IMG", true));
        assertEquals("/vms/a.d/disk", ApplianceCheck.targetPath("/vms/a.d/disk", true));
        /* Main gives disks as file names, which it reads from the new machine's folder. */
        assertEquals("/vms/Servers/Db 1/Db-disk002.vdi",
                     ApplianceCheck.targetPath("/vms/Servers/Db 1", "Db-disk002.vmdk", true));
        assertEquals("/other/d.vmdk", ApplianceCheck.targetPath("/vms/Web", "/other/d.vmdk", false));
    }

    @Test
    void machineFolder()
    {
        assertEquals("/vms/Web", ApplianceCheck.machineFolder("/vms", "/", "Web"));
        assertEquals("/vms/Servers/Db 1", ApplianceCheck.machineFolder(" /vms ", "/Servers", " Db 1"));
    }

    @Test
    void disks()
    {
        ApplianceCheck.Disk fine = new ApplianceCheck.Disk("Disk 1", "/vms/a/d1.vmdk", "/vms/a/d1.vdi", false, 3, 0,
                                                           30, false);
        assertTrue(ApplianceCheck.disks("The machine", List.of(fine), Set.of()).isEmpty());
        assertEquals(List.of("The machine: Disk 1 needs a file to be written to."),
                     ApplianceCheck.disks("The machine", List.of(disk(" ", false, 0, false)), Set.of()));
        assertEquals(List.of("The machine: Disk 1 needs a file name with an extension, such as .vmdk or .vdi."),
                     ApplianceCheck.disks("The machine", List.of(disk("/vms/a/d1", false, 0, false)), Set.of()));
        assertEquals(List.of("The machine: Disk 1: /vms/a/d1.vdi already exists; choose another file."),
                     ApplianceCheck.disks("The machine", List.of(disk("/vms/a/d1.vmdk", true, 0, false)), Set.of()));
        assertEquals(List.of("The machine: Disk 1: another disk is also written to /vms/a/d1.vdi."),
                     ApplianceCheck.disks("The machine", List.of(fine), Set.of("/vms/a/d1.vdi")));
        /* A port out of range matters only once the disk is moved: Main checks it then. */
        assertTrue(ApplianceCheck.disks("The machine", List.of(disk("/vms/a/d1.vmdk", false, 31, false)),
                                        Set.of()).isEmpty());
        assertEquals(List.of("The machine: Disk 1: this controller has ports 0 to 29 only."),
                     ApplianceCheck.disks("The machine", List.of(disk("/vms/a/d1.vmdk", false, 30, true)), Set.of()));
        ApplianceCheck.Disk second = new ApplianceCheck.Disk("Disk 2", "/vms/a/d2.vmdk", "/vms/a/d2.vdi", false, 3, 1,
                                                             30, true);
        ApplianceCheck.Disk moved = new ApplianceCheck.Disk("Disk 1", "/vms/a/d1.vmdk", "/vms/a/d1.vdi", false, 3, 1,
                                                            30, true);
        assertEquals(List.of("The machine: Disk 2: another disk is already on this controller and port."),
                     ApplianceCheck.disks("The machine", List.of(moved, second), Set.of()));
    }

    private static ApplianceCheck.Disk disk(String path, boolean exists, long port, boolean moved)
    {
        return new ApplianceCheck.Disk("Disk 1", path, ApplianceCheck.targetPath(path, true), exists, 3, port, 30,
                                       moved);
    }

    @Test
    void primaryGroup()
    {
        assertTrue(ApplianceCheck.primaryGroup("The machine", "/", Set.of()).isEmpty());
        assertTrue(ApplianceCheck.primaryGroup("The machine", "/Servers/Web", Set.of("Web")).isEmpty());
        assertEquals(List.of("The machine: the group must start with / and not end with one, such as /Servers/Web."),
                     ApplianceCheck.primaryGroup("The machine", "Servers", Set.of()));
        assertEquals(List.of("The machine: the group must start with / and not end with one, such as /Servers/Web."),
                     ApplianceCheck.primaryGroup("The machine", "/Servers/", Set.of()));
        assertEquals(List.of("The machine: Enter a name for the group."),
                     ApplianceCheck.primaryGroup("The machine", "/Servers//Web", Set.of()));
        /* A group above the last cannot be named after a machine (Main's i_validateMachineGroup). */
        assertEquals(List.of("The machine: There is a machine called Web; a group cannot have the same name."),
                     ApplianceCheck.primaryGroup("The machine", "/Web/Db", Set.of("Web")));
        assertEquals(List.of("The machine: A group name cannot contain \"*\". Use letters, digits, spaces, ( ) - . "
                             + "and _."),
                     ApplianceCheck.primaryGroup("The machine", "/Ser*vers", Set.of()));
    }
}
