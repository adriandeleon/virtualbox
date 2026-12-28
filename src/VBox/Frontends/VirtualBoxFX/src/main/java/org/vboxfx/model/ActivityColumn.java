package org.vboxfx.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import org.vboxfx.api.VmActivity;

/**
 * The columns of the VM activity overview besides the name: the Qt manager's,
 * under the names it keeps the hidden ones by in GUI/VMActivityOverviewHiddenColumns.
 */
public enum ActivityColumn
{
    CPU_GUEST("CPUGuestLoad", ActivityMetric.CPU, 0, false, "Guest"),
    CPU_VMM("CPUVMMLoad", ActivityMetric.CPU, 1, false, "VMM"),
    MEMORY_USED("RAMUsedAndTotal", ActivityMetric.MEMORY, 0, false, "Used"),
    MEMORY_PERCENT("RAMUsedPercentage", null, 0, false, "Used %"),
    NETWORK_RECEIVE("NetworkReceiveRate", ActivityMetric.NETWORK, 0, false, "Receiving"),
    NETWORK_SEND("NetworkTransmitRate", ActivityMetric.NETWORK, 1, false, "Sending"),
    NETWORK_RECEIVED("NetworkReceiveTotal", ActivityMetric.NETWORK, 0, true, "Received"),
    NETWORK_SENT("NetworkTransmitTotal", ActivityMetric.NETWORK, 1, true, "Sent"),
    DISK_READING("DiskIOReadRate", ActivityMetric.DISK, 0, false, "Reading"),
    DISK_WRITING("DiskIOWriteRate", ActivityMetric.DISK, 1, false, "Writing"),
    DISK_READ("DiskIOReadTotal", ActivityMetric.DISK, 0, true, "Read"),
    DISK_WRITTEN("DiskIOWriteTotal", ActivityMetric.DISK, 1, true, "Written"),
    USB_READING("USBReadRate", ActivityMetric.USB, 0, false, "Reading"),
    USB_WRITING("USBWriteRate", ActivityMetric.USB, 1, false, "Writing"),
    USB_READ("USBReadTotal", ActivityMetric.USB, 0, true, "Read"),
    USB_WRITTEN("USBWriteTotal", ActivityMetric.USB, 1, true, "Written"),
    EXITS("VMExits", ActivityMetric.EXITS, 0, false, "VM exits");

    public static final String HIDDEN_KEY = "GUI/VMActivityOverviewHiddenColumns";
    public static final String SHOW_ALL_KEY = "GUI/VMActivityOverviewShowAllMachines";
    public static final String SHOW_EXITS_KEY = "GUI/VMActivityMonitorShowVMExits";

    private final String id;
    private final ActivityMetric metric;
    private final int series;
    private final boolean total;
    private final String title;

    ActivityColumn(String id, ActivityMetric metric, int series, boolean total, String title)
    {
        this.id = id;
        this.metric = metric;
        this.series = series;
        this.total = total;
        this.title = title;
    }

    /** The heading, below that of the group. */
    public String title() { return title; }

    /** The heading over the columns of one kind. */
    public String group()
    {
        return metric == null ? ActivityMetric.MEMORY.title() : metric.title();
    }

    /** The value to sort by; negative if there is none, as for the first rate. */
    public double value(VmActivity before, VmActivity a)
    {
        if (a == null)
            return -1;
        if (metric == null || metric == ActivityMetric.MEMORY)
            return !a.hasMemory() ? -1 : metric == null ? 100.0 * a.memoryUsed() / a.memoryTotal()
                                                        : a.memoryUsed() * 1024.0;
        ToDoubleFunction<VmActivity> of = metric.series().get(series).of();
        return total || !metric.isRate() ? of.applyAsDouble(a) : ActivityHistory.rate(metric, series, before, a);
    }

    /** The cell's text; a dash for what is not known. */
    public String text(VmActivity before, VmActivity a)
    {
        double value = value(before, a);
        if (value < 0)
            return "–";
        if (metric == null)
            return Math.round(value) + " %";
        if (this == MEMORY_USED)
            return metric.total(value) + " of " + metric.total(a.memoryTotal() * 1024.0);
        return total ? metric.total(value) : metric.format(value);
    }

    /** The columns a stored value hides; names it does not know are left out. */
    public static Set<ActivityColumn> parseHidden(String stored)
    {
        Set<ActivityColumn> hidden = EnumSet.noneOf(ActivityColumn.class);
        for (String name : names(stored))
            Arrays.stream(values()).filter(c -> c.id.equalsIgnoreCase(name)).forEach(hidden::add);
        return hidden;
    }

    /** The value to store for hidden, keeping the names in stored that are not known here (such as the name column). */
    public static String formatHidden(Set<ActivityColumn> hidden, String stored)
    {
        List<String> out = new ArrayList<>(names(stored));
        out.removeIf(name -> Arrays.stream(values()).anyMatch(c -> c.id.equalsIgnoreCase(name)));
        hidden.stream().sorted().forEach(c -> out.add(c.id));
        return String.join(",", out);
    }

    private static List<String> names(String stored)
    {
        return stored == null ? List.of()
               : Arrays.stream(stored.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    /** Whether an extradata switch is on, as the Qt GUI reads it. */
    public static boolean isOn(String stored)
    {
        return stored != null && List.of("true", "yes", "on", "1").contains(stored.toLowerCase(java.util.Locale.ROOT));
    }
}
