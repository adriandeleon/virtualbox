package org.vboxfx.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.vboxfx.api.MachineSettings.Adapter;
import org.vboxfx.api.MachineSettings.Attachment;
import org.vboxfx.api.MachineSettings.BandwidthGroup;
import org.vboxfx.api.MachineSettings.Controller;

/**
 * Bandwidth groups: limits that the hard disks or network adapters assigned
 * to one share (VBoxManage bandwidthctl; the Qt GUI has no editor for them).
 * The rules are Main's (BandwidthControl::createBandwidthGroup) and the
 * network shaper's (PDM_NET_SHAPER_MAX_GROUPS, PDM_NET_SHAPER_MAX_NAME_LEN).
 */
public final class BandwidthCheck
{
    public static final String DISK = "Disk";
    public static final String NETWORK = "Network";

    /** Limits are entered in MB/s, as VBoxManage's "M": 2^20 bytes. */
    public static final long MB = 1L << 20;

    /** At most this many network groups; disk groups have no such limit. */
    public static final int MAX_NETWORK_GROUPS = 32;

    /** The longest name a network group can have. */
    public static final int MAX_NETWORK_NAME = 63;

    private BandwidthCheck()
    {
    }

    /** The limit in words: "20 MB/s", or for a network group with 0 "No limit". */
    public static String describe(BandwidthGroup g)
    {
        if (g.maxBytesPerSec() == 0)
            return g.type().equals(NETWORK) ? "No limit" : "Stopped";
        long mb = g.maxBytesPerSec() / MB;
        return mb * MB == g.maxBytesPerSec() ? mb + " MB/s"
                                             : String.format("%.2f MB/s", g.maxBytesPerSec() / (double) MB);
    }

    /** The names of the groups of this type, in order. */
    public static List<String> namesOf(List<BandwidthGroup> groups, String type)
    {
        return groups.stream().filter(g -> g.type().equals(type)).map(BandwidthGroup::name).toList();
    }

    /** How many disks and adapters use each group. */
    public static Map<String, Integer> uses(List<Controller> storage, List<Adapter> network)
    {
        List<String> names = new ArrayList<>();
        for (Controller c : storage)
            for (Attachment a : c.attachments())
                if (!a.bandwidthGroup().isEmpty())
                    names.add(a.bandwidthGroup());
        for (Adapter n : network)
            if (!n.bandwidthGroup().isEmpty())
                names.add(n.bandwidthGroup());
        return names.stream().collect(Collectors.toMap(Function.identity(), n -> 1, Integer::sum));
    }

    /** What is wrong with a name for a new group, "" if nothing. */
    public static String nameProblem(String name, String type, List<BandwidthGroup> existing)
    {
        if (name.isEmpty())
            return "A bandwidth group needs a name.";
        if (!name.equals(name.strip()))
            return "A bandwidth group's name cannot start or end with a space.";
        /* The name is a key in the VM's configuration tree, where / separates the levels. */
        if (name.contains("/"))
            return "A bandwidth group's name cannot contain /.";
        if (type.equals(NETWORK) && name.length() > MAX_NETWORK_NAME)
            return "A network group's name can have at most " + MAX_NETWORK_NAME + " characters.";
        if (existing.stream().anyMatch(g -> g.name().equals(name)))
            return "There is already a bandwidth group called \"" + name + "\".";
        return "";
    }

    /** Everything wrong with the groups and their use, in words prefixed "Storage: " or "Network: ". */
    public static List<String> problems(List<BandwidthGroup> groups, List<Controller> storage, List<Adapter> network)
    {
        List<String> out = new ArrayList<>();
        Set<String> names = new HashSet<>();
        int nets = 0;
        for (BandwidthGroup g : groups)
        {
            String page = g.type().equals(NETWORK) ? "Network: " : "Storage: ";
            if (!names.add(g.name()))
                out.add(page + "two bandwidth groups are called \"" + g.name() + "\".");
            String bad = nameProblem(g.name(), g.type(), List.of());
            if (!bad.isEmpty())
                out.add(page + bad.substring(0, 1).toLowerCase() + bad.substring(1));
            if (g.maxBytesPerSec() < 0)
                out.add(page + "the limit of " + g.name() + " cannot be negative.");
            /* A disk group with no bytes per second stops its disks altogether. */
            if (g.type().equals(DISK) && g.maxBytesPerSec() == 0)
                out.add(page + "the disk group " + g.name() + " needs a limit of at least 1 MB/s.");
            if (g.type().equals(NETWORK))
                nets++;
        }
        if (nets > MAX_NETWORK_GROUPS)
            out.add("Network: a machine can have at most " + MAX_NETWORK_GROUPS + " network bandwidth groups.");

        Set<String> disk = new HashSet<>(namesOf(groups, DISK));
        Set<String> net = new HashSet<>(namesOf(groups, NETWORK));
        for (Controller c : storage)
            for (Attachment a : c.attachments())
                if (!a.bandwidthGroup().isEmpty() && !disk.contains(a.bandwidthGroup()))
                    out.add("Storage: the disk on " + c.name() + " port " + a.port() + " is in bandwidth group \""
                            + a.bandwidthGroup() + "\", which is not a disk group.");
        for (Adapter n : network)
            if (!n.bandwidthGroup().isEmpty() && !net.contains(n.bandwidthGroup()))
                out.add("Network: adapter " + (n.slot() + 1) + " is in bandwidth group \"" + n.bandwidthGroup()
                        + "\", which is not a network group.");
        return out;
    }

    /** Whether before and after differ only in the groups' limits, which Main changes in any state. */
    public static boolean onlyLimits(List<BandwidthGroup> before, List<BandwidthGroup> after)
    {
        return before.stream().map(g -> g.withLimit(0)).toList()
                     .equals(after.stream().map(g -> g.withLimit(0)).toList());
    }
}
