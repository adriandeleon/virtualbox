package org.vboxfx.api;

import java.util.Map;

/**
 * What the Snapshots tab shows of one snapshot: its machine's settings then
 * and the machine's settings now, so the differences can be marked as the
 * Qt GUI marks them. baseDisks gives each hard disk's location (in either)
 * the name of its base image: a snapshot and the current state use
 * different differencing images of the same disk. screenshotPng is the
 * screen saved with a snapshot taken while running, or null.
 */
public record SnapshotDetails(MachineSettings then, MachineSettings now, Map<String, String> baseDisks,
                              byte[] screenshotPng)
{
}
