package org.vboxfx.ui;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;

import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.vboxfx.api.CloneSpec;
import org.vboxfx.api.MacPolicy;
import org.vboxfx.api.SnapshotInfo;
import org.vboxfx.model.ApplianceCheck;
import org.vboxfx.model.VmItem;

/** The Clone dialog: the Qt Clone wizard's choices on one page, for the current state or a snapshot. */
final class CloneDialog
{
    /** A CloneMode with the words the Qt wizard uses for it. */
    private record Scope(String mode, String text)
    {
        @Override
        public String toString()
        {
            return text;
        }
    }

    private static final List<Scope> SCOPES = List.of(
            new Scope("MachineState", "Current state only"),
            new Scope("MachineAndChildStates", "Current snapshot and the snapshots after it"),
            new Scope("AllStates", "Everything, with all snapshots"));
    /* From a snapshot the Qt wizard offers these two; the second only when the snapshot has children. */
    private static final Scope SNAPSHOT_ONLY = new Scope("MachineState", "This snapshot's state only");
    private static final Scope SNAPSHOT_AND_LATER = new Scope("MachineAndChildStates",
                                                              "This snapshot and the snapshots after it");

    private CloneDialog() {}

    static Dialog<CloneSpec> create(Window owner, VmItem source, String baseFolder, Set<String> otherNames)
    {
        return create(owner, source, null, baseFolder, otherNames);
    }

    /** The dialog for a clone of snapshot, or of the current state when snapshot is null. */
    static Dialog<CloneSpec> create(Window owner, VmItem source, SnapshotInfo snapshot, String baseFolder,
                                    Set<String> otherNames)
    {
        String sourceName = source.nameProperty().get();
        TextField name = new TextField(freeName(sourceName + " Clone", otherNames));
        TextField folder = new TextField(baseFolder);
        Button browse = new Button("Browse…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        browse.setOnAction(e ->
        {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Folder for the Clone");
            File current = new File(folder.getText());
            if (current.isDirectory())
                chooser.setInitialDirectory(current);
            File f = chooser.showDialog(owner);
            if (f != null)
                folder.setText(f.getPath());
        });
        HBox.setHgrow(folder, Priority.ALWAYS);

        ToggleGroup kind = new ToggleGroup();
        RadioButton full = new RadioButton("Full clone");
        RadioButton linked = new RadioButton("Linked clone");
        full.setToggleGroup(kind);
        linked.setToggleGroup(kind);
        full.setSelected(true);
        VBox kindBox = new VBox(6,
                full, ToolsWindow.note("Copies every disk. The clone does not depend on " + sourceName + "."),
                linked, ToolsWindow.note(snapshot == null
                        ? "Shares " + sourceName + "'s disks, so it is made at once and takes little space, but needs "
                          + sourceName + " to stay. A snapshot named \"Linked Base\" is taken of " + sourceName
                          + " first."
                        : "Shares the disks as they were in this snapshot, so it is made at once and takes little "
                          + "space, but needs " + sourceName + " and the snapshot to stay."));

        ComboBox<Scope> scope = new ComboBox<>();
        if (snapshot == null)
            scope.getItems().setAll(SCOPES);
        else if (snapshot.children().isEmpty())
            scope.getItems().setAll(SNAPSHOT_ONLY);
        else
            scope.getItems().setAll(SNAPSHOT_ONLY, SNAPSHOT_AND_LATER);
        scope.getSelectionModel().selectFirst();
        scope.disableProperty().bind(linked.selectedProperty());

        ComboBox<MacPolicy> macs = new ComboBox<>();
        macs.getItems().setAll(MacPolicy.values());
        macs.getSelectionModel().select(MacPolicy.NEW);
        CheckBox keepDiskNames = new CheckBox("Keep disk names");
        CheckBox keepUuids = new CheckBox("Keep hardware UUIDs");

        GridPane g = ToolsWindow.grid();
        int row = 0;
        ToolsWindow.row(g, row++, "Name", name);
        ToolsWindow.row(g, row++, "Folder", new HBox(8, folder, browse));
        ToolsWindow.row(g, row++, "Type", kindBox);
        if (snapshot != null)
            ToolsWindow.row(g, row++, "From", ToolsWindow.note("Snapshot \"" + snapshot.name() + "\""));
        if (snapshot == null ? source.snapshotCountProperty().get() > 0 : !snapshot.children().isEmpty())
            ToolsWindow.row(g, row++, "Snapshots", scope);
        ToolsWindow.row(g, row++, "MAC addresses", macs);
        ToolsWindow.row(g, row++, "", ToolsWindow.note("New addresses let the clone share a network with "
                                                       + sourceName + "."));
        ToolsWindow.row(g, row, "", new HBox(16, keepDiskNames, keepUuids));

        String title = snapshot == null ? "Clone " + sourceName
                                        : "Clone " + sourceName + " from \"" + snapshot.name() + "\"";
        return ToolsWindow.form(owner, title, Material2OutlinedAL.CONTENT_COPY, "Clone", g,
                                () ->
                                {
                                    List<String> p = new ArrayList<>(ApplianceCheck.machineName(name.getText(),
                                                                                                otherNames));
                                    if (!absolute(folder.getText()))
                                        p.add("The folder needs a full path, starting with /.");
                                    return p;
                                },
                                () -> new CloneSpec(source.id(), name.getText().strip(), folder.getText().strip(),
                                                    linked.isSelected(), scope.getValue().mode(), macs.getValue(),
                                                    keepDiskNames.isSelected(), keepUuids.isSelected(),
                                                    snapshot == null ? "" : snapshot.id()),
                                name.textProperty(), folder.textProperty());
    }

    /** base, or base 2, base 3, … when that name is taken. */
    static String freeName(String base, Set<String> taken)
    {
        String n = base;
        for (int i = 2; taken.contains(n); i++)
            n = base + " " + i;
        return n;
    }

    private static boolean absolute(String path)
    {
        try
        {
            return !path.isBlank() && Path.of(path.strip()).isAbsolute();
        }
        catch (InvalidPathException e)
        {
            return false;
        }
    }
}
