package org.vboxfx.api;

import java.util.List;

/** One node of a machine's snapshot tree. */
public record SnapshotInfo(String id,
                           String name,
                           String description,
                           long timeStampMs,
                           boolean online,
                           boolean current,
                           List<SnapshotInfo> children)
{
}
