package org.vboxfx.api;

/**
 * The host's load. Memory and disk space are in MB; the disk is the host's
 * root file system (the drive Windows is on). What Main has not measured yet
 * is negative.
 */
public record HostActivity(double cpuUser, double cpuKernel, long memoryTotal, long memoryFree,
                           long diskTotal, long diskFree)
{
    public boolean hasCpu()
    {
        return cpuUser >= 0 && cpuKernel >= 0;
    }

    public boolean hasDisk()
    {
        return diskTotal > 0 && diskFree >= 0;
    }
}
