package org.vboxfx.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Names for Main's enum constants, shared by the Settings dialog and the
 * details. A constant without one is shown as it is.
 */
public final class SettingLabels
{
    public static final Map<String, String> FIRMWARE = labels("BIOS", "BIOS", "EFI", "EFI", "EFI32", "EFI (32-bit)",
                                                              "EFI64", "EFI (64-bit)", "EFIDUAL", "EFI (dual)");
    public static final Map<String, String> BOOT = labels("Null", "—", "Floppy", "Floppy", "DVD", "Optical",
                                                          "HardDisk", "Hard Disk", "Network", "Network");
    public static final Map<String, String> TPM = labels("None", "None", "v1_2", "TPM 1.2", "v2_0", "TPM 2.0",
                                                         "Host", "Host TPM", "Swtpm", "Software TPM");
    public static final Map<String, String> CHIPSET = labels("PIIX3", "PIIX3", "ICH9", "ICH9",
                                                             "ARMv8Virtual", "ARMv8 Virtual");
    public static final Map<String, String> PARAVIRT = labels("None", "None", "Default", "Default",
                                                              "Legacy", "Legacy", "Minimal", "Minimal",
                                                              "HyperV", "Hyper-V", "KVM", "KVM");
    public static final Map<String, String> AUDIO = labels("AC97", "ICH AC97", "SB16", "SoundBlaster 16",
                                                           "HDA", "Intel HD Audio", "VirtioSound", "Virtio Sound");
    public static final Map<String, String> ATTACH = labels("Null", "Not attached", "NAT", "NAT",
                                                            "Bridged", "Bridged Adapter",
                                                            "Internal", "Internal Network",
                                                            "HostOnly", "Host-only Adapter",
                                                            "NATNetwork", "NAT Network",
                                                            "HostOnlyNetwork", "Host-only Network",
                                                            "Generic", "Generic Driver", "Cloud", "Cloud Network");
    public static final Map<String, String> NIC = labels(
            "Am79C970A", "PCnet-PCI II (Am79C970A)", "Am79C973", "PCnet-FAST III (Am79C973)",
            "I82540EM", "Intel PRO/1000 MT Desktop (82540EM)", "I82543GC", "Intel PRO/1000 T Server (82543GC)",
            "I82545EM", "Intel PRO/1000 MT Server (82545EM)", "I82583V", "Intel 82583V", "I82574", "Intel 82574L",
            "Virtio", "Paravirtualized Network (virtio-net)", "UsbNet", "USB Network");
    public static final Map<String, String> USB = labels("None", "No USB controller", "OHCI", "USB 1.1 (OHCI)",
                                                         "EHCI", "USB 2.0 (OHCI + EHCI)", "XHCI", "USB 3.0 (xHCI)");
    public static final Map<String, String> PORT_MODES = labels("Disconnected", "Disconnected", "HostPipe", "Host pipe",
                                                                "HostDevice", "Host device", "RawFile", "Raw file",
                                                                "TCP", "TCP");
    public static final Map<String, String> CONTROLLER_TYPES = labels(
            "PIIX3", "IDE (PIIX3)", "PIIX4", "IDE (PIIX4)", "ICH6", "IDE (ICH6)", "IntelAhci", "SATA (AHCI)",
            "LsiLogic", "SCSI (LsiLogic)", "BusLogic", "SCSI (BusLogic)", "LsiLogicSas", "SAS (LsiLogic SAS)",
            "I82078", "Floppy (I82078)", "USB", "USB", "NVMe", "NVMe", "VirtioSCSI", "virtio-scsi");
    public static final Map<String, String> AUDIO_DRIVER = labels("Default", "Default", "Null", "Null Audio Driver",
                                                                  "OSS", "OSS Audio Driver",
                                                                  "ALSA", "ALSA Audio Driver",
                                                                  "Pulse", "PulseAudio",
                                                                  "WinMM", "Windows Multimedia",
                                                                  "DirectSound", "Windows DirectSound",
                                                                  "WAS", "Windows Audio Session",
                                                                  "CoreAudio", "Core Audio");
    public static final Map<String, String> MEDIUM_TYPE = labels("Writethrough", "Write-through",
                                                                 "MultiAttach", "Multi-attach",
                                                                 "Readonly", "Read-only");
    /** How a machine's window opens (WindowSettings). */
    public static final Map<String, String> VISUAL_STATE = labels("Normal", "Normal (window)",
                                                                  "Fullscreen", "Full-screen", "Scale", "Scaled");
    public static final Map<String, String> MINI_TOOLBAR = labels("Top", "At the top", "Bottom", "At the bottom");
    /** The mouse capture policies, GUI/MouseCapturePolicy. */
    public static final Map<String, String> MOUSE_CAPTURE = labels("Default", "On a click or with the host key",
                                                                   "HostComboOnly", "With the host key only",
                                                                   "Disabled", "Never");
    /** The close actions, GUI/DefaultCloseAction; "" asks, with the close dialog. Qt's wording. */
    public static final Map<String, String> CLOSE_ACTION = labels("", "Asks what to do",
                                                                  "Detach", "Continue running in the background",
                                                                  "SaveState", "Save the machine state",
                                                                  "Shutdown", "Send the shutdown signal",
                                                                  "PowerOff", "Power off the machine",
                                                                  "PowerOffRestoringSnapshot",
                                                                  "Power off and restore the current snapshot");

    /** What the window does on a guru meditation, GUI/GuruMeditationHandler. */
    public static final Map<String, String> GURU_HANDLER = labels("Default", "Asks whether to power off",
                                                                  "PowerOff", "Powers the machine off",
                                                                  "Ignore", "Nothing");

    private SettingLabels() {}

    /** The name of value in labels, or value itself. */
    public static String of(Map<String, String> labels, String value)
    {
        return labels.getOrDefault(value, value);
    }

    /** "Mini Toolbar" as "Mini toolbar". */
    static String sentence(String title)
    {
        return title.charAt(0) + title.substring(1).toLowerCase(java.util.Locale.ROOT);
    }

    private static Map<String, String> labels(String... pairs)
    {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2)
            m.put(pairs[i], pairs[i + 1]);
        return Collections.unmodifiableMap(m);
    }
}
