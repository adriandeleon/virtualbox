package org.vboxfx.api;

import java.util.List;
import java.util.Map;

/**
 * What the settings dialog may offer for one machine: the choices its platform
 * supports, the host's limits and networks, and how much of it can be edited
 * now (access, with accessNote saying why when not everything can).
 * Enum choices are Main constant names, as in MachineSettings.
 * remoteDisplayExtPack is the extension pack that provides the remote display
 * server, empty when none is installed; recordingFeatures is empty when this
 * build cannot record; hostUsbDevices are the host's USB devices as filters
 * that match each one exactly. genericDrivers are the drivers VirtualBox
 * offers for the Generic network attachment. recordingScalingModes are the
 * RecordingVideoScalingMode names Main supports: only None in release builds.
 */
public record SettingsOptions(Access access, String accessNote, String architecture,
                              long minMemoryMb, long maxMemoryMb, long hostMemoryMb,
                              long minCpus, long maxCpus, long hostCpus,
                              long maxMonitors, Map<String, VramRange> vramRanges, List<String> controllersWith3d,
                              List<String> firmwareTypes, List<String> bootDevices, int bootPositions,
                              List<String> tpmTypes, List<String> graphicsControllers,
                              List<String> audioControllers, List<String> networkAdapterTypes, int networkAdapters,
                              List<String> usbControllers, Map<String, Bus> buses,
                              List<String> bridgedInterfaces, List<String> hostOnlyInterfaces,
                              List<String> internalNetworks, List<String> natNetworks,
                              List<String> hostOnlyNetworks, String machineFolder,
                              List<String> clipboardModes, List<String> dndModes, int serialPorts,
                              List<String> portModes, List<String> authTypes, String remoteDisplayExtPack,
                              List<String> recordingFeatures, List<MachineSettings.UsbFilter> hostUsbDevices,
                              List<String> chipsets, List<String> pointingDevices, List<String> paravirtProviders,
                              List<String> executionEngines, boolean hostPae, boolean hostNestedHwVirt,
                              boolean hostNestedPaging, List<String> audioDrivers, List<String> keyboards,
                              List<String> uartTypes, List<String> genericDrivers,
                              List<String> recordingScalingModes)
{
    /** Recording without scaling, as release builds of Main offer, for callers that do not ask Main. */
    public SettingsOptions(Access access, String accessNote, String architecture, long minMemoryMb, long maxMemoryMb,
                           long hostMemoryMb, long minCpus, long maxCpus, long hostCpus, long maxMonitors,
                           Map<String, VramRange> vramRanges, List<String> controllersWith3d,
                           List<String> firmwareTypes, List<String> bootDevices, int bootPositions,
                           List<String> tpmTypes, List<String> graphicsControllers,
                           List<String> audioControllers, List<String> networkAdapterTypes, int networkAdapters,
                           List<String> usbControllers, Map<String, Bus> buses,
                           List<String> bridgedInterfaces, List<String> hostOnlyInterfaces,
                           List<String> internalNetworks, List<String> natNetworks,
                           List<String> hostOnlyNetworks, String machineFolder,
                           List<String> clipboardModes, List<String> dndModes, int serialPorts,
                           List<String> portModes, List<String> authTypes, String remoteDisplayExtPack,
                           List<String> recordingFeatures, List<MachineSettings.UsbFilter> hostUsbDevices,
                           List<String> chipsets, List<String> pointingDevices, List<String> paravirtProviders,
                           List<String> executionEngines, boolean hostPae, boolean hostNestedHwVirt,
                           boolean hostNestedPaging, List<String> audioDrivers, List<String> keyboards,
                           List<String> uartTypes, List<String> genericDrivers)
    {
        this(access, accessNote, architecture, minMemoryMb, maxMemoryMb, hostMemoryMb, minCpus, maxCpus, hostCpus,
             maxMonitors, vramRanges, controllersWith3d, firmwareTypes, bootDevices, bootPositions, tpmTypes,
             graphicsControllers, audioControllers, networkAdapterTypes, networkAdapters, usbControllers, buses,
             bridgedInterfaces, hostOnlyInterfaces, internalNetworks, natNetworks, hostOnlyNetworks, machineFolder,
             clipboardModes, dndModes, serialPorts, portModes, authTypes, remoteDisplayExtPack, recordingFeatures,
             hostUsbDevices, chipsets, pointingDevices, paravirtProviders, executionEngines, hostPae,
             hostNestedHwVirt, hostNestedPaging, audioDrivers, keyboards, uartTypes, genericDrivers,
             List.of("None"));
    }

    /** UDPTunnel as the one generic network driver, for callers that do not ask Main. */
    public SettingsOptions(Access access, String accessNote, String architecture, long minMemoryMb, long maxMemoryMb,
                           long hostMemoryMb, long minCpus, long maxCpus, long hostCpus, long maxMonitors,
                           Map<String, VramRange> vramRanges, List<String> controllersWith3d,
                           List<String> firmwareTypes, List<String> bootDevices, int bootPositions,
                           List<String> tpmTypes, List<String> graphicsControllers,
                           List<String> audioControllers, List<String> networkAdapterTypes, int networkAdapters,
                           List<String> usbControllers, Map<String, Bus> buses,
                           List<String> bridgedInterfaces, List<String> hostOnlyInterfaces,
                           List<String> internalNetworks, List<String> natNetworks,
                           List<String> hostOnlyNetworks, String machineFolder,
                           List<String> clipboardModes, List<String> dndModes, int serialPorts,
                           List<String> portModes, List<String> authTypes, String remoteDisplayExtPack,
                           List<String> recordingFeatures, List<MachineSettings.UsbFilter> hostUsbDevices,
                           List<String> chipsets, List<String> pointingDevices, List<String> paravirtProviders,
                           List<String> executionEngines, boolean hostPae, boolean hostNestedHwVirt,
                           boolean hostNestedPaging, List<String> audioDrivers, List<String> keyboards,
                           List<String> uartTypes)
    {
        this(access, accessNote, architecture, minMemoryMb, maxMemoryMb, hostMemoryMb, minCpus, maxCpus, hostCpus,
             maxMonitors, vramRanges, controllersWith3d, firmwareTypes, bootDevices, bootPositions, tpmTypes,
             graphicsControllers, audioControllers, networkAdapterTypes, networkAdapters, usbControllers, buses,
             bridgedInterfaces, hostOnlyInterfaces, internalNetworks, natNetworks, hostOnlyNetworks, machineFolder,
             clipboardModes, dndModes, serialPorts, portModes, authTypes, remoteDisplayExtPack, recordingFeatures,
             hostUsbDevices, chipsets, pointingDevices, paravirtProviders, executionEngines, hostPae,
             hostNestedHwVirt, hostNestedPaging, audioDrivers, keyboards, uartTypes, List.of("UDPTunnel"));
    }

    /** A PS/2 or USB keyboard and the three UARTs, for callers that do not ask Main. */
    public SettingsOptions(Access access, String accessNote, String architecture, long minMemoryMb, long maxMemoryMb,
                           long hostMemoryMb, long minCpus, long maxCpus, long hostCpus, long maxMonitors,
                           Map<String, VramRange> vramRanges, List<String> controllersWith3d,
                           List<String> firmwareTypes, List<String> bootDevices, int bootPositions,
                           List<String> tpmTypes, List<String> graphicsControllers,
                           List<String> audioControllers, List<String> networkAdapterTypes, int networkAdapters,
                           List<String> usbControllers, Map<String, Bus> buses,
                           List<String> bridgedInterfaces, List<String> hostOnlyInterfaces,
                           List<String> internalNetworks, List<String> natNetworks,
                           List<String> hostOnlyNetworks, String machineFolder,
                           List<String> clipboardModes, List<String> dndModes, int serialPorts,
                           List<String> portModes, List<String> authTypes, String remoteDisplayExtPack,
                           List<String> recordingFeatures, List<MachineSettings.UsbFilter> hostUsbDevices,
                           List<String> chipsets, List<String> pointingDevices, List<String> paravirtProviders,
                           List<String> executionEngines, boolean hostPae, boolean hostNestedHwVirt,
                           boolean hostNestedPaging, List<String> audioDrivers)
    {
        this(access, accessNote, architecture, minMemoryMb, maxMemoryMb, hostMemoryMb, minCpus, maxCpus, hostCpus,
             maxMonitors, vramRanges, controllersWith3d, firmwareTypes, bootDevices, bootPositions, tpmTypes,
             graphicsControllers, audioControllers, networkAdapterTypes, networkAdapters, usbControllers, buses,
             bridgedInterfaces, hostOnlyInterfaces, internalNetworks, natNetworks, hostOnlyNetworks, machineFolder,
             clipboardModes, dndModes, serialPorts, portModes, authTypes, remoteDisplayExtPack, recordingFeatures,
             hostUsbDevices, chipsets, pointingDevices, paravirtProviders, executionEngines, hostPae,
             hostNestedHwVirt, hostNestedPaging, audioDrivers, List.of("PS2Keyboard", "USBKeyboard"),
             List.of("U16450", "U16550A", "U16750"));
    }

    /**
     * What Main lets a settings session change in the machine's current state.
     * FULL when it is powered off or aborted; SAVED with a saved state;
     * RUNNING while it runs or is paused, through a shared lock on its
     * session; READ_ONLY otherwise (busy, stuck, or locked by another client).
     */
    public enum Access
    {
        FULL, SAVED, RUNNING, READ_ONLY;

        /** What a machine in this state allows; unlocked when no session has it. */
        public static Access of(VmState state, boolean unlocked)
        {
            if (state == VmState.RUNNING || state == VmState.PAUSED)
                return RUNNING;
            if (!unlocked)
                return READ_ONLY;
            return switch (state)
            {
                case POWERED_OFF, ABORTED -> FULL;
                case SAVED, ABORTED_SAVED -> SAVED;
                default -> READ_ONLY;
            };
        }
    }

    /** Whether anything can be changed now. */
    public boolean editable()
    {
        return access != Access.READ_ONLY;
    }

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
