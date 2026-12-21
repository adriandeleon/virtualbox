package org.vboxfx.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.api.SettingsOptions.Access;
import org.vboxfx.api.WindowSettings;

/**
 * A value in the Details tab that can be changed there, as the Qt manager's
 * links (UIDetailsElement). A drive or disk is named by its controller, port
 * and device; a network adapter by its slot, in port.
 */
public record QuickEdit(Kind kind, String controller, int port, int device)
{
    public enum Kind
    {
        NAME("Name"), LOCATION("Location"), OS_TYPE("Operating System"), MEMORY("Base Memory"),
        BOOT_ORDER("Boot Order"), VIDEO_MEMORY("Video Memory"), GRAPHICS_CONTROLLER("Graphics Controller"),
        DISK("Hard Disk"), DRIVE("Disc"), AUDIO_DRIVER("Host Audio Driver"), AUDIO_CONTROLLER("Audio Controller"),
        NETWORK("Network Adapter"), USB_CONTROLLER("USB Controller"), VISUAL_STATE("Visual State"),
        MENU_BAR("Menu Bar"), STATUS_BAR("Status Bar"), MINI_TOOLBAR("Mini Toolbar");

        private final String title;

        Kind(String title)
        {
            this.title = title;
        }

        public String title() { return title; }
    }

    private static final String DISABLED = "Disabled";
    private static final String ENABLED = "Enabled";

    public static QuickEdit of(Kind kind)
    {
        return new QuickEdit(kind, "", 0, 0);
    }

    /** Whether Main takes this change with the given access; SettingsCheck.lockedChanges has the same rules. */
    public boolean allowedIn(Access access)
    {
        return switch (kind)
        {
            case VISUAL_STATE, MENU_BAR, STATUS_BAR, MINI_TOOLBAR, NETWORK -> access != Access.READ_ONLY;
            case NAME, AUDIO_DRIVER -> access == Access.FULL || access == Access.SAVED;
            case DRIVE -> access == Access.FULL || access == Access.RUNNING;
            default -> access == Access.FULL;
        };
    }

    /** The values to choose from, for a setting that is one of a few; otherwise empty. */
    public List<String> choices(MachineSettings s, SettingsOptions o)
    {
        List<String> out = new ArrayList<>(switch (kind)
        {
            case GRAPHICS_CONTROLLER -> o.graphicsControllers();
            case AUDIO_DRIVER -> o.audioDrivers();
            case AUDIO_CONTROLLER -> o.audioControllers();
            case USB_CONTROLLER -> o.usbControllers();
            case VISUAL_STATE -> s.window().visualStates();
            case MENU_BAR, STATUS_BAR -> List.of(DISABLED, ENABLED);
            case MINI_TOOLBAR -> List.of(DISABLED, "Top", "Bottom");
            default -> List.<String>of();
        });
        if (!out.isEmpty() && !out.contains(choice(s)))
            out.add(choice(s));
        return out;
    }

    /** Which of the choices s has. */
    public String choice(MachineSettings s)
    {
        WindowSettings w = s.window();
        return switch (kind)
        {
            case GRAPHICS_CONTROLLER -> s.display().controller();
            case AUDIO_DRIVER -> s.audio().driver();
            case AUDIO_CONTROLLER -> s.audio().controller();
            case USB_CONTROLLER -> s.usbController();
            case VISUAL_STATE -> w.visualState();
            case MENU_BAR -> w.menuBar() ? ENABLED : DISABLED;
            case STATUS_BAR -> w.statusBar() ? ENABLED : DISABLED;
            case MINI_TOOLBAR -> !w.miniToolbar() ? DISABLED : w.miniToolbarAtTop() ? "Top" : "Bottom";
            default -> throw new IllegalStateException(kind.name());
        };
    }

    /** A choice in words. */
    public String label(String choice)
    {
        Map<String, String> names = switch (kind)
        {
            case AUDIO_DRIVER -> SettingLabels.AUDIO_DRIVER;
            case AUDIO_CONTROLLER -> SettingLabels.AUDIO;
            case USB_CONTROLLER -> SettingLabels.USB;
            case VISUAL_STATE -> SettingLabels.VISUAL_STATE;
            case MINI_TOOLBAR -> SettingLabels.MINI_TOOLBAR;
            default -> Map.of();
        };
        return SettingLabels.of(names, choice);
    }

    /** s with another choice, and with what depends on it put right. */
    public MachineSettings with(MachineSettings s, SettingsOptions o, String choice)
    {
        WindowSettings w = s.window();
        return switch (kind)
        {
            case GRAPHICS_CONTROLLER -> s.withDisplay(display(s.display(), o, choice));
            case AUDIO_DRIVER -> s.withAudio(s.audio().withDriver(choice));
            case AUDIO_CONTROLLER -> s.withAudio(s.audio().withController(choice));
            case USB_CONTROLLER -> s.withUsbController(choice);
            case VISUAL_STATE -> s.withWindow(w.withVisualState(choice));
            case MENU_BAR -> s.withWindow(w.withMenuBar(choice.equals(ENABLED)));
            case STATUS_BAR -> s.withWindow(w.withStatusBar(choice.equals(ENABLED)));
            case MINI_TOOLBAR -> s.withWindow(choice.equals(DISABLED) ? w.withMiniToolbar(false)
                                              : w.withMiniToolbar(true).withMiniToolbarAtTop(choice.equals("Top")));
            default -> throw new IllegalStateException(kind.name());
        };
    }

    /** With another graphics controller, without 3D and with other video memory where it needs that. */
    private static MachineSettings.Display display(MachineSettings.Display d, SettingsOptions o, String controller)
    {
        boolean use3d = d.accelerate3d() && o.controllersWith3d().contains(controller);
        long vram = d.vramMb();
        SettingsOptions.VramRange r = o.vramRanges().get(controller);
        if (r != null)
            vram = Math.clamp(vram, r.min(), use3d ? r.max3d() : r.max());
        return new MachineSettings.Display(vram, d.monitors(), controller, use3d);
    }

    /** The disk or drive this names in s, or null if it is gone. */
    public MachineSettings.Attachment attachment(MachineSettings s)
    {
        return s.storage().stream().filter(c -> c.name().equals(controller)).flatMap(c -> c.attachments().stream())
                .filter(a -> a.port() == port && a.device() == device).findFirst().orElse(null);
    }

    /** s with another medium in this drive, or none ("", ""). */
    public MachineSettings withMedium(MachineSettings s, String location, String name)
    {
        return s.withStorage(s.storage().stream().map(c -> !c.name().equals(controller) ? c
                : c.withAttachments(c.attachments().stream().map(a -> a.port() == port && a.device() == device
                                                                      ? a.withMedium(location, name) : a)
                                     .toList())).toList());
    }

    /** The network adapter this names in s. */
    public MachineSettings.Adapter adapter(MachineSettings s)
    {
        return s.network().stream().filter(a -> a.slot() == port).findFirst().orElse(null);
    }

    /**
     * What would be wrong with after, saved in place of before. What is wrong
     * already does not count: it is not this edit's doing.
     */
    public static List<String> problems(MachineSettings before, MachineSettings after, SettingsOptions o,
                                        java.util.Set<String> otherNames)
    {
        List<String> out = new ArrayList<>(SettingsCheck.lockedChanges(before, after, o.access(), o.buses()));
        List<String> found = new ArrayList<>(SettingsCheck.problems(after, o, otherNames));
        found.removeAll(SettingsCheck.problems(before, o, otherNames));
        out.addAll(found);
        return out;
    }
}
