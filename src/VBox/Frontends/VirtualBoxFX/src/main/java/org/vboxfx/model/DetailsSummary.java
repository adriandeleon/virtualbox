package org.vboxfx.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.vboxfx.api.MachineDetails;
import org.vboxfx.api.MachineSettings;
import org.vboxfx.model.DetailsLayout.Section;
import org.vboxfx.model.QuickEdit.Kind;

/**
 * The Details tab's text, section by section, as the Qt manager's
 * (UIDetailsGenerator): settings at their usual value, such as one
 * processor, are left out.
 */
public final class DetailsSummary
{
    /**
     * One line. label is empty for a line that is only text; under marks one
     * that belongs to the line above it, a device to its controller; problem
     * one that needs the user's attention; edit what a click on the value
     * changes, or null.
     */
    public record Row(String label, String value, boolean under, boolean problem, QuickEdit edit)
    {
        Row(String label, String value)
        {
            this(label, value, false, false);
        }

        public Row(String label, String value, boolean under, boolean problem)
        {
            this(label, value, under, problem, null);
        }

        public Row(String label, String value, Kind edit)
        {
            this(label, value, false, false, QuickEdit.of(edit));
        }
    }

    private DetailsSummary() {}

    /** Every section but General, which the manager knows without asking, and Preview. */
    public static Map<Section, List<Row>> sections(MachineDetails d)
    {
        Map<Section, List<Row>> out = new EnumMap<>(Section.class);
        MachineSettings s = d.settings();
        out.put(Section.SYSTEM, system(s.system(), d.paravirt()));
        out.put(Section.DISPLAY, display(s));
        out.put(Section.STORAGE, storage(s, d.media()));
        out.put(Section.AUDIO, audio(s.audio()));
        out.put(Section.NETWORK, network(s));
        out.put(Section.SERIAL_PORTS, serialPorts(s));
        out.put(Section.USB, usb(s));
        out.put(Section.SHARED_FOLDERS, sharedFolders(s));
        out.put(Section.USER_INTERFACE, userInterface(s));
        String text = s.general().description();
        out.put(Section.DESCRIPTION, List.of(new Row("", text == null || text.isBlank() ? "None" : text.strip())));
        return out;
    }

    private static List<Row> system(MachineSettings.SystemSettings s, String paravirt)
    {
        List<Row> out = new ArrayList<>();
        out.add(new Row("Base memory", s.memoryMb() + " MB", Kind.MEMORY));
        if (s.cpus() > 1)
            out.add(new Row("Processors", String.valueOf(s.cpus())));
        if (s.executionCap() < 100)
            out.add(new Row("Execution cap", s.executionCap() + "%"));
        List<String> boot = s.bootOrder().stream().filter(b -> !b.equals(MachineSettings.BOOT_NONE))
                             .map(b -> SettingLabels.of(SettingLabels.BOOT, b)).toList();
        out.add(new Row("Boot order", boot.isEmpty() ? "None" : String.join(", ", boot), Kind.BOOT_ORDER));
        if (s.chipset().equals("ICH9"))
            out.add(new Row("Chipset", SettingLabels.of(SettingLabels.CHIPSET, s.chipset())));
        if (!s.tpm().equals("None"))
            out.add(new Row("TPM", SettingLabels.of(SettingLabels.TPM, s.tpm())));
        if (!s.firmware().equals("BIOS"))
            out.add(new Row("Firmware", SettingLabels.of(SettingLabels.FIRMWARE, s.firmware())));
        if (s.secureBoot())
            out.add(new Row("Secure Boot", "Enabled"));
        List<String> acceleration = new ArrayList<>();
        if (s.nestedPaging())
            acceleration.add("Nested Paging");
        if (s.nestedHwVirt())
            acceleration.add("Nested VT-x/AMD-V");
        if (s.pae())
            acceleration.add("PAE/NX");
        if (List.of("Minimal", "HyperV", "KVM").contains(paravirt))
            acceleration.add(SettingLabels.of(SettingLabels.PARAVIRT, paravirt) + " Paravirtualization");
        if (!acceleration.isEmpty())
            out.add(new Row("Acceleration", String.join(", ", acceleration)));
        return out;
    }

    private static List<Row> display(MachineSettings s)
    {
        List<Row> out = new ArrayList<>();
        MachineSettings.Display d = s.display();
        out.add(new Row("Video memory", d.vramMb() + " MB", Kind.VIDEO_MEMORY));
        if (d.monitors() > 1)
            out.add(new Row("Screens", String.valueOf(d.monitors())));
        out.add(new Row("Graphics controller", d.controller(), Kind.GRAPHICS_CONTROLLER));
        if (d.accelerate3d())
            out.add(new Row("3D acceleration", "Enabled"));
        MachineSettings.RemoteDisplay r = s.remoteDisplay();
        out.add(r.enabled() ? new Row("Remote display port", r.ports()) : new Row("Remote display", "Disabled"));
        MachineSettings.Recording rec = s.recording();
        if (!rec.enabled())
        {
            out.add(new Row("Recording", "Disabled"));
            return out;
        }
        out.add(new Row("Recording file", rec.file()));
        if (rec.video())
            out.add(new Row("Recording options", rec.width() + " × " + rec.height() + ", " + rec.fps() + " fps, "
                                                 + rec.videoKbps() + " kbps"));
        return out;
    }

    private static List<Row> storage(MachineSettings s, Map<String, MachineDetails.Medium> media)
    {
        List<Row> out = new ArrayList<>();
        for (MachineSettings.Controller c : s.storage())
        {
            out.add(new Row("Controller: " + c.name(), ""));
            for (MachineSettings.Attachment a : c.attachments())
            {
                MachineDetails.Medium m = media.get(a.mediumLocation());
                String drive = a.type().equals("DVD") ? "[Optical Drive] " : "";
                out.add(new Row(StorageCheck.slotLabel(c.bus(), a.port(), a.device()), drive + medium(a, m), true,
                                m != null && m.inaccessible(),
                                new QuickEdit(a.type().equals("HardDisk") ? Kind.DISK : Kind.DRIVE, c.name(), a.port(),
                                              a.device())));
            }
        }
        return out.isEmpty() ? List.of(new Row("", "Not attached")) : out;
    }

    private static String medium(MachineSettings.Attachment a, MachineDetails.Medium m)
    {
        if (a.mediumLocation().isEmpty())
            return "Empty";
        if (m == null)
            return a.mediumName();
        if (m.hostDrive())
            return "Host Drive " + a.mediumName();
        String size = m.inaccessible() ? "Inaccessible" : size(m.bytes());
        if (!a.type().equals("HardDisk"))
            return a.mediumName() + " (" + size + ")";
        return m.baseName() + " (" + SettingLabels.of(SettingLabels.MEDIUM_TYPE, m.type()) + ", " + size + ")";
    }

    private static List<Row> audio(MachineSettings.Audio a)
    {
        if (!a.enabled())
            return List.of(new Row("", "Disabled"));
        String io = a.output() && a.input() ? "Output and input" : a.output() ? "Output only"
                    : a.input() ? "Input only" : "Neither output nor input";
        return List.of(new Row("Host driver", SettingLabels.of(SettingLabels.AUDIO_DRIVER, a.driver()),
                               Kind.AUDIO_DRIVER),
                       new Row("Controller", SettingLabels.of(SettingLabels.AUDIO, a.controller()),
                               Kind.AUDIO_CONTROLLER),
                       new Row("Guest sound", io));
    }

    private static List<Row> network(MachineSettings s)
    {
        List<Row> out = new ArrayList<>();
        for (MachineSettings.Adapter a : s.network())
        {
            if (!a.enabled())
                continue;
            String to = SettingLabels.of(SettingLabels.ATTACH, a.attachment());
            if (!a.networkName().isEmpty())
                to += ", '" + a.networkName() + "'";
            if (!a.cableConnected())
                to += ", cable unplugged";
            out.add(new Row("Adapter " + (a.slot() + 1),
                            SettingLabels.of(SettingLabels.NIC, a.adapterType()) + " – " + to, false, false,
                            new QuickEdit(Kind.NETWORK, "", (int) a.slot(), 0)));
        }
        return out.isEmpty() ? List.of(new Row("", "Disabled")) : out;
    }

    private static List<Row> serialPorts(MachineSettings s)
    {
        List<Row> out = new ArrayList<>();
        for (MachineSettings.SerialPort p : s.serialPorts())
            if (p.enabled())
                out.add(new Row("Port " + (p.slot() + 1),
                                SettingLabels.of(SettingLabels.PORT_MODES, p.hostMode())
                                + (p.hostMode().equals("Disconnected") ? "" : " (" + p.path() + ")")));
        return out.isEmpty() ? List.of(new Row("", "Disabled")) : out;
    }

    private static List<Row> usb(MachineSettings s)
    {
        if (s.usbController().equals(MachineSettings.USB_NONE))
            return List.of(new Row("", "Disabled", Kind.USB_CONTROLLER));
        long active = s.usbFilters().stream().filter(MachineSettings.UsbFilter::active).count();
        return List.of(new Row("Controller", SettingLabels.of(SettingLabels.USB, s.usbController()),
                               Kind.USB_CONTROLLER),
                       new Row("Device filters", s.usbFilters().size() + " (" + active + " active)"));
    }

    /** Each folder by name; the Qt manager only says how many there are. */
    private static List<Row> sharedFolders(MachineSettings s)
    {
        if (s.sharedFolders().isEmpty())
            return List.of(new Row("", "None"));
        return s.sharedFolders().stream()
                .map(f -> new Row(f.name(), f.hostPath() + (f.writable() ? "" : " (read-only)"))).toList();
    }

    private static List<Row> userInterface(MachineSettings s)
    {
        List<Row> out = new ArrayList<>();
        for (Kind k : List.of(Kind.VISUAL_STATE, Kind.MENU_BAR, Kind.STATUS_BAR, Kind.MINI_TOOLBAR))
        {
            QuickEdit e = QuickEdit.of(k);
            out.add(new Row(SettingLabels.sentence(k.title()), e.label(e.choice(s)), k));
        }
        return out;
    }

    /** Sizes as the Qt GUI shows them: 2.00 GB, 512.00 MB. */
    public static String size(long bytes)
    {
        String[] units = { "B", "KB", "MB", "GB", "TB" };
        double v = bytes;
        int u = 0;
        while (v >= 1024 && u < units.length - 1)
        {
            v /= 1024;
            u++;
        }
        return u == 0 ? bytes + " B" : String.format(Locale.ROOT, "%.2f %s", v, units[u]);
    }
}
