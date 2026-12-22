package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.vboxfx.api.MachineSettings.PortForward;
import org.vboxfx.api.NatNetworkInfo.Loopback;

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
    @Test
    void copies()
    {
        long mb = 1024L * 1024;
        assertTrue(ToolsCheck.canSplit("/vms/a.VMDK"));
        assertTrue(!ToolsCheck.canSplit("/vms/a.vdi"));
        assertTrue(ToolsCheck.copySize(2048 * mb, 0).isEmpty());
        assertTrue(ToolsCheck.copySize(2048 * mb, 3072 * mb).isEmpty());
        assertEquals(List.of("A copy can only be bigger: choose more than 2048 MB."),
                     ToolsCheck.copySize(2048 * mb, 2048 * mb));
        assertTrue(ToolsCheck.copyImage("/isos/b.iso", "/isos/a.iso", false, "DVD").isEmpty());
        assertTrue(ToolsCheck.copyImage("/f/b.IMG", "/f/a.img", false, "Floppy").isEmpty());
        assertEquals(List.of("The file name must end in .iso or .cdr."),
                     ToolsCheck.copyImage("/isos/b.vdi", "/isos/a.iso", false, "DVD"));
        assertEquals(List.of("The file name must end in .img, .ima, .dsk, .flp or .vfd."),
                     ToolsCheck.copyImage("/f/b.iso", "/f/a.img", false, "Floppy"));
        assertEquals(List.of("Choose another file: this is the image being copied."),
                     ToolsCheck.copyImage("/isos/./a.iso", "/isos/a.iso", true, "DVD"));
        assertEquals(List.of("A file with this name already exists."),
                     ToolsCheck.copyImage("/isos/b.iso", "/isos/a.iso", true, "DVD"));
        assertEquals(List.of("The copy needs a full path, starting with /."),
                     ToolsCheck.copyImage("b.iso", "/isos/a.iso", false, "DVD"));
    }

    @Test
    void natIPv6Prefix()
    {
        assertTrue(ToolsCheck.natIPv6Prefix("").isEmpty());
        assertTrue(ToolsCheck.natIPv6Prefix("fd17:625c:f037:2::/64").isEmpty());
        assertTrue(ToolsCheck.natIPv6Prefix(" 2001:db8:1:2:: ").isEmpty());
        assertEquals(List.of("Write the IPv6 prefix as a /64 network, such as fd17:625c:f037:2::/64."),
                     ToolsCheck.natIPv6Prefix("fd17::/48"));
        assertEquals(List.of("Write the IPv6 prefix as a /64 network, such as fd17:625c:f037:2::/64."),
                     ToolsCheck.natIPv6Prefix("10.0.2.0/24"));
        assertEquals(List.of("The IPv6 prefix must be a unicast one: global (2000::/3) or local (fc00::/7)."),
                     ToolsCheck.natIPv6Prefix("fe80::/64"));
        assertEquals(List.of("The last 64 bits of the IPv6 prefix must be zero, such as fd17:625c:f037:2::/64."),
                     ToolsCheck.natIPv6Prefix("fd17:625c:f037:2::1/64"));
    }

    @Test
    void natRules()
    {
        PortForward ssh = new PortForward("ssh", "TCP", "", 2222, "10.0.2.15", 22);
        assertTrue(ToolsCheck.natRules(List.of(ssh), false, "10.0.2.0/24").isEmpty());
        assertEquals(List.of("IPv4 rule \"web\": give the guest's IPv4 address on this network."),
                     ToolsCheck.natRules(List.of(new PortForward("web", "TCP", "", 80, "", 80)), false,
                                         "10.0.2.0/24"));
        assertEquals(List.of("IPv4 rule \"web\": the guest IP must be in the network, 10.0.2.0/24."),
                     ToolsCheck.natRules(List.of(new PortForward("web", "TCP", "", 80, "10.0.3.5", 80)), false,
                                         "10.0.2.0/24"));
        assertEquals(List.of("IPv4 rule \"web\": the host IP must be empty or an IPv4 address.",
                             "IPv4 rule \"web\": the guest IP must be an IPv4 address."),
                     ToolsCheck.natRules(List.of(new PortForward("web", "TCP", "::1", 80, "fd17::5", 80)), false,
                                         "10.0.2.0/24"));
        assertEquals(List.of("Two IPv4 rules are called \"ssh\".",
                             "IPv4 rule \"ssh\": another rule already forwards TCP host port 2222."),
                     ToolsCheck.natRules(List.of(ssh, ssh), false, "10.0.2.0/24"));
        assertTrue(ToolsCheck.natRules(List.of(new PortForward("v6", "UDP", "::1", 53, "fd17:625c:f037:2::5", 53)),
                                       true, "10.0.2.0/24").isEmpty());
        assertEquals(List.of("IPv6 rule \"v6\": ports go from 1 to 65535.",
                             "IPv6 rule \"v6\": the guest IP must be an IPv6 address."),
                     ToolsCheck.natRules(List.of(new PortForward("v6", "TCP", "", 0, "10.0.2.15", 22)), true,
                                         "bad"));
    }

    @Test
    void loopbackMappings()
    {
        String cidr = "10.0.2.0/24";
        assertEquals(List.of(), ToolsCheck.natLoopbacks(List.of(new Loopback("127.0.0.1", 2),
                                                                new Loopback("127.0.1.1", 4)), cidr));
        assertEquals("10.0.2.2", ToolsCheck.natAddress(cidr, 2));
        assertEquals("10.0.2.254", ToolsCheck.natAddress(cidr, 254));
        assertEquals("", ToolsCheck.natAddress("10.0.2.0", 2));
        List<String> p = ToolsCheck.natLoopbacks(List.of(new Loopback("10.0.0.1", 4),
                                                         new Loopback("127.0.0.2", 1),
                                                         new Loopback("127.0.0.3", 3),
                                                         new Loopback("127.0.0.4", 255),
                                                         new Loopback("127.0.0.5", 5),
                                                         new Loopback("127.0.0.5", 6),
                                                         new Loopback("127.0.0.7", 6)), cidr);
        assertEquals(List.of("Loopback 10.0.0.1: the host address must be a loopback one, such as 127.0.0.1 or "
                             + "127.0.1.1.",
                             "Loopback 127.0.0.2: offset 1 is the network's gateway; use 2 or 4 and up.",
                             "Loopback 127.0.0.3: offset 3 is the network's DNS address; use 2 or 4 and up.",
                             "Loopback 127.0.0.4: the offset must give an address inside the network, from 2 to 254.",
                             "Two loopback mappings are for 127.0.0.5.",
                             "Two loopback mappings use offset 6."), p);
        /* Main's own form of a mapping. */
        assertEquals(new Loopback("127.0.1.1", 4), Loopback.parse("127.0.1.1=4"));
        assertEquals(null, Loopback.parse("127.0.1.1"));
    }
}
