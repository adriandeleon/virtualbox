package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.vboxfx.model.GroupDefinitions.Child;

class GroupDefinitionsTest
{
    private static final String A = "7412549f-3d74-4580-b7fb-b4089638ffe9";
    private static final String B = "b50eec1a-1b5b-46e7-bd84-490604eacea3";

    private static GroupDefinitions qtStyle()
    {
        /* As the Qt manager writes it: a cloud provider entry, an opened and a closed group, machines. */
        return GroupDefinitions.parse(Map.of(
                "GUI/GroupDefinitions/", "p=OCI,go=Lab,g=Old,m=" + B,
                "GUI/GroupDefinitions/Lab", "m=" + A,
                "GUI/LastItemSelected", "m=" + A));
    }

    @Test
    void readsOrderAndOpenedState()
    {
        GroupDefinitions d = qtStyle();
        assertEquals(1, d.groupPosition("/", "Lab"));
        assertEquals(2, d.groupPosition("/", "Old"));
        assertEquals(3, d.machinePosition("/", B));
        assertEquals(3, d.machinePosition("/", B.toUpperCase()));
        assertEquals(0, d.machinePosition("/Lab", A));
        assertEquals(-1, d.machinePosition("/", A));
        assertTrue(d.isOpened("/", "Lab"));
        assertEquals(Boolean.FALSE, d.isOpened("/", "Old"));
        assertNull(d.isOpened("/", "Missing"));
    }

    @Test
    void togglesOpenedFlagAndKeepsUnknownEntries()
    {
        GroupDefinitions d = qtStyle();
        Map<String, List<Child>> tree = new LinkedHashMap<>();
        tree.put("/", List.of(new Child(true, "Lab", false), new Child(true, "Old", true), new Child(false, B, false)));
        tree.put("/Lab", List.of(new Child(false, A, false)));

        Map<String, String> changed = d.changedValues(tree);

        assertEquals(Map.of("GUI/GroupDefinitions/", "p=OCI,g=Lab,go=Old,m=" + B), changed);
    }

    @Test
    void appendsNewChildrenAndCreatesMissingKeys()
    {
        GroupDefinitions d = qtStyle();
        Map<String, List<Child>> tree = new LinkedHashMap<>();
        tree.put("/", List.of(new Child(true, "Lab", true), new Child(true, "Old", false), new Child(true, "New", true),
                              new Child(false, B, false)));
        tree.put("/New", List.of(new Child(false, A, false)));

        Map<String, String> changed = d.changedValues(tree);

        assertEquals("p=OCI,go=Lab,g=Old,m=" + B + ",go=New", changed.get("GUI/GroupDefinitions/"));
        assertEquals("m=" + A, changed.get("GUI/GroupDefinitions/New"));
        assertEquals(2, changed.size());
    }

    @Test
    void unchangedTreeWritesNothing()
    {
        GroupDefinitions d = qtStyle();
        Map<String, List<Child>> tree = new LinkedHashMap<>();
        tree.put("/", List.of(new Child(true, "Lab", true), new Child(true, "Old", false), new Child(false, B, false)));
        tree.put("/Lab", List.of(new Child(false, A, false)));
        assertTrue(d.changedValues(tree).isEmpty());
        /* And a second merge after a write stays a no-op. */
        assertTrue(d.changedValues(tree).isEmpty());
    }

    @Test
    void itemDefinitionMatchesQt()
    {
        assertEquals("m=" + A, GroupDefinitions.itemDefinition(false, A));
        assertEquals("g=/Lab/Linux", GroupDefinitions.itemDefinition(true, "/Lab/Linux"));
    }

    @Test
    void placesADroppedMachineWhereItWasAimed()
    {
        GroupDefinitions d = qtStyle();
        String c = "0bd5c4f4-6d1c-4b5e-9a35-6b3c7c1b2d11";
        /* The tree shows Lab, Old, B, then C (not listed yet); A is dropped between B and C. */
        List<Child> shown = List.of(new Child(true, "Lab", true), new Child(true, "Old", false),
                                    new Child(false, B, false), new Child(false, c, false));
        Map<String, String> changed = d.placeBefore("/", shown, new Child(false, A, false), new Child(false, c, false));
        assertEquals("p=OCI,go=Lab,g=Old,m=" + B + ",m=" + A + ",m=" + c, changed.get("GUI/GroupDefinitions/"));
        assertEquals(4, d.machinePosition("/", A));

        /* Moving within the group takes it out of its old place; null means the end. */
        d.placeBefore("/", shown, new Child(false, B, false), null);
        assertEquals(List.of(3, 4, 5), List.of(d.machinePosition("/", A), d.machinePosition("/", c),
                                               d.machinePosition("/", B)));

        /* And it leaves the group it came from. */
        assertEquals("", d.remove("/Lab", new Child(false, A, false)).get("GUI/GroupDefinitions/Lab"));
        assertTrue(d.remove("/Lab", new Child(false, A, false)).isEmpty());
    }

    @Test
    void aMovedGroupKeepsItsLayout()
    {
        GroupDefinitions d = GroupDefinitions.parse(Map.of(
                "GUI/GroupDefinitions/", "go=Lab,go=Work",
                "GUI/GroupDefinitions/Lab", "g=Linux,m=" + A,
                "GUI/GroupDefinitions/Lab/Linux", "m=" + B,
                "GUI/GroupDefinitions/Work", "go=Lab"));
        Map<String, String> changed = d.moveGroup("/Lab", "/Work/Lab");
        assertEquals("", changed.get("GUI/GroupDefinitions/Lab"));
        assertEquals("", changed.get("GUI/GroupDefinitions/Lab/Linux"));
        assertEquals("g=Linux,m=" + A, changed.get("GUI/GroupDefinitions/Work/Lab"));
        assertEquals("m=" + B, changed.get("GUI/GroupDefinitions/Work/Lab/Linux"));
        assertEquals(1, d.machinePosition("/Work/Lab", A));
        assertEquals(-1, d.machinePosition("/Lab", A));
        assertEquals(Boolean.FALSE, d.isOpened("/Work/Lab", "Linux"));
    }

    private static GroupDefinitions lab()
    {
        Map<String, String> ed = new LinkedHashMap<>();
        ed.put("GUI/GroupDefinitions/", "go=Lab,m=" + B + ",g=Old");
        ed.put("GUI/GroupDefinitions/Lab", "g=Inner,m=" + A);
        ed.put("GUI/GroupDefinitions/Lab/Inner", "m=" + C);
        return GroupDefinitions.parse(ed);
    }

    private static final String C = "0bd5c4f4-6d1c-4b5e-9a35-6b3c7c1b2d11";

    @Test
    void aRenamedGroupKeepsItsPlaceAndLayout()
    {
        GroupDefinitions d = lab();
        List<Child> top = List.of(new Child(true, "Lab", true), new Child(true, "Old", false), new Child(false, B, false));
        Map<String, String> changed = d.renameGroup("/", top, "Lab", "Bench");
        assertEquals("go=Bench,m=" + B + ",g=Old", changed.get("GUI/GroupDefinitions/"));
        assertEquals("", changed.get("GUI/GroupDefinitions/Lab"));
        assertEquals("g=Inner,m=" + A, changed.get("GUI/GroupDefinitions/Bench"));
        assertEquals("m=" + C, changed.get("GUI/GroupDefinitions/Bench/Inner"));
        assertEquals("", changed.get("GUI/GroupDefinitions/Lab/Inner"));
        assertEquals(0, d.groupPosition("/", "Bench"));
        assertTrue(d.isOpened("/", "Bench"));
    }

    @Test
    void ungroupPutsTheChildrenWhereTheGroupWas()
    {
        GroupDefinitions d = lab();
        List<Child> top = List.of(new Child(true, "Lab", true), new Child(true, "Old", false), new Child(false, B, false));
        List<Child> labShown = List.of(new Child(true, "Inner", false), new Child(false, A, false));
        Map<String, String> changed = d.ungroup("/", top, "Lab", labShown);
        assertEquals("g=Inner,m=" + A + ",m=" + B + ",g=Old", changed.get("GUI/GroupDefinitions/"));
        assertEquals("", changed.get("GUI/GroupDefinitions/Lab"));
        assertEquals("m=" + C, changed.get("GUI/GroupDefinitions/Inner"));
        assertEquals("", changed.get("GUI/GroupDefinitions/Lab/Inner"));

        /* A machine the parent already lists keeps its place there. */
        GroupDefinitions e = lab();
        List<Child> labWithB = List.of(new Child(true, "Inner", false), new Child(false, A, false),
                                       new Child(false, B, false));
        assertEquals("g=Inner,m=" + A + ",m=" + B + ",g=Old",
                     e.ungroup("/", top, "Lab", labWithB).get("GUI/GroupDefinitions/"));
    }

    @Test
    void sortPutsGroupsThenMachinesInNameOrder()
    {
        GroupDefinitions d = lab();
        Map<String, String> names = Map.of(A, "zeta", B, "Alpha", C, "beta");
        List<Child> top = List.of(new Child(true, "Lab", true), new Child(false, B, false),
                                  new Child(true, "Old", false), new Child(false, C, false), new Child(false, A, false));
        Map<String, String> changed = d.sort("/", top, names::get);
        assertEquals("go=Lab,g=Old,m=" + B + ",m=" + C + ",m=" + A, changed.get("GUI/GroupDefinitions/"));
        /* Sorting again changes nothing more. */
        assertTrue(d.sort("/", top, names::get).isEmpty());
    }
}
