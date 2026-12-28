package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.vboxfx.api.VmState;

class InstallProgressTest
{
    @Test
    void endsWhenTheAdditionsReportFromUserland()
    {
        InstallProgress.Step s = InstallProgress.step(VmState.RUNNING, "Userland", 25 * 60_000L);
        assertTrue(s.finished());
        assertFalse(s.failed());
        assertEquals("Done in 25 min: the Guest Additions have started.", s.message());
        assertTrue(InstallProgress.step(VmState.RUNNING, "Desktop", 0).finished());
    }

    @Test
    void keepsGoingWhileTheGuestInstalls()
    {
        assertFalse(InstallProgress.step(VmState.RUNNING, "None", 60_000).finished());
        assertFalse(InstallProgress.step(VmState.RUNNING, "", 60_000).finished());
        assertTrue(InstallProgress.step(VmState.RUNNING, "System", 60_000).message().startsWith("Starting"));
        assertTrue(InstallProgress.step(VmState.PAUSED, "", 60_000).message().startsWith("Paused"));
        /* Saving or restoring passes. */
        assertFalse(InstallProgress.step(VmState.SAVING, "", 60_000).finished());
    }

    @Test
    void failsWhenTheMachineStopsOrIsRemoved()
    {
        InstallProgress.Step off = InstallProgress.step(VmState.POWERED_OFF, "", 60_000);
        assertTrue(off.finished() && off.failed());
        assertTrue(off.message().contains("Powered Off"));
        assertTrue(InstallProgress.step(VmState.ABORTED, "", 0).failed());
        assertTrue(InstallProgress.step(null, "", 0).failed());
    }

    @Test
    void givesUpAfterFourHours()
    {
        InstallProgress.Step s = InstallProgress.step(VmState.RUNNING, "None", InstallProgress.GIVE_UP_MS);
        assertTrue(s.finished() && s.failed());
        assertTrue(s.message().contains("4 h 00 min"));
    }

    @Test
    void writesTimesShortly()
    {
        assertEquals("0 s", InstallProgress.minutes(-5));
        assertEquals("59 s", InstallProgress.minutes(59_999));
        assertEquals("1 min", InstallProgress.minutes(60_000));
        assertEquals("1 h 05 min", InstallProgress.minutes(65 * 60_000L));
    }
}
