package org.vboxfx.api;

/**
 * Everything the New VM dialog collects.
 *
 * @param baseFolder  folder the machine folder is created in
 * @param diskBytes   size of a new dynamically allocated VDI, or 0 for no disk
 * @param isoPath     optional installer ISO to insert, or blank
 */
public record NewVmSpec(String name,
                        String baseFolder,
                        OsTypeInfo osType,
                        long memoryMb,
                        long cpus,
                        long diskBytes,
                        String isoPath)
{
}
