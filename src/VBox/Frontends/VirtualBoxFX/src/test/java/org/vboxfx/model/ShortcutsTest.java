package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import org.vboxfx.model.Shortcuts.Action;
import org.vboxfx.model.Shortcuts.Pool;

class ShortcutsTest
{
    private static Map<String, String> with(Pool pool, String raw, String id, String keys)
    {
        Map<String, String> m = new HashMap<>(Shortcuts.read(pool, raw));
        m.put(id, keys);
        return m;
    }

    private static KeyEvent press(KeyCode code, boolean shift, boolean ctrl, boolean alt, boolean meta)
    {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, alt, meta);
    }

    @Test
    void defaultsAreUniqueAndUsable()
    {
        for (Pool p : Pool.values())
        {
            Map<String, String> k = Shortcuts.read(p, "");
            assertEquals(Shortcuts.actions(p).size(), k.size(), "IDs are unique");
            assertEquals(List.of(), Shortcuts.problems(p, k));
            for (Action a : Shortcuts.actions(p))
            {
                assertFalse(a.label().isEmpty() || a.label().contains("%"), a.id());
                assertEquals(a.defaults(), QtKeys.normalize(a.defaults()), a.id());
                if (!a.defaults().isEmpty())
                    assertNotNull(QtKeys.combination(a.defaults()), a.id());
            }
            for (HostKey.Host h : HostKey.Host.values())
                assertFalse(Shortcuts.load(p.name().toLowerCase(), h).isEmpty());
        }
        assertEquals("Ctrl+N", Shortcuts.read(Pool.MANAGER, "").get("NewVM"));
        assertEquals("F1", Shortcuts.read(Pool.MANAGER, "").get("Help"));
    }

    @Test
    void readsOverridesAsQtDoes()
    {
        Map<String, String> k = Shortcuts.read(Pool.MACHINE, "Save=V,Pause=None,Reset=,SettingsDialog=x,junk,TypeCAD=Delete");
        assertEquals("V", k.get("SaveState"));
        assertEquals("", k.get("Pause"));
        assertEquals("", k.get("Reset"));
        assertEquals("X", k.get("SettingsDialog"));
        assertEquals("Del", k.get("TypeCAD"));
        assertEquals("Q", k.get("Close"));
    }

    @Test
    void writesOnlyWhatDiffers()
    {
        assertEquals("NewVM=Ctrl+Shift+N", Shortcuts.write(Pool.MANAGER, "", with(Pool.MANAGER, "", "NewVM",
                                                                                  "Ctrl+Shift+N")));
        assertEquals("", Shortcuts.write(Pool.MANAGER, "NewVM=F7", with(Pool.MANAGER, "", "NewVM", "Ctrl+N")));
        assertEquals("NewVM=None", Shortcuts.write(Pool.MANAGER, "", with(Pool.MANAGER, "", "NewVM", "")));
        /* An action this list does not have keeps its keys. */
        String raw = "CommandLineWindow=F8,Pause=F9";
        assertEquals("CommandLineWindow=F8,Pause=F9,Reset=Z",
                     Shortcuts.write(Pool.MACHINE, raw, with(Pool.MACHINE, raw, "Reset", "Z")));
    }

    @Test
    void findsKeysUsedTwiceInAScope()
    {
        Map<String, String> k = with(Pool.MANAGER, "", "CloneVM", "Ctrl+S");
        assertEquals(Set.of("SettingsVM", "CloneVM"), Shortcuts.duplicates(Pool.MANAGER, k));
        assertEquals(List.of("Ctrl+S is used for both \"Settings…\" and \"Clone…\"."),
                     Shortcuts.problems(Pool.MANAGER, k));
        /* Another scope may use the same keys, as Qt's own defaults do. */
        assertEquals(Set.of(), Shortcuts.duplicates(Pool.MANAGER, with(Pool.MANAGER, "", "CopyMedium", "Ctrl+S")));
        assertTrue(Shortcuts.problems(Pool.MACHINE, with(Pool.MACHINE, "", "Reset", "P")).get(0).startsWith("Host+P "));
    }

    @Test
    void keepsTheStandardKeysBesideTheDefault()
    {
        Map<String, Action> byId = new HashMap<>();
        Shortcuts.actions(Pool.MANAGER).forEach(a -> byId.put(a.id(), a));
        /* Refresh has Qt's own default and F5 beside it; Search has only the standard Ctrl+F, as its default. */
        assertEquals("Ctrl+Shift+F", byId.get("RefreshNetworks").defaults());
        assertEquals("F5", byId.get("RefreshNetworks").standard());
        assertEquals("F5", byId.get("RefreshMedia").standard());
        assertEquals("Ctrl+F", byId.get("ToggleMediumSearch").defaults());
        assertEquals("", byId.get("ToggleMediumSearch").standard());
        assertEquals("Ctrl+Shift+C", byId.get("CreateNetwork").defaults());
        assertEquals("", byId.get("CreateNetwork").standard());
    }

    @Test
    void convertsKeys()
    {
        assertEquals("Ctrl+Alt+Shift+PgUp", QtKeys.normalize("shift+alt+ctrl+Page Up"));
        assertEquals("Ctrl++", QtKeys.normalize("ctrl++"));
        assertEquals("Hyper+X", QtKeys.normalize("Hyper+X"));
        assertNull(QtKeys.combination(""));
        assertNull(QtKeys.combination("Ctrl+Media Play"));
        assertTrue(QtKeys.combination("Ctrl+Shift+T").match(press(KeyCode.T, true, true, false, false)));
        assertFalse(QtKeys.combination("Ctrl+T").match(press(KeyCode.T, true, true, false, false)));
        assertEquals("Ctrl+Shift+T", QtKeys.record(press(KeyCode.T, true, true, false, false), true));
        assertEquals("Meta+Alt+F5", QtKeys.record(press(KeyCode.F5, false, false, true, true), true));
        assertEquals("T", QtKeys.record(press(KeyCode.T, true, true, false, false), false));
        assertNull(QtKeys.record(press(KeyCode.CONTROL, false, true, false, false), true));
        /* The stored list is separated by commas. */
        assertNull(QtKeys.record(press(KeyCode.COMMA, false, true, false, false), true));
        assertTrue(QtKeys.isTyping("A") && QtKeys.isTyping("Shift+A") && QtKeys.isTyping("Del"));
        assertFalse(QtKeys.isTyping("Alt+A") || QtKeys.isTyping("F5") || QtKeys.isTyping(""));
    }
}
