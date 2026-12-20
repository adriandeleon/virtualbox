package org.vboxfx.api;

/**
 * The app's own view of IMachine::state, so nothing outside the api package
 * depends on the versioned generated enum (org.virtualbox_7_3.MachineState).
 */
public enum VmState
{
    POWERED_OFF("Powered Off", Kind.OFF),
    SAVED("Saved", Kind.SAVED),
    ABORTED("Aborted", Kind.ERROR),
    ABORTED_SAVED("Aborted (Saved)", Kind.ERROR),
    TELEPORTED("Teleported", Kind.OFF),
    RUNNING("Running", Kind.RUNNING),
    PAUSED("Paused", Kind.PAUSED),
    STUCK("Guru Meditation", Kind.ERROR),
    STARTING("Starting", Kind.BUSY),
    STOPPING("Stopping", Kind.BUSY),
    SAVING("Saving", Kind.BUSY),
    RESTORING("Restoring", Kind.BUSY),
    SNAPSHOTTING("Taking Snapshot", Kind.BUSY),
    SETTING_UP("Setting Up", Kind.BUSY),
    OTHER_BUSY("Busy", Kind.BUSY),
    INACCESSIBLE("Inaccessible", Kind.ERROR);

    /** Coarse grouping used for styling and for deciding which actions apply. */
    public enum Kind { OFF, SAVED, RUNNING, PAUSED, BUSY, ERROR }

    private final String label;
    private final Kind kind;

    VmState(String label, Kind kind)
    {
        this.label = label;
        this.kind = kind;
    }

    public String label() { return label; }
    public Kind kind() { return kind; }

    /** States from which IMachine::launchVMProcess is allowed. */
    public boolean canStart()
    {
        return this == POWERED_OFF || this == SAVED || this == ABORTED || this == ABORTED_SAVED || this == TELEPORTED;
    }

    /** States in which a console session exists and can be shut down or saved. */
    public boolean isOnline()
    {
        return this == RUNNING || this == PAUSED || this == STUCK;
    }

    /** States with a saved state to discard (IMachine::discardSavedState). */
    public boolean hasSavedState()
    {
        return this == SAVED || this == ABORTED_SAVED;
    }

    /** States in which a running machine's window can be shown, as in the Qt manager. */
    public boolean canShow()
    {
        return this == RUNNING || this == PAUSED;
    }

    public boolean isPaused()
    {
        return this == PAUSED;
    }

    /** On its way to another state. */
    public boolean isBusy()
    {
        return kind == Kind.BUSY;
    }

    /** Maps the generated enum by name, so new or renamed Main states degrade to "Busy". */
    static VmState fromMain(String name)
    {
        return switch (name)
        {
            case "PoweredOff" -> POWERED_OFF;
            case "Saved" -> SAVED;
            case "Aborted" -> ABORTED;
            case "AbortedSaved" -> ABORTED_SAVED;
            case "Teleported" -> TELEPORTED;
            case "Running" -> RUNNING;
            case "Paused" -> PAUSED;
            case "Stuck" -> STUCK;
            case "Starting" -> STARTING;
            case "Stopping" -> STOPPING;
            case "Saving" -> SAVING;
            case "Restoring" -> RESTORING;
            case "Snapshotting", "OnlineSnapshotting", "LiveSnapshotting" -> SNAPSHOTTING;
            case "SettingUp" -> SETTING_UP;
            default -> OTHER_BUSY;
        };
    }
}
