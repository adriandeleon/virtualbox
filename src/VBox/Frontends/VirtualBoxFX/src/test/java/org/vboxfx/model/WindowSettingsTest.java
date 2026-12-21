package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.WindowSettings;
import org.vboxfx.api.WindowSettings.Indicator;
import org.vboxfx.api.WindowSettings.Item;
import org.vboxfx.api.WindowSettings.Menu;

/** The extra data's formats are the Qt GUI's (UIExtraDataManager, UIConverterBackendGlobal). */
class WindowSettingsTest
{
    private static final WindowSettings DEFAULT = WindowSettings.DEFAULT;

    private static WindowSettings of(String key, String value)
    {
        return new WindowSettings(Map.of(key, value));
    }

    private static Item item(Menu m, String name)
    {
        return m.items().stream().filter(i -> i.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void showsEverythingWithoutExtraData()
    {
        assertEquals("Normal", DEFAULT.visualState());
        assertTrue(DEFAULT.menuBar() && DEFAULT.statusBar() && DEFAULT.miniToolbar());
        assertFalse(DEFAULT.miniToolbarAtTop());
        for (Menu m : Menu.values())
        {
            assertTrue(DEFAULT.isShown(m));
            assertTrue(m.items().stream().allMatch(i -> DEFAULT.isShown(m, i)));
        }
        assertEquals(List.of(Indicator.values()), DEFAULT.indicators());
        assertTrue(DEFAULT.indicators().stream().allMatch(DEFAULT::isShown));
    }

    @Test
    void readsBarsInEverySpellingQtTakes()
    {
        for (String no : List.of("false", "No", "OFF", "0"))
            assertFalse(of("GUI/MenuBar/Enabled", no).menuBar(), no);
        assertTrue(of("GUI/MenuBar/Enabled", "maybe").menuBar());
        assertEquals("Scale", of("GUI/Scale", "Yes").visualState());
        assertEquals("Normal", of("GUI/Scale", "maybe").visualState());
        assertTrue(of("GUI/MiniToolBarAlignment", "top").miniToolbarAtTop());
    }

    @Test
    void writesOnlyWhatChanged()
    {
        WindowSettings w = DEFAULT.withStatusBar(false).withVisualState("Seamless").withMiniToolbarAtTop(true);
        assertEquals(Map.of("GUI/StatusBar/Enabled", "false", "GUI/Seamless", "true", "GUI/MiniToolBarAlignment", "Top"),
                     w.changesFrom(DEFAULT));
        assertEquals(Map.of("GUI/Seamless", "", "GUI/Fullscreen", "true"),
                     w.withVisualState("Fullscreen").changesFrom(w));
        assertEquals(DEFAULT, w.withStatusBar(true).withVisualState("Normal").withMiniToolbarAtTop(false));
    }

    @Test
    void leavesOtherSpellingsAloneUnlessChanged()
    {
        WindowSettings w = of("GUI/MenuBar/Enabled", "no");
        assertSame(w, w.withMenuBar(false));
        assertEquals(Map.of("GUI/MenuBar/Enabled", ""), w.withMenuBar(true).changesFrom(w));
    }

    @Test
    void hidesMenusAndItemsAndKeepsWhatItDoesNotOffer()
    {
        WindowSettings w = of("GUI/RestrictedRuntimeViewMenuActions", "Later,recording;Scale");
        assertFalse(w.isShown(Menu.VIEW, item(Menu.VIEW, "Scale")));
        WindowSettings more = w.withShown(Menu.VIEW, item(Menu.VIEW, "Fullscreen"), false);
        assertEquals(Map.of("GUI/RestrictedRuntimeViewMenuActions", "Fullscreen,Scale,Recording,Later"),
                     more.changesFrom(w));
        assertEquals(Map.of("GUI/RestrictedRuntimeMenus", "Machine,Help"),
                     DEFAULT.withShown(Menu.HELP, false).withShown(Menu.MACHINE, false).changesFrom(DEFAULT));
        assertEquals("GUI/RestrictedRuntimeDebuggerMenuActions",
                     DEFAULT.withShown(Menu.DEBUG, item(Menu.DEBUG, "Logging"), false).changesFrom(DEFAULT).keySet()
                            .iterator().next());
    }

    @Test
    void takesOneOutOfAll()
    {
        WindowSettings w = of("GUI/RestrictedRuntimeMenus", "All");
        assertFalse(w.isShown(Menu.INPUT));
        assertSame(w, w.withShown(Menu.INPUT, false));
        assertEquals(Map.of("GUI/RestrictedRuntimeMenus", "Application,Machine,View,Devices,Debug,Help"),
                     w.withShown(Menu.INPUT, true).changesFrom(w));
    }

    @Test
    void putsMissingIndicatorsWhereQtDoes()
    {
        List<Indicator> order = of("GUI/StatusBar/IndicatorOrder", "Keyboard,Audio,audio,Bogus").indicators();
        /* Hard Disks has none before it, so it goes first; the rest follow the one before them. */
        assertEquals(List.of(Indicator.HARD_DISKS, Indicator.OPTICAL_DISKS, Indicator.FLOPPY_DISKS, Indicator.KEYBOARD,
                             Indicator.AUDIO, Indicator.NETWORK, Indicator.USB, Indicator.SHARED_FOLDERS,
                             Indicator.DISPLAY, Indicator.RECORDING, Indicator.FEATURES, Indicator.MOUSE), order);
    }

    @Test
    void keepsAnOrderOnlyWhileItDiffers()
    {
        List<Indicator> order = new ArrayList<>(DEFAULT.indicators());
        order.add(0, order.remove(11));
        WindowSettings w = DEFAULT.withIndicators(order);
        assertEquals("Keyboard,HardDisks,OpticalDisks,FloppyDisks,Audio,Network,USB,SharedFolders,Display,Recording,"
                     + "Features,Mouse", w.changesFrom(DEFAULT).get("GUI/StatusBar/IndicatorOrder"));
        assertEquals(order, w.indicators());
        assertEquals(DEFAULT, w.withIndicators(List.of(Indicator.values())));
        assertEquals(Map.of("GUI/RestrictedStatusBarIndicators", "USB"),
                     DEFAULT.withShown(Indicator.USB, false).changesFrom(DEFAULT));
    }

    @Test
    void offersVisualStatesTheMachineIsNotKeptFrom()
    {
        assertEquals(List.of("Normal", "Fullscreen", "Scale"),
                     of("GUI/RestrictedVisualStates", "Seamless").visualStates());
        assertEquals(List.of("Normal", "Seamless"), new WindowSettings(
                Map.of("GUI/RestrictedVisualStates", "All", "GUI/Seamless", "true")).visualStates());
    }

    /** Where the global extra data has a value, removing the machine's would bring that one back. */
    @Test
    void canSayTheDefaultOutLoud()
    {
        for (String key : WindowSettings.KEYS)
        {
            WindowSettings w = of(key, WindowSettings.explicitDefault(key));
            assertEquals(DEFAULT.visualState(), w.visualState(), key);
            assertTrue(w.menuBar() && w.statusBar() && w.miniToolbar() && !w.miniToolbarAtTop(), key);
            assertEquals(DEFAULT.indicators(), w.indicators(), key);
            assertEquals(DEFAULT.visualStates(), w.visualStates(), key);
            assertTrue(java.util.Arrays.stream(Menu.values()).allMatch(
                    m -> w.isShown(m) && m.items().stream().allMatch(i -> w.isShown(m, i))), key);
            assertTrue(java.util.Arrays.stream(Indicator.values()).allMatch(w::isShown), key);
        }
    }
}
