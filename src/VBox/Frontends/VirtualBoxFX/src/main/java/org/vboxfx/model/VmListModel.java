package org.vboxfx.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import org.vboxfx.api.VmInfo;
import org.vboxfx.api.VmState;

/** The VM list, keyed by machine UUID. Only touched on the JavaFX thread. */
public final class VmListModel
{
    private final ObservableList<VmItem> items = FXCollections.observableArrayList(
            item -> new javafx.beans.Observable[] { item.nameProperty(), item.stateProperty(), item.groupsProperty() });
    private final Map<String, VmItem> byId = new HashMap<>();

    public ObservableList<VmItem> items() { return items; }

    /** Takes a new list. A machine known already keeps its VmItem, as the tree and the details hold on to it. */
    public void replaceAll(List<VmInfo> infos)
    {
        Map<String, VmItem> known = new HashMap<>(byId);
        byId.clear();
        List<VmItem> all = new ArrayList<>();
        for (VmInfo info : infos)
        {
            VmItem item = known.get(info.id());
            if (item == null)
                item = new VmItem(info);
            else
                item.update(info);
            byId.put(item.id(), item);
            all.add(item);
        }
        items.setAll(all);
    }

    public void upsert(VmInfo info)
    {
        VmItem existing = byId.get(info.id());
        if (existing != null)
        {
            existing.update(info);
            return;
        }
        VmItem item = new VmItem(info);
        byId.put(item.id(), item);
        items.add(item);
    }

    public void remove(String id)
    {
        VmItem item = byId.remove(id);
        if (item != null)
            items.remove(item);
    }

    public void setState(String id, VmState state)
    {
        VmItem item = byId.get(id);
        if (item != null)
            item.stateProperty().set(state);
    }

    public void setSessionState(String id, String sessionState)
    {
        VmItem item = byId.get(id);
        if (item != null)
            item.sessionStateProperty().set(sessionState);
    }

    public boolean contains(String id) { return byId.containsKey(id); }

    public VmItem get(String id) { return byId.get(id); }
}
