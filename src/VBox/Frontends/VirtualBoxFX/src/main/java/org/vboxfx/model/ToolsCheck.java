package org.vboxfx.model;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.NatNetworkInfo;

/**
 * Checks for the Tools window's dialogs: new, copied and resized media, NAT
 * networks and their rules, and host-only interfaces. Each returns what is
 * wrong in words, empty when the input is fine. Main checks again; this is
 * for saying it early and plainly.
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

    /** Main can keep only VMDK disks in files of up to 2 GB (CreateSplit2G). */
    public static boolean canSplit(String path)
    {
        return path.strip().toLowerCase(Locale.ROOT).endsWith(".vmdk");
    }

    /** A copy made bigger than the disk (newBytes); 0 keeps its size. */
    public static List<String> copySize(long currentBytes, long newBytes)
    {
        if (newBytes == 0)
            return List.of();
        if (newBytes <= currentBytes)
            return List.of("A copy can only be bigger: choose more than " + (currentBytes + MB - 1) / MB + " MB.");
        return List.of();
    }

    /** The extensions Main's RAW backend takes for an optical (DVD) or floppy image. */
    public static List<String> imageExtensions(String deviceType)
    {
        return deviceType.equals("Floppy") ? List.of(".img", ".ima", ".dsk", ".flp", ".vfd") : List.of(".iso", ".cdr");
    }

    /** An optical or floppy image is copied as it is, to a new file with one of its kind's extensions. */
    public static List<String> copyImage(String path, String sourcePath, boolean exists, String deviceType)
    {
        String target = path.strip();
        List<String> p = new ArrayList<>();
        List<String> extensions = imageExtensions(deviceType);
        if (target.isEmpty())
            p.add("Choose where to save the copy.");
        else if (!Path.of(target).isAbsolute())
            p.add("The copy needs a full path, starting with /.");
        else if (!extensions.contains(extension(target)))
            p.add("The file name must end in " + String.join(", ", extensions.subList(0, extensions.size() - 1))
                  + " or " + extensions.getLast() + ".");
        else if (same(target, sourcePath))
            p.add("Choose another file: this is the image being copied.");
        else if (exists)
            p.add("A file with this name already exists.");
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

    /**
     * A NAT network's IPv6 prefix, checked as Main checks it
     * (NATNetwork::setIPv6Prefix): an address with no length or /64, unicast
     * (global 2000::/3 or local fc00::/7), and nothing in its last 64 bits.
     * Empty leaves Main's own, which it derives from the IPv4 prefix.
     */
    public static List<String> natIPv6Prefix(String prefix)
    {
        String t = prefix.strip();
        if (t.isEmpty())
            return List.of();
        String[] parts = t.split("/", -1);
        byte[] a = parts.length <= 2 ? ipv6(parts[0]) : null;
        if (a == null || parts.length == 2 && intOr(parts[1], -1) != 64)
            return List.of("Write the IPv6 prefix as a /64 network, such as fd17:625c:f037:2::/64.");
        if ((a[0] & 0xe0) != 0x20 && (a[0] & 0xfe) != 0xfc)
            return List.of("The IPv6 prefix must be a unicast one: global (2000::/3) or local (fc00::/7).");
        for (int i = 8; i < 16; i++)
            if (a[i] != 0)
                return List.of("The last 64 bits of the IPv6 prefix must be zero, such as "
                               + "fd17:625c:f037:2::/64.");
        return List.of();
    }

    /**
     * A NAT network's port-forwarding rules, as the Qt GUI checks them
     * (UIPortForwardingTable::validate, with no empty guest IPs) plus Main's
     * refusals: names without commas and different, ports from 1, a host IP
     * empty or of the table's family, a guest IP of that family (and, for
     * IPv4, in the network), and no two rules on one protocol, host port and
     * host IP. cidr is the network's IPv4 prefix, when it is valid.
     */
    public static List<String> natRules(List<MachineSettings.PortForward> rules, boolean v6, String cidr)
    {
        List<String> p = new ArrayList<>();
        String family = v6 ? "IPv6" : "IPv4";
        Set<String> names = new HashSet<>();
        Set<String> hostPorts = new HashSet<>();
        String[] net = cidr.strip().split("/", -1);
        long netIp = net.length == 2 ? ipv4(net[0]) : -1;
        int bits = net.length == 2 ? intOr(net[1], -1) : -1;
        for (MachineSettings.PortForward r : rules)
        {
            String where = family + " rule \"" + r.name() + "\": ";
            if (r.name().isBlank())
            {
                where = "An unnamed " + family + " rule: ";
                p.add("Every " + family + " port-forwarding rule needs a name.");
            }
            else if (r.name().contains(","))
                p.add(where + "a name cannot contain a comma.");
            else if (!names.add(r.name()))
                p.add("Two " + family + " rules are called \"" + r.name() + "\".");
            if (r.hostPort() < 1 || r.hostPort() > 65535 || r.guestPort() < 1 || r.guestPort() > 65535)
                p.add(where + "ports go from 1 to 65535.");
            if (!r.hostIp().isBlank() && !(v6 ? ipv6(r.hostIp()) != null : ipv4(r.hostIp()) >= 0))
                p.add(where + "the host IP must be empty or an " + family + " address.");
            if (r.guestIp().isBlank())
                p.add(where + "give the guest's " + family + " address on this network.");
            else if (v6 ? ipv6(r.guestIp()) == null : ipv4(r.guestIp()) < 0)
                p.add(where + "the guest IP must be an " + family + " address.");
            else if (!v6 && netIp >= 0 && bits >= 8 && bits <= 30
                     && (ipv4(r.guestIp()) & mask(bits)) != (netIp & mask(bits)))
                p.add(where + "the guest IP must be in the network, " + text(netIp & mask(bits)) + "/" + bits + ".");
            if (!hostPorts.add(r.protocol() + " " + r.hostIp().strip() + " " + r.hostPort()))
                p.add(where + "another rule already forwards " + r.protocol() + " host port " + r.hostPort()
                      + (r.hostIp().isBlank() ? "" : " on " + r.hostIp().strip()) + ".");
        }
        return p;
    }

    /**
     * A NAT network's loopback mappings, as Main and the NAT service take
     * them (NATNetwork::addLocalMapping, VBoxNetSlirpNAT::initIPv4LoopbackMap):
     * each a 127.x.y.z address, once, at an offset inside the network that
     * is not the network's own address, its gateway (1), its DNS address (3)
     * or its broadcast address, and no two at one offset. cidr is the
     * network's IPv4 prefix; the offsets are checked only when it is valid.
     */
    public static List<String> natLoopbacks(List<NatNetworkInfo.Loopback> loopbacks, String cidr)
    {
        List<String> p = new ArrayList<>();
        String[] net = cidr.strip().split("/", -1);
        long netIp = net.length == 2 ? ipv4(net[0]) : -1;
        int bits = net.length == 2 ? intOr(net[1], -1) : -1;
        long size = netIp >= 0 && bits >= 8 && bits <= 30 ? 1L << (32 - bits) : -1;
        Set<String> addresses = new HashSet<>();
        Set<Integer> offsets = new HashSet<>();
        for (NatNetworkInfo.Loopback l : loopbacks)
        {
            long a = ipv4(l.address());
            String where = "Loopback " + l.address().strip() + ": ";
            if (a < 0 || a >>> 24 != 127)
                p.add(where + "the host address must be a loopback one, such as 127.0.0.1 or 127.0.1.1.");
            else if (!addresses.add(text(a)))
                p.add("Two loopback mappings are for " + text(a) + ".");
            if (l.offset() == 1 || l.offset() == 3)
                p.add(where + "offset " + l.offset() + " is the network's "
                      + (l.offset() == 1 ? "gateway" : "DNS address") + "; use 2 or 4 and up.");
            else if (l.offset() < 1 || size > 0 && l.offset() >= size - 1)
                p.add(where + "the offset must give an address inside the network"
                      + (size > 0 ? ", from 2 to " + (size - 2) + "." : "."));
            else if (!offsets.add(l.offset()))
                p.add("Two loopback mappings use offset " + l.offset() + ".");
        }
        return p;
    }

    /** The address offset steps into the network of cidr, such as 10.0.2.2 for 2; "" if cidr is not valid. */
    public static String natAddress(String cidr, int offset)
    {
        String[] net = cidr.strip().split("/", -1);
        long netIp = net.length == 2 ? ipv4(net[0]) : -1;
        int bits = net.length == 2 ? intOr(net[1], -1) : -1;
        if (netIp < 0 || bits < 8 || bits > 30 || offset < 0 || offset >= 1L << (32 - bits))
            return "";
        return text((netIp & mask(bits)) + offset);
    }

    /** The 16 bytes of a literal IPv6 address, or null; never looks a name up. */
    static byte[] ipv6(String text)
    {
        String t = text.strip();
        if (!t.contains(":") || !t.matches("[0-9A-Fa-f:.]+"))
            return null;
        try
        {
            InetAddress a = Inet6Address.ofLiteral(t);
            return a instanceof Inet6Address ? a.getAddress() : null;
        }
        catch (IllegalArgumentException e)
        {
            return null;
        }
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
