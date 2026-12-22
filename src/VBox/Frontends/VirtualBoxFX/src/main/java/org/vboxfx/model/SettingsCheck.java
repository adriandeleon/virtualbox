package org.vboxfx.model;

import java.io.File;
import java.math.BigInteger;
import java.net.Inet6Address;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.api.WindowSettings;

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
        /* The Qt GUI turns these on by itself; the dialog does too, so these catch only what it missed. */
        if (!sys.ioApic() && sys.cpus() > 1)
            out.add("System: more than one processor needs the I/O APIC.");
        if (!sys.ioApic() && sys.chipset().equals("ICH9"))
            out.add("System: the ICH9 chipset needs the I/O APIC.");
        if (sys.nestedHwVirt() && !sys.nestedPaging() && o.hostNestedPaging())
            out.add("System: nested VT-x/AMD-V needs nested paging (Acceleration).");
        /* As the Qt GUI's isHIDEnabled: anything but a PS/2 mouse is (also) a USB device. */
        if (!sys.pointingDevice().equals("PS2Mouse") && !sys.pointingDevice().equals("None")
            && s.usbController().equals(MachineSettings.USB_NONE))
            out.add("System: a USB pointing device needs a USB controller (USB page).");
        if (sys.keyboard().equals("USBKeyboard") && s.usbController().equals(MachineSettings.USB_NONE))
            out.add("System: a USB keyboard needs a USB controller (USB page).");
        if (sys.executionCap() < 1 || sys.executionCap() > 100)
            out.add("System: the execution cap must be between 1 and 100%.");
        if (sys.cpuHotPlug())
        {
            List<Long> ids = sys.attachedCpus();
            if (!ids.contains(0L))
                out.add("System: processor 0 is always attached.");
            if (ids.stream().anyMatch(id -> id < 0 || id >= sys.cpus()) || new HashSet<>(ids).size() != ids.size())
                out.add("System: only processors 0 to " + (sys.cpus() - 1) + " can be attached.");
        }
        String debug = paravirtDebugProblem(sys.paravirtDebug());
        if (!debug.isEmpty())
            out.add("System: " + debug);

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
        out.addAll(BandwidthCheck.problems(s.bandwidthGroups(), s.storage(), s.network()));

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
                    case "Generic" -> out.add(where + "choose or name the generic driver.");
                    default -> { /* No name needed. */ }
                }
            String mac = n.mac();
            if (!mac.matches("[0-9A-Fa-f]{12}"))
                out.add(where + "the MAC address must be 12 hexadecimal digits.");
            else if ((Integer.parseInt(mac.substring(0, 2), 16) & 1) != 0)
                out.add(where + "the MAC address cannot be a multicast address (its first byte must be even).");
        }

        for (MachineSettings.Adapter n : s.network())
            out.addAll(portForwardProblems(n));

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
        out.addAll(usbFilterProblems(s.usbFilters()));
        out.addAll(serialPortProblems(s.serialPorts()));
        out.addAll(remoteDisplayProblems(s.remoteDisplay()));
        out.addAll(recordingProblems(s.recording()));
        out.addAll(windowProblems(s.window()));
        return out;
    }

    /**
     * A filter field that is not one number, as Main's USBFilter parses it:
     * expressions joined by "|", each optionally after "int:", each a
     * number N, a range M-N or M,N (both mean M to N), -N, or M- (only
     * last). Numbers here are decimal, 0x hexadecimal or 0 octal.
     */
    private static final Pattern USB_EXPRESSION;
    static
    {
        String n = "\\s*(0[xX][0-9a-fA-F]+|0[0-7]*|[1-9][0-9]*)\\s*";
        String term = "(int:)?\\s*(-" + n + "|" + n + "|" + n + "[-,]" + n + ")";
        USB_EXPRESSION = Pattern.compile("(" + term + "\\|)*(" + term + "|(int:)?" + n + "-)");
    }

    /** Ports and port ranges, comma-separated, as the Qt GUI takes them for the remote display. */
    private static final Pattern VRDE_PORTS = Pattern.compile("(\\d{1,5}(-\\d{1,5})?)(,\\d{1,5}(-\\d{1,5})?)*");

    static List<String> usbFilterProblems(List<MachineSettings.UsbFilter> filters)
    {
        List<String> out = new ArrayList<>();
        for (MachineSettings.UsbFilter f : filters)
        {
            String where = "USB, filter \"" + f.name() + "\": ";
            if (f.name().isBlank())
            {
                out.add("USB: every filter needs a name.");
                where = "USB, an unnamed filter: ";
            }
            for (String[] field : new String[][] { { "vendor ID", f.vendorId() }, { "product ID", f.productId() },
                                                   { "revision", f.revision() }, { "port", f.port() } })
                if (!usbFieldOk(field[1]))
                    out.add(where + "the " + field[0] + " must be one hexadecimal number up to FFFF (such as "
                            + "046D), or ranges such as 0x10-0x1F joined by |.");
        }
        return out;
    }

    /**
     * Whether Main takes this ID, revision or port field. Main reads a field
     * that is one number as hexadecimal ("046D", "0x046D") up to FFFF;
     * anything else is an expression, where a number without 0x is decimal.
     * The Qt GUI's pattern also passes "0-ff" and "1,2,3", which Main
     * refuses (and a debug VBoxSVC asserts on "0-ff").
     */
    static boolean usbFieldOk(String value)
    {
        String t = value.strip();
        if (t.isEmpty())
            return true;
        if (t.matches("(0[xX])?[0-9a-fA-F]+"))
            return new BigInteger(t.replaceFirst("^0[xX]", ""), 16).compareTo(BigInteger.valueOf(0xFFFF)) <= 0;
        return USB_EXPRESSION.matcher(t).matches();
    }

    /**
     * The window's close settings, as the Qt close dialog (UIVMCloseDialog)
     * uses them: it is empty, and closing the window does nothing, unless it
     * offers Save State or Power Off (Detach is only there for a detachable
     * window, Shut Down only while the guest listens); and a default action
     * it does not offer is ignored, so the window would ask after all.
     */
    public static List<String> windowProblems(WindowSettings w)
    {
        List<String> out = new ArrayList<>();
        if (!w.isCloseOffered("SaveState") && !w.isCloseOffered("PowerOff"))
            out.add("User Interface: the close dialog must offer to save the state or power off, or closing the "
                    + "window does nothing.");
        if (!w.defaultCloseAction().isEmpty() && !w.isCloseOffered(w.defaultCloseAction()))
            out.add("User Interface: closing the window cannot default to an action the close dialog does not "
                    + "offer.");
        return out;
    }

    /**
     * An adapter's NAT rules, checked as the Qt GUI checks them
     * (UIPortForwardingTable::validate) plus Main's own refusals: a name
     * without commas, different names, ports from 1, IPs empty or literal
     * IPv4 or IPv6 addresses, and no two rules on one protocol, host port
     * and host IP. Checked whatever the attachment, as they are kept.
     */
    public static List<String> portForwardProblems(MachineSettings.Adapter n)
    {
        List<String> out = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Set<String> hostPorts = new HashSet<>();
        for (MachineSettings.PortForward r : n.portForwards())
        {
            String where = "Network, Adapter " + (n.slot() + 1) + ", rule \"" + r.name() + "\": ";
            if (r.name().isBlank())
            {
                where = "Network, Adapter " + (n.slot() + 1) + ", an unnamed rule: ";
                out.add("Network, Adapter " + (n.slot() + 1) + ": every port-forwarding rule needs a name.");
            }
            else if (r.name().contains(","))
                out.add(where + "a name cannot contain a comma.");
            else if (!names.add(r.name()))
                out.add("Network, Adapter " + (n.slot() + 1) + ": two rules are called \"" + r.name() + "\".");
            if (r.hostPort() < 1 || r.hostPort() > 65535 || r.guestPort() < 1 || r.guestPort() > 65535)
                out.add(where + "ports go from 1 to 65535.");
            if (!ipOk(r.hostIp()))
                out.add(where + "the host IP must be empty or an IPv4 or IPv6 address.");
            if (!ipOk(r.guestIp()))
                out.add(where + "the guest IP must be empty or an IPv4 or IPv6 address.");
            if (!hostPorts.add(r.protocol() + " " + r.hostIp().strip() + " " + r.hostPort()))
                out.add(where + "another rule already forwards " + r.protocol() + " host port " + r.hostPort()
                        + (r.hostIp().isBlank() ? "" : " on " + r.hostIp().strip()) + ".");
        }
        return out;
    }

    /** Empty, or a literal address: IPv4 in four parts, as RTNetIsIPv4AddrStr wants, or IPv6. */
    static boolean ipOk(String ip)
    {
        String t = ip.strip();
        if (t.isEmpty())
            return true;
        if (t.matches("((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)"))
            return true;
        if (!t.contains(":") || !t.matches("[0-9A-Fa-f:.]+"))
            return false;
        try
        {
            /* A literal only: ofLiteral never looks a name up. */
            Inet6Address.ofLiteral(t);
            return true;
        }
        catch (IllegalArgumentException e)
        {
            return false;
        }
    }

    /** The keys Main's Hyper-V interface takes (ConsoleImplConfigX86); any other stops the machine from starting. */
    public static final List<String> PARAVIRT_DEBUG_KEYS = List.of("enabled", "address", "port", "vendor",
                                                                   "vsinterface", "hypercallinterface");

    /**
     * What is wrong with paravirtualization debug options, or "": a list of
     * key=value separated by commas, with keys Main knows and a port from 1
     * to 65535. As Main's Utf8Str::parseKeyValue, spaces are part of a key
     * or value and empty items are skipped.
     */
    public static String paravirtDebugProblem(String options)
    {
        for (String item : options.split(",", -1))
        {
            if (item.isEmpty())
                continue;
            int eq = item.indexOf('=');
            if (eq <= 0)
                return "each debug option must be key=value, separated by commas, without spaces (\"" + item
                       + "\" is not).";
            String key = item.substring(0, eq), value = item.substring(eq + 1);
            if (!key.equals(key.strip()))
                return "debug options take no spaces around their names (\"" + key + "\").";
            if (!PARAVIRT_DEBUG_KEYS.contains(key))
                return "\"" + key + "\" is not a debug option; the options are "
                       + String.join(", ", PARAVIRT_DEBUG_KEYS) + ".";
            if (key.equals("port") && !(value.matches("[0-9]{1,5}") && Integer.parseInt(value) >= 1
                                        && Integer.parseInt(value) <= 65535))
                return "the debug port must be a number from 1 to 65535.";
            if (List.of("enabled", "vsinterface", "hypercallinterface").contains(key) && !value.matches("[01]"))
                return "the debug option " + key + " must be 0 or 1.";
        }
        return "";
    }

    static List<String> serialPortProblems(List<MachineSettings.SerialPort> ports)
    {
        List<String> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        Set<String> paths = new HashSet<>();
        for (MachineSettings.SerialPort p : ports)
        {
            if (!p.enabled())
                continue;
            String where = "Serial Ports, Port " + (p.slot() + 1) + ": ";
            if (p.irq() < 0 || p.irq() > 255)
                out.add(where + "the IRQ must be between 0 and 255.");
            if (p.ioAddress() < 0 || p.ioAddress() > 0xFFFF)
                out.add(where + "the I/O port must be between 0x0 and 0xFFFF.");
            if (!used.add(p.irq() + "/" + p.ioAddress()))
                out.add(where + "another port has the same IRQ and I/O port.");
            if (!p.hostMode().equals("Disconnected"))
            {
                if (p.path().isBlank())
                    out.add(where + (p.hostMode().equals("TCP") ? "give the TCP port or address."
                                                                 : "give the path on the host."));
                else if (!paths.add(p.path().strip()))
                    out.add(where + "another port uses the same path or address.");
            }
        }
        return out;
    }

    static List<String> remoteDisplayProblems(MachineSettings.RemoteDisplay r)
    {
        List<String> out = new ArrayList<>();
        if (!r.enabled())
            return out;
        if (!VRDE_PORTS.matcher(r.ports().strip()).matches())
            out.add("Display, Remote Display: the server port must be port numbers or ranges (such as 3389 or "
                    + "5000-5050), separated by commas.");
        else
            for (String n : r.ports().strip().split("[,-]"))
                if (Integer.parseInt(n) > 65535)
                {
                    out.add("Display, Remote Display: port numbers go up to 65535.");
                    break;
                }
        if (r.authTimeoutMs() < 0)
            out.add("Display, Remote Display: the authentication timeout cannot be negative.");
        if (r.address().strip().contains(" ") || r.address().strip().contains(","))
            out.add("Display, Remote Display: the address must be one host address or name.");
        if (r.videoChannel() && (r.videoQuality() < 10 || r.videoQuality() > 100))
            out.add("Display, Remote Display: the video quality must be between 10 and 100.");
        return out;
    }

    /** Qt's limits: frames 16x16 to 2880x1800, 1 to 30 frames a second, 32 to 2048 kbps. */
    static List<String> recordingProblems(MachineSettings.Recording r)
    {
        List<String> out = new ArrayList<>();
        if (!r.enabled())
            return out;
        String where = "Display, Recording: ";
        if (!r.video() && !r.audio())
            out.add(where + "record video, audio or both.");
        if (!r.screens().contains(true))
            out.add(where + "choose at least one screen to record.");
        if (!r.file().isBlank() && !new File(r.file()).isAbsolute())
            out.add(where + "the file needs a full path.");
        if (r.video())
        {
            if (r.width() < 16 || r.width() > 2880 || r.height() < 16 || r.height() > 1800)
                out.add(where + "the frame size must be between 16 x 16 and 2880 x 1800.");
            if (r.fps() < 1 || r.fps() > 30)
                out.add(where + "the frame rate must be between 1 and 30 frames a second.");
            if (r.videoKbps() < 32 || r.videoKbps() > 2048)
                out.add(where + "the bitrate must be between 32 and 2048 kbps.");
        }
        if (r.maxSeconds() < 0 || r.maxMb() < 0)
            out.add(where + "the limits cannot be negative.");
        return out;
    }

    /**
     * Changes from before to after that Main does not allow with the given
     * access, each starting with its page. The dialog disables these
     * controls; this is the check behind it. With READ_ONLY any change is one.
     * buses says which controllers a running machine can hot-plug on.
     */
    public static List<String> lockedChanges(MachineSettings before, MachineSettings after,
                                             SettingsOptions.Access access, Map<String, SettingsOptions.Bus> buses)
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

        /* Only the execution cap (Machine::setCPUExecutionCap) and, with CPU hot-plug, the processors attached
           (Machine::hotPlugCPU) also change while the machine runs. */
        MachineSettings.SystemSettings sys0 = before.system(), sys1 = after.system();
        if (!sys0.withExecutionCap(0).withAttachedCpus(List.of())
                 .equals(sys1.withExecutionCap(0).withAttachedCpus(List.of())))
            out.add("System: these settings " + only("powered off"));
        if (sys0.executionCap() != sys1.executionCap() && !running)
            out.add("System: the execution cap " + only("powered off or running"));
        if (!sys0.attachedCpus().equals(sys1.attachedCpus()) && !running)
            out.add("System: the processors attached " + only("powered off or running"));
        if (!before.display().equals(after.display()))
            out.add("Display: these settings " + only("powered off"));

        if (running)
        {
            if (!changesWhileRunning(before.storage(), after.storage(), buses))
                out.add("Storage: controllers, and disks and drives that are not hot-pluggable, "
                        + only("powered off"));
        }
        else if (!fixedStorage(before.storage()).equals(fixedStorage(after.storage())))
            out.add("Storage: controllers, disks and drives " + only("powered off"));
        else if (!removableMedia(before.storage()).equals(removableMedia(after.storage())))
            out.add("Storage: discs and floppies " + only("powered off or running"));

        MachineSettings.Audio a0 = before.audio(), a1 = after.audio();
        if (a0.enabled() != a1.enabled() || !a0.controller().equals(a1.controller()))
            out.add("Audio: turning audio on or off and the controller " + only("powered off"));
        if (!a0.driver().equals(a1.driver()) && !saved)
            out.add("Audio: the host driver " + only("powered off or saved"));

        for (MachineSettings.Adapter n1 : after.network())
        {
            MachineSettings.Adapter n0 = before.network().stream().filter(n -> n.slot() == n1.slot())
                                               .findFirst().orElse(null);
            if (n0 == null || n0.enabled() != n1.enabled() || !n0.adapterType().equals(n1.adapterType())
                || !n0.mac().equalsIgnoreCase(n1.mac()))
                out.add("Network: adapter " + (n1.slot() + 1) + "'s on/off, type and MAC address "
                        + only("powered off"));
            else if (!n0.bandwidthGroup().equals(n1.bandwidthGroup()))
                out.add("Network: adapter " + (n1.slot() + 1) + "'s bandwidth group " + only("powered off"));
        }
        /* Main changes a limit in any state, and a running machine follows it at once. */
        if (!BandwidthCheck.onlyLimits(before.bandwidthGroups(), after.bandwidthGroups()))
            out.add("Bandwidth groups can be added and removed only while the machine is powered off.");

        if (!before.usbController().equals(after.usbController()))
            out.add("USB: the controller " + only("powered off"));
        if (!passthroughs(before.storage()).equals(passthroughs(after.storage())))
            out.add("Storage: passthrough " + only("powered off"));
        if (before.encryption().changedBy(after.encryption()))
            out.add("General: disk encryption " + only("powered off"));

        if (!running && !before.sharedFolders().equals(after.sharedFolders()))
            out.add("Shared Folders: these " + only("powered off or running"));
        /* USB filters and the remote display change in any of these states. Serial ports are off-only as in the
           Qt GUI (a running machine takes only a new port mode, and pauses for it). */
        if (!before.serialPorts().equals(after.serialPorts()))
            out.add("Serial Ports: these settings " + only("powered off"));
        /* While running, enabled also means recording now; Main fixes the options until it is off. */
        if (running && before.recording().enabled()
            && !before.recording().equals(after.recording().withEnabled(true)))
            out.add("Display: the recording options cannot change while recording is on and the machine runs.");
        return out;
    }

    private static String only(String states)
    {
        return "can be changed only while the machine is " + states + ".";
    }

    /** Whether a device on c can be attached or detached while the machine runs (Main: SATA and USB). */
    public static boolean canHotPlugOn(MachineSettings.Controller c, Map<String, SettingsOptions.Bus> buses)
    {
        SettingsOptions.Bus bus = buses.get(c.bus());
        return bus != null && bus.hotplugTypes().contains(c.type());
    }

    /**
     * Whether Main can turn before into after while the machine runs: discs,
     * floppies and Live CD/DVD change; hot-pluggable devices go and new ones
     * come on controllers that can hot-plug, within their port count.
     */
    private static boolean changesWhileRunning(List<MachineSettings.Controller> before,
                                               List<MachineSettings.Controller> after,
                                               Map<String, SettingsOptions.Bus> buses)
    {
        if (before.size() != after.size())
            return false;
        for (int i = 0; i < before.size(); i++)
        {
            MachineSettings.Controller c0 = before.get(i), c1 = after.get(i);
            if (!c0.withAttachments(List.of()).equals(c1.withAttachments(List.of())))
                return false;
            boolean hotPlug = canHotPlugOn(c1, buses);
            for (MachineSettings.Attachment a0 : c0.attachments())
                if (!a0.hotPluggable() && c1.attachments().stream().noneMatch(a1 -> sameDevice(a0, a1)))
                    return false;
            for (MachineSettings.Attachment a1 : c1.attachments())
            {
                MachineSettings.Attachment a0 = c0.attachments().stream().filter(a -> sameDevice(a, a1))
                                                  .findFirst().orElse(null);
                if (a0 == null ? !hotPlug || a1.type().equals("Floppy") || a1.nonRotational()
                                 || a1.port() >= c1.portCount()
                               : a0.nonRotational() != a1.nonRotational() || a0.hotPluggable() != a1.hotPluggable())
                    return false;
            }
            if (!hotPlug && c0.attachments().size() != c1.attachments().size())
                return false;
        }
        return true;
    }

    /** Whether a1 is a0, perhaps with another disc in the drive. */
    private static boolean sameDevice(MachineSettings.Attachment a0, MachineSettings.Attachment a1)
    {
        return a1.sameSlot(a0) && a1.type().equals(a0.type()) && !a1.isNewDisk()
               && (!a0.type().equals("HardDisk") || a1.mediumLocation().equals(a0.mediumLocation()));
    }

    /** The storage without what may change with a saved state or is checked apart: media and Live CD/DVD. */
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

    /** The optical drives that pass the host's drive through, by controller and slot. */
    private static Set<String> passthroughs(List<MachineSettings.Controller> storage)
    {
        Set<String> out = new HashSet<>();
        for (MachineSettings.Controller c : storage)
            for (MachineSettings.Attachment a : c.attachments())
                if (a.passthrough())
                    out.add(c.name() + "@" + a.port() + "." + a.device());
        return out;
    }

    /**
     * Problems with changing the disk encryption from before to after, as
     * the Qt GUI checks them. confirmation is the new password typed again;
     * storage is the machine's storage as it will be (what is encrypted).
     */
    public static List<String> encryptionProblems(MachineSettings.DiskEncryption before,
                                                  MachineSettings.DiskEncryption after, String confirmation,
                                                  List<MachineSettings.Controller> storage)
    {
        List<String> out = new ArrayList<>();
        if (!before.changedBy(after))
            return out;
        String where = "General, Disk Encryption: ";
        if (after.enabled() && !before.enabled())
        {
            if (after.cipher().isEmpty())
                out.add(where + "choose a cipher.");
            if (after.newPassword().isEmpty())
                out.add(where + "enter the password to encrypt the disks with.");
            if (storage.stream().flatMap(c -> c.attachments().stream()).noneMatch(a -> a.type().equals("HardDisk")))
                out.add(where + "the machine has no hard disk to encrypt.");
        }
        if (!after.newPassword().equals(confirmation))
            out.add(where + "the two new passwords are not the same.");
        if (before.enabled())
            for (String id : before.passwordIds())
                if (after.currentPasswords().getOrDefault(id, "").isEmpty())
                    out.add(where + "enter the current password" + (before.passwordIds().size() > 1
                                                                     ? " \"" + id + "\"." : "."));
        return out;
    }

    /**
     * A generic network driver's settings written one to a line as
     * name=value; blank lines are left out. Lines without a name are left
     * out too: propertyProblems names them.
     */
    public static Map<String, String> parseProperties(String text)
    {
        Map<String, String> out = new java.util.TreeMap<>();
        for (String line : text.split("\\R"))
        {
            int eq = line.indexOf('=');
            if (eq > 0 && !line.substring(0, eq).isBlank())
                out.put(line.substring(0, eq).strip(), line.substring(eq + 1).strip());
        }
        return out;
    }

    /** The properties one to a line, by name, as parseProperties reads them. */
    public static String formatProperties(Map<String, String> properties)
    {
        StringBuilder b = new StringBuilder();
        new java.util.TreeMap<>(properties).forEach((k, v) -> b.append(k).append('=').append(v).append('\n'));
        return b.toString();
    }

    /** What is wrong with the lines of a generic driver's settings, starting with where. */
    public static List<String> propertyProblems(String where, String text)
    {
        List<String> out = new ArrayList<>();
        Set<String> names = new HashSet<>();
        String[] lines = text.split("\\R");
        for (int i = 0; i < lines.length; i++)
        {
            String line = lines[i];
            if (line.isBlank())
                continue;
            int eq = line.indexOf('=');
            if (eq <= 0 || line.substring(0, eq).isBlank())
                out.add(where + "line " + (i + 1) + " needs the form name=value.");
            else if (!names.add(line.substring(0, eq).strip()))
                out.add(where + "\"" + line.substring(0, eq).strip() + "\" is set twice.");
            else if (line.substring(eq + 1).isBlank())
                out.add(where + "\"" + line.substring(0, eq).strip() + "\" needs a value.");
        }
        return out;
    }

    /**
     * A USB filter's masked interfaces as typed: hexadecimal (0x optional),
     * at most 32 bits; "" is 0. -1 if it is not that.
     */
    public static long parseMask(String text)
    {
        String t = text.strip();
        if (t.startsWith("0x") || t.startsWith("0X"))
            t = t.substring(2);
        if (text.isBlank())
            return 0;
        if (!t.matches("[0-9A-Fa-f]{1,8}"))
            return -1;
        return Long.parseLong(t, 16);
    }

    /** A mask as parseMask reads it: "" for 0. */
    public static String formatMask(long mask)
    {
        return mask == 0 ? "" : String.format("0x%X", mask);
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
