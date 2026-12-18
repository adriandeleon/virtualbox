package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.vboxfx.api.MachineSettings.Attachment;
import org.vboxfx.api.MachineSettings.Controller;
import org.vboxfx.api.SettingsOptions.Bus;

class StorageCheckTest
{
    /* The limits Main reports for an x86 machine with the PIIX3 chipset. */
    private static final Map<String, Bus> BUSES = Map.of(
            "IDE", new Bus(2, 2, List.of("DVD", "HardDisk"), 2, 1, List.of("PIIX3", "PIIX4", "ICH6"), List.of()),
            "SATA", new Bus(30, 1, List.of("DVD", "HardDisk"), 1, 8, List.of("IntelAhci"), List.of("IntelAhci")),
            "Floppy", new Bus(1, 2, List.of("Floppy"), 1, 1, List.of("I82078"), List.of()));

    private static final long GB = 1024L * 1024 * 1024;

    private static Controller sata(List<Attachment> devices)
    {
        return new Controller("SATA", "SATA", "IntelAhci", 2, devices);
    }

    private static List<String> problems(Controller... controllers)
    {
        return StorageCheck.problems(List.of(controllers), BUSES, path -> path.equals("/vm/taken.vdi"));
    }

    @Test
    void newControllersGetTheQtNames()
    {
        assertEquals("AHCI", StorageCheck.newControllerName("IntelAhci", List.of("IDE")));
        assertEquals("AHCI 2", StorageCheck.newControllerName("IntelAhci", List.of("AHCI")));
        assertEquals("AHCI 4", StorageCheck.newControllerName("IntelAhci", List.of("AHCI", "AHCI 3")));
        assertEquals("VirtIO", StorageCheck.newControllerName("VirtioSCSI", List.of("SATA")));
    }

    @Test
    void slotsAreNamedAsInQt()
    {
        assertEquals("Primary device 0", StorageCheck.slotLabel("IDE", 0, 0));
        assertEquals("Secondary device 1", StorageCheck.slotLabel("IDE", 1, 1));
        assertEquals("Port 3", StorageCheck.slotLabel("SATA", 3, 0));
        assertEquals("Device 1", StorageCheck.slotLabel("Floppy", 0, 1));
        assertEquals(4, StorageCheck.slots(BUSES.get("IDE")).size());
    }

    @Test
    void aValidLayoutHasNoProblems()
    {
        Controller ide = new Controller("IDE", "IDE", "PIIX4", 2, List.of(new Attachment(1, 0, "DVD", "", "")));
        Controller sata = sata(List.of(new Attachment(0, 0, "HardDisk", "/vm/a.vdi", "a.vdi"),
                                       new Attachment(1, 0, "HardDisk", "/vm/new.vdi", "new.vdi", true, true, false,
                                                      20 * GB)));
        assertEquals(List.of(), problems(ide, sata));
    }

    @Test
    void controllerNamesMustBeGivenAndDifferent()
    {
        Controller a = new Controller(" ", "SATA", "IntelAhci", 1, List.of());
        Controller b = new Controller("Disks", "SATA", "IntelAhci", 1, List.of());
        Controller c = new Controller("disks", "SATA", "IntelAhci", 1, List.of());
        List<String> p = problems(a, b, c);
        assertTrue(p.contains("Storage: the controller at position 1 has no name."), p.toString());
        assertTrue(p.contains("Storage: two controllers are called \"disks\"."), p.toString());
    }

    @Test
    void busLimitsAreKept()
    {
        Controller ide1 = new Controller("IDE", "IDE", "PIIX4", 2, List.of());
        Controller ide2 = new Controller("IDE 2", "IDE", "PIIX4", 2, List.of());
        Controller sata = new Controller("SATA", "SATA", "IntelAhci", 31, List.of());
        List<String> p = problems(ide1, ide2, sata);
        assertTrue(p.contains("Storage: this machine can have at most 1 IDE controller."), p.toString());
        assertTrue(p.contains("Storage: SATA can have 1 to 30 ports."), p.toString());
    }

    @Test
    void devicesMustFitTheirController()
    {
        Controller floppy = new Controller("Floppy", "Floppy", "I82078", 1,
                                           List.of(new Attachment(0, 0, "DVD", "", "")));
        Controller sata = sata(List.of(new Attachment(2, 0, "HardDisk", "/vm/a.vdi", "a.vdi"),
                                       new Attachment(0, 0, "HardDisk", "", "")));
        Controller ide = new Controller("IDE", "IDE", "PIIX4", 2,
                                        List.of(new Attachment(0, 0, "DVD", "", "", false, true, false, 0)));
        List<String> p = problems(floppy, sata, ide);
        assertTrue(p.contains("Storage: Floppy controllers cannot hold optical drives (Floppy device 0)."),
                   p.toString());
        assertTrue(p.contains("Storage: SATA port 2 is beyond the controller's 2 ports."), p.toString());
        assertTrue(p.contains("Storage: no hard disk is chosen for SATA port 0."), p.toString());
        assertTrue(p.contains("Storage: devices on IDE cannot be hot-pluggable."), p.toString());
    }

    @Test
    void newDisksNeedAFreeVdiPathAndASize()
    {
        Controller sata = sata(List.of(new Attachment(0, 0, "HardDisk", "/vm/taken.vdi", "taken.vdi", false, false,
                                                      false, 1024),
                                       new Attachment(1, 0, "HardDisk", "/vm/disk.vmdk", "disk.vmdk", false, false,
                                                      false, GB)));
        List<String> p = problems(sata);
        assertTrue(p.contains("Storage: a new disk needs at least 4 MB (SATA port 0)."), p.toString());
        assertTrue(p.contains("Storage: taken.vdi already exists; choose another name for the new disk."),
                   p.toString());
        assertTrue(p.contains("Storage: a new disk is a VDI file; its name must end in .vdi."), p.toString());
    }

    @Test
    void newDiskPathsSkipFilesThatExistOrAreAlreadyPlanned()
    {
        assertEquals("/vm/Lab.vdi", StorageCheck.newDiskPath("/vm", "Lab", p -> false, Set.of()));
        assertEquals("/vm/Lab_2.vdi", StorageCheck.newDiskPath("/vm", "Lab", p -> p.equals("/vm/Lab.vdi"),
                                                               Set.of("/vm/Lab_1.vdi")));
        assertEquals("/vm/a_b.vdi", StorageCheck.newDiskPath("/vm", "a/b", p -> false, Set.of()));
    }
}
