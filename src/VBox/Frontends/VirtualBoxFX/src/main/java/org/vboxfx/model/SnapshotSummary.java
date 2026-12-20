package org.vboxfx.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import org.vboxfx.api.MachineSettings;

/**
 * A snapshot's settings beside the machine's current ones, for the
 * Snapshots tab, as the Qt GUI's snapshot details list them; and the check
 * on a snapshot's name.
 */
public final class SnapshotSummary
{
    /** One line: what it was in the snapshot and what it is now. */
    public record Row(String section, String label, String then, String now)
    {
        public boolean changed()
        {
            return !then.equals(now);
        }
    }

    /** Shown for a device or adapter one side does not have. */
    public static final String ABSENT = "—";

    /* Guid() in Main takes a UUID with or without braces. */
    private static final String HEX_UUID = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    private static final Pattern UUID = Pattern.compile(HEX_UUID + "|\\{" + HEX_UUID + "}");

    private static final Pattern NUMBERED = Pattern.compile("Snapshot ([0-9]+)");

    private SnapshotSummary() {}

    /**
     * What is wrong with a snapshot name, or null. The Qt GUI wants a name;
     * Main refuses a UUID other than the zero one (it could not be told
     * from an id).
     */
    public static String nameProblem(String name)
    {
        String n = name.strip();
        if (n.isEmpty())
            return "A snapshot needs a name.";
        if (UUID.matcher(n).matches() && !n.replaceAll("[{}0-]", "").isEmpty())
            return "A snapshot cannot be named with a UUID.";
        return null;
    }

    /**
     * The name the Qt GUI suggests for a new snapshot: "Snapshot N", one
     * past the highest N among the names already there.
     */
    public static String nextName(List<String> names)
    {
        int max = 0;
        for (String n : names)
        {
            var m = NUMBERED.matcher(n);
            if (m.matches() && m.group(1).length() < 10)
                max = Math.max(max, Integer.parseInt(m.group(1)));
        }
        return "Snapshot " + (max + 1);
    }

    /**
     * The rows, section by section. baseDisks names each hard disk by its
     * base image, so a disk reads the same in the snapshot and now though
     * each uses a differencing image of its own.
     */
    public static List<Row> rows(MachineSettings then, MachineSettings now, Map<String, String> baseDisks)
    {
        List<Row> out = new ArrayList<>();
        add(out, "General", "Name", then.general().name(), now.general().name());
        add(out, "General", "Operating system", then.general().osTypeId(), now.general().osTypeId());

        MachineSettings.SystemSettings s0 = then.system(), s1 = now.system();
        add(out, "System", "Base memory", s0.memoryMb() + " MB", s1.memoryMb() + " MB");
        add(out, "System", "Processors", String.valueOf(s0.cpus()), String.valueOf(s1.cpus()));
        add(out, "System", "Execution cap", s0.executionCap() + "%", s1.executionCap() + "%");
        add(out, "System", "Firmware", s0.firmware(), s1.firmware());
        add(out, "System", "Chipset", s0.chipset(), s1.chipset());
        add(out, "System", "Boot order", bootOrder(s0), bootOrder(s1));

        MachineSettings.Display d0 = then.display(), d1 = now.display();
        add(out, "Display", "Graphics controller", d0.controller(), d1.controller());
        add(out, "Display", "Video memory", d0.vramMb() + " MB", d1.vramMb() + " MB");
        add(out, "Display", "Monitors", String.valueOf(d0.monitors()), String.valueOf(d1.monitors()));
        add(out, "Display", "3D acceleration", onOff(d0.accelerate3d()), onOff(d1.accelerate3d()));

        Map<String, String> disks0 = devices(then, baseDisks), disks1 = devices(now, baseDisks);
        Map<String, String> slots = new LinkedHashMap<>(disks0);
        disks1.forEach(slots::putIfAbsent);
        if (slots.isEmpty())
            add(out, "Storage", "Devices", "None", "None");
        for (String slot : slots.keySet())
            add(out, "Storage", slot, disks0.getOrDefault(slot, ABSENT), disks1.getOrDefault(slot, ABSENT));

        add(out, "Audio", "Controller", audio(then.audio()), audio(now.audio()));
        add(out, "Audio", "Host driver", SettingLabels.of(SettingLabels.AUDIO_DRIVER, then.audio().driver()),
            SettingLabels.of(SettingLabels.AUDIO_DRIVER, now.audio().driver()));

        int adapters = Math.max(then.network().size(), now.network().size());
        boolean anyAdapter = false;
        for (int i = 0; i < adapters; i++)
        {
            MachineSettings.Adapter a0 = i < then.network().size() ? then.network().get(i) : null;
            MachineSettings.Adapter a1 = i < now.network().size() ? now.network().get(i) : null;
            if ((a0 == null || !a0.enabled()) && (a1 == null || !a1.enabled()))
                continue;
            anyAdapter = true;
            add(out, "Network", "Adapter " + (i + 1), adapter(a0), adapter(a1));
        }
        if (!anyAdapter)
            add(out, "Network", "Adapters", "Disabled", "Disabled");

        add(out, "USB", "Controller", usb(then.usbController()), usb(now.usbController()));
        add(out, "Shared Folders", "Folders", folders(then), folders(now));
        return List.copyOf(out);
    }

    private static void add(List<Row> out, String section, String label, String then, String now)
    {
        out.add(new Row(section, label, Objects.requireNonNullElse(then, ""), Objects.requireNonNullElse(now, "")));
    }

    private static String bootOrder(MachineSettings.SystemSettings s)
    {
        List<String> order = s.bootOrder().stream().filter(d -> !d.equals(MachineSettings.BOOT_NONE)).toList();
        return order.isEmpty() ? "None" : String.join(", ", order);
    }

    private static String onOff(boolean on)
    {
        return on ? "On" : "Off";
    }

    /** Each device by "controller, port P[, device D]", in the controllers' order. */
    private static Map<String, String> devices(MachineSettings s, Map<String, String> baseDisks)
    {
        Map<String, String> out = new LinkedHashMap<>();
        for (MachineSettings.Controller c : s.storage())
            for (MachineSettings.Attachment a : c.attachments())
            {
                String slot = c.name() + ", port " + a.port() + (a.device() != 0 ? ", device " + a.device() : "");
                out.put(slot, device(a, baseDisks));
            }
        return out;
    }

    private static String device(MachineSettings.Attachment a, Map<String, String> baseDisks)
    {
        String kind = switch (a.type())
        {
            case "HardDisk" -> "Disk";
            case "DVD" -> "Optical";
            default -> a.type();
        };
        if (a.mediumLocation().isEmpty())
            return kind + ": empty";
        String name = a.type().equals("HardDisk") ? baseDisks.getOrDefault(a.mediumLocation(), a.mediumName())
                                                  : a.mediumName();
        return kind + ": " + name;
    }

    private static String audio(MachineSettings.Audio a)
    {
        return a.enabled() ? a.controller() : "Disabled";
    }

    private static String adapter(MachineSettings.Adapter a)
    {
        if (a == null)
            return ABSENT;
        if (!a.enabled())
            return "Disabled";
        String on = a.networkName().isEmpty() ? a.attachment() : a.attachment() + " (" + a.networkName() + ")";
        return on + ", " + a.adapterType();
    }

    private static String usb(String controller)
    {
        return controller.equals(MachineSettings.USB_NONE) ? "Disabled" : controller;
    }

    private static String folders(MachineSettings s)
    {
        List<String> names = s.sharedFolders().stream().map(MachineSettings.SharedFolder::name).toList();
        return names.isEmpty() ? "None" : String.join(", ", names);
    }
}
