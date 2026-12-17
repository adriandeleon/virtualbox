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
}
