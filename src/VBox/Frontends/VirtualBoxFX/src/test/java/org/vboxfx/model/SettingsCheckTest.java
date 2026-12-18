package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    private static final SettingsOptions OPTIONS = new SettingsOptions(
            SettingsOptions.Access.FULL, "", "x86", 4, 16384, 16384, 1, 8, 8, 64,
            Map.of("VMSVGA", new SettingsOptions.VramRange(2, 256, 256),
                   "VBoxVGA", new SettingsOptions.VramRange(1, 256, 256)),
            List.of("VMSVGA"), List.of("BIOS", "EFI"), List.of("Null", "Floppy", "DVD", "HardDisk", "Network"), 4,
            List.of("None", "v2_0"), List.of("VBoxVGA", "VMSVGA"), List.of("AC97", "HDA"), List.of("I82540EM"), 4,
            List.of("None", "OHCI"), Map.of(), List.of("eth0"), List.of(), List.of(), List.of(), List.of(), "/vm",
            List.of("Disabled", "Bidirectional"), List.of("Disabled", "Bidirectional"));

    private static MachineSettings valid()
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
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, live, SettingsOptions.Access.RUNNING));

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
                "Storage: controllers, disks and drives can be changed only while the machine is powered off.",
                "Audio: turning audio on or off and the controller can be changed only while the machine is "
                + "powered off.",
                "Network: adapter 1's on/off, type and MAC address can be changed only while the machine is "
                + "powered off.",
                "USB: the controller can be changed only while the machine is powered off."),
                     SettingsCheck.lockedChanges(v, offline, SettingsOptions.Access.RUNNING));
    }

    @Test
    void aSavedMachineTakesItsNameButNotMediaOrFolders()
    {
        MachineSettings before = withDrive(valid(), "", false);
        MachineSettings renamed = with(before, new MachineSettings.General("renamed", "Debian_64", "notes"),
                                       before.audio(), before.network(), before.sharedFolders());
        assertEquals(List.of(), SettingsCheck.lockedChanges(before, renamed, SettingsOptions.Access.SAVED));

        MachineSettings disc = withDrive(valid(), "/iso/d.iso", false);
        MachineSettings shared = with(disc, new MachineSettings.General("vm", "Debian_64", "", "Bidirectional",
                                                                        "Disabled"),
                                      before.audio(), before.network(), List.of());
        assertEquals(List.of(
                "General: shared clipboard and drag and drop can be changed only while the machine is powered off "
                + "or running.",
                "Storage: discs and floppies can be changed only while the machine is powered off or running.",
                "Shared Folders: these can be changed only while the machine is powered off or running."),
                     SettingsCheck.lockedChanges(before, shared, SettingsOptions.Access.SAVED));
    }

    @Test
    void powerOffAllowsAllAndReadOnlyNothing()
    {
        MachineSettings v = valid();
        MachineSettings other = with(v, new MachineSettings.General("renamed", "Other", ""), v.audio(), v.network(),
                                     List.of());
        assertEquals(List.of(), SettingsCheck.lockedChanges(v, other, SettingsOptions.Access.FULL));
        assertEquals(List.of(), SettingsCheck.lockedChanges(v, v, SettingsOptions.Access.READ_ONLY));
        assertEquals(List.of("The machine's settings cannot be changed now."),
                     SettingsCheck.lockedChanges(v, other, SettingsOptions.Access.READ_ONLY));
    }
}
