package org.vboxfx.api;

/**
 * A clone to make, with the Qt Clone wizard's choices. scope is a Main
 * CloneMode name: MachineState (one state only), MachineAndChildStates or
 * AllStates. snapshotId is the snapshot to clone from, or empty for the
 * current state. A linked clone shares the source's disks: from the current
 * state a snapshot named "Linked Base for <source> and <name>" is taken
 * first, as the Qt GUI does; from a snapshot it is made from that one.
 */
public record CloneSpec(String sourceId, String name, String baseFolder, boolean linked, String scope,
                        MacPolicy macs, boolean keepDiskNames, boolean keepHardwareUuids, String snapshotId)
{
    /** A clone of the current state. */
    public CloneSpec(String sourceId, String name, String baseFolder, boolean linked, String scope, MacPolicy macs,
                     boolean keepDiskNames, boolean keepHardwareUuids)
    {
        this(sourceId, name, baseFolder, linked, scope, macs, keepDiskNames, keepHardwareUuids, "");
    }

    public boolean fromSnapshot()
    {
        return !snapshotId.isEmpty();
    }
}
