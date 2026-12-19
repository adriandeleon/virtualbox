package org.vboxfx.api;

import java.util.List;

/**
 * A registered disk image. deviceType is "HardDisk", "DVD" or "Floppy";
 * children are the differencing images made by snapshots (hard disks only).
 * attachedTo names the machines using it, with "(snapshot)" after those where
 * only snapshots use it; attachedNow is true when some machine's current
 * state uses it, which is what Release undoes. machineCount counts the
 * machines using it in any state; fixed is a pre-allocated image;
 * differencing is one with a parent.
 */
public record MediumInfo(String id, String name, String location, String deviceType, String state, String format,
                         long logicalSize, long size, String type, boolean readOnly, String lastError,
                         List<String> attachedTo, boolean attachedNow, List<MediumInfo> children,
                         int machineCount, boolean fixed, boolean differencing, String description)
{
    public boolean inUse()
    {
        return !attachedTo.isEmpty() || children.stream().anyMatch(MediumInfo::inUse);
    }
}
