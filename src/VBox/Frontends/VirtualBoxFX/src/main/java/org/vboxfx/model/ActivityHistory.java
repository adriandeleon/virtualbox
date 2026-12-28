package org.vboxfx.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.vboxfx.api.VmActivity;

/**
 * What one machine used during the last two minutes. Unlike the Qt GUI, which
 * takes each step for a second, rates are worked out from the time between two
 * readings, and a time without readings stays a gap.
 */
public final class ActivityHistory
{
    /** How far back the charts go, as in the Qt GUI. */
    public static final int SECONDS = 120;
    /** Readings further apart than this have a gap between them; they are normally a second apart. */
    static final double GAP_SECONDS = 5;

    /**
     * A value for each of a metric's series.
     *
     * @param ago   how many seconds before the latest reading
     * @param after whether it goes on from the point before it, without a gap
     */
    public record Point(double ago, double[] values, boolean after) {}

    private final List<VmActivity> readings = new ArrayList<>();

    /** Adds a reading. A machine that was started again starts a new history. */
    public void add(VmActivity a)
    {
        if (!readings.isEmpty() && a.restartedSince(readings.getLast()))
            readings.clear();
        readings.add(a);
        /* One older reading stays, for the first rate. */
        while (readings.size() > 2 && seconds(readings.get(1), a) > SECONDS)
            readings.removeFirst();
    }

    public boolean isEmpty()
    {
        return readings.isEmpty();
    }

    /** The last reading, or null. */
    public VmActivity latest()
    {
        return readings.isEmpty() ? null : readings.getLast();
    }

    /** The metric's points, oldest first. */
    public List<Point> points(ActivityMetric metric)
    {
        List<Point> points = new ArrayList<>();
        boolean unbroken = false;
        for (int i = 0; i < readings.size(); i++)
        {
            VmActivity a = readings.get(i), before = i == 0 ? null : readings.get(i - 1);
            double ago = seconds(a, readings.getLast());
            boolean near = before != null && seconds(before, a) <= GAP_SECONDS;
            unbroken &= near;
            if (ago > SECONDS || !metric.isIn(a) || metric.isRate() && !near)
            {
                unbroken = false;
                continue;
            }
            points.add(new Point(ago, values(metric, before, a), unbroken));
            unbroken = true;
        }
        return points;
    }

    private static double[] values(ActivityMetric metric, VmActivity before, VmActivity a)
    {
        return metric.series().stream().mapToDouble(s ->
        {
            double value = s.of().applyAsDouble(a);
            return metric.isRate() ? (value - s.of().applyAsDouble(before)) / seconds(before, a) : value;
        }).toArray();
    }

    /** The rate of a counter between two readings, or a negative number if they do not give one. */
    public static double rate(ActivityMetric metric, int series, VmActivity before, VmActivity a)
    {
        return before == null || a.restartedSince(before) || a.nanos() <= before.nanos() ? -1
               : values(metric, before, a)[series];
    }

    /** The mean of one series over points, or a negative number if there are none. */
    public static double average(List<Point> points, int series)
    {
        return points.stream().mapToDouble(p -> p.values()[series]).average().orElse(-1);
    }

    private static double seconds(VmActivity from, VmActivity to)
    {
        return (to.nanos() - from.nanos()) / 1e9;
    }

    /** The readings and rates as tab-separated text with a heading, as the Qt GUI exports them. */
    public String export(List<ActivityMetric> metrics)
    {
        record Column(ActivityMetric metric, int series, List<Point> points) {}
        List<Column> columns = new ArrayList<>();
        for (ActivityMetric m : metrics)
        {
            List<Point> points = points(m);
            for (int i = 0; i < m.series().size(); i++)
                columns.add(new Column(m, i, points));
        }
        StringBuilder out = new StringBuilder("Seconds ago\t");
        out.append(columns.stream().map(c -> c.metric().title() + " " + c.metric().series().get(c.series()).name()
                                             + (c.metric() == ActivityMetric.CPU ? " (%)"
                                                : c.metric() == ActivityMetric.EXITS ? " (1/s)"
                                                : c.metric().isRate() ? " (bytes/s)" : " (bytes)"))
                          .collect(Collectors.joining("\t"))).append('\n');
        for (VmActivity a : readings)
        {
            double ago = seconds(a, readings.getLast());
            if (ago > SECONDS)
                continue;
            out.append(String.format(Locale.ROOT, "%.1f", ago));
            for (Column c : columns)
            {
                out.append('\t');
                c.points().stream().filter(p -> p.ago() == ago).findFirst()
                 .ifPresent(p -> out.append(Math.round(p.values()[c.series()])));
            }
            out.append('\n');
        }
        return out.toString();
    }
}
