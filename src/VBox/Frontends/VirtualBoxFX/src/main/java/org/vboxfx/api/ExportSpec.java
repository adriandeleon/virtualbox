package org.vboxfx.api;

import java.util.List;
import java.util.Map;

/**
 * An appliance to write. format is a Main format id (ovf-0.9, ovf-1.0,
 * ovf-2.0); the path's extension decides between one .ova file and an .ovf
 * with its disks beside it. details holds what the appliance says about
 * each machine, by machine id; a machine without details keeps its name and
 * description and gets no product information.
 */
public record ExportSpec(List<String> machineIds, String path, String format, MacPolicy macs, boolean manifest,
                         boolean includeIsos, Map<String, Details> details)
{
    public ExportSpec
    {
        machineIds = List.copyOf(machineIds);
        details = Map.copyOf(details);
    }

    public ExportSpec(List<String> machineIds, String path, String format, MacPolicy macs, boolean manifest,
                      boolean includeIsos)
    {
        this(machineIds, path, format, macs, manifest, includeIsos, Map.of());
    }

    /**
     * What the appliance says about one machine, as Qt's export editor
     * offers it: the name and description it is written with, and the OVF
     * product section and license. Blank entries are left out of the file.
     */
    public record Details(String name, String product, String productUrl, String vendor, String vendorUrl,
                          String version, String description, String license) {}
}
