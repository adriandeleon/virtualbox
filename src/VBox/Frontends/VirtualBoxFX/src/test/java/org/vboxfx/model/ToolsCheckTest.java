package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ToolsCheckTest
{
    @Test
    void newDisk()
    {
        assertTrue(ToolsCheck.newDisk("/vms/a.vdi", 2048, false).isEmpty());
        assertTrue(ToolsCheck.newDisk("/vms/a.VMDK", 4, false).isEmpty());
        assertEquals(List.of("Choose where to save the disk.", "The disk must be at least 4 MB."),
                     ToolsCheck.newDisk(" ", 0, false));
        assertEquals(List.of("The disk file needs a full path, starting with /."),
                     ToolsCheck.newDisk("a.vdi", 10, false));
        assertEquals(List.of("The file name must end in .vdi, .vmdk or .vhd; that sets the disk format."),
                     ToolsCheck.newDisk("/vms/a.qcow2", 10, false));
        assertEquals(List.of("A file with this name already exists."), ToolsCheck.newDisk("/vms/a.vdi", 10, true));
    }

    @Test
    void resizeOnlyGrows()
    {
        long mb = 1024L * 1024;
        assertTrue(ToolsCheck.resize(2048 * mb, 2049 * mb).isEmpty());
        assertEquals(List.of("A disk can only grow: choose more than 2048 MB."),
                     ToolsCheck.resize(2048 * mb, 2048 * mb));
        assertEquals(List.of("A disk can only grow: choose more than 3 MB."), ToolsCheck.resize(2 * mb + 1, mb));
    }

    @Test
    void natNetwork()
    {
        assertTrue(ToolsCheck.natNetwork("NatNetwork", "10.0.2.0/24", Set.of("Other")).isEmpty());
        assertEquals(List.of("Another NAT network is already called Other."),
                     ToolsCheck.natNetwork(" Other ", "10.0.2.0/24", Set.of("Other")));
        assertEquals(List.of("Use the network's first address: 10.0.2.0/24."),
                     ToolsCheck.natNetwork("n", "10.0.2.15/24", Set.of()));
        String format = "Write the prefix as an IPv4 network and size, such as 10.0.2.0/24 (the size from 8 to 30).";
        for (String bad : List.of("10.0.2.0", "10.0.2.0/31", "10.0.2.0/x", "10.0.256.0/24", "10.0.2/24", ""))
            assertEquals(List.of(format), ToolsCheck.natNetwork("n", bad, Set.of()), bad);
        assertEquals(List.of("Give the network a name.", format), ToolsCheck.natNetwork("", "", Set.of()));
    }

    @Test
    void hostOnly()
    {
        String ip = "192.168.56.1";
        String mask = "255.255.255.0";
        assertTrue(ToolsCheck.hostOnly(ip, mask, true, "192.168.56.100", "192.168.56.101", "192.168.56.254")
                             .isEmpty());
        assertTrue(ToolsCheck.hostOnly(ip, mask, false, "", "", "").isEmpty());
        assertEquals(List.of("The host's IPv4 address is not valid.", "The network mask is not valid, such as 255.255.255.0."),
                     ToolsCheck.hostOnly("192.168.56", "255.0.255.0", true, "", "", ""));
        assertEquals(List.of("The DHCP server and range must be in the host's network, 192.168.56.0."),
                     ToolsCheck.hostOnly(ip, mask, true, "192.168.57.100", "192.168.56.101", "192.168.56.254"));
        assertEquals(List.of("The lower address of the DHCP range must come before the upper one."),
                     ToolsCheck.hostOnly(ip, mask, true, "192.168.56.100", "192.168.56.200", "192.168.56.101"));
        assertEquals(List.of("The DHCP server's own address must be outside the range it hands out."),
                     ToolsCheck.hostOnly(ip, mask, true, "192.168.56.150", "192.168.56.101", "192.168.56.254"));
        assertEquals(List.of("The DHCP server needs an address of its own, not the host's."),
                     ToolsCheck.hostOnly(ip, mask, true, ip, "192.168.56.101", "192.168.56.254"));
    }

    @Test
    void copyNeedsANewFileInAKnownFormat()
    {
        assertTrue(ToolsCheck.copy("/vms/b.vmdk", "/vms/a.vdi", false).isEmpty());
        assertEquals("VMDK", ToolsCheck.formatFor("/vms/b.VMDK"));
        assertEquals("VDI", ToolsCheck.formatFor("/vms/b.vdi"));
        assertEquals(List.of("Choose another file: this is the disk being copied."),
                     ToolsCheck.copy("/vms/./a.vdi", "/vms/a.vdi", false));
        assertEquals(List.of("A file with this name already exists."), ToolsCheck.copy("/vms/b.vdi", "/vms/a.vdi", true));
    }

    @Test
    void moveKeepsTheExtensionAndNeedsAFolder()
    {
        assertTrue(ToolsCheck.move("/new/a.vdi", "/vms/a.vdi", false, true).isEmpty());
        assertEquals(List.of("Choose another location: the file is already there."),
                     ToolsCheck.move("/vms/a.vdi", "/vms/a.vdi", true, true));
        assertEquals(List.of("Keep the extension .vdi: moving does not convert the file."),
                     ToolsCheck.move("/vms/a.vmdk", "/vms/a.vdi", false, true));
        assertEquals(List.of("The folder does not exist."), ToolsCheck.move("/nope/a.vdi", "/vms/a.vdi", false, false));
        assertEquals(List.of("The new location needs a full path, starting with /."),
                     ToolsCheck.move("a.vdi", "/vms/a.vdi", false, true));
    }

    @Test
    void typeChangesFollowMain()
    {
        assertEquals("", ToolsCheck.typeProblem("HardDisk", "Immutable", 0, true, false, false));
        assertEquals("", ToolsCheck.typeProblem("HardDisk", "Writethrough", 1, false, false, false));
        assertEquals("", ToolsCheck.typeProblem("HardDisk", "Shareable", 1, false, true, false));
        assertTrue(ToolsCheck.typeProblem("HardDisk", "Immutable", 1, false, false, false).startsWith("Release"));
        assertTrue(ToolsCheck.typeProblem("HardDisk", "Shareable", 0, false, false, false).contains("pre-allocated"));
        assertTrue(ToolsCheck.typeProblem("HardDisk", "Writethrough", 1, true, false, false).contains("snapshot"));
        assertTrue(ToolsCheck.typeProblem("HardDisk", "Normal", 2, false, false, false).contains("2 machines"));
        assertTrue(ToolsCheck.typeProblem("HardDisk", "Normal", 0, false, false, true).contains("differencing"));
        assertTrue(ToolsCheck.typeProblem("HardDisk", "Readonly", 0, false, false, false).contains("cannot be"));
        assertEquals("", ToolsCheck.typeProblem("Floppy", "Readonly", 1, false, false, false));
        assertEquals(List.of("Readonly"), ToolsCheck.mediumTypes("DVD"));
        assertTrue(ToolsCheck.canCompact("VDI"));
        assertTrue(ToolsCheck.canCompact("VHD"));
        assertTrue(!ToolsCheck.canCompact("VMDK"));
    }
}
