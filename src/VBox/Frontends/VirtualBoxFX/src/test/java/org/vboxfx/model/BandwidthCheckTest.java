package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.vboxfx.api.MachineSettings.Adapter;
import org.vboxfx.api.MachineSettings.Attachment;
import org.vboxfx.api.MachineSettings.BandwidthGroup;
import org.vboxfx.api.MachineSettings.Controller;

class BandwidthCheckTest
{
    private static final long MB = BandwidthCheck.MB;

    private static final BandwidthGroup DISKS = new BandwidthGroup("slow", "Disk", 20 * MB);
    private static final BandwidthGroup NET = new BandwidthGroup("dsl", "Network", 0);

    private static Controller sata(String group)
    {
        return new Controller("SATA", "SATA", "IntelAhci", 1,
                              List.of(new Attachment(0, 0, "HardDisk", "/vm/a.vdi", "a.vdi")
                                              .withBandwidthGroup(group)));
    }

    private static Adapter nic(String group)
    {
        return new Adapter(0, true, "NAT", "", "I82540EM", "080027AABBCC", true, "Deny", List.of(), group);
    }

    @Test
    void limitsAreShownInMegabytes()
    {
        assertEquals("20 MB/s", BandwidthCheck.describe(DISKS));
        assertEquals("No limit", BandwidthCheck.describe(NET));
        assertEquals("1.50 MB/s", BandwidthCheck.describe(DISKS.withLimit(3 * MB / 2)));
    }

    @Test
    void namesFollowMainsRules()
    {
        List<BandwidthGroup> existing = List.of(DISKS, NET);
        assertEquals("", BandwidthCheck.nameProblem("fast", "Disk", existing));
        assertTrue(BandwidthCheck.nameProblem("", "Disk", existing).contains("needs a name"));
        assertTrue(BandwidthCheck.nameProblem(" fast", "Disk", existing).contains("space"));
        assertTrue(BandwidthCheck.nameProblem("a/b", "Disk", existing).contains("/"));
        /* Names are shared between the two types. */
        assertTrue(BandwidthCheck.nameProblem("dsl", "Disk", existing).contains("already"));
        assertTrue(BandwidthCheck.nameProblem("x".repeat(64), "Network", existing).contains("63"));
        assertEquals("", BandwidthCheck.nameProblem("x".repeat(64), "Disk", existing));
    }

    @Test
    void assignmentsMustNameAGroupOfTheirType()
    {
        assertEquals(List.of(), BandwidthCheck.problems(List.of(DISKS, NET), List.of(sata("slow")),
                                                       List.of(nic("dsl"))));
        List<String> wrong = BandwidthCheck.problems(List.of(DISKS, NET), List.of(sata("dsl")), List.of(nic("slow")));
        assertEquals(2, wrong.size(), wrong.toString());
        assertTrue(wrong.get(0).startsWith("Storage: "));
        assertTrue(wrong.get(1).startsWith("Network: adapter 1"));
        assertEquals(Map.of("slow", 1, "dsl", 1), BandwidthCheck.uses(List.of(sata("slow")), List.of(nic("dsl"))));
    }

    @Test
    void limitsAndCountsAreChecked()
    {
        assertTrue(BandwidthCheck.problems(List.of(DISKS.withLimit(0)), List.of(), List.of()).get(0)
                                 .contains("at least 1 MB/s"));
        assertEquals(List.of(), BandwidthCheck.problems(List.of(NET), List.of(), List.of()));
        List<BandwidthGroup> many = new ArrayList<>();
        for (int i = 0; i < 33; i++)
            many.add(new BandwidthGroup("n" + i, "Network", MB));
        assertEquals(List.of("Network: a machine can have at most 32 network bandwidth groups."),
                     BandwidthCheck.problems(many, List.of(), List.of()));
        assertEquals(1, BandwidthCheck.problems(List.of(DISKS, DISKS), List.of(), List.of()).size());
    }

    @Test
    void onlyLimitsChangeInEveryState()
    {
        assertTrue(BandwidthCheck.onlyLimits(List.of(DISKS, NET), List.of(DISKS.withLimit(5 * MB), NET)));
        assertFalse(BandwidthCheck.onlyLimits(List.of(DISKS), List.of(DISKS, NET)));
        assertFalse(BandwidthCheck.onlyLimits(List.of(DISKS, NET), List.of(NET)));
    }
}
