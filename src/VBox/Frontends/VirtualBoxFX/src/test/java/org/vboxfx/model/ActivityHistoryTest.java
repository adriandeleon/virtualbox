package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.VmActivity;

class ActivityHistoryTest
{
    /** A reading at a time in seconds; cpu is the guest's load, disk the bytes read since the start. */
    private static VmActivity at(double seconds, long cpu, long disk)
    {
        return new VmActivity((long) (seconds * 1e9), cpu, 0, 0, 0, 0, 0, disk, 0, 0, 0, 0);
    }

    private static List<Double> first(List<ActivityHistory.Point> points)
    {
        return points.stream().map(p -> p.values()[0]).toList();
    }

    @Test
    void ratesUseTheTimeBetweenReadings()
    {
        ActivityHistory h = new ActivityHistory();
        h.add(at(0, 10, 1000));
        assertEquals(List.of(), h.points(ActivityMetric.DISK));
        h.add(at(1, 20, 3000));
        h.add(at(3, 30, 4000));
        assertEquals(List.of(2000.0, 500.0), first(h.points(ActivityMetric.DISK)));
        assertEquals(List.of(10.0, 20.0, 30.0), first(h.points(ActivityMetric.CPU)));
        assertEquals(List.of(3.0, 2.0, 0.0), h.points(ActivityMetric.CPU).stream().map(p -> p.ago()).toList());
        assertEquals(1250, ActivityHistory.average(h.points(ActivityMetric.DISK), 0));
        assertEquals(-1, ActivityHistory.average(List.of(), 0));
    }

    @Test
    void timeWithoutReadingsIsAGapAndNoRate()
    {
        ActivityHistory h = new ActivityHistory();
        for (VmActivity a : List.of(at(0, 1, 0), at(1, 1, 10), at(20, 1, 9999), at(21, 1, 10000)))
            h.add(a);
        assertEquals(List.of(false, true, false, true),
                     h.points(ActivityMetric.CPU).stream().map(p -> p.after()).toList());
        assertEquals(List.of(10.0, 1.0), first(h.points(ActivityMetric.DISK)));
        assertEquals(List.of(false, false), h.points(ActivityMetric.DISK).stream().map(p -> p.after()).toList());
    }

    @Test
    void keepsTwoMinutesAndStartsAnewWithTheMachine()
    {
        ActivityHistory h = new ActivityHistory();
        for (int i = 0; i <= 300; i++)
            h.add(at(i, i % 100, i));
        assertEquals(121, h.points(ActivityMetric.CPU).size());
        assertEquals(121, h.points(ActivityMetric.DISK).size());
        h.add(at(301, 5, 0));
        assertEquals(List.of(5.0), first(h.points(ActivityMetric.CPU)));
    }

    @Test
    void memoryNeedsTheGuestAdditions()
    {
        ActivityHistory h = new ActivityHistory();
        h.add(at(0, 1, 0));
        h.add(new VmActivity(1_000_000_000L, 1, 0, 4096, 1024, 0, 0, 0, 0, 0, 0, 0));
        assertEquals(List.of(3072 * 1024.0), first(h.points(ActivityMetric.MEMORY)));
    }

    @Test
    void exportsWhatTheChartsShow()
    {
        ActivityHistory h = new ActivityHistory();
        h.add(at(0, 10, 1000));
        h.add(at(1.5, 20, 4000));
        assertEquals("Seconds ago\tCPU Guest (%)\tCPU VMM (%)\tMemory Used (bytes)\tDisk Read (bytes/s)"
                     + "\tDisk Written (bytes/s)\n1.5\t10\t0\t\t\t\n0.0\t20\t0\t\t2000\t0\n",
                     h.export(List.of(ActivityMetric.CPU, ActivityMetric.MEMORY, ActivityMetric.DISK)));
    }

    @Test
    void scalesAreRound()
    {
        assertEquals(100, ActivityMetric.CPU.scale(3));
        assertEquals(1024, ActivityMetric.DISK.scale(0));
        assertEquals(5 * 1024, ActivityMetric.DISK.scale(2049));
        assertEquals(1024 * 1024, ActivityMetric.DISK.scale(600 * 1024));
        assertEquals(500 * 1024, ActivityMetric.DISK.scale(500 * 1024));
        assertEquals(2_000_000, ActivityMetric.EXITS.scale(1_000_001));
        assertEquals("12 %", ActivityMetric.CPU.format(12));
        assertEquals("1.50 KB/s", ActivityMetric.DISK.format(1536));
        assertEquals("1.5 k/s", ActivityMetric.EXITS.format(1500));
        assertEquals("999", ActivityMetric.EXITS.total(999));
    }

    @Test
    void overviewCells()
    {
        VmActivity a = at(0, 7, 1024), b = new VmActivity(2_000_000_000L, 9, 0, 4096, 1024, 0, 0, 3072, 0, 0, 0, 0);
        assertEquals("–", ActivityColumn.DISK_READING.text(null, a));
        assertEquals("1.00 KB", ActivityColumn.DISK_READ.text(null, a));
        assertEquals("1.00 KB/s", ActivityColumn.DISK_READING.text(a, b));
        assertEquals("–", ActivityColumn.DISK_READING.text(b, a));
        assertEquals("9 %", ActivityColumn.CPU_GUEST.text(a, b));
        assertEquals("–", ActivityColumn.MEMORY_USED.text(null, a));
        assertEquals("3.00 MB of 4.00 MB", ActivityColumn.MEMORY_USED.text(a, b));
        assertEquals("75 %", ActivityColumn.MEMORY_PERCENT.text(a, b));
        assertEquals("–", ActivityColumn.CPU_GUEST.text(null, null));
    }

    @Test
    void hiddenColumnsInTheQtFormat()
    {
        assertEquals(EnumSet.noneOf(ActivityColumn.class), ActivityColumn.parseHidden(null));
        var hidden = ActivityColumn.parseHidden("USBReadRate, vmexits,Future");
        assertEquals(EnumSet.of(ActivityColumn.USB_READING, ActivityColumn.EXITS), hidden);
        hidden.remove(ActivityColumn.EXITS);
        hidden.add(ActivityColumn.CPU_VMM);
        assertEquals("Future,CPUVMMLoad,USBReadRate",
                     ActivityColumn.formatHidden(hidden, "USBReadRate, vmexits,Future"));
        assertEquals("", ActivityColumn.formatHidden(EnumSet.noneOf(ActivityColumn.class), "VMExits"));
        assertTrue(ActivityColumn.isOn("Yes") && !ActivityColumn.isOn("") && !ActivityColumn.isOn(null));
        /* Every column of the Qt manager's, so that its stored names are all known. */
        assertEquals(17, Arrays.stream(ActivityColumn.values()).count());
    }
}
