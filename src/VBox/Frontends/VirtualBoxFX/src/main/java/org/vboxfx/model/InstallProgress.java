package org.vboxfx.model;

import java.util.Locale;

import org.vboxfx.api.VmState;

/**
 * Follows an unattended installation from the host. VirtualBox gives no
 * progress for it: the guest's installer writes its log inside the guest
 * (/var/log/vboxpostinstall.log on Linux). What the host can see is the
 * Guest Additions: the installation sets them up last, and once the new
 * system has booted, VBoxService reports in (IGuest::additionsRunLevel
 * Userland, or Desktop with a desktop session). So without the Guest
 * Additions there is nothing to follow.
 */
public final class InstallProgress
{
    /** How often to look. */
    public static final long POLL_MS = 15_000;
    /** When to stop looking: a slow installation over the network takes an hour or two. */
    public static final long GIVE_UP_MS = 4 * 3600_000L;

    /** What a look found: still going (with what to show), done, or failed (with why). */
    public record Step(boolean finished, boolean failed, String message)
    {
    }

    private InstallProgress()
    {
    }

    /**
     * @param state     the machine's state now, or null when it was removed
     * @param runLevel  IGuest::additionsRunLevel's name, "" when it could not be read
     * @param elapsedMs since the machine was started
     */
    public static Step step(VmState state, String runLevel, long elapsedMs)
    {
        if (state == null)
            return new Step(true, true, "The machine was removed.");
        String level = runLevel.toLowerCase(Locale.ROOT);
        if (level.equals("userland") || level.equals("desktop"))
            return new Step(true, false, "Done in " + minutes(elapsedMs) + ": the Guest Additions have started.");
        if (!state.isOnline() && state.kind() != VmState.Kind.BUSY)
            return new Step(true, true, "The machine stopped (" + state.label() + ") before the Guest Additions "
                                        + "started: the installation may not have finished.");
        if (elapsedMs >= GIVE_UP_MS)
            return new Step(true, true, "The Guest Additions have not started after " + minutes(elapsedMs)
                                        + "; look at the machine's screen.");
        if (state == VmState.PAUSED)
            return new Step(false, false, "Paused, after " + minutes(elapsedMs));
        if (level.equals("system"))
            return new Step(false, false, "Starting the new system, after " + minutes(elapsedMs));
        return new Step(false, false, "Installing, for " + minutes(elapsedMs) + "; done when the Guest "
                                      + "Additions start");
    }

    /** "45 s", "1 min", "1 h 05 min". */
    public static String minutes(long ms)
    {
        long s = Math.max(0, ms) / 1000;
        if (s < 60)
            return s + " s";
        long m = s / 60;
        if (m < 60)
            return m + " min";
        return String.format(Locale.ROOT, "%d h %02d min", m / 60, m % 60);
    }
}
