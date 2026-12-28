package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.VmState;

class MachineActionTest
{
    private static String possible(VmState state, boolean accessible)
    {
        return Arrays.stream(MachineAction.values()).filter(a -> a.appliesTo(state, accessible)).map(Enum::name)
                     .collect(Collectors.joining(" "));
    }

    @Test
    void followsTheState()
    {
        assertEquals("START REMOVE", possible(VmState.POWERED_OFF, true));
        assertEquals("START REMOVE", possible(VmState.ABORTED, true));
        assertEquals("START DISCARD REMOVE", possible(VmState.SAVED, true));
        assertEquals("SHOW PAUSE RESET SHUT_DOWN SAVE POWER_OFF", possible(VmState.RUNNING, true));
        assertEquals("SHOW RESUME SAVE POWER_OFF", possible(VmState.PAUSED, true));
        assertEquals("POWER_OFF", possible(VmState.STUCK, true));
        assertEquals("", possible(VmState.SAVING, true));
        assertEquals("REMOVE", possible(VmState.INACCESSIBLE, false));
    }

    @Test
    void asksMoreOftenForSeveral()
    {
        assertTrue(MachineAction.RESET.asks(false, 1));
        assertFalse(MachineAction.POWER_OFF.asks(false, 1));
        assertTrue(MachineAction.POWER_OFF.asks(true, 1));
        assertTrue(MachineAction.SHUT_DOWN.asks(true, 2));
        assertFalse(MachineAction.START.asks(true, 1));
        assertTrue(MachineAction.START.asks(true, 2));
        assertFalse(MachineAction.SAVE.asks(true, 5));
        assertFalse(MachineAction.PAUSE.asks(true, 5));
    }

    @Test
    void namesTheMachines()
    {
        assertEquals("Reset \"web\"?", MachineAction.RESET.question(List.of("web")));
        assertEquals("Discard the saved state of 2 machines?", MachineAction.DISCARD.question(List.of("web", "db")));
        assertEquals("Shut down 2 machines?", MachineAction.SHUT_DOWN.question(List.of("web", "db")));
        assertEquals("", MachineAction.listed(List.of("web"), 1));
        assertEquals("web, db", MachineAction.listed(List.of("web", "db"), 2));
        assertEquals("1 other selected machine is in a state where this is not possible, and stays as it is.",
                     MachineAction.listed(List.of("web"), 2));
        assertEquals("web, db\n\n3 other selected machines are in a state where this is not possible, and stay as "
                     + "they are.", MachineAction.listed(List.of("web", "db"), 5));
        List<String> many = IntStream.rangeClosed(1, 12).mapToObj(i -> "m" + i).toList();
        assertEquals("m1, m2, m3, m4, m5, m6, m7, m8, m9, m10 and 2 more", MachineAction.listed(many, 12));
    }
}
