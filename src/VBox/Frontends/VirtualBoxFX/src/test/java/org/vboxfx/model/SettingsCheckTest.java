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
            true, "", "x86", 4, 16384, 16384, 1, 8, 8, 64,
            Map.of("VMSVGA", new SettingsOptions.VramRange(2, 256, 256),
                   "VBoxVGA", new SettingsOptions.VramRange(1, 256, 256)),
            List.of("VMSVGA"), List.of("BIOS", "EFI"), List.of("Null", "Floppy", "DVD", "HardDisk", "Network"), 4,
            List.of("None", "v2_0"), List.of("VBoxVGA", "VMSVGA"), List.of("AC97", "HDA"), List.of("I82540EM"), 4,
            List.of("None", "OHCI"), Map.of(), List.of("eth0"), List.of(), List.of(), List.of(), List.of(), "/vm");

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
}
