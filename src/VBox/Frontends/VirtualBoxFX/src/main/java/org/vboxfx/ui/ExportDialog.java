package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.beans.Observable;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.vboxfx.api.ExportSpec;
import org.vboxfx.api.MacPolicy;
import org.vboxfx.model.ApplianceCheck;
import org.vboxfx.model.VmItem;

/** The Export Appliance dialog: which machines, where, and in which OVF version. */
final class ExportDialog
{
    private record Format(String id, String text)
    {
        @Override
        public String toString()
        {
            return text;
        }
    }

    private static final List<Format> FORMATS = List.of(new Format("ovf-1.0", "OVF 1.0"),
                                                        new Format("ovf-2.0", "OVF 2.0"),
                                                        new Format("ovf-0.9", "OVF 0.9 (legacy)"));

    private ExportDialog() {}

    static Dialog<ExportSpec> create(Window owner, List<VmItem> machines, List<VmItem> selected)
    {
        Map<VmItem, BooleanProperty> chosen = new LinkedHashMap<>();
        for (VmItem vm : machines)
            chosen.put(vm, new SimpleBooleanProperty(selected.contains(vm)));
        ListView<VmItem> list = new ListView<>();
        list.getItems().setAll(machines);
        list.setPrefHeight(Math.min(8, Math.max(3, machines.size())) * 30 + 4);
        list.setCellFactory(v ->
        {
            CheckBoxListCell<VmItem> cell = new CheckBoxListCell<>(chosen::get, new StringConverter<>()
            {
                @Override public String toString(VmItem vm) { return vm == null ? "" : vm.nameProperty().get(); }
                @Override public VmItem fromString(String s) { return null; }
            })
            {
                @Override
                public void updateItem(VmItem vm, boolean empty)
                {
                    super.updateItem(vm, empty);
                    /* The cell's graphic is its check box; the OS icon goes in front of the text. */
                    if (!empty && vm != null && getGraphic() instanceof CheckBox box)
                        setGraphic(new HBox(6, box, Icons.os(vm.osTypeIdProperty().get(), 16)));
                }
            };
            return cell;
        });

        String home = System.getProperty("user.home");
        File documents = new File(home, "Documents");
        String fileName = (selected.size() == 1 ? selected.get(0).nameProperty().get() : "Appliance") + ".ova";
        TextField path = new TextField(new File(documents.isDirectory() ? documents : new File(home), fileName)
                                               .getPath());
        Button browse = new Button("Browse…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        browse.setOnAction(e ->
        {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Export Appliance");
            chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("One file (OVA)", "*.ova"),
                                                 new FileChooser.ExtensionFilter("OVF with separate disks", "*.ovf"));
            File current = new File(path.getText());
            if (current.getParentFile() != null && current.getParentFile().isDirectory())
                chooser.setInitialDirectory(current.getParentFile());
            chooser.setInitialFileName(current.getName());
            File f = chooser.showSaveDialog(owner);
            if (f != null)
                path.setText(f.getPath());
        });
        HBox.setHgrow(path, Priority.ALWAYS);

        ComboBox<Format> format = new ComboBox<>();
        format.getItems().setAll(FORMATS);
        format.getSelectionModel().selectFirst();
        ComboBox<MacPolicy> macs = new ComboBox<>();
        macs.getItems().setAll(MacPolicy.values());
        /* The Qt wizard's default. */
        macs.getSelectionModel().select(MacPolicy.KEEP_NAT);
        CheckBox manifest = new CheckBox("Write a manifest (checksums of every file)");
        manifest.setSelected(true);
        CheckBox isos = new CheckBox("Include ISO images in the appliance");

        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Machines", list);
        ToolsWindow.row(g, 1, "File", new HBox(8, path, browse));
        ToolsWindow.row(g, 2, "", ToolsWindow.note(".ova is one file; .ovf writes the disks beside it."));
        ToolsWindow.row(g, 3, "Format", format);
        ToolsWindow.row(g, 4, "MAC addresses", macs);
        ToolsWindow.row(g, 5, "", manifest);
        ToolsWindow.row(g, 6, "", isos);

        List<Observable> inputs = new java.util.ArrayList<>(chosen.values());
        inputs.add(path.textProperty());
        return ToolsWindow.form(owner, "Export Appliance", Material2OutlinedAL.FILE_UPLOAD, "Export", g,
                                () -> ApplianceCheck.export(path.getText(), ids(chosen).size(),
                                                            exists(path.getText())),
                                () -> new ExportSpec(ids(chosen), path.getText().strip(), format.getValue().id(),
                                                     macs.getValue(), manifest.isSelected(), isos.isSelected()),
                                inputs.toArray(Observable[]::new));
    }

    private static List<String> ids(Map<VmItem, BooleanProperty> chosen)
    {
        return chosen.entrySet().stream().filter(e -> e.getValue().get()).map(e -> e.getKey().id()).toList();
    }

    private static boolean exists(String path)
    {
        try
        {
            return !path.isBlank() && Files.exists(Path.of(path.strip()));
        }
        catch (InvalidPathException e)
        {
            return false;
        }
    }
}
