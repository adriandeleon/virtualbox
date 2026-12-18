package org.vboxfx.api;

import java.util.List;

/**
 * An appliance to write. format is a Main format id (ovf-0.9, ovf-1.0,
 * ovf-2.0); the path's extension decides between one .ova file and an .ovf
 * with its disks beside it.
 */
public record ExportSpec(List<String> machineIds, String path, String format, MacPolicy macs, boolean manifest,
                         boolean includeIsos) {}
