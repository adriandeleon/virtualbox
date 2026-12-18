package org.vboxfx.model;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.vboxfx.api.MachineSettings.Attachment;
import org.vboxfx.api.MachineSettings.Controller;
import org.vboxfx.api.SettingsOptions.Bus;

/**
 * The Storage page's rules: the Qt settings dialog's checks
 * (UIMachineSettingsStorage::validate), the limits Main reports for each bus,
 * and the names the Qt editor gives new controllers. Problems are in words,
 * prefixed "Storage: " like the other pages'.
 */
public final class StorageCheck
{
    /** The smallest new disk the Qt wizard allows. */
    public static final long MIN_DISK_BYTES = 4L * 1024 * 1024;

    /** The Qt editor's name for a new controller of each type (UIStorageSettingsEditor). */
    private static final Map<String, String> TEMPLATES = Map.ofEntries(
            Map.entry("PIIX3", "PIIX3"), Map.entry("PIIX4", "PIIX4"), Map.entry("ICH6", "ICH6"),
            Map.entry("IntelAhci", "AHCI"), Map.entry("LsiLogic", "LsiLogic"), Map.entry("BusLogic", "BusLogic"),
            Map.entry("I82078", "Floppy"), Map.entry("LsiLogicSas", "LsiLogic SAS"), Map.entry("USB", "USB"),
            Map.entry("NVMe", "NVMe"), Map.entry("VirtioSCSI", "VirtIO"));

    private StorageCheck()
    {
    }

    /**
     * A name for a new controller of this type: the Qt template ("AHCI"),
     * or the template and the next number if one already starts with it.
     */
    public static String newControllerName(String type, Collection<String> existing)
    {
        String template = TEMPLATES.getOrDefault(type, type);
        int max = 0;
        for (String n : existing)
        {
            if (!n.startsWith(template))
                continue;
            String rest = n.substring(template.length()).strip();
            if (rest.isEmpty())
                max = Math.max(max, 1);
            else if (rest.matches("\\d{1,6}"))
                max = Math.max(max, Integer.parseInt(rest));
        }
        return max == 0 ? template : template + " " + (max + 1);
    }

    /** "Primary device 0" on IDE, "Device 1" on a floppy controller, "Port 2" elsewhere. */
    public static String slotLabel(String bus, int port, int device)
    {
        return switch (bus)
        {
            case "IDE" -> (port == 0 ? "Primary" : port == 1 ? "Secondary" : "Channel " + port) + " device " + device;
            case "Floppy" -> "Device " + device;
            default -> "Port " + port;
        };
    }

    /** Every {port, device} of the bus, up to its maximum number of ports. */
    public static List<int[]> slots(Bus bus)
    {
        List<int[]> out = new ArrayList<>();
        for (int port = 0; port < bus.maxPorts(); port++)
            for (int dev = 0; dev < bus.devicesPerPort(); dev++)
                out.add(new int[] { port, dev });
        return out;
    }

    /** A file name for a new disk in folder: "NAME.vdi", or "NAME_1.vdi" … when taken on disk or in the dialog. */
    public static String newDiskPath(String folder, String machineName, Predicate<String> exists, Set<String> taken)
    {
        String base = machineName.replaceAll("[\\\\/:*?\"<>|]", "_").strip();
        if (base.isEmpty())
            base = "disk";
        for (int i = 0; ; i++)
        {
            String path = new File(folder, base + (i == 0 ? "" : "_" + i) + ".vdi").getPath();
            if (!exists.test(path) && !taken.contains(path))
                return path;
        }
    }

    /**
     * Everything wrong with the storage as the dialog has it.
     *
     * @param exists whether a file is already on the host, for new disks
     */
    public static List<String> problems(List<Controller> controllers, Map<String, Bus> buses, Predicate<String> exists)
    {
        List<String> out = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Map<String, Integer> perBus = new HashMap<>();
        Set<String> disks = new HashSet<>();
        Set<String> newDisks = new HashSet<>();
        for (int i = 0; i < controllers.size(); i++)
        {
            Controller c = controllers.get(i);
            String name = c.name().strip();
            if (name.isEmpty())
                out.add("Storage: the controller at position " + (i + 1) + " has no name.");
            else if (!names.add(name.toLowerCase(Locale.ROOT)))
                out.add("Storage: two controllers are called \"" + name + "\".");
            perBus.merge(c.bus(), 1, Integer::sum);

            /* Without Main's limits for the bus, only the checks that need none are made. */
            Bus bus = buses.get(c.bus());
            if (bus != null && (c.portCount() < bus.minPorts() || c.portCount() > bus.maxPorts()))
                out.add("Storage: " + name + " can have " + bus.minPorts() + " to " + bus.maxPorts() + " ports.");

            Set<String> used = new HashSet<>();
            for (Attachment a : c.attachments())
            {
                String where = name + " " + slotLabel(c.bus(), a.port(), a.device()).toLowerCase(Locale.ROOT);
                if (!used.add(a.port() + ":" + a.device()))
                    out.add("Storage: two devices are on " + where + ".");
                if (a.port() >= c.portCount())
                    out.add("Storage: " + where + " is beyond the controller's " + c.portCount()
                            + (c.portCount() == 1 ? " port." : " ports."));
                if (bus != null && a.device() >= bus.devicesPerPort())
                    out.add("Storage: " + where + " does not exist on " + c.bus() + ".");
                if (bus != null && !bus.deviceTypes().contains(a.type()))
                    out.add("Storage: " + c.bus() + " controllers cannot hold " + kind(a.type()) + "s (" + where + ").");
                if (bus != null && a.hotPluggable() && !bus.hotplugTypes().contains(c.type()))
                    out.add("Storage: devices on " + name + " cannot be hot-pluggable.");
                if (!a.type().equals("HardDisk"))
                    continue;
                if (a.mediumLocation().isEmpty())
                    out.add("Storage: no hard disk is chosen for " + where + ".");
                else if (!disks.add(a.mediumLocation()))
                    out.add("Storage: " + new File(a.mediumLocation()).getName() + " is attached more than once.");
                if (a.isNewDisk())
                {
                    if (a.newDiskBytes() < MIN_DISK_BYTES)
                        out.add("Storage: a new disk needs at least 4 MB (" + where + ").");
                    if (!new File(a.mediumLocation()).isAbsolute())
                        out.add("Storage: the new disk for " + where + " needs a full path.");
                    else if (exists.test(a.mediumLocation()))
                        out.add("Storage: " + new File(a.mediumLocation()).getName()
                                + " already exists; choose another name for the new disk.");
                    if (!a.mediumLocation().toLowerCase(Locale.ROOT).endsWith(".vdi"))
                        out.add("Storage: a new disk is a VDI file; its name must end in .vdi.");
                    newDisks.add(a.mediumLocation());
                }
            }
        }
        for (Map.Entry<String, Integer> e : perBus.entrySet())
        {
            Bus bus = buses.get(e.getKey());
            if (bus != null && e.getValue() > bus.maxInstances())
                out.add("Storage: this machine can have at most " + bus.maxInstances() + " " + e.getKey()
                        + (bus.maxInstances() == 1 ? " controller." : " controllers."));
        }
        return out;
    }

    private static String kind(String type)
    {
        return switch (type)
        {
            case "DVD" -> "optical drive";
            case "Floppy" -> "floppy drive";
            default -> "hard disk";
        };
    }
}
