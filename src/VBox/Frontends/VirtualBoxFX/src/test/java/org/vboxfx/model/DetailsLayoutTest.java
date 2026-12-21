package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import org.vboxfx.model.DetailsLayout.Section;

class DetailsLayoutTest
{
    private static final String DEFAULTS =
            "general,preview,system,display,storage,audio,network,usb,sharedFolders,description";

    @Test
    void defaultsAreTheQtManagers()
    {
        assertEquals(DEFAULTS, DetailsLayout.parse(null).value());
        assertEquals(DEFAULTS, DetailsLayout.parse("").value());
        assertFalse(DetailsLayout.parse(null).isShown(Section.SERIAL_PORTS));
        assertFalse(DetailsLayout.parse(null).isShown(Section.USER_INTERFACE));
    }

    @Test
    void readsClosedSectionsInAnyCase()
    {
        DetailsLayout l = DetailsLayout.parse("General, systemclosed,USBClosed,serialports");
        assertTrue(l.isOpen(Section.GENERAL));
        assertTrue(l.isShown(Section.SYSTEM));
        assertFalse(l.isOpen(Section.SYSTEM));
        assertFalse(l.isShown(Section.AUDIO));
        assertEquals("general,systemClosed,serialPorts,usbClosed", l.value());
    }

    @Test
    void keepsSectionsItDoesNotKnow()
    {
        DetailsLayout l = DetailsLayout.parse("general,laterClosed,userInterface,audio");
        assertEquals("generalClosed,audio,userInterface,laterClosed", l.withOpen(Section.GENERAL, false).value());
    }

    @Test
    void changesOneSection()
    {
        DetailsLayout l = DetailsLayout.parse("general,audioClosed");
        assertEquals("general,audio", l.withOpen(Section.AUDIO, true).value());
        assertEquals("general", l.withShown(Section.AUDIO, false).value());
        assertEquals("general,audioClosed", l.withShown(Section.AUDIO, true).value());
        assertEquals("general,audioClosed", l.value());
        assertTrue(l.canHide(Section.AUDIO));
        assertFalse(DetailsLayout.parse("general").canHide(Section.GENERAL));
    }

    @Test
    void intervalsAreTheQtManagers()
    {
        assertEquals(0, DetailsLayout.interval("disabled"));
        assertEquals(5000, DetailsLayout.interval("5000"));
        assertEquals(1000, DetailsLayout.interval(null));
        assertEquals(1000, DetailsLayout.interval("0"));
        for (int ms : DetailsLayout.INTERVALS)
            assertEquals(ms, DetailsLayout.interval(DetailsLayout.intervalValue(ms)));
        assertEquals("Every 0.5 s", DetailsLayout.intervalLabel(500));
        assertEquals("Every 10 s", DetailsLayout.intervalLabel(10000));
    }
}
