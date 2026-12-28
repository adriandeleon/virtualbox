package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.vboxfx.model.HostKey.Host;

class HostKeyTest
{
    @Test
    void readsWhatTheQtGuiStores()
    {
        assertEquals(List.of(65508), HostKey.parse(Host.X11, "65508"));
        assertEquals(List.of(65507, 65513), HostKey.parse(Host.X11, "65513,65507"));
        assertEquals(List.of(), HostKey.parse(Host.X11, "0"));
        assertEquals("Left Ctrl + Left Alt", HostKey.describe(Host.X11, List.of(65507, 65513)));
        assertEquals("None", HostKey.describe(Host.X11, List.of()));
    }

    @Test
    void fallsBackToTheHostsDefault()
    {
        for (String bad : new String[] { "", null, "x", "0,65508", "65508,", "65,65508", "65379",
                                         "65505,65506,65507,65508", "99999999999" })
            assertEquals(List.of(65508), HostKey.parse(Host.X11, bad), bad);
        assertEquals("Right Ctrl", HostKey.describe(Host.WINDOWS, HostKey.parse(Host.WINDOWS, "")));
        assertEquals("Left ⌘", HostKey.describe(Host.MAC, HostKey.parse(Host.MAC, "65508")));
    }

    @Test
    void writesSortedCodes()
    {
        assertEquals("0", HostKey.format(List.of()));
        assertEquals("65507,65513", HostKey.format(List.of(65513, 65507)));
        assertEquals(List.of(65507, 65508), HostKey.with(HostKey.with(List.of(65508), 65507), 65508));
    }

    @Test
    void offersOnlyValidKeys()
    {
        for (Host h : Host.values())
            HostKey.choices(h).values().forEach(g -> g.keySet().forEach(c -> assertTrue(HostKey.valid(h, c), h + " " + c)));
        assertFalse(HostKey.valid(Host.X11, 0xff63));   /* Insert. */
        assertFalse(HostKey.valid(Host.WINDOWS, 0x13)); /* Pause. */
        assertFalse(HostKey.valid(Host.MAC, 57));       /* Caps Lock. */
        assertEquals("Key 65512", HostKey.name(Host.X11, 65512));
        assertEquals(Host.WINDOWS, Host.of("Windows 11"));
        assertEquals(Host.MAC, Host.of("Mac OS X"));
        assertEquals(Host.X11, Host.of("Linux"));
    }
}
