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
