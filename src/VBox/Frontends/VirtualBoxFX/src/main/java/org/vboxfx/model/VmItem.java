package org.vboxfx.model;

import java.util.List;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.LongProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import org.vboxfx.api.VmInfo;
import org.vboxfx.api.VmState;

/** Observable view-model of one machine. Only touched on the JavaFX thread. */
public final class VmItem
{
    private final String id;
    private final BooleanProperty accessible = new SimpleBooleanProperty();
    private final StringProperty name = new SimpleStringProperty();
    private final ObjectProperty<VmState> state = new SimpleObjectProperty<>(VmState.POWERED_OFF);
    private final StringProperty sessionState = new SimpleStringProperty();
    private final StringProperty osTypeId = new SimpleStringProperty();
    private final LongProperty memoryMb = new SimpleLongProperty();
    private final LongProperty cpuCount = new SimpleLongProperty();
    private final ObjectProperty<List<String>> groups = new SimpleObjectProperty<>(List.of());
    private final StringProperty description = new SimpleStringProperty();
    private final StringProperty settingsFile = new SimpleStringProperty();
    private final StringProperty accessError = new SimpleStringProperty();
    private final LongProperty snapshotCount = new SimpleLongProperty();
    private final StringProperty currentSnapshotName = new SimpleStringProperty();
    private final BooleanProperty currentStateModified = new SimpleBooleanProperty();
    /** Bumped on every update from VBoxSVC, so views like the snapshot tree know to re-read. */
    private final IntegerProperty revision = new SimpleIntegerProperty();

    public VmItem(VmInfo info)
    {
        this.id = info.id();
        update(info);
    }

    public void update(VmInfo info)
    {
        accessible.set(info.accessible());
        name.set(info.name());
        state.set(info.state());
        sessionState.set(info.sessionState());
        osTypeId.set(info.osTypeId());
        memoryMb.set(info.memoryMb());
        cpuCount.set(info.cpuCount());
        groups.set(info.groups());
        description.set(info.description());
        settingsFile.set(info.settingsFile());
        accessError.set(info.accessError());
        snapshotCount.set(info.snapshotCount());
        currentSnapshotName.set(info.currentSnapshotName());
        currentStateModified.set(info.currentStateModified());
        revision.set(revision.get() + 1);
    }

    public String id() { return id; }
    public BooleanProperty accessibleProperty() { return accessible; }
    public StringProperty nameProperty() { return name; }
    public ObjectProperty<VmState> stateProperty() { return state; }
    public StringProperty sessionStateProperty() { return sessionState; }
    public StringProperty osTypeIdProperty() { return osTypeId; }
    public LongProperty memoryMbProperty() { return memoryMb; }
    public LongProperty cpuCountProperty() { return cpuCount; }
    public ObjectProperty<List<String>> groupsProperty() { return groups; }
    public StringProperty descriptionProperty() { return description; }
    public StringProperty settingsFileProperty() { return settingsFile; }
    public StringProperty accessErrorProperty() { return accessError; }
    public LongProperty snapshotCountProperty() { return snapshotCount; }
    public StringProperty currentSnapshotNameProperty() { return currentSnapshotName; }
    public BooleanProperty currentStateModifiedProperty() { return currentStateModified; }
    public IntegerProperty revisionProperty() { return revision; }

    /** The machine's groups, with "/" for machines in no group. */
    public List<String> groupPaths()
    {
        List<String> g = groups.get();
        return g == null || g.isEmpty() ? List.of("/") : g;
    }

    /** Group path for display: "/" is the root group and is shown as nothing. */
    public String groupLabel()
    {
        List<String> g = groups.get();
        if (g == null || g.isEmpty() || (g.size() == 1 && "/".equals(g.get(0))))
            return "";
        return String.join(", ", g);
    }
}
