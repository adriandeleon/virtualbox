package org.vboxfx.model;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks for the Tools window's dialogs: new and resized disks, NAT networks
 * and host-only interfaces. Each returns what is wrong in words, empty when
 * the input is fine. Main checks again; this is for saying it early and
 * plainly.
 */
public final class ToolsCheck
{
    private static final List<String> DISK_EXTENSIONS = List.of(".vdi", ".vmdk", ".vhd");
    private static final long MB = 1024L * 1024;

    private ToolsCheck() {}

    public static List<String> newDisk(String path, long sizeMb, boolean exists)
    {
        List<String> p = new ArrayList<>();
        String lower = path.strip().toLowerCase(Locale.ROOT);
        if (lower.isEmpty())
            p.add("Choose where to save the disk.");
        else if (!Path.of(path.strip()).isAbsolute())
            p.add("The disk file needs a full path, starting with /.");
        else if (DISK_EXTENSIONS.stream().noneMatch(lower::endsWith))
            p.add("The file name must end in .vdi, .vmdk or .vhd; that sets the disk format.");
        else if (exists)
            p.add("A file with this name already exists.");
        if (sizeMb < 4)
            p.add("The disk must be at least 4 MB.");
        return p;
    }

    public static List<String> resize(long currentBytes, long newBytes)
    {
        if (newBytes <= currentBytes)
            return List.of("A disk can only grow: choose more than " + (currentBytes + MB - 1) / MB + " MB.");
        return List.of();
    }

    /** The disk formats a copy can be made in, by file extension. */
    public static String formatFor(String path)
    {
        String lower = path.strip().toLowerCase(Locale.ROOT);
        return lower.endsWith(".vmdk") ? "VMDK" : lower.endsWith(".vhd") ? "VHD" : "VDI";
    }

    /** A copy goes to a new file whose extension (.vdi, .vmdk, .vhd) sets the format. */
    public static List<String> copy(String path, String sourcePath, boolean exists)
    {
        List<String> p = newDisk(path, 4, exists);
        if (p.isEmpty() && same(path.strip(), sourcePath))
            p.add("Choose another file: this is the disk being copied.");
        return p;
    }

    /**
     * A move goes to a new path in an existing folder, keeping the file's
     * extension: Main moves the file but does not convert it.
     */
    public static List<String> move(String path, String sourcePath, boolean exists, boolean folderExists)
    {
        String target = path.strip();
        if (target.isEmpty())
            return List.of("Choose where to move the file.");
        if (!Path.of(target).isAbsolute())
            return List.of("The new location needs a full path, starting with /.");
        if (same(target, sourcePath))
            return List.of("Choose another location: the file is already there.");
        List<String> p = new ArrayList<>();
        if (!extension(target).equals(extension(sourcePath)))
            p.add("Keep the extension " + extension(sourcePath) + ": moving does not convert the file.");
        if (!folderExists)
            p.add("The folder does not exist.");
        else if (exists)
            p.add("A file with this name already exists.");
        return p;
    }

    private static boolean same(String a, String b)
    {
        return Path.of(a).normalize().equals(Path.of(b).normalize());
    }

    private static String extension(String path)
    {
        String name = Path.of(path).getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot);
    }

    /** The types (MediumType names) a medium of this device type can have. */
    public static List<String> mediumTypes(String deviceType)
    {
        return switch (deviceType)
        {
            case "HardDisk" -> List.of("Normal", "Immutable", "Writethrough", "Shareable", "MultiAttach");
            case "Floppy" -> List.of("Writethrough", "Readonly");
            default -> List.of("Readonly");
        };
    }

    /**
     * Why the medium's type cannot become type, or "" if Main allows it
     * (Medium::setType): differencing images and media used by several
     * machines keep theirs; Immutable and MultiAttach need it detached;
     * Writethrough, Shareable and Readonly need it without snapshots;
     * Shareable needs a pre-allocated image.
     */
    public static String typeProblem(String deviceType, String type, int machineCount, boolean hasChildren,
                                     boolean fixed, boolean differencing)
    {
        if (!mediumTypes(deviceType).contains(type))
            return "This kind of medium cannot be " + type + ".";
        if (differencing)
            return "A differencing image (made by a snapshot) keeps the type of its parent.";
        if (machineCount > 1)
            return "Used by " + machineCount + " machines: release it from all but one first.";
        if ((type.equals("Immutable") || type.equals("MultiAttach")) && machineCount > 0)
            return "Release it from its machine first: " + type + " disks are attached through a differencing image.";
        if ((type.equals("Writethrough") || type.equals("Shareable") || type.equals("Readonly")) && hasChildren)
            return "It has snapshot images; delete those snapshots first.";
        if (type.equals("Shareable") && !fixed)
            return "Only a pre-allocated (fixed size) disk can be shareable.";
        return "";
    }

    /** Main can compact VDI and VHD images only (the other formats have no compact in their backend). */
    public static boolean canCompact(String format)
    {
        return format.equalsIgnoreCase("VDI") || format.equalsIgnoreCase("VHD");
    }

    /** cidr is the IPv4 prefix, such as 10.0.2.0/24. */
    public static List<String> natNetwork(String name, String cidr, Set<String> otherNames)
    {
        List<String> p = new ArrayList<>();
        if (name.isBlank())
            p.add("Give the network a name.");
        else if (otherNames.contains(name.strip()))
            p.add("Another NAT network is already called " + name.strip() + ".");
        String[] parts = cidr.strip().split("/", -1);
        long ip = parts.length == 2 ? ipv4(parts[0]) : -1;
        int bits = parts.length == 2 ? intOr(parts[1], -1) : -1;
        if (ip < 0 || bits < 8 || bits > 30)
            p.add("Write the prefix as an IPv4 network and size, such as 10.0.2.0/24 (the size from 8 to 30).");
        else if ((ip & ~mask(bits) & 0xFFFFFFFFL) != 0)
            p.add("Use the network's first address: " + text(ip & mask(bits)) + "/" + bits + ".");
        return p;
    }

    /** All addresses are dotted IPv4; the DHCP ones are checked only when dhcp is on. */
    public static List<String> hostOnly(String address, String netmask, boolean dhcp, String server, String lower,
                                        String upper)
    {
        List<String> p = new ArrayList<>();
        long ip = ipv4(address);
        long mask = ipv4(netmask);
        if (ip < 0)
            p.add("The host's IPv4 address is not valid.");
        if (mask < 0 || !contiguous(mask))
            p.add("The network mask is not valid, such as 255.255.255.0.");
        if (!dhcp || !p.isEmpty())
            return p;
        long s = ipv4(server);
        long lo = ipv4(lower);
        long hi = ipv4(upper);
        if (s < 0 || lo < 0 || hi < 0)
        {
            p.add("The DHCP server and address range need valid IPv4 addresses.");
            return p;
        }
        long net = ip & mask;
        if ((s & mask) != net || (lo & mask) != net || (hi & mask) != net)
            p.add("The DHCP server and range must be in the host's network, " + text(net) + ".");
        else if (lo > hi)
            p.add("The lower address of the DHCP range must come before the upper one.");
        else if (s >= lo && s <= hi)
            p.add("The DHCP server's own address must be outside the range it hands out.");
        else if (s == ip)
            p.add("The DHCP server needs an address of its own, not the host's.");
        return p;
    }

    /** The address as a number, or -1 if it is not a dotted IPv4 address. */
    public static long ipv4(String text)
    {
        String[] parts = text.strip().split("\\.", -1);
        if (parts.length != 4)
            return -1;
        long v = 0;
        for (String part : parts)
        {
            int n = part.length() > 3 ? -1 : intOr(part, -1);
            if (n < 0 || n > 255)
                return -1;
            v = v << 8 | n;
        }
        return v;
    }

    public static String text(long ip)
    {
        return (ip >> 24 & 255) + "." + (ip >> 16 & 255) + "." + (ip >> 8 & 255) + "." + (ip & 255);
    }

    private static long mask(int bits)
    {
        return 0xFFFFFFFFL << (32 - bits) & 0xFFFFFFFFL;
    }

    private static boolean contiguous(long mask)
    {
        long inverted = ~mask & 0xFFFFFFFFL;
        return mask != 0 && (inverted & (inverted + 1)) == 0;
    }

    private static int intOr(String s, int fallback)
    {
        if (s.isEmpty() || !s.chars().allMatch(Character::isDigit))
            return fallback;
        try
        {
            return Integer.parseInt(s);
        }
        catch (NumberFormatException e)
        {
            return fallback;
        }
    }
}
