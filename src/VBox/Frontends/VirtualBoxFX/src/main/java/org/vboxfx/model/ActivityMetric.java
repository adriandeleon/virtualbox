package org.vboxfx.model;

import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

import org.vboxfx.api.VmActivity;

/** What the VM Activity tab draws a chart of: the Qt manager's metrics, in its order. */
public enum ActivityMetric
{
    CPU("CPU", Unit.PERCENT, false, new Series("Guest", VmActivity::cpuGuest), new Series("VMM", VmActivity::cpuVmm)),
    /* Qt draws the free memory too; it is only the rest. */
    MEMORY("Memory", Unit.BYTES, false, new Series("Used", a -> a.memoryUsed() * 1024.0)),
    NETWORK("Network", Unit.BYTES, true, new Series("Received", VmActivity::networkReceived),
            new Series("Sent", VmActivity::networkSent)),
    DISK("Disk", Unit.BYTES, true, new Series("Read", VmActivity::diskRead),
         new Series("Written", VmActivity::diskWritten)),
    USB("USB", Unit.BYTES, true, new Series("Read", VmActivity::usbRead),
        new Series("Written", VmActivity::usbWritten)),
    /** For developers: shown only if the Qt GUI's extradata asks for it, as in Qt's release builds. */
    EXITS("VM exits", Unit.TIMES, true, new Series("Exits", VmActivity::exits));

    /** One line of a chart. For a rate, of is the counter it is the rate of. */
    public record Series(String name, ToDoubleFunction<VmActivity> of) {}

    private enum Unit { PERCENT, BYTES, TIMES }

    private final String title;
    private final Unit unit;
    private final boolean rate;
    private final List<Series> series;

    ActivityMetric(String title, Unit unit, boolean rate, Series... series)
    {
        this.title = title;
        this.unit = unit;
        this.rate = rate;
        this.series = List.of(series);
    }

    public String title() { return title; }
    /** Whether the values are per second, and so have a total as well. */
    public boolean isRate() { return rate; }
    public List<Series> series() { return series; }

    /** Whether a has this at all: the memory needs the Guest Additions. */
    public boolean isIn(VmActivity a)
    {
        return this != MEMORY || a.hasMemory();
    }

    /** A value of the chart, such as "12 %" or "1.50 MB/s". */
    public String format(double value)
    {
        return total(value) + (rate ? "/s" : "");
    }

    /** A total, such as "1.50 MB". */
    public String total(double value)
    {
        return switch (unit)
        {
            case PERCENT -> Math.round(value) + " %";
            case BYTES -> DetailsSummary.size(Math.round(value));
            case TIMES -> times(value);
        };
    }

    /** The top of the chart's scale for values up to max. */
    public double scale(double max)
    {
        return switch (unit)
        {
            case PERCENT -> 100;
            case BYTES -> niceMaximum(max, 1024);
            case TIMES -> niceMaximum(max, 1000);
        };
    }

    /** The smallest of 1, 2, 5, 10, 20, 50… 500 thousands, millions and so on that is not below max. */
    static double niceMaximum(double max, int thousand)
    {
        double unit = thousand;
        while (max > unit * 500)
            unit *= thousand;
        for (int step : new int[] { 1, 2, 5, 10, 20, 50, 100, 200 })
            if (max <= unit * step)
                return unit * step;
        return unit * 500;
    }

    private static String times(double value)
    {
        String[] units = { "", " k", " M", " G", " T" };
        int u = 0;
        while (value >= 1000 && u < units.length - 1)
        {
            value /= 1000;
            u++;
        }
        return u == 0 ? String.valueOf(Math.round(value)) : String.format(Locale.ROOT, "%.1f%s", value, units[u]);
    }
}
