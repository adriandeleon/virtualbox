package org.vboxfx.api;

/**
 * Everything the New VM dialog collects.
 *
 * @param baseFolder  folder the machine folder is created in
 * @param diskBytes   size of a new dynamically allocated VDI, or 0 for no disk
 * @param isoPath     optional installer ISO to insert, or blank
 * @param unattended  install the guest OS from isoPath unattended, or null
 */
public record NewVmSpec(String name,
                        String baseFolder,
                        OsTypeInfo osType,
                        long memoryMb,
                        long cpus,
                        long diskBytes,
                        String isoPath,
                        UnattendedSpec unattended)
{
    /** A machine without an unattended installation. */
    public NewVmSpec(String name, String baseFolder, OsTypeInfo osType, long memoryMb, long cpus, long diskBytes,
                     String isoPath)
    {
        this(name, baseFolder, osType, memoryMb, cpus, diskBytes, isoPath, null);
    }
}
