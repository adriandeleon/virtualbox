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
                              List<SharedFolder> sharedFolders)
{
    /** The USB controller value meaning "no USB controller". */
    public static final String USB_NONE = "None";
    /** The boot order value meaning "no device in this position". */
    public static final String BOOT_NONE = "Null";

    public record General(String name, String osTypeId, String description) {}

    /** bootOrder has one entry per boot position, BOOT_NONE for an empty one. */
    public record SystemSettings(long memoryMb, long cpus, String firmware, List<String> bootOrder, String tpm,
                                 boolean rtcUseUtc) {}

    public record Display(long vramMb, long monitors, String controller, boolean accelerate3d) {}

    public record Controller(String name, String bus, String type, long portCount, List<Attachment> attachments) {}

    /**
     * A device on a controller. type is "HardDisk", "DVD" or "Floppy";
     * mediumLocation is empty for an empty optical or floppy drive.
     */
    public record Attachment(int port, int device, String type, String mediumLocation, String mediumName)
    {
        public boolean sameSlot(Attachment o)
        {
            return port == o.port && device == o.device;
        }
    }

    public record Audio(boolean enabled, String controller, boolean input, boolean output) {}

    /**
     * A network adapter. networkName is the bridged/host-only interface,
     * internal network, NAT network or host-only network name, depending on
     * the attachment; empty for NAT and "not attached".
     */
    public record Adapter(long slot, boolean enabled, String attachment, String networkName, String adapterType,
                          String mac, boolean cableConnected) {}

    public record SharedFolder(String name, String hostPath, boolean writable, boolean autoMount,
                               String mountPoint) {}
}
