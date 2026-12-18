package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class GroupMovesTest
{
    private static Map<String, List<String>> machines()
    {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("a", List.of("/"));
        m.put("b", List.of("/Lab", "/Work"));
        m.put("c", List.of("/Lab/Linux"));
        m.put("d", List.of("/Laboratory"));
        return m;
    }

    @Test
    void movingAMachineReplacesOnlyTheGroupItWasDraggedFrom()
    {
        assertEquals(Map.of("b", List.of("/Home", "/Work")),
                     GroupMoves.moveMachine(machines(), "b", "/Lab", "/Home", false));
        /* Into a group it is already in: the two become one. */
        assertEquals(Map.of("b", List.of("/Work")), GroupMoves.moveMachine(machines(), "b", "/Lab", "/Work", false));
        /* A copy keeps it where it was. */
        assertEquals(Map.of("a", List.of("/", "/Lab")), GroupMoves.moveMachine(machines(), "a", "/", "/Lab", true));
        assertTrue(GroupMoves.moveMachine(machines(), "b", "/Lab", "/Work", true).isEmpty());
        assertTrue(GroupMoves.moveMachine(machines(), "a", "/", "/", false).isEmpty());
    }

    @Test
    void movingAGroupTakesItsSubgroupsButNotSimilarNames()
    {
        Map<String, List<String>> changed = GroupMoves.moveGroup(machines(), "/Lab", "/Work");
        assertEquals(List.of("/Work/Lab", "/Work"), changed.get("b"));
        assertEquals(List.of("/Work/Lab/Linux"), changed.get("c"));
        assertEquals(2, changed.size()); /* Not "a", and not "/Laboratory". */

        assertEquals(Map.of("c", List.of("/Linux")), GroupMoves.moveGroup(machines(), "/Lab/Linux", "/"));
        assertTrue(GroupMoves.moveGroup(machines(), "/Lab", "/").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> GroupMoves.moveGroup(machines(), "/Lab", "/Lab/Linux"));
        assertThrows(IllegalArgumentException.class, () -> GroupMoves.moveGroup(machines(), "/Lab", "/Lab"));
    }

    @Test
    void groupNamesFollowMainsRules()
    {
        Set<String> vms = Set.of("Debian 13");
        assertNull(GroupMoves.nameProblem("Lab (old) 2.0_x", vms));
        assertNull(GroupMoves.nameProblem("Écoles", vms));
        assertEquals("Enter a name for the group.", GroupMoves.nameProblem("", vms));
        assertTrue(GroupMoves.nameProblem("a/b", vms).contains("\"/\""));
        assertTrue(GroupMoves.nameProblem("a:b*", vms).contains("\":\" \"*\""));
        assertTrue(GroupMoves.nameProblem(".hidden", vms).contains("start with"));
        assertTrue(GroupMoves.nameProblem("end.", vms).contains("end with"));
        assertTrue(GroupMoves.nameProblem(" x", vms).contains("space"));
        assertTrue(GroupMoves.nameProblem("Debian 13", vms).contains("same name"));
    }
}
