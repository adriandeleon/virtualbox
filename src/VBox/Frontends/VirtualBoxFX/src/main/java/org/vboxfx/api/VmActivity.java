package org.vboxfx.api;

/**
 * What a running machine has used, read at one moment: loads are percentages
 * over about the last second, everything else counts since the machine started.
 *
 * @param nanos       System.nanoTime() when it was read; rates are worked out from two of these
 * @param cpuGuest    time spent running guest code
 * @param cpuVmm      time spent on virtualization and waiting for the host
 * @param memoryTotal the guest's memory in KB, as its Guest Additions report it; 0 if they do not
 * @param usbRead     bytes from USB devices to the guest
 */
public record VmActivity(long nanos, long cpuGuest, long cpuVmm, long memoryTotal, long memoryFree,
                         long networkReceived, long networkSent, long diskRead, long diskWritten,
                         long usbRead, long usbWritten, long exits)
{
    /** Whether the Guest Additions report the guest's memory. */
    public boolean hasMemory()
    {
        return memoryTotal > 0;
    }

    public long memoryUsed()
    {
        return Math.max(0, memoryTotal - memoryFree);
    }

    /** Whether the machine was started again between earlier and this, so that its counters began anew. */
    public boolean restartedSince(VmActivity earlier)
    {
        return networkReceived < earlier.networkReceived || networkSent < earlier.networkSent
               || diskRead < earlier.diskRead || diskWritten < earlier.diskWritten
               || usbRead < earlier.usbRead || usbWritten < earlier.usbWritten || exits < earlier.exits;
    }
}
