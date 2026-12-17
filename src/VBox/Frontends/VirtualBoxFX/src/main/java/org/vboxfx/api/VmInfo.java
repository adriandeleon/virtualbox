package org.vboxfx.api;

import java.util.List;

/**
 * Immutable snapshot of one machine, read on the API thread. COM objects never
 * leave the api package; the UI only ever sees these plain values.
 */
public record VmInfo(String id,
                     boolean accessible,
                     String name,
                     VmState state,
                     String sessionState,
                     String osTypeId,
                     long memoryMb,
                     long cpuCount,
                     List<String> groups,
                     String description,
                     String settingsFile,
                     String accessError,
                     long snapshotCount,
                     String currentSnapshotName,
                     boolean currentStateModified)
{
}
