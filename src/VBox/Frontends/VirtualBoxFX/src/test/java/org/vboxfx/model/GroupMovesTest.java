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

    @Test
    void renameAndUngroupRewriteEveryPathInside()
    {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        groups.put("a", List.of("/Lab"));
        groups.put("b", List.of("/Lab/Inner", "/Other"));
        groups.put("c", List.of("/Other"));
        groups.put("d", List.of("/", "/Lab"));
        assertEquals(Map.of("a", List.of("/Bench"), "b", List.of("/Bench/Inner", "/Other"), "d", List.of("/", "/Bench")),
                     GroupMoves.renameGroup(groups, "/Lab", "Bench"));
        assertEquals(Map.of("b", List.of("/Lab/Deep", "/Other")), GroupMoves.renameGroup(groups, "/Lab/Inner", "Deep"));
        /* Ungroup: one level up; a machine already in the parent is listed once. */
        assertEquals(Map.of("a", List.of("/"), "b", List.of("/Inner", "/Other"), "d", List.of("/")),
                     GroupMoves.ungroup(groups, "/Lab"));
        assertEquals(Map.of("b", List.of("/Lab", "/Other")), GroupMoves.ungroup(groups, "/Lab/Inner"));
    }

    @Test
    void aRenameCannotMergeWithAGroupBesideIt()
    {
        assertTrue(GroupMoves.renameProblem("/Lab", "Old", Set.of("Lab", "Old"), Set.of()).contains("already"));
        assertNull(GroupMoves.renameProblem("/Lab", "Lab", Set.of("Lab", "Old"), Set.of()));
        assertNull(GroupMoves.renameProblem("/Lab", "Bench", Set.of("Lab", "Old"), Set.of()));
        assertTrue(GroupMoves.renameProblem("/Lab", "a:b", Set.of(), Set.of()).contains(":"));
        assertTrue(GroupMoves.renameProblem("/Lab", "vm1", Set.of(), Set.of("vm1")).contains("machine"));
    }

    @Test
    void namesANewGroupAsTheQtManagerDoes()
    {
        assertEquals("New Group 1", GroupMoves.newGroupName(Set.of("Lab", "New Group"), Set.of()));
        assertEquals("New Group 8", GroupMoves.newGroupName(Set.of("New Group 2", "new group 7"), Set.of()));
        /* Main refuses a group with the name of a machine. */
        assertEquals("New Group 3", GroupMoves.newGroupName(Set.of("New Group 1"), Set.of("New Group 2")));
    }
}
