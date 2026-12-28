package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.MachineDetails;
import org.vboxfx.api.MachineSettings;
import org.vboxfx.model.DetailsLayout.Section;
import org.vboxfx.model.QuickEdit.Kind;

class DetailsSummaryTest
{
    private static final long GB = 1024L * 1024 * 1024;

    private static MachineSettings.Attachment attach(int port, String type, String location)
    {
        return new MachineSettings.Attachment(port, 0, type, location, location.substring(location.lastIndexOf('/') + 1));
    }

    private static MachineSettings settings(MachineSettings.SystemSettings system, String description,
                                            List<MachineSettings.Controller> storage, boolean audio,
                                            List<MachineSettings.Adapter> network)
    {
        return new MachineSettings(new MachineSettings.General("vm", "Debian_64", description), system,
                                   new MachineSettings.Display(16, 1, "VMSVGA", false), storage,
                                   new MachineSettings.Audio(audio, "Pulse", "HDA", false, true), network, "None", List.of());
    }

    private static MachineSettings.SystemSettings plain()
    {
        return new MachineSettings.SystemSettings(2048, 1, "BIOS", List.of("Floppy", "HardDisk", "Null"), "None", true);
    }

    private static String text(MachineSettings s, Map<String, MachineDetails.Medium> media, Section section)
    {
        return DetailsSummary.sections(new MachineDetails(s, "Debian", "KVM", media)).get(section).stream()
                .map(r -> (r.under() ? "  " : "") + r.label() + (r.value().isEmpty() ? "" : "=" + r.value())
                          + (r.problem() ? "!" : ""))
                .collect(Collectors.joining("\n"));
    }

    private static String text(MachineSettings s, Section section)
    {
        return text(s, Map.of(), section);
    }

    @Test
    void leavesOutUsualSettings()
    {
        MachineSettings s = settings(plain(), "", List.of(), false, List.of());
        assertEquals("Base memory=2048 MB\nBoot order=Floppy, Hard Disk\nAcceleration=Nested Paging, KVM Paravirtualization",
                     text(s, Section.SYSTEM));
        assertEquals("Video memory=16 MB\nGraphics controller=VMSVGA\nRemote display=Disabled\nRecording=Disabled",
                     text(s, Section.DISPLAY));
        assertEquals("=Not attached", text(s, Section.STORAGE));
        assertEquals("=Disabled", text(s, Section.AUDIO));
        assertEquals("=Disabled", text(s, Section.NETWORK));
        assertEquals("=Disabled", text(s, Section.SERIAL_PORTS));
        assertEquals("=Disabled", text(s, Section.USB));
        assertEquals("=None", text(s, Section.SHARED_FOLDERS));
        assertEquals("=None", text(s, Section.DESCRIPTION));
        assertEquals("Visual state=Normal (window)\nMenu bar=Enabled\nStatus bar=Enabled\nMini toolbar=At the bottom",
                     text(s, Section.USER_INTERFACE));
    }

    @Test
    void showsUnusualSystemSettings()
    {
        MachineSettings.SystemSettings sys = new MachineSettings.SystemSettings(
                4096, 4, "EFI", List.of("Null"), "v2_0", true, "ICH9", "PS2Mouse", true, false, 80, true, true,
                "Default", false, "Default");
        assertEquals("Base memory=4096 MB\nProcessors=4\nExecution cap=80%\nBoot order=None\nChipset=ICH9\nTPM=TPM 2.0\n"
                     + "Firmware=EFI\nAcceleration=Nested VT-x/AMD-V, PAE/NX, KVM Paravirtualization",
                     text(settings(sys, "", List.of(), false, List.of()), Section.SYSTEM));
    }

    @Test
    void showsDisksByTheirBaseImage()
    {
        MachineSettings s = settings(plain(), "", List.of(
                new MachineSettings.Controller("IDE", "IDE", "PIIX4", 2, List.of(attach(1, "DVD", ""))),
                new MachineSettings.Controller("SATA", "SATA", "IntelAhci", 3, List.of(
                        attach(0, "HardDisk", "/vm/{diff}.vdi"), attach(1, "HardDisk", "/gone.vdi"),
                        attach(2, "DVD", "/iso/a.iso")))), false, List.of());
        assertEquals("Controller: IDE\n  Secondary device 0=[Optical Drive] Empty\nController: SATA\n"
                     + "  Port 0=disk.vdi (Normal, 20.00 GB)\n  Port 1=gone.vdi (Multi-attach, Inaccessible)!\n"
                     + "  Port 2=[Optical Drive] a.iso (1.50 GB)",
                     text(s, Map.of("/vm/{diff}.vdi", new MachineDetails.Medium("disk.vdi", "Normal", 20 * GB, false, false),
                                    "/gone.vdi", new MachineDetails.Medium("gone.vdi", "MultiAttach", 0, false, true),
                                    "/iso/a.iso", new MachineDetails.Medium("a.iso", "Readonly", 3 * GB / 2, false, false)),
                          Section.STORAGE));
    }

    @Test
    void showsEnabledAdaptersOnly()
    {
        MachineSettings s = settings(plain(), "  Two\nlines ", List.of(), true, List.of(
                new MachineSettings.Adapter(0, true, "NAT", "", "I82540EM", "", true),
                new MachineSettings.Adapter(1, false, "NAT", "", "I82540EM", "", true),
                new MachineSettings.Adapter(2, true, "Bridged", "eth0", "Virtio", "", false)));
        assertEquals("Adapter 1=Intel PRO/1000 MT Desktop (82540EM) – NAT\n"
                     + "Adapter 3=Paravirtualized Network (virtio-net) – Bridged Adapter, 'eth0', cable unplugged",
                     text(s, Section.NETWORK));
        assertEquals("Host driver=PulseAudio\nController=Intel HD Audio\nGuest sound=Output only", text(s, Section.AUDIO));
        assertEquals("=Two\nlines", text(s, Section.DESCRIPTION));
    }

    @Test
    void saysWhatAClickChanges()
    {
        MachineSettings s = settings(plain(), "", List.of(
                new MachineSettings.Controller("SATA", "SATA", "IntelAhci", 3, List.of(
                        attach(0, "HardDisk", "/a.vdi"), attach(2, "DVD", "")))), true, List.of(
                new MachineSettings.Adapter(2, true, "NAT", "", "Virtio", "", true)));
        var sections = DetailsSummary.sections(new MachineDetails(s, "", "None", Map.of()));
        assertEquals(List.of(new QuickEdit(Kind.DISK, "SATA", 0, 0), new QuickEdit(Kind.DRIVE, "SATA", 2, 0)),
                     sections.get(Section.STORAGE).stream().map(DetailsSummary.Row::edit).filter(e -> e != null).toList());
        assertEquals(new QuickEdit(Kind.NETWORK, "", 2, 0), sections.get(Section.NETWORK).get(0).edit());
        assertEquals(QuickEdit.of(Kind.USB_CONTROLLER), sections.get(Section.USB).get(0).edit());
        /* Each edit is offered once, or a click would be ambiguous. */
        List<QuickEdit> all = sections.values().stream().flatMap(List::stream).map(DetailsSummary.Row::edit)
                                      .filter(e -> e != null).toList();
        assertEquals(all.size(), all.stream().distinct().count());
    }

    @Test
    void coversEverySectionReadFromMain()
    {
        var shown = DetailsSummary.sections(new MachineDetails(settings(plain(), "", List.of(), false, List.of()), "", "None",
                                                               Map.of()));
        for (Section s : Section.values())
            assertEquals(s != Section.GENERAL && s != Section.PREVIEW, shown.containsKey(s), s.name());
        assertTrue(shown.values().stream().noneMatch(List::isEmpty));
        assertFalse(shown.isEmpty());
    }
}
