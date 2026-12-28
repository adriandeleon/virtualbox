package org.vboxfx.api;

/** Main API events the manager reacts to, translated on the API thread into plain values. */
public sealed interface VmEvent
{
    /** Machine UUID; empty for global events. */
    String machineId();

    record StateChanged(String machineId, VmState state) implements VmEvent {}
    record Registered(String machineId, boolean registered) implements VmEvent {}
    record SessionChanged(String machineId, String sessionState) implements VmEvent {}
    /** Settings, groups or snapshots changed: the receiver should re-read the machine. */
    record DataChanged(String machineId, String what) implements VmEvent {}
    /** Extradata changed; machineId is empty for global (VirtualBox.xml) keys. */
    record ExtraDataChanged(String machineId, String key, String value) implements VmEvent {}
}
