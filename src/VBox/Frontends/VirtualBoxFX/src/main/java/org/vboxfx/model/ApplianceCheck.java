package org.vboxfx.model;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks for the Clone, Export and Import dialogs, in words; empty when the
 * input is fine. Main checks again, but some mistakes it does not catch: it
 * imports a machine with 0 MB of memory, for one.
 */
public final class ApplianceCheck
{
    /** Main's smallest guest memory, in MB. */
    public static final long MIN_MEMORY_MB = 4;

    private ApplianceCheck() {}

    /** A new machine name: not blank, no path separators, not another machine's. */
    public static List<String> machineName(String name, Set<String> otherNames)
    {
        String n = name.strip();
        if (n.isEmpty())
            return List.of("Give the machine a name.");
        if (n.contains("/") || n.contains("\\"))
            return List.of("A machine name cannot contain / or \\.");
        if (otherNames.contains(n))
            return List.of("Another machine is already called " + n + ".");
        return List.of();
    }

    public static List<String> export(String path, int machines, boolean exists)
    {
        List<String> p = new ArrayList<>();
        if (machines == 0)
            p.add("Choose at least one machine to export.");
        String lower = path.strip().toLowerCase(Locale.ROOT);
        if (lower.isEmpty())
            p.add("Choose where to save the appliance.");
        else if (!absolute(path.strip()))
            p.add("The file needs a full path, starting with /.");
        else if (!lower.endsWith(".ova") && !lower.endsWith(".ovf"))
            p.add("The file name must end in .ova (one file) or .ovf (disks in separate files).");
        else if (exists)
            p.add("A file with this name already exists; choose another name.");
        return p;
    }

    /**
     * The names machines get in an appliance being exported: each needs one,
     * and no two can share one (it is the virtual system's id in the OVF).
     */
    public static List<String> exportNames(List<String> names)
    {
        List<String> p = new ArrayList<>();
        if (names.stream().anyMatch(String::isBlank))
            p.add("Each machine needs a name in the appliance (Appliance details).");
        Set<String> twice = duplicates(names.stream().filter(n -> !n.isBlank()).toList());
        if (!twice.isEmpty())
            p.add("Two machines would be called " + String.join(", ", new java.util.TreeSet<>(twice))
                  + " in the appliance; give each its own name.");
        return p;
    }

    /**
     * One machine of an appliance being imported. otherNames holds existing
     * machines and the appliance's other machines. memoryMb and cpus are as
     * typed, -1 when not numbers.
     */
    public static List<String> importedMachine(String label, String name, Set<String> otherNames, long memoryMb,
                                               long cpus)
    {
        List<String> p = new ArrayList<>();
        for (String s : machineName(name, otherNames))
            p.add(label + ": " + s);
        if (memoryMb < MIN_MEMORY_MB)
            p.add(label + ": memory must be at least " + MIN_MEMORY_MB + " MB.");
        if (cpus < 1)
            p.add(label + ": it needs at least one processor.");
        return p;
    }

    /**
     * One disk of a machine being imported. path is the file it will be
     * written to as typed (Main reads a relative one from the machine's
     * folder), finalPath that file in full after the conversion to VDI (see
     * targetPath), exists whether finalPath exists. controller is the
     * position of its controller entry, port the port on it, maxPorts the
     * ports that controller has; moved says whether the user changed the port.
     */
    public record Disk(String label, String path, String finalPath, boolean exists, int controller, long port,
                       long maxPorts, boolean moved) {}

    /** Main's raw formats, which an import never converts to VDI (the RAW backend's extensions). */
    private static final Set<String> RAW = Set.of("iso", "cdr", "img", "ima", "dsk", "flp", "vfd");

    /**
     * The folder an imported machine is made in, as
     * IVirtualBox::composeMachineFilename puts it: the base folder, the
     * primary group (unless it is "/") and the machine's name.
     */
    public static String machineFolder(String baseFolder, String group, String name)
    {
        String g = group.strip();
        String folder = baseFolder.strip();
        if (!g.isEmpty() && !g.equals("/"))
            folder += g;
        return folder + "/" + name.strip();
    }

    /**
     * The file Main writes a disk to: a relative path is taken from the
     * machine's folder, and with "Convert disks to VDI" a disk that is not a
     * raw image gets the .vdi extension instead of its own
     * (Appliance::i_importOneDiskImage).
     */
    public static String targetPath(String folder, String path, boolean toVdi)
    {
        String p = path.strip();
        if (!p.isEmpty() && !absolute(p))
            p = folder + "/" + p;
        return targetPath(p, toVdi);
    }

    /** As above, for a full path. */
    public static String targetPath(String path, boolean toVdi)
    {
        String p = path.strip();
        String extension = extension(p);
        if (!toVdi || extension.isEmpty() || RAW.contains(extension.toLowerCase(Locale.ROOT)))
            return p;
        return p.substring(0, p.length() - extension.length()) + "vdi";
    }

    /**
     * The disks of one machine being imported. finalPathsTwice holds the
     * files that more than one disk of the appliance would be written to.
     * Main refuses a disk without an extension, a file that exists, and a
     * moved disk on a port its controller does not have; two disks moved to
     * the same port would end up in the same place.
     */
    public static List<String> disks(String label, List<Disk> disks, Set<String> finalPathsTwice)
    {
        List<String> p = new ArrayList<>();
        Set<String> ports = new HashSet<>();
        for (Disk d : disks)
        {
            String where = label + ": " + d.label();
            String path = d.path().strip();
            if (path.isEmpty())
                p.add(where + " needs a file to be written to.");
            else if (extension(path).isEmpty())
                p.add(where + " needs a file name with an extension, such as .vmdk or .vdi.");
            else if (d.exists())
                p.add(where + ": " + d.finalPath() + " already exists; choose another file.");
            else if (finalPathsTwice.contains(d.finalPath()))
                p.add(where + ": another disk is also written to " + d.finalPath() + ".");
            if (d.moved() && d.port() >= d.maxPorts())
                p.add(where + ": this controller has ports 0 to " + (d.maxPorts() - 1) + " only.");
            if (d.moved() && !ports.add(d.controller() + ":" + d.port()))
                p.add(where + ": another disk is already on this controller and port.");
        }
        return p;
    }

    /**
     * A machine's primary group as Main checks it
     * (VirtualBox::i_validateMachineGroup): "/" or a path of valid group
     * names, without a trailing /; a group above the last cannot share its
     * name with a machine.
     */
    public static List<String> primaryGroup(String label, String group, Set<String> machineNames)
    {
        String g = group.strip();
        if (g.equals("/"))
            return List.of();
        if (!g.startsWith("/") || g.endsWith("/"))
            return List.of(label + ": the group must start with / and not end with one, such as /Servers/Web.");
        String[] parts = g.substring(1).split("/", -1);
        for (int i = 0; i < parts.length; i++)
        {
            String problem = GroupMoves.nameProblem(parts[i], i < parts.length - 1 ? machineNames : Set.of());
            if (problem != null)
                return List.of(label + ": " + problem);
        }
        return List.of();
    }

    private static String extension(String path)
    {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot <= 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1);
    }

    /** Names that appear more than once, for importing several machines at once. */
    public static Set<String> duplicates(List<String> names)
    {
        Set<String> seen = new HashSet<>();
        Set<String> twice = new HashSet<>();
        for (String n : names)
            if (!seen.add(n.strip()))
                twice.add(n.strip());
        return twice;
    }

    private static boolean absolute(String path)
    {
        try
        {
            return Path.of(path).isAbsolute();
        }
        catch (InvalidPathException e)
        {
            return false;
        }
    }
}
