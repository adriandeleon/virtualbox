package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.api.SettingsOptions.Access;
import org.vboxfx.api.VmState;
import org.vboxfx.model.QuickEdit.Kind;

class QuickEditTest
{
    private static final MachineSettings SETTINGS = SettingsCheckTest.valid();
    private static final SettingsOptions OPTIONS = SettingsCheckTest.OPTIONS;

    private static MachineSettings with(Kind kind, String choice)
    {
        return QuickEdit.of(kind).with(SETTINGS, OPTIONS, choice);
    }

    private static SettingsOptions as(Access a)
    {
        return SettingsCheckTest.optionsFor(a);
    }

    @Test
    void everyChoiceCanBeMadeAndReadBack()
    {
        int menus = 0;
        for (Kind k : Kind.values())
        {
            QuickEdit e = QuickEdit.of(k);
            List<String> choices = e.choices(SETTINGS, OPTIONS);
            if (choices.isEmpty())
                continue;
            menus++;
            assertTrue(choices.contains(e.choice(SETTINGS)), k.name());
            for (String c : choices)
            {
                assertEquals(c, e.choice(e.with(SETTINGS, OPTIONS, c)), k.name());
                assertFalse(e.label(c).isBlank());
            }
            assertEquals(SETTINGS, e.with(SETTINGS, OPTIONS, e.choice(SETTINGS)), k.name());
        }
        assertEquals(8, menus);
    }

    @Test
    void anotherGraphicsControllerKeepsOnlyWhatItCanDo()
    {
        MachineSettings s = SETTINGS.withDisplay(new MachineSettings.Display(256, 2, "VMSVGA", true));
        assertEquals(new MachineSettings.Display(256, 2, "VBoxVGA", false),
                     QuickEdit.of(Kind.GRAPHICS_CONTROLLER).with(s, OPTIONS, "VBoxVGA").display());
        MachineSettings small = SETTINGS.withDisplay(new MachineSettings.Display(1, 1, "VBoxVGA", false));
        assertEquals(2, QuickEdit.of(Kind.GRAPHICS_CONTROLLER).with(small, OPTIONS, "VMSVGA").display().vramMb());
    }

    /** A link must lead to a change that lockedChanges lets through, and no link to one that it does not. */
    @Test
    void offersWhatTheMachinesStateAllows()
    {
        Map<Kind, MachineSettings> changes = Map.ofEntries(
                Map.entry(Kind.NAME, SETTINGS.withGeneral(new MachineSettings.General("new", "Debian_64", ""))),
                Map.entry(Kind.OS_TYPE, SETTINGS.withGeneral(new MachineSettings.General("vm", "Other", ""))),
                Map.entry(Kind.MEMORY, SETTINGS.withSystem(SETTINGS.system().withMemoryMb(2048))),
                Map.entry(Kind.BOOT_ORDER, SETTINGS.withSystem(SETTINGS.system().withBootOrder(
                        List.of("HardDisk", "DVD", "Null", "Null")))),
                Map.entry(Kind.VIDEO_MEMORY, SETTINGS.withDisplay(new MachineSettings.Display(32, 1, "VMSVGA", false))),
                Map.entry(Kind.GRAPHICS_CONTROLLER, with(Kind.GRAPHICS_CONTROLLER, "VBoxVGA")),
                Map.entry(Kind.AUDIO_DRIVER, with(Kind.AUDIO_DRIVER, "Pulse")),
                Map.entry(Kind.AUDIO_CONTROLLER, with(Kind.AUDIO_CONTROLLER, "AC97")),
                Map.entry(Kind.USB_CONTROLLER, with(Kind.USB_CONTROLLER, "OHCI")),
                Map.entry(Kind.DISK, new QuickEdit(Kind.DISK, "SATA", 0, 0).withMedium(SETTINGS, "/vm/b.vdi", "b.vdi")),
                Map.entry(Kind.NETWORK, SETTINGS.withNetwork(SETTINGS.network().stream()
                        .map(a -> a.slot() == 0 ? a.withAttachment("Bridged", "eth0") : a).toList())),
                Map.entry(Kind.VISUAL_STATE, with(Kind.VISUAL_STATE, "Scale")),
                Map.entry(Kind.MENU_BAR, with(Kind.MENU_BAR, "Disabled")),
                Map.entry(Kind.STATUS_BAR, with(Kind.STATUS_BAR, "Disabled")),
                Map.entry(Kind.MINI_TOOLBAR, with(Kind.MINI_TOOLBAR, "Top")));
        for (Access a : Access.values())
            changes.forEach((kind, after) -> assertEquals(
                    QuickEdit.of(kind).allowedIn(a),
                    SettingsCheck.lockedChanges(SETTINGS, after, a, OPTIONS.buses()).isEmpty(), a + " " + kind));
    }

    @Test
    void changesOneDrive()
    {
        MachineSettings s = SETTINGS.withStorage(List.of(new MachineSettings.Controller("IDE", "IDE", "PIIX4", 2, List.of(
                new MachineSettings.Attachment(0, 0, "DVD", "/a.iso", "a.iso", false, false, true, 0),
                new MachineSettings.Attachment(1, 0, "DVD", "", "")))));
        QuickEdit e = new QuickEdit(Kind.DRIVE, "IDE", 1, 0);
        MachineSettings after = e.withMedium(s, "/b.iso", "b.iso");
        assertEquals("/b.iso", e.attachment(after).mediumLocation());
        assertEquals(s.storage().get(0).attachments().get(0), after.storage().get(0).attachments().get(0));
        assertEquals(s, e.withMedium(after, "", ""));
        assertEquals(null, new QuickEdit(Kind.DRIVE, "gone", 0, 0).attachment(s));
        for (Access a : Access.values())
            assertEquals(e.allowedIn(a), SettingsCheck.lockedChanges(s, after, a, OPTIONS.buses()).isEmpty(), a.name());
    }

    @Test
    void blamesAnEditOnlyForItsOwnProblems()
    {
        MachineSettings wrong = SETTINGS.withUsbController("OHCI").withSystem(new MachineSettings.SystemSettings(
                1024, 1, "BIOS", List.of("DVD", "DVD", "Null", "Null"), "None", true, "PIIX3", "USBTablet", true, false,
                100, false, false, "Default", true, "Default"));
        QuickEdit usb = QuickEdit.of(Kind.USB_CONTROLLER);
        assertEquals(List.of(), QuickEdit.problems(wrong, wrong.withAudio(wrong.audio().withController("AC97")), OPTIONS,
                                                   Set.of()));
        assertEquals(List.of("System: a USB pointing device needs a USB controller (USB page)."),
                     QuickEdit.problems(wrong, usb.with(wrong, OPTIONS, "None"), OPTIONS, Set.of()));
        assertEquals(1, QuickEdit.problems(SETTINGS, with(Kind.AUDIO_CONTROLLER, "AC97"), as(Access.RUNNING), Set.of())
                                 .size());
    }

    @Test
    void knowsWhatAStateAllows()
    {
        assertEquals(Access.FULL, Access.of(VmState.POWERED_OFF, true));
        assertEquals(Access.FULL, Access.of(VmState.ABORTED, true));
        assertEquals(Access.READ_ONLY, Access.of(VmState.POWERED_OFF, false));
        assertEquals(Access.RUNNING, Access.of(VmState.PAUSED, false));
        assertEquals(Access.SAVED, Access.of(VmState.SAVED, true));
        assertEquals(Access.READ_ONLY, Access.of(VmState.STARTING, false));
        assertEquals(Access.READ_ONLY, Access.of(VmState.STUCK, true));
    }
}
