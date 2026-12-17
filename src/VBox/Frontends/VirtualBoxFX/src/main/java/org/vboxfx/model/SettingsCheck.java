package org.vboxfx.model;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.SettingsOptions;

/**
 * Checks settings before they are sent to VBoxSVC, so the dialog can say what
 * is wrong and where, in words, instead of failing on Save. VBoxSVC still has
 * the last word; this only catches what can be known up front.
 */
public final class SettingsCheck
{
    private SettingsCheck() {}

    /**
     * Problems with s, each starting with the page it is on.
     *
     * @param otherNames names of the other registered machines
     */
    public static List<String> problems(MachineSettings s, SettingsOptions o, Set<String> otherNames)
    {
        List<String> out = new ArrayList<>();

        String name = s.general().name().strip();
        if (name.isEmpty())
            out.add("General: the name cannot be empty.");
        else if (name.contains("/") || name.contains("\\"))
            out.add("General: the name cannot contain / or \\.");
        else if (otherNames.stream().anyMatch(n -> n.equalsIgnoreCase(name)))
            out.add("General: another machine is already called \"" + name + "\".");

        MachineSettings.SystemSettings sys = s.system();
        if (sys.memoryMb() < o.minMemoryMb() || sys.memoryMb() > o.maxMemoryMb())
            out.add("System: memory must be between " + o.minMemoryMb() + " and " + o.maxMemoryMb() + " MB.");
        if (sys.cpus() < o.minCpus() || sys.cpus() > o.maxCpus())
            out.add("System: the number of processors must be between " + o.minCpus() + " and " + o.maxCpus() + ".");
        List<String> boot = sys.bootOrder().stream().filter(d -> !d.equals(MachineSettings.BOOT_NONE)).toList();
        if (new HashSet<>(boot).size() != boot.size())
            out.add("System: each device can appear only once in the boot order.");

        MachineSettings.Display d = s.display();
        SettingsOptions.VramRange range = o.vramRanges().get(d.controller());
        if (range != null)
        {
            long max = d.accelerate3d() ? range.max3d() : range.max();
            if (d.vramMb() < range.min() || d.vramMb() > max)
                out.add("Display: video memory must be between " + range.min() + " and " + max + " MB.");
        }
        if (d.monitors() < 1 || d.monitors() > o.maxMonitors())
            out.add("Display: the number of monitors must be between 1 and " + o.maxMonitors() + ".");
        if (d.accelerate3d() && !o.controllersWith3d().contains(d.controller()))
            out.add("Display: the " + d.controller() + " controller does not support 3D acceleration.");

        Set<String> disks = new HashSet<>();
        for (MachineSettings.Controller c : s.storage())
            for (MachineSettings.Attachment a : c.attachments())
                if (a.type().equals("HardDisk") && !a.mediumLocation().isEmpty() && !disks.add(a.mediumLocation()))
                    out.add("Storage: " + new File(a.mediumLocation()).getName() + " is attached more than once.");

        for (MachineSettings.Adapter n : s.network())
        {
            if (!n.enabled())
                continue;
            String where = "Network, Adapter " + (n.slot() + 1) + ": ";
            if (n.networkName().isBlank())
                switch (n.attachment())
                {
                    case "Bridged" -> out.add(where + "choose a host interface to bridge to.");
                    case "HostOnly" -> out.add(where + "choose a host-only interface.");
                    case "Internal" -> out.add(where + "name the internal network.");
                    case "NATNetwork" -> out.add(where + "choose a NAT network.");
                    case "HostOnlyNetwork" -> out.add(where + "choose a host-only network.");
                    default -> { /* No name needed. */ }
                }
            String mac = n.mac();
            if (!mac.matches("[0-9A-Fa-f]{12}"))
                out.add(where + "the MAC address must be 12 hexadecimal digits.");
            else if ((Integer.parseInt(mac.substring(0, 2), 16) & 1) != 0)
                out.add(where + "the MAC address cannot be a multicast address (its first byte must be even).");
        }

        Set<String> folderNames = new HashSet<>();
        for (MachineSettings.SharedFolder f : s.sharedFolders())
        {
            if (f.name().isBlank())
                out.add("Shared Folders: every folder needs a name.");
            else if (!folderNames.add(f.name().toLowerCase(Locale.ROOT)))
                out.add("Shared Folders: two folders are called \"" + f.name() + "\".");
            if (!new File(f.hostPath()).isAbsolute())
                out.add("Shared Folders: \"" + f.name() + "\" needs a full path on the host.");
        }
        return out;
    }
}
