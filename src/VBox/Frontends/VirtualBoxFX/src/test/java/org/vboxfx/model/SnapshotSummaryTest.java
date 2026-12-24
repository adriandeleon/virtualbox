package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.MachineSettings.Adapter;
import org.vboxfx.api.MachineSettings.Attachment;
import org.vboxfx.api.MachineSettings.Controller;

class SnapshotSummaryTest
{
    /** A machine with one disk at location disk, an optical drive with iso (or empty), and the given memory. */
    private static MachineSettings machine(long memoryMb, String disk, String iso, boolean bridged)
    {
        return new MachineSettings(
                new MachineSettings.General("vm", "Debian_64", ""),
                new MachineSettings.SystemSettings(memoryMb, 1, "BIOS", List.of("DVD", "HardDisk", "Null", "Null"),
                                                   "None", true),
                new MachineSettings.Display(16, 1, "VMSVGA", false),
                List.of(new Controller("SATA", "SATA", "IntelAhci", 2,
                                       List.of(new Attachment(0, 0, "HardDisk", disk, disk.substring(4)),
                                               new Attachment(1, 0, "DVD", iso, iso.isEmpty() ? "" : "d.iso")))),
                new MachineSettings.Audio(true, "HDA", false, true),
                List.of(bridged ? new Adapter(0, true, "Bridged", "eth0", "I82540EM", "080027AABBCC", true)
                                : new Adapter(0, true, "NAT", "", "I82540EM", "080027AABBCC", true),
                        new Adapter(1, false, "Null", "", "I82540EM", "", true)),
                "None", List.of());
    }

    private static List<String> changed(List<SnapshotSummary.Row> rows)
    {
        return rows.stream().filter(SnapshotSummary.Row::changed)
                   .map(r -> r.section() + "/" + r.label() + ": " + r.then() + " -> " + r.now()).toList();
    }

    @Test
    void theSameDiskThroughDifferentDifferencingImagesIsNoChange()
    {
        /* The snapshot and the current state each use their own differencing image of a.vdi. */
        Map<String, String> bases = Map.of("/vm/{1111}.vdi", "a.vdi", "/vm/{2222}.vdi", "a.vdi");
        List<SnapshotSummary.Row> rows = SnapshotSummary.rows(machine(1024, "/vm/{1111}.vdi", "", false),
                                                              machine(1024, "/vm/{2222}.vdi", "", false), bases);
        assertEquals(List.of(), changed(rows));
        assertEquals(new SnapshotSummary.Row("Storage", "SATA, port 0", "Disk: a.vdi", "Disk: a.vdi"),
                     rows.stream().filter(r -> r.label().equals("SATA, port 0")).findFirst().orElseThrow());
    }

    @Test
    void marksWhatDiffersFromNow()
    {
        Map<String, String> bases = Map.of("/vm/{1111}.vdi", "a.vdi", "/vm/{2222}.vdi", "b.vdi");
        List<SnapshotSummary.Row> rows = SnapshotSummary.rows(machine(1024, "/vm/{1111}.vdi", "", false),
                                                              machine(2048, "/vm/{2222}.vdi", "/iso/d.iso", true),
                                                              bases);
        assertEquals(List.of("System/Base memory: 1024 MB -> 2048 MB",
                             "Storage/SATA, port 0: Disk: a.vdi -> Disk: b.vdi",
                             "Storage/SATA, port 1: Optical: empty -> Optical: d.iso",
                             "Network/Adapter 1: NAT, I82540EM -> Bridged (eth0), I82540EM"), changed(rows));
    }

    @Test
    void aDeviceOnlyOneSideHasShowsAsAbsent()
    {
        MachineSettings then = machine(1024, "/vm/a.vdi", "", false);
        MachineSettings now = new MachineSettings(then.general(), then.system(), then.display(), List.of(),
                                                  then.audio(), then.network(), then.usbController(),
                                                  then.sharedFolders());
        assertEquals(List.of("Storage/SATA, port 0: Disk: a.vdi -> —", "Storage/SATA, port 1: Optical: empty -> —"),
                     changed(SnapshotSummary.rows(then, now, Map.of())));
    }

    @Test
    void checksNames()
    {
        assertEquals("A snapshot needs a name.", SnapshotSummary.nameProblem("  "));
        assertEquals("A snapshot cannot be named with a UUID.",
                     SnapshotSummary.nameProblem("6f347e29-5b7a-4f2e-9c1d-1234567890ab"));
        assertEquals("A snapshot cannot be named with a UUID.",
                     SnapshotSummary.nameProblem("{6F347E29-5B7A-4F2E-9C1D-1234567890AB}"));
        /* Main lets the zero UUID through, and anything that is not a UUID. */
        assertNull(SnapshotSummary.nameProblem("00000000-0000-0000-0000-000000000000"));
        assertNull(SnapshotSummary.nameProblem("{6f347e29-5b7a-4f2e-9c1d-1234567890ab"));
        assertNull(SnapshotSummary.nameProblem("Before the upgrade"));
    }

    @Test
    void suggestsTheNextNumberAsQtDoes()
    {
        assertEquals("Snapshot 1", SnapshotSummary.nextName(List.of()));
        assertEquals("Snapshot 4", SnapshotSummary.nextName(List.of("Snapshot 1", "Snapshot 3", "Before upgrade")));
        assertEquals("Snapshot 1", SnapshotSummary.nextName(List.of("Snapshot one", "Snapshot 99999999999")));
    }
}
