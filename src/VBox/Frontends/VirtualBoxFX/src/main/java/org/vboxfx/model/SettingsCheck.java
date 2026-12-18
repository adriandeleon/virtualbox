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

        out.addAll(StorageCheck.problems(s.storage(), o.buses(), path -> new File(path).exists()));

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

    /**
     * Changes from before to after that Main does not allow with the given
     * access, each starting with its page. The dialog disables these
     * controls; this is the check behind it. With READ_ONLY any change is one.
     */
    public static List<String> lockedChanges(MachineSettings before, MachineSettings after,
                                             SettingsOptions.Access access)
    {
        List<String> out = new ArrayList<>();
        if (access == SettingsOptions.Access.FULL || before.equals(after))
            return out;
        if (access == SettingsOptions.Access.READ_ONLY)
        {
            out.add("The machine's settings cannot be changed now.");
            return out;
        }
        boolean saved = access == SettingsOptions.Access.SAVED;
        boolean running = access == SettingsOptions.Access.RUNNING;

        MachineSettings.General g0 = before.general(), g1 = after.general();
        if (!g0.name().equals(g1.name()) && !saved)
            out.add("General: the name " + only("powered off or saved"));
        if (!g0.osTypeId().equals(g1.osTypeId()))
            out.add("General: the type and version " + only("powered off"));
        if (!running && (!g0.clipboard().equals(g1.clipboard()) || !g0.dragAndDrop().equals(g1.dragAndDrop())))
            out.add("General: shared clipboard and drag and drop " + only("powered off or running"));

        if (!before.system().equals(after.system()))
            out.add("System: these settings " + only("powered off"));
        if (!before.display().equals(after.display()))
            out.add("Display: these settings " + only("powered off"));

        if (!fixedStorage(before.storage()).equals(fixedStorage(after.storage())))
            out.add("Storage: controllers, disks and drives " + only("powered off"));
        else if (!running && !removableMedia(before.storage()).equals(removableMedia(after.storage())))
            out.add("Storage: discs and floppies " + only("powered off or running"));

        MachineSettings.Audio a0 = before.audio(), a1 = after.audio();
        if (a0.enabled() != a1.enabled() || !a0.controller().equals(a1.controller()))
            out.add("Audio: turning audio on or off and the controller " + only("powered off"));

        for (MachineSettings.Adapter n1 : after.network())
        {
            MachineSettings.Adapter n0 = before.network().stream().filter(n -> n.slot() == n1.slot())
                                               .findFirst().orElse(null);
            if (n0 == null || n0.enabled() != n1.enabled() || !n0.adapterType().equals(n1.adapterType())
                || !n0.mac().equalsIgnoreCase(n1.mac()))
                out.add("Network: adapter " + (n1.slot() + 1) + "'s on/off, type and MAC address "
                        + only("powered off"));
        }

        if (!before.usbController().equals(after.usbController()))
            out.add("USB: the controller " + only("powered off"));

        if (!running && !before.sharedFolders().equals(after.sharedFolders()))
            out.add("Shared Folders: these " + only("powered off or running"));
        return out;
    }

    private static String only(String states)
    {
        return "can be changed only while the machine is " + states + ".";
    }

    /** The storage without what may change while the machine runs: removable media and Live CD/DVD. */
    private static List<MachineSettings.Controller> fixedStorage(List<MachineSettings.Controller> storage)
    {
        List<MachineSettings.Controller> out = new ArrayList<>();
        for (MachineSettings.Controller c : storage)
            out.add(c.withAttachments(c.attachments().stream()
                                       .map(a -> a.type().equals("HardDisk") ? a
                                                 : new MachineSettings.Attachment(a.port(), a.device(), a.type(), "",
                                                                                 "", a.nonRotational(),
                                                                                 a.hotPluggable(), false,
                                                                                 a.newDiskBytes()))
                                       .toList()));
        return out;
    }

    /** Each optical and floppy drive's medium, by controller and slot. */
    private static List<String> removableMedia(List<MachineSettings.Controller> storage)
    {
        List<String> out = new ArrayList<>();
        for (MachineSettings.Controller c : storage)
            for (MachineSettings.Attachment a : c.attachments())
                if (!a.type().equals("HardDisk"))
                    out.add(c.name() + "@" + a.port() + "." + a.device() + "=" + a.mediumLocation());
        return out;
    }
}
