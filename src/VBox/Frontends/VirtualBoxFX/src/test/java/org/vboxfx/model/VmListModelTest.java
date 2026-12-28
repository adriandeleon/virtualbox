package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.vboxfx.api.VmInfo;
import org.vboxfx.api.VmState;

class VmListModelTest
{
    private static VmInfo info(String id, VmState state)
    {
        return new VmInfo(id, true, id, state, "Unlocked", "Debian_64", 1024, 1, List.of("/"), "", "/" + id + ".vbox",
                          "", 0, "", false);
    }

    /** The tree and the details keep the items they were given: a refresh must not leave them with old ones. */
    @Test
    void aRefreshKeepsTheItemsOfKnownMachines()
    {
        VmListModel model = new VmListModel();
        model.replaceAll(List.of(info("a", VmState.POWERED_OFF), info("b", VmState.POWERED_OFF)));
        VmItem a = model.get("a");
        model.replaceAll(List.of(info("a", VmState.SAVED), info("c", VmState.POWERED_OFF)));
        assertSame(a, model.get("a"));
        assertSame(a, model.items().get(0));
        assertEquals(VmState.SAVED, a.stateProperty().get());
        assertFalse(model.contains("b"));
        assertEquals(2, model.items().size());
        model.setState("a", VmState.RUNNING);
        assertEquals(VmState.RUNNING, a.stateProperty().get());
    }
}
