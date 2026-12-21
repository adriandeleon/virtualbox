package org.vboxfx.api;

import java.util.List;

/**
 * A machine's editable settings as plain values. Enum-typed settings are kept
 * as the Main enum constant names (e.g. "EFI", "VMSVGA", "Bridged") so the UI
 * never sees the versioned API package. VBoxClient.applySettings writes the
 * difference between two of these.
 */
public record MachineSettings(General general, SystemSettings system, Display display, List<Controller> storage,
                              Audio audio, List<Adapter> network, String usbController,
                              List<SharedFolder> sharedFolders, List<UsbFilter> usbFilters,
                              List<SerialPort> serialPorts, RemoteDisplay remoteDisplay, Recording recording,
                              WindowSettings window, List<BandwidthGroup> bandwidthGroups)
{
    /** Without bandwidth groups. */
    public MachineSettings(General general, SystemSettings system, Display display, List<Controller> storage,
                           Audio audio, List<Adapter> network, String usbController,
                           List<SharedFolder> sharedFolders, List<UsbFilter> usbFilters,
                           List<SerialPort> serialPorts, RemoteDisplay remoteDisplay, Recording recording,
                           WindowSettings window)
    {
        this(general, system, display, storage, audio, network, usbController, sharedFolders, usbFilters, serialPorts,
             remoteDisplay, recording, window, List.of());
    }

    /** With the window as the Qt GUI has it by default. */
    public MachineSettings(General general, SystemSettings system, Display display, List<Controller> storage,
                           Audio audio, List<Adapter> network, String usbController,
                           List<SharedFolder> sharedFolders, List<UsbFilter> usbFilters,
                           List<SerialPort> serialPorts, RemoteDisplay remoteDisplay, Recording recording)
    {
        this(general, system, display, storage, audio, network, usbController, sharedFolders, usbFilters, serialPorts,
             remoteDisplay, recording, WindowSettings.DEFAULT);
    }

    /** Without USB filters, serial ports, remote display or recording (all off). */
    public MachineSettings(General general, SystemSettings system, Display display, List<Controller> storage,
                           Audio audio, List<Adapter> network, String usbController,
                           List<SharedFolder> sharedFolders)
    {
        this(general, system, display, storage, audio, network, usbController, sharedFolders, List.of(), List.of(),
             RemoteDisplay.OFF, Recording.OFF);
    }

    /* The same settings but for one page. */

    public MachineSettings withGeneral(General g)
    {
        return new MachineSettings(g, system, display, storage, audio, network, usbController, sharedFolders,
                                   usbFilters, serialPorts, remoteDisplay, recording, window, bandwidthGroups);
    }

    public MachineSettings withSystem(SystemSettings s)
    {
        return new MachineSettings(general, s, display, storage, audio, network, usbController, sharedFolders,
                                   usbFilters, serialPorts, remoteDisplay, recording, window, bandwidthGroups);
    }

    public MachineSettings withDisplay(Display d)
    {
        return new MachineSettings(general, system, d, storage, audio, network, usbController, sharedFolders,
                                   usbFilters, serialPorts, remoteDisplay, recording, window, bandwidthGroups);
    }

    public MachineSettings withStorage(List<Controller> s)
    {
        return new MachineSettings(general, system, display, List.copyOf(s), audio, network, usbController,
                                   sharedFolders, usbFilters, serialPorts, remoteDisplay, recording, window,
                                   bandwidthGroups);
    }

    public MachineSettings withAudio(Audio a)
    {
        return new MachineSettings(general, system, display, storage, a, network, usbController, sharedFolders,
                                   usbFilters, serialPorts, remoteDisplay, recording, window, bandwidthGroups);
    }

    public MachineSettings withNetwork(List<Adapter> n)
    {
        return new MachineSettings(general, system, display, storage, audio, List.copyOf(n), usbController,
                                   sharedFolders, usbFilters, serialPorts, remoteDisplay, recording, window,
                                   bandwidthGroups);
    }

    public MachineSettings withUsbController(String usb)
    {
        return new MachineSettings(general, system, display, storage, audio, network, usb, sharedFolders, usbFilters,
                                   serialPorts, remoteDisplay, recording, window, bandwidthGroups);
    }

    public MachineSettings withWindow(WindowSettings w)
    {
        return new MachineSettings(general, system, display, storage, audio, network, usbController, sharedFolders,
                                   usbFilters, serialPorts, remoteDisplay, recording, w, bandwidthGroups);
    }

    public MachineSettings withBandwidthGroups(List<BandwidthGroup> groups)
    {
        return new MachineSettings(general, system, display, storage, audio, network, usbController, sharedFolders,
                                   usbFilters, serialPorts, remoteDisplay, recording, window, List.copyOf(groups));
    }

    /**
     * A bandwidth group: a limit that the disks or network adapters assigned
     * to it share. type is "Disk" or "Network" (BandwidthGroupType). For a
     * network group, 0 means no limit.
     */
    public record BandwidthGroup(String name, String type, long maxBytesPerSec)
    {
        public BandwidthGroup withLimit(long bytesPerSec)
        {
            return new BandwidthGroup(name, type, bytesPerSec);
        }
    }

    /** The USB controller value meaning "no USB controller". */
    public static final String USB_NONE = "None";
    /** The boot order value meaning "no device in this position". */
    public static final String BOOT_NONE = "Null";

    /**
     * clipboard and dragAndDrop are ClipboardMode and DnDMode names
     * ("Disabled", "HostToGuest", "GuestToHost", "Bidirectional").
     */
    public record General(String name, String osTypeId, String description, String clipboard, String dragAndDrop)
    {
        /** Shared clipboard and drag and drop off. */
        public General(String name, String osTypeId, String description)
        {
            this(name, osTypeId, description, "Disabled", "Disabled");
        }
    }

    /** bootOrder has one entry per boot position, BOOT_NONE for an empty one. */
    /**
     * The System page: Motherboard, Processor and Acceleration, as in the Qt
     * GUI. Strings are Main's enum names (ChipsetType, PointingHIDType,
     * KeyboardHIDType, ParavirtProvider, VMExecutionEngine). pae,
     * nestedHwVirt and nestedPaging are x86 settings (IPlatformX86), false on
     * other platforms; executionCap is a percentage, 1 to 100. paravirtDebug
     * is Main's "key=value,…" string for the paravirtualization interface.
     * With cpuHotPlug, cpus is the most the machine can have and
     * attachedCpus the ids of those attached, sorted; without it,
     * attachedCpus is empty. resetSecureBootKeys asks for the default secure
     * boot keys to be enrolled anew on save; it is false when read.
     */
    public record SystemSettings(long memoryMb, long cpus, String firmware, List<String> bootOrder, String tpm,
                                 boolean rtcUseUtc, String chipset, String pointingDevice, boolean ioApic,
                                 boolean secureBoot, long executionCap, boolean pae, boolean nestedHwVirt,
                                 String paravirt, boolean nestedPaging, String executionEngine, String keyboard,
                                 String paravirtDebug, boolean cpuHotPlug, List<Long> attachedCpus,
                                 boolean resetSecureBootKeys)
    {
        public SystemSettings
        {
            bootOrder = List.copyOf(bootOrder);
            attachedCpus = List.copyOf(attachedCpus);
        }

        /** Main's defaults for a new x86 machine for the rest. */
        public SystemSettings(long memoryMb, long cpus, String firmware, List<String> bootOrder, String tpm,
                              boolean rtcUseUtc)
        {
            this(memoryMb, cpus, firmware, bootOrder, tpm, rtcUseUtc, "PIIX3", "PS2Mouse", true, false, 100, false,
                 false, "Default", true, "Default");
        }

        /** A PS/2 keyboard, no debug options and no CPU hot-plug. */
        public SystemSettings(long memoryMb, long cpus, String firmware, List<String> bootOrder, String tpm,
                              boolean rtcUseUtc, String chipset, String pointingDevice, boolean ioApic,
                              boolean secureBoot, long executionCap, boolean pae, boolean nestedHwVirt,
                              String paravirt, boolean nestedPaging, String executionEngine)
        {
            this(memoryMb, cpus, firmware, bootOrder, tpm, rtcUseUtc, chipset, pointingDevice, ioApic, secureBoot,
                 executionCap, pae, nestedHwVirt, paravirt, nestedPaging, executionEngine, "PS2Keyboard", "", false,
                 List.of(), false);
        }

        /** The same settings with another execution cap. */
        public SystemSettings withExecutionCap(long cap)
        {
            return new SystemSettings(memoryMb, cpus, firmware, bootOrder, tpm, rtcUseUtc, chipset, pointingDevice,
                                      ioApic, secureBoot, cap, pae, nestedHwVirt, paravirt, nestedPaging,
                                      executionEngine, keyboard, paravirtDebug, cpuHotPlug, attachedCpus,
                                      resetSecureBootKeys);
        }

        public SystemSettings withMemoryMb(long mb)
        {
            return new SystemSettings(mb, cpus, firmware, bootOrder, tpm, rtcUseUtc, chipset, pointingDevice, ioApic,
                                      secureBoot, executionCap, pae, nestedHwVirt, paravirt, nestedPaging,
                                      executionEngine, keyboard, paravirtDebug, cpuHotPlug, attachedCpus,
                                      resetSecureBootKeys);
        }

        public SystemSettings withBootOrder(List<String> order)
        {
            return new SystemSettings(memoryMb, cpus, firmware, order, tpm, rtcUseUtc, chipset, pointingDevice,
                                      ioApic, secureBoot, executionCap, pae, nestedHwVirt, paravirt, nestedPaging,
                                      executionEngine, keyboard, paravirtDebug, cpuHotPlug, attachedCpus,
                                      resetSecureBootKeys);
        }

        /** The same settings with other processors attached (with CPU hot-plug). */
        public SystemSettings withAttachedCpus(List<Long> ids)
        {
            return new SystemSettings(memoryMb, cpus, firmware, bootOrder, tpm, rtcUseUtc, chipset, pointingDevice,
                                      ioApic, secureBoot, executionCap, pae, nestedHwVirt, paravirt, nestedPaging,
                                      executionEngine, keyboard, paravirtDebug, cpuHotPlug, ids, resetSecureBootKeys);
        }

        /** The processor ids attached: attachedCpus with CPU hot-plug, otherwise 0 to cpus - 1. */
        public List<Long> attachedIds()
        {
            if (cpuHotPlug)
                return attachedCpus;
            List<Long> all = new java.util.ArrayList<>();
            for (long i = 0; i < cpus; i++)
                all.add(i);
            return all;
        }
    }

    public record Display(long vramMb, long monitors, String controller, boolean accelerate3d) {}

    /**
     * A storage controller. originalName is its name when the dialog opened,
     * or "" for one the dialog added: Main knows a controller by name, so a
     * rename is found through it.
     */
    public record Controller(String name, String bus, String type, long portCount, boolean hostIoCache,
                             String originalName, List<Attachment> attachments)
    {
        /** An existing controller without host I/O cache. */
        public Controller(String name, String bus, String type, long portCount, List<Attachment> attachments)
        {
            this(name, bus, type, portCount, false, name, attachments);
        }

        public boolean isNew()
        {
            return originalName.isEmpty();
        }

        public Controller withAttachments(List<Attachment> list)
        {
            return new Controller(name, bus, type, portCount, hostIoCache, originalName, List.copyOf(list));
        }
    }

    /**
     * A device on a controller. type is "HardDisk", "DVD" or "Floppy";
     * mediumLocation is empty for an empty optical or floppy drive.
     *
     * @param nonRotational a hard disk the guest sees as a solid-state drive
     * @param hotPluggable  the guest may treat the device as removable (SATA, USB)
     * @param tempEject     Live CD/DVD: the disc stays in when the guest ejects it
     * @param newDiskBytes  above 0: a disk of this size is created at
     *                      mediumLocation when the settings are saved, in the
     *                      format its file extension names (VDI, VMDK, VHD)
     * @param newDiskFixed  that new disk takes its full size at once
     * @param bandwidthGroup the hard disk's bandwidth group, "" for none
     */
    public record Attachment(int port, int device, String type, String mediumLocation, String mediumName,
                             boolean nonRotational, boolean hotPluggable, boolean tempEject, long newDiskBytes,
                             boolean newDiskFixed, String bandwidthGroup)
    {
        /** Without a bandwidth group; a new disk is dynamically allocated. */
        public Attachment(int port, int device, String type, String mediumLocation, String mediumName,
                          boolean nonRotational, boolean hotPluggable, boolean tempEject, long newDiskBytes)
        {
            this(port, device, type, mediumLocation, mediumName, nonRotational, hotPluggable, tempEject,
                 newDiskBytes, false, "");
        }

        /** A device without flags, for an existing medium or an empty drive. */
        public Attachment(int port, int device, String type, String mediumLocation, String mediumName)
        {
            this(port, device, type, mediumLocation, mediumName, false, false, false, 0);
        }

        public boolean sameSlot(Attachment o)
        {
            return port == o.port && device == o.device;
        }

        public boolean isNewDisk()
        {
            return newDiskBytes > 0;
        }

        public Attachment withSlot(int newPort, int newDevice)
        {
            return new Attachment(newPort, newDevice, type, mediumLocation, mediumName, nonRotational, hotPluggable,
                                  tempEject, newDiskBytes, newDiskFixed, bandwidthGroup);
        }

        public Attachment withMedium(String location, String name)
        {
            return new Attachment(port, device, type, location, name, nonRotational, hotPluggable, tempEject, 0,
                                  false, bandwidthGroup);
        }

        public Attachment withFlags(boolean ssd, boolean hotPlug, boolean liveCd)
        {
            return new Attachment(port, device, type, mediumLocation, mediumName, ssd, hotPlug, liveCd, newDiskBytes,
                                  newDiskFixed, bandwidthGroup);
        }

        public Attachment withBandwidthGroup(String group)
        {
            return new Attachment(port, device, type, mediumLocation, mediumName, nonRotational, hotPluggable,
                                  tempEject, newDiskBytes, newDiskFixed, group);
        }
    }

    /** driver is the host's AudioDriverType, "Default" for the host's usual one. */
    public record Audio(boolean enabled, String driver, String controller, boolean input, boolean output)
    {
        /** With the host's usual driver. */
        public Audio(boolean enabled, String controller, boolean input, boolean output)
        {
            this(enabled, "Default", controller, input, output);
        }

        public Audio withDriver(String newDriver)
        {
            return new Audio(enabled, newDriver, controller, input, output);
        }

        public Audio withController(String newController)
        {
            return new Audio(enabled, driver, newController, input, output);
        }
    }

    /**
     * A network adapter. networkName is the bridged/host-only interface,
     * internal network, NAT network or host-only network name, depending on
     * the attachment; empty for NAT and "not attached".
     */
    /**
     * A network adapter. promiscuous is a NetworkAdapterPromiscModePolicy
     * name (Deny, AllowNetwork, AllowAll). portForwards are its NAT engine's
     * rules, kept whatever the attachment, as Main keeps them.
     * bandwidthGroup is the adapter's bandwidth group, "" for none.
     */
    public record Adapter(long slot, boolean enabled, String attachment, String networkName, String adapterType,
                          String mac, boolean cableConnected, String promiscuous, List<PortForward> portForwards,
                          String bandwidthGroup)
    {
        /** Without a bandwidth group. */
        public Adapter(long slot, boolean enabled, String attachment, String networkName, String adapterType,
                       String mac, boolean cableConnected, String promiscuous, List<PortForward> portForwards)
        {
            this(slot, enabled, attachment, networkName, adapterType, mac, cableConnected, promiscuous, portForwards,
                 "");
        }

        /** An adapter that denies promiscuous mode and forwards no ports. */
        public Adapter(long slot, boolean enabled, String attachment, String networkName, String adapterType,
                       String mac, boolean cableConnected)
        {
            this(slot, enabled, attachment, networkName, adapterType, mac, cableConnected, "Deny", List.of());
        }

        public Adapter withAttachment(String newAttachment, String newNetworkName)
        {
            return new Adapter(slot, enabled, newAttachment, newNetworkName, adapterType, mac, cableConnected,
                               promiscuous, portForwards, bandwidthGroup);
        }
    }

    /**
     * A NAT port-forwarding rule (INATEngine::addRedirect). protocol is TCP
     * or UDP; an empty host IP listens on every host address, an empty guest
     * IP forwards to the guest's DHCP address.
     */
    public record PortForward(String name, String protocol, String hostIp, int hostPort, String guestIp,
                              int guestPort) {}

    /**
     * A shared folder. A temporary one belongs to the running machine's
     * console (IConsole::createSharedFolder) and is gone when it powers off;
     * there are temporary folders only while the machine runs.
     */
    public record SharedFolder(String name, String hostPath, boolean writable, boolean autoMount,
                               String mountPoint, boolean temporary)
    {
        /** A permanent folder, kept in the machine's settings. */
        public SharedFolder(String name, String hostPath, boolean writable, boolean autoMount, String mountPoint)
        {
            this(name, hostPath, writable, autoMount, mountPoint, false);
        }
    }

    /**
     * A USB device filter, in the order Main tries them. The ID fields and
     * port take Main's filter expressions (hex values and ranges, e.g.
     * "046d" or "0-ff,1a2b"); empty matches anything. remote is "" (any),
     * "yes" or "no".
     */
    public record UsbFilter(String name, boolean active, String vendorId, String productId, String revision,
                            String manufacturer, String product, String serialNumber, String port, String remote) {}

    /**
     * Serial port slot (0 is COM1's place). hostMode is a PortMode name
     * ("Disconnected", "HostPipe", "HostDevice", "RawFile", "TCP"); path is
     * the pipe, device, file or TCP address; server means VirtualBox
     * creates the pipe or listens on the port, rather than connecting.
     */
    /** A serial port; uartType is Main's UartType name. */
    public record SerialPort(long slot, boolean enabled, long irq, long ioAddress, String hostMode, boolean server,
                             String path, String uartType)
    {
        /** A 16550A UART, Main's default. */
        public SerialPort(long slot, boolean enabled, long irq, long ioAddress, String hostMode, boolean server,
                          String path)
        {
            this(slot, enabled, irq, ioAddress, hostMode, server, path, "U16550A");
        }
    }

    /** The remote display (VRDE) server. ports is Main's "TCP/Ports" (e.g. "3389" or "5000-5010,5050"). */
    public record RemoteDisplay(boolean enabled, String ports, String authType, long authTimeoutMs,
                                boolean multipleConnections)
    {
        /** Off, with Main's defaults. */
        public static final RemoteDisplay OFF = new RemoteDisplay(false, "3389", "Null", 5000, false);
    }

    /**
     * Recording of the machine's screens to a WebM file. Like the Qt GUI,
     * every screen shares the file, size, rate and features; screens says
     * which monitors are recorded.
     */
    public record Recording(boolean enabled, boolean video, boolean audio, String file, long width, long height,
                            long fps, long videoKbps, List<Boolean> screens)
    {
        /** Off, with Main's defaults for one monitor. */
        public static final Recording OFF = new Recording(false, true, false, "", 1024, 768, 25, 512,
                                                          List.of(true));

        /** The same options, on or off. */
        public Recording withEnabled(boolean on)
        {
            return new Recording(on, video, audio, file, width, height, fps, videoKbps, screens);
        }
    }
}
