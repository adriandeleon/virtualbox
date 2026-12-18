package org.vboxfx.api;

import java.util.List;
import java.util.Map;

/**
 * What the settings dialog may offer for one machine: the choices its platform
 * supports, the host's limits and networks, and whether it can be edited now.
 * Enum choices are Main constant names, as in MachineSettings.
 */
public record SettingsOptions(boolean editable, String readOnlyReason, String architecture,
                              long minMemoryMb, long maxMemoryMb, long hostMemoryMb,
                              long minCpus, long maxCpus, long hostCpus,
                              long maxMonitors, Map<String, VramRange> vramRanges, List<String> controllersWith3d,
                              List<String> firmwareTypes, List<String> bootDevices, int bootPositions,
                              List<String> tpmTypes, List<String> graphicsControllers,
                              List<String> audioControllers, List<String> networkAdapterTypes, int networkAdapters,
                              List<String> usbControllers, Map<String, Bus> buses,
                              List<String> bridgedInterfaces, List<String> hostOnlyInterfaces,
                              List<String> internalNetworks, List<String> natNetworks,
                              List<String> hostOnlyNetworks, String machineFolder)
{
    /** VRAM limits for a graphics controller, without and with 3D acceleration. */
    public record VramRange(long min, long max, long max3d) {}

    /**
     * Storage bus limits, which device types it takes, and the controller
     * types it has (those whose devices can be hot-plugged in hotplugTypes).
     * maxInstances is for this machine's chipset.
     */
    public record Bus(long maxPorts, long devicesPerPort, List<String> deviceTypes, long minPorts, long maxInstances,
                      List<String> controllerTypes, List<String> hotplugTypes) {}
}
