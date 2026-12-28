package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.MachineSettings.Adapter;
import org.vboxfx.api.MachineSettings.Attachment;
import org.vboxfx.api.MachineSettings.Controller;
import org.vboxfx.api.SettingsOptions;

class SettingsCheckTest
{
    static final SettingsOptions OPTIONS = optionsFor(SettingsOptions.Access.FULL);

    static SettingsOptions optionsFor(SettingsOptions.Access access)
    {
        return new SettingsOptions(
                access, "", "x86", 4, 16384, 16384, 1, 8, 8, 64,
                Map.of("VMSVGA", new SettingsOptions.VramRange(2, 256, 256),
                       "VBoxVGA", new SettingsOptions.VramRange(1, 256, 256)),
                List.of("VMSVGA"), List.of("BIOS", "EFI"), List.of("Null", "Floppy", "DVD", "HardDisk", "Network"), 4,
                List.of("None", "v2_0"), List.of("VBoxVGA", "VMSVGA"), List.of("AC97", "HDA"), List.of("I82540EM"), 4,
                List.of("None", "OHCI"), Map.of(), List.of("eth0"), List.of(), List.of(), List.of(), List.of(), "/vm",
                List.of("Disabled", "Bidirectional"), List.of("Disabled", "Bidirectional"), 4,
                List.of("Disconnected", "HostPipe", "HostDevice", "RawFile", "TCP"), List.of("Null", "External", "Guest"),
                "", List.of("Video", "Audio"), List.of(), List.of("PIIX3", "ICH9"), List.of("PS2Mouse", "USBTablet"),
                List.of("None", "Default", "KVM"), List.of("Default", "HwVirt", "NativeApi"), true, true, true,
                List.of("Default", "Null", "Pulse"));
    }

    static MachineSettings valid()
    {
        return new MachineSettings(
                new MachineSettings.General("vm", "Debian_64", ""),
                new MachineSettings.SystemSettings(1024, 1, "BIOS", List.of("DVD", "HardDisk", "Null", "Null"),
                                                   "None", true),
                new MachineSettings.Display(16, 1, "VMSVGA", false),
                List.of(new Controller("SATA", "SATA", "IntelAhci", 1,
                                       List.of(new Attachment(0, 0, "HardDisk", "/vm/a.vdi", "a.vdi")))),
                new MachineSettings.Audio(true, "HDA", false, true),
                List.of(new Adapter(0, true, "NAT", "", "I82540EM", "080027AABBCC", true),
                        new Adapter(1, false, "Null", "", "I82540EM", "", true)),
                "None",
                List.of(new MachineSettings.SharedFolder("share", "/home/me/share", true, true, "")));
    }

    @Test
    void validSettingsHaveNoProblems()
    {
        assertEquals(List.of(), SettingsCheck.problems(valid(), OPTIONS, Set.of("other")));
    }

    @Test
    void reportsEachPageInWords()
    {
        MachineSettings v = valid();
        MachineSettings bad = new MachineSettings(
                new MachineSettings.General("Other", "Debian_64", ""),
                new MachineSettings.SystemSettings(2, 9, "BIOS", List.of("DVD", "DVD", "Null", "Null"), "None", true),
                new MachineSettings.Display(512, 0, "VBoxVGA", true),
                List.of(new Controller("SATA", "SATA", "IntelAhci", 2,
                                       List.of(new Attachment(0, 0, "HardDisk", "/vm/a.vdi", "a.vdi"),
                                               new Attachment(1, 0, "HardDisk", "/vm/a.vdi", "a.vdi")))),
                v.audio(),
                List.of(new Adapter(0, true, "Bridged", "", "I82540EM", "010027AABBCC", true),
                        new Adapter(1, true, "Internal", " ", "I82540EM", "08:00:27", true)),
                "None",
                List.of(new MachineSettings.SharedFolder("s", "relative/path", true, true, ""),
                        new MachineSettings.SharedFolder("S", "/abs", true, true, "")));
        List<String> problems = SettingsCheck.problems(bad, OPTIONS, Set.of("other"));
        assertEquals(List.of(
                "General: another machine is already called \"Other\".",
                "System: memory must be between 4 and 16384 MB.",
                "System: the number of processors must be between 1 and 8.",
                "System: each device can appear only once in the boot order.",
                "Display: video memory must be between 1 and 256 MB.",
                "Display: the number of monitors must be between 1 and 64.",
                "Display: the VBoxVGA controller does not support 3D acceleration.",
                "Storage: a.vdi is attached more than once.",
                "Network, Adapter 1: choose a host interface to bridge to.",
                "Network, Adapter 1: the MAC address cannot be a multicast address (its first byte must be even).",
                "Network, Adapter 2: name the internal network.",
                "Network, Adapter 2: the MAC address must be 12 hexadecimal digits.",
                "Shared Folders: \"s\" needs a full path on the host.",
                "Shared Folders: two folders are called \"S\"."), problems);
    }

    @Test
    void disabledAdaptersAreNotChecked()
    {
        MachineSettings v = valid();
        assertTrue(v.network().get(1).mac().isEmpty());
        assertEquals(List.of(), SettingsCheck.problems(v, OPTIONS, Set.of()));
    }

    @Test
    void nameRules()
    {
        MachineSettings v = valid();
        for (String[] c : new String[][] { { " ", "General: the name cannot be empty." },
                                           { "a/b", "General: the name cannot contain / or \\." } })
        {
            MachineSettings s = new MachineSettings(new MachineSettings.General(c[0], "Debian_64", ""), v.system(),
                                                    v.display(), v.storage(), v.audio(), v.network(),
                                                    v.usbController(), v.sharedFolders());
            assertEquals(List.of(c[1]), SettingsCheck.problems(s, OPTIONS, Set.of()));
        }
    }

    /** valid() with an empty optical drive on IDE, as a running machine would have. */
    private static MachineSettings withDrive(MachineSettings v, String iso, boolean liveCd)
    {
        List<Controller> storage = List.of(v.storage().get(0),
                                           new Controller("IDE", "IDE", "PIIX4", 2,
                                                          List.of(new Attachment(1, 0, "DVD", iso,
                                                                                 iso.isEmpty() ? "" : "d.iso",
                                                                                 false, false, liveCd, 0))));
        return new MachineSettings(v.general(), v.system(), v.display(), storage, v.audio(), v.network(),
                                   v.usbController(), v.sharedFolders());
    }

    private static MachineSettings with(MachineSettings v, MachineSettings.General g, MachineSettings.Audio a,
                                        List<Adapter> n, List<MachineSettings.SharedFolder> f)
    {
        return new MachineSettings(g, v.system(), v.display(), v.storage(), a, n, v.usbController(), f);
    }

    @Test
    void aRunningMachineTakesWhatMainChangesWhileItRuns()
    {
        MachineSettings before = withDrive(valid(), "", false);
        MachineSettings live = with(withDrive(valid(), "/iso/d.iso", true),
                                    new MachineSettings.General("vm", "Debian_64", "notes", "Bidirectional",
                                                                "HostToGuest"),
                                    new MachineSettings.Audio(true, "HDA", true, false),
                                    List.of(new Adapter(0, true, "Internal", "lab", "I82540EM", "080027AABBCC", false),
                                            before.network().get(1)),
                                    List.of(new MachineSettings.SharedFolder("share", "/home/me/share", true, true,
                                                                             ""),
                                            new MachineSettings.SharedFolder("tmp", "/tmp", false, true, "", true)));
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, live, SettingsOptions.Access.RUNNING, Map.of()));

        MachineSettings v = valid();
        MachineSettings offline = new MachineSettings(
                new MachineSettings.General("renamed", "Debian_64", ""),
                new MachineSettings.SystemSettings(2048, 1, "BIOS", v.system().bootOrder(), "None", true),
                v.display(),
                List.of(new Controller("SATA", "SATA", "IntelAhci", 1,
                                       List.of(new Attachment(0, 0, "HardDisk", "/vm/b.vdi", "b.vdi")))),
                new MachineSettings.Audio(true, "AC97", false, true),
                List.of(new Adapter(0, true, "NAT", "", "I82540EM", "080027AABBCD", true), v.network().get(1)),
                "OHCI", v.sharedFolders());
        assertEquals(List.of(
                "General: the name can be changed only while the machine is powered off or saved.",
                "System: these settings can be changed only while the machine is powered off.",
                "Storage: controllers, and disks and drives that are not hot-pluggable, can be changed only while "
                + "the machine is powered off.",
                "Audio: turning audio on or off and the controller can be changed only while the machine is "
                + "powered off.",
                "Network: adapter 1's on/off, type and MAC address can be changed only while the machine is "
                + "powered off.",
                "USB: the controller can be changed only while the machine is powered off."),
                     SettingsCheck.lockedChanges(v, offline, SettingsOptions.Access.RUNNING, Map.of()));
    }

    @Test
    void aSavedMachineTakesItsNameButNotMediaOrFolders()
    {
        MachineSettings before = withDrive(valid(), "", false);
        MachineSettings renamed = with(before, new MachineSettings.General("renamed", "Debian_64", "notes"),
                                       before.audio(), before.network(), before.sharedFolders());
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, renamed, SettingsOptions.Access.SAVED, Map.of()));

        MachineSettings disc = withDrive(valid(), "/iso/d.iso", false);
        MachineSettings shared = with(disc, new MachineSettings.General("vm", "Debian_64", "", "Bidirectional",
                                                                        "Disabled"),
                                      before.audio(), before.network(), List.of());
        assertEquals(List.of(
                "General: shared clipboard and drag and drop can be changed only while the machine is powered off "
                + "or running.",
                "Storage: discs and floppies can be changed only while the machine is powered off or running.",
                "Shared Folders: these can be changed only while the machine is powered off or running."),
                     SettingsCheck.lockedChanges(before, shared, SettingsOptions.Access.SAVED, Map.of()));
    }

    private static MachineSettings extras(MachineSettings v, List<MachineSettings.UsbFilter> filters,
                                          List<MachineSettings.SerialPort> serial,
                                          MachineSettings.RemoteDisplay remote, MachineSettings.Recording recording)
    {
        return new MachineSettings(v.general(), v.system(), v.display(), v.storage(), v.audio(), v.network(),
                                   v.usbController(), v.sharedFolders(), filters, serial, remote, recording);
    }

    private static final MachineSettings.UsbFilter ANY_FILTER =
            new MachineSettings.UsbFilter("Mouse", true, "046d", "0x0-0xff|0xc52b", "int:0100", "", "", "", "0x0002",
                                          "");

    private static final List<MachineSettings.SerialPort> PORTS_OFF =
            List.of(new MachineSettings.SerialPort(0, false, 4, 0x3F8, "Disconnected", false, ""),
                    new MachineSettings.SerialPort(1, false, 3, 0x2F8, "Disconnected", false, ""));

    @Test
    void checksFiltersPortsRemoteDisplayAndRecording()
    {
        MachineSettings v = valid();
        MachineSettings good = extras(v, List.of(ANY_FILTER),
                                      List.of(new MachineSettings.SerialPort(0, true, 4, 0x3F8, "RawFile", true,
                                                                             "/tmp/com1.log"),
                                              new MachineSettings.SerialPort(1, true, 3, 0x2F8, "TCP", true, "2023")),
                                      new MachineSettings.RemoteDisplay(true, "5000-5010,5050", "Null", 5000, false),
                                      new MachineSettings.Recording(true, true, false, "/vm/vm.webm", 1024, 768, 25,
                                                                    512, List.of(true)));
        assertEquals(List.of(), SettingsCheck.problems(good, OPTIONS, Set.of()));

        MachineSettings bad = extras(v, List.of(new MachineSettings.UsbFilter("", true, "10000", "0-ff", "", "",
                                                                              "", "", "1-2-3", "")),
                                     List.of(new MachineSettings.SerialPort(0, true, 4, 0x3F8, "HostPipe", true, ""),
                                             new MachineSettings.SerialPort(1, true, 4, 0x3F8, "Disconnected", true,
                                                                            ""),
                                             new MachineSettings.SerialPort(2, true, 300, -1, "Disconnected", true,
                                                                            "")),
                                     new MachineSettings.RemoteDisplay(true, "70000", "Null", 5000, false),
                                     new MachineSettings.Recording(true, false, false, "vm.webm", 8, 768, 60, 512,
                                                                   List.of(false)));
        assertEquals(List.of(
                "USB: every filter needs a name.",
                "USB, an unnamed filter: the vendor ID must be one hexadecimal number up to FFFF (such as 046D), "
                + "or ranges such as 0x10-0x1F joined by |.",
                "USB, an unnamed filter: the product ID must be one hexadecimal number up to FFFF (such as 046D), "
                + "or ranges such as 0x10-0x1F joined by |.",
                "USB, an unnamed filter: the port must be one hexadecimal number up to FFFF (such as 046D), "
                + "or ranges such as 0x10-0x1F joined by |.",
                "Serial Ports, Port 1: give the path on the host.",
                "Serial Ports, Port 2: another port has the same IRQ and I/O port.",
                "Serial Ports, Port 3: the IRQ must be between 0 and 255.",
                "Serial Ports, Port 3: the I/O port must be between 0x0 and 0xFFFF.",
                "Display, Remote Display: port numbers go up to 65535.",
                "Display, Recording: record video, audio or both.",
                "Display, Recording: choose at least one screen to record.",
                "Display, Recording: the file needs a full path."),
                     SettingsCheck.problems(bad, OPTIONS, Set.of()));

        /* Turned off, what they hold is not checked (as in the Qt GUI). */
        MachineSettings off = extras(v, List.of(), PORTS_OFF,
                                     new MachineSettings.RemoteDisplay(false, "", "Null", 5000, false),
                                     new MachineSettings.Recording(false, false, false, "", 0, 0, 0, 0, List.of()));
        assertEquals(List.of(), SettingsCheck.problems(off, OPTIONS, Set.of()));
    }

    private static Adapter natWith(MachineSettings.PortForward... rules)
    {
        return new Adapter(0, true, "NAT", "", "I82540EM", "080027AABBCC", true, "Deny", List.of(rules));
    }

    @Test
    void checksPortForwardingRules()
    {
        assertEquals(List.of(), SettingsCheck.portForwardProblems(natWith(
                new MachineSettings.PortForward("ssh", "TCP", "", 2222, "", 22),
                new MachineSettings.PortForward("dns", "UDP", "", 2222, "10.0.2.15", 53),
                new MachineSettings.PortForward("web", "TCP", "127.0.0.1", 2222, "", 80),
                new MachineSettings.PortForward("v6", "TCP", "::1", 8080, "fe80::1", 80))));
        assertEquals(List.of(
                "Network, Adapter 1: every port-forwarding rule needs a name.",
                "Network, Adapter 1, an unnamed rule: ports go from 1 to 65535.",
                "Network, Adapter 1, rule \"a,b\": a name cannot contain a comma.",
                "Network, Adapter 1, rule \"a,b\": the host IP must be empty or an IPv4 or IPv6 address.",
                "Network, Adapter 1, rule \"a,b\": the guest IP must be empty or an IPv4 or IPv6 address.",
                "Network, Adapter 1: two rules are called \"ssh\".",
                "Network, Adapter 1, rule \"ssh\": another rule already forwards TCP host port 2222."),
                     SettingsCheck.portForwardProblems(natWith(
                             new MachineSettings.PortForward(" ", "TCP", "", 0, "", 22),
                             new MachineSettings.PortForward("a,b", "TCP", "localhost", 1, "10.0.2.256", 1),
                             new MachineSettings.PortForward("ssh", "TCP", "", 2222, "", 22),
                             new MachineSettings.PortForward("ssh", "TCP", "", 2222, "", 23))));
        for (String ok : List.of("", "0.0.0.0", "192.168.1.10", "::", "::1", "2001:db8::2:1", "::ffff:10.0.0.1"))
            assertTrue(SettingsCheck.ipOk(ok), ok);
        for (String bad : List.of("1.2.3", "1.2.3.4.5", "01.2.3.4", "host", "[::1]", "fe80::1%eth0", "1:2:3"))
            assertTrue(!SettingsCheck.ipOk(bad), bad);
    }

    @Test
    void rulesAndPromiscuousModeChangeInAnyState()
    {
        MachineSettings v = valid();
        List<Adapter> nics = List.of(new Adapter(0, true, "NAT", "", "I82540EM", "080027AABBCC", true, "Deny",
                                                 List.of(new MachineSettings.PortForward("ssh", "TCP", "", 2222, "",
                                                                                         22))),
                                     new Adapter(1, false, "Null", "", "I82540EM", "", true, "AllowAll",
                                                 List.of()));
        MachineSettings changed = with(v, v.general(), v.audio(), nics, v.sharedFolders());
        for (SettingsOptions.Access a : List.of(SettingsOptions.Access.RUNNING, SettingsOptions.Access.SAVED))
            assertEquals(List.of(), SettingsCheck.lockedChanges(v, changed, a, Map.of()));
    }

    private static MachineSettings withSystem(MachineSettings v, MachineSettings.SystemSettings sys, String usb)
    {
        return new MachineSettings(v.general(), sys, v.display(), v.storage(), v.audio(), v.network(), usb,
                                   v.sharedFolders(), v.usbFilters(), v.serialPorts(), v.remoteDisplay(),
                                   v.recording());
    }

    private static MachineSettings.SystemSettings sys(long cpus, String chipset, String pointing, boolean ioApic,
                                                      long cap, boolean nested, boolean nestedPaging)
    {
        return new MachineSettings.SystemSettings(1024, cpus, "BIOS", List.of("DVD", "HardDisk", "Null", "Null"),
                                                  "None", true, chipset, pointing, ioApic, false, cap, true, nested,
                                                  "Default", nestedPaging, "Default");
    }

    @Test
    void checksProcessorAndMotherboard()
    {
        MachineSettings v = valid();
        assertEquals(List.of(), SettingsCheck.problems(
                withSystem(v, sys(4, "ICH9", "USBTablet", true, 50, true, true), "OHCI"), OPTIONS, Set.of()));
        assertEquals(List.of(
                "System: more than one processor needs the I/O APIC.",
                "System: the ICH9 chipset needs the I/O APIC.",
                "System: nested VT-x/AMD-V needs nested paging (Acceleration).",
                "System: a USB pointing device needs a USB controller (USB page).",
                "System: the execution cap must be between 1 and 100%."),
                     SettingsCheck.problems(withSystem(v, sys(2, "ICH9", "USBTablet", false, 0, true, false), "None"),
                                            OPTIONS, Set.of()));
    }

    @Test
    void onlyTheExecutionCapChangesWhileRunning()
    {
        MachineSettings v = withSystem(valid(), sys(1, "PIIX3", "PS2Mouse", true, 100, false, true), "None");
        MachineSettings capped = withSystem(v, v.system().withExecutionCap(60), "None");
        assertEquals(List.of(), SettingsCheck.lockedChanges(v, capped, SettingsOptions.Access.RUNNING, Map.of()));
        assertEquals(List.of("System: the execution cap can be changed only while the machine is powered off or "
                             + "running."),
                     SettingsCheck.lockedChanges(v, capped, SettingsOptions.Access.SAVED, Map.of()));
        MachineSettings pae = withSystem(v, sys(1, "PIIX3", "PS2Mouse", true, 60, false, false), "None");
        assertEquals(List.of("System: these settings can be changed only while the machine is powered off."),
                     SettingsCheck.lockedChanges(v, pae, SettingsOptions.Access.RUNNING, Map.of()));
    }

    @Test
    void usbFieldsFollowMainsGrammar()
    {
        for (String ok : List.of("", "046D", "0x046d", "ffff", "09", "0-9", "0x0-0xff", "0x10,0x20", "-20",
                                 "1-2|0x30|-5", "int:0x1-0x2", "1|int:2", "3|0x10-", "017"))
            assertTrue(SettingsCheck.usbFieldOk(ok), ok);
        for (String bad : List.of("10000", "0-ff", "ff-", "1-2-3", "1,2,3", "zz", "0x", "|", "1||2", "0x10-|2",
                                  "018-1", "1-a"))
            assertTrue(!SettingsCheck.usbFieldOk(bad), bad);
    }

    @Test
    void filtersAndRemoteDisplayChangeAnytimeSerialPortsOnlyOff()
    {
        MachineSettings before = extras(valid(), List.of(), PORTS_OFF, MachineSettings.RemoteDisplay.OFF,
                                        MachineSettings.Recording.OFF);
        MachineSettings live = extras(before, List.of(ANY_FILTER), PORTS_OFF,
                                      new MachineSettings.RemoteDisplay(true, "3390", "External", 10000, true),
                                      MachineSettings.Recording.OFF);
        for (SettingsOptions.Access a : List.of(SettingsOptions.Access.RUNNING, SettingsOptions.Access.SAVED))
            assertEquals(List.of(), SettingsCheck.lockedChanges(before, live, a, Map.of()));

        MachineSettings serial = extras(before, List.of(), List.of(
                new MachineSettings.SerialPort(0, true, 4, 0x3F8, "Disconnected", false, ""), PORTS_OFF.get(1)),
                                        MachineSettings.RemoteDisplay.OFF, MachineSettings.Recording.OFF);
        assertEquals(List.of("Serial Ports: these settings can be changed only while the machine is powered off."),
                     SettingsCheck.lockedChanges(before, serial, SettingsOptions.Access.SAVED, Map.of()));

        MachineSettings recording = extras(before, List.of(), PORTS_OFF, MachineSettings.RemoteDisplay.OFF,
                                           new MachineSettings.Recording(true, true, true, "", 1024, 768, 25, 512,
                                                                         List.of(true)));
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, recording, SettingsOptions.Access.SAVED, Map.of()));
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, recording, SettingsOptions.Access.RUNNING,
                                                            Map.of()));
    }

    @Test
    void aRecordingMachineCanOnlyStopRecording()
    {
        MachineSettings.Recording on = new MachineSettings.Recording(true, true, false, "/vm/a", 1024, 768, 25, 512,
                                                                     List.of(true));
        MachineSettings.Recording other = new MachineSettings.Recording(true, true, false, "/vm/a", 640, 480, 25, 512,
                                                                        List.of(true));
        MachineSettings before = recorded(on);
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, recorded(on.withEnabled(false)),
                                                            SettingsOptions.Access.RUNNING, Map.of()));
        for (MachineSettings.Recording r : List.of(other, other.withEnabled(false)))
            assertEquals(List.of("Display: the recording options cannot change while recording is on and the machine "
                                 + "runs."),
                         SettingsCheck.lockedChanges(before, recorded(r), SettingsOptions.Access.RUNNING, Map.of()));
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, recorded(other), SettingsOptions.Access.SAVED,
                                                            Map.of()));
    }

    private static MachineSettings recorded(MachineSettings.Recording r)
    {
        return extras(valid(), List.of(), PORTS_OFF, MachineSettings.RemoteDisplay.OFF, r);
    }

    private static final Map<String, SettingsOptions.Bus> BUSES = Map.of(
            "SATA", new SettingsOptions.Bus(30, 1, List.of("HardDisk", "DVD"), 1, 1, List.of("IntelAhci"),
                                            List.of("IntelAhci")),
            "IDE", new SettingsOptions.Bus(2, 2, List.of("HardDisk", "DVD"), 2, 1, List.of("PIIX4"), List.of()));

    /** Whether a running machine whose controller has the devices before can go to after. */
    private static boolean hotPlugs(String bus, String type, List<Attachment> before, List<Attachment> after)
    {
        MachineSettings v = valid();
        MachineSettings[] s = new MachineSettings[2];
        for (int i = 0; i < 2; i++)
            s[i] = new MachineSettings(v.general(), v.system(), v.display(),
                                       List.of(new Controller(bus, bus, type, 2, i == 0 ? before : after)), v.audio(),
                                       v.network(), v.usbController(), v.sharedFolders());
        List<String> locked = SettingsCheck.lockedChanges(s[0], s[1], SettingsOptions.Access.RUNNING, BUSES);
        assertTrue(locked.isEmpty() || locked.equals(List.of(
                "Storage: controllers, and disks and drives that are not hot-pluggable, can be changed only while the "
                + "machine is powered off.")), locked::toString);
        return locked.isEmpty();
    }

    @Test
    void aRunningMachineHotPlugsWhereMainDoes()
    {
        Attachment fixed = new Attachment(0, 0, "HardDisk", "/vm/a.vdi", "a.vdi");
        Attachment plug = new Attachment(1, 0, "HardDisk", "/vm/b.vdi", "b.vdi").withFlags(false, true, false);
        Attachment fresh = new Attachment(1, 0, "HardDisk", "/vm/n.vdi", "n.vdi", false, true, false, 1 << 20);
        Attachment drive = new Attachment(1, 0, "DVD", "", "").withFlags(false, true, false);
        List<Attachment> one = List.of(fixed);
        for (Attachment a : List.of(plug, fresh, drive))
            assertTrue(hotPlugs("SATA", "IntelAhci", one, List.of(fixed, a)));
        assertTrue(hotPlugs("SATA", "IntelAhci", List.of(fixed, plug), one));
        /* Another disk in the same slot: the old one goes, the new one comes. */
        assertTrue(hotPlugs("SATA", "IntelAhci", List.of(fixed, plug), List.of(fixed, fresh)));

        assertFalse(hotPlugs("SATA", "IntelAhci", one, List.of()), "not hot-pluggable");
        assertFalse(hotPlugs("SATA", "IntelAhci", one, List.of(fixed, plug.withSlot(2, 0))), "no such port");
        assertFalse(hotPlugs("SATA", "IntelAhci", one, List.of(fixed, plug.withFlags(true, true, false))), "SSD flag");
        assertFalse(hotPlugs("SATA", "IntelAhci", one, List.of(fixed.withFlags(false, true, false))), "flag changed");
        assertFalse(hotPlugs("IDE", "PIIX4", one, List.of(fixed, plug)), "IDE cannot");
        assertFalse(hotPlugs("IDE", "PIIX4", List.of(fixed, plug), one), "IDE cannot");
    }

    @Test
    void powerOffAllowsAllAndReadOnlyNothing()
    {
        MachineSettings v = valid();
        MachineSettings other = with(v, new MachineSettings.General("renamed", "Other", ""), v.audio(), v.network(),
                                     List.of());
        assertEquals(List.of(), SettingsCheck.lockedChanges(v, other, SettingsOptions.Access.FULL, Map.of()));
        assertEquals(List.of(), SettingsCheck.lockedChanges(v, v, SettingsOptions.Access.READ_ONLY, Map.of()));
        assertEquals(List.of("The machine's settings cannot be changed now."),
                     SettingsCheck.lockedChanges(v, other, SettingsOptions.Access.READ_ONLY, Map.of()));
    }

    @Test
    void onlyBandwidthLimitsChangeWhileTheMachineRuns()
    {
        MachineSettings.BandwidthGroup g = new MachineSettings.BandwidthGroup("slow", "Disk", 20L << 20);
        MachineSettings v = valid().withBandwidthGroups(List.of(g));
        MachineSettings faster = v.withBandwidthGroups(List.of(g.withLimit(40L << 20)));
        for (SettingsOptions.Access a : List.of(SettingsOptions.Access.RUNNING, SettingsOptions.Access.SAVED))
        {
            assertEquals(List.of(), SettingsCheck.lockedChanges(v, faster, a, Map.of()));
            assertEquals(List.of("Bandwidth groups can be added and removed only while the machine is powered off."),
                         SettingsCheck.lockedChanges(v, valid(), a, Map.of()));
        }
        Adapter n = v.network().get(0);
        MachineSettings grouped = v.withNetwork(List.of(new Adapter(n.slot(), n.enabled(), n.attachment(),
                                                                    n.networkName(), n.adapterType(), n.mac(),
                                                                    n.cableConnected(), n.promiscuous(),
                                                                    n.portForwards(), "slow"),
                                                        v.network().get(1)));
        assertEquals(List.of("Network: adapter 1's bandwidth group can be changed only while the machine is "
                             + "powered off."),
                     SettingsCheck.lockedChanges(v, grouped, SettingsOptions.Access.RUNNING, Map.of()));
        /* A network adapter in a disk group. */
        assertEquals(1, SettingsCheck.problems(grouped, OPTIONS, Set.of()).size());
    }

    /** Four processors, PS/2 mouse; the keyboard, debug options and hot-plug as given. */
    private static MachineSettings.SystemSettings devices(String keyboard, String debug, boolean hotPlug,
                                                          List<Long> attached)
    {
        return new MachineSettings.SystemSettings(1024, 4, "BIOS", List.of("DVD", "HardDisk", "Null", "Null"), "None",
                                                  true, "PIIX3", "PS2Mouse", true, false, 100, true, false,
                                                  "Default", true, "Default", keyboard, debug, hotPlug, attached,
                                                  false);
    }

    @Test
    void checksKeyboardDebugOptionsAndAttachedProcessors()
    {
        MachineSettings v = valid();
        assertEquals(List.of(), SettingsCheck.problems(
                withSystem(v, devices("USBKeyboard", "enabled=1,port=50000,", true, List.of(0L, 2L)), "OHCI"),
                OPTIONS, Set.of()));
        assertEquals(List.of("System: a USB keyboard needs a USB controller (USB page)."),
                     SettingsCheck.problems(withSystem(v, devices("USBKeyboard", "", false, List.of()), "None"),
                                            OPTIONS, Set.of()));
        assertEquals(List.of("System: processor 0 is always attached.",
                             "System: only processors 0 to 3 can be attached."),
                     SettingsCheck.problems(withSystem(v, devices("PS2Keyboard", "", true, List.of(1L, 4L)), "None"),
                                            OPTIONS, Set.of()));
    }

    @Test
    void debugOptionsAreReadAsMainReadsThem()
    {
        assertEquals("", SettingsCheck.paravirtDebugProblem(""));
        assertEquals("", SettingsCheck.paravirtDebugProblem("enabled=1,address=10.0.0.1,vendor=Microsoft Hv"));
        assertTrue(SettingsCheck.paravirtDebugProblem("enabled").contains("key=value"));
        /* Main keeps the space, so " port" is not a key it knows. */
        assertTrue(SettingsCheck.paravirtDebugProblem("enabled=1, port=1").contains("no spaces"));
        assertTrue(SettingsCheck.paravirtDebugProblem("speed=1").contains("\"speed\" is not a debug option"));
        assertTrue(SettingsCheck.paravirtDebugProblem("port=70000").contains("1 to 65535"));
        assertTrue(SettingsCheck.paravirtDebugProblem("enabled=yes").contains("0 or 1"));
    }

    @Test
    void attachedProcessorsAlsoChangeWhileRunning()
    {
        MachineSettings v = withSystem(valid(), devices("PS2Keyboard", "", true, List.of(0L, 1L)), "OHCI");
        MachineSettings more = withSystem(v, v.system().withAttachedCpus(List.of(0L, 1L, 3L)), "OHCI");
        assertEquals(List.of(), SettingsCheck.lockedChanges(v, more, SettingsOptions.Access.RUNNING, Map.of()));
        assertEquals(List.of("System: the processors attached can be changed only while the machine is powered off "
                             + "or running."),
                     SettingsCheck.lockedChanges(v, more, SettingsOptions.Access.SAVED, Map.of()));
        MachineSettings off = withSystem(v, devices("PS2Keyboard", "", false, List.of()), "OHCI");
        assertEquals(1, SettingsCheck.lockedChanges(v, off, SettingsOptions.Access.RUNNING, Map.of()).size());
        assertEquals(List.of(0L, 1L, 2L, 3L), off.system().attachedIds());
        assertEquals(List.of(0L, 1L), v.system().attachedIds());
    }

    @Test
    void encryptionNeedsPasswordsAsQtAsks()
    {
        MachineSettings.DiskEncryption off = MachineSettings.DiskEncryption.NONE;
        List<Controller> disks = valid().storage();
        MachineSettings.DiskEncryption on = new MachineSettings.DiskEncryption(true, "AES-XTS256-PLAIN64", List.of(),
                                                                               "secret", Map.of());
        assertTrue(off.changedBy(on));
        assertEquals(List.of(), SettingsCheck.encryptionProblems(off, on, "secret", disks));
        assertEquals(List.of("General, Disk Encryption: the two new passwords are not the same."),
                     SettingsCheck.encryptionProblems(off, on, "secreT", disks));
        MachineSettings.DiskEncryption noPassword = new MachineSettings.DiskEncryption(true, "AES-XTS256-PLAIN64",
                                                                                       List.of(), "", Map.of());
        assertEquals(List.of("General, Disk Encryption: enter the password to encrypt the disks with."),
                     SettingsCheck.encryptionProblems(off, noPassword, "", disks));
        assertEquals(List.of("General, Disk Encryption: the machine has no hard disk to encrypt."),
                     SettingsCheck.encryptionProblems(off, on, "secret", List.of()));

        /* Encrypted already: the same cipher and no new password is no change; anything else needs the old one. */
        MachineSettings.DiskEncryption was = new MachineSettings.DiskEncryption(true, "AES-XTS256-PLAIN64",
                                                                                List.of("vm"), "", Map.of());
        assertFalse(was.changedBy(was));
        assertFalse(was.changedBy(new MachineSettings.DiskEncryption(true, "", List.of("vm"), "", Map.of("vm", "x"))));
        MachineSettings.DiskEncryption weaker = new MachineSettings.DiskEncryption(true, "AES-XTS128-PLAIN64",
                                                                                   List.of("vm"), "", Map.of());
        assertTrue(was.changedBy(weaker));
        assertEquals(List.of("General, Disk Encryption: enter the current password."),
                     SettingsCheck.encryptionProblems(was, weaker, "", disks));
        MachineSettings.DiskEncryption decrypt = new MachineSettings.DiskEncryption(false, "", List.of("vm"), "",
                                                                                    Map.of("vm", "old"));
        assertEquals(List.of(), SettingsCheck.encryptionProblems(was, decrypt, "", disks));
        assertFalse(decrypt.toString().contains("old"), "toString must not show the passwords");
    }

    @Test
    void encryptionAndPassthroughChangeOnlyWhilePoweredOff()
    {
        MachineSettings v = valid();
        MachineSettings encrypted = v.withEncryption(new MachineSettings.DiskEncryption(
                true, "AES-XTS256-PLAIN64", List.of(), "secret", Map.of()));
        assertEquals(List.of("General: disk encryption can be changed only while the machine is powered off."),
                     SettingsCheck.lockedChanges(v, encrypted, SettingsOptions.Access.SAVED, Map.of()));
        assertEquals(List.of(), SettingsCheck.lockedChanges(v, encrypted, SettingsOptions.Access.FULL, Map.of()));

        Attachment drive = new Attachment(1, 0, "DVD", "/dev/sr0", "sr0", false, false, false, 0, false, "", true,
                                          false);
        MachineSettings withDrive = v.withStorage(List.of(new Controller("IDE", "IDE", "PIIX4", 2, List.of(drive))));
        MachineSettings passed = v.withStorage(List.of(new Controller("IDE", "IDE", "PIIX4", 2,
                                                                      List.of(drive.withPassthrough(true)))));
        assertEquals(List.of("Storage: passthrough can be changed only while the machine is powered off."),
                     SettingsCheck.lockedChanges(withDrive, passed, SettingsOptions.Access.RUNNING, Map.of()));
        /* Another disc in a passthrough drive keeps the flag, as Main keeps it, so a running machine takes it. */
        MachineSettings iso = passed.withStorage(List.of(new Controller(
                "IDE", "IDE", "PIIX4", 2, List.of(drive.withPassthrough(true).withMedium("/iso/a.iso", "a.iso")))));
        assertTrue(iso.storage().getFirst().attachments().getFirst().passthrough());
        assertFalse(iso.storage().getFirst().attachments().getFirst().hostDrive());
        assertEquals(List.of(), SettingsCheck.lockedChanges(passed, iso, SettingsOptions.Access.RUNNING, Map.of()));
    }

    @Test
    void genericDriverSettingsAreNameValueLines()
    {
        assertEquals(Map.of("dest", "10.0.0.2", "dport", "10001"),
                     SettingsCheck.parseProperties("dest=10.0.0.2\n\n dport = 10001\nbroken\n=x\n"));
        assertEquals("a=1\nb=x=y\n", SettingsCheck.formatProperties(Map.of("b", "x=y", "a", "1")));
        assertEquals(Map.of("b", "x=y", "a", "1"), SettingsCheck.parseProperties("a=1\nb=x=y\n"));
        assertEquals(List.of("N: line 2 needs the form name=value.", "N: \"a\" is set twice.",
                             "N: \"c\" needs a value."),
                     SettingsCheck.propertyProblems("N: ", "a=1\nbroken\na=2\nc=\n\n"));
        MachineSettings v = valid();
        MachineSettings generic = v.withNetwork(List.of(new Adapter(0, true, "Generic", "", "I82540EM",
                                                                    "080027AABBCC", true), v.network().get(1)));
        assertEquals(List.of("Network, Adapter 1: choose or name the generic driver."),
                     SettingsCheck.problems(generic, OPTIONS, Set.of()));
    }

    @Test
    void maskedInterfacesAreHexadecimal()
    {
        assertEquals(0, SettingsCheck.parseMask(" "));
        assertEquals(6, SettingsCheck.parseMask("0x6"));
        assertEquals(0xFFFFFFFFL, SettingsCheck.parseMask("ffffffff"));
        assertEquals(-1, SettingsCheck.parseMask("0x123456789"));
        assertEquals(-1, SettingsCheck.parseMask("6h"));
        assertEquals("", SettingsCheck.formatMask(0));
        assertEquals("0x1F", SettingsCheck.formatMask(31));
    }

    @Test
    void remoteDisplayAndRecordingExtrasAreChecked()
    {
        MachineSettings.RemoteDisplay rd = new MachineSettings.RemoteDisplay(true, "3389", "Null", 5000, false, "RDP",
                                                                             "a b", true, 5);
        assertEquals(List.of("Display, Remote Display: the address must be one host address or name.",
                             "Display, Remote Display: the video quality must be between 10 and 100."),
                     SettingsCheck.remoteDisplayProblems(rd));
        MachineSettings.Recording r = new MachineSettings.Recording(true, true, true, "", 1024, 768, 25, 512,
                                                                    List.of(true), "high", -1, 0);
        assertEquals(List.of("Display, Recording: the limits cannot be negative."),
                     SettingsCheck.recordingProblems(r));
    }
}
