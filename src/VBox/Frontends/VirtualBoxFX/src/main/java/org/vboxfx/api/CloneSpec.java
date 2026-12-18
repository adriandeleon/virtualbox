package org.vboxfx.api;

/**
 * A clone to make, with the Qt Clone wizard's choices. scope is a Main
 * CloneMode name: MachineState (current state only), MachineAndChildStates
 * or AllStates. A linked clone shares the source's disks: a snapshot named
 * "Linked Base for <source> and <name>" is taken first, as the Qt GUI does.
 */
public record CloneSpec(String sourceId, String name, String baseFolder, boolean linked, String scope,
                        MacPolicy macs, boolean keepDiskNames, boolean keepHardwareUuids) {}
