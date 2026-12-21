package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.beans.Observable;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import org.kordamp.ikonli.material2.Material2OutlinedAL;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.ExportSpec;
import org.vboxfx.api.MacPolicy;
import org.vboxfx.model.ApplianceCheck;
import org.vboxfx.model.VmItem;

/**
 * The Export Appliance dialog: which machines, where, in which OVF version,
 * and what the appliance says about each machine (name, product, vendor,
 * version, their web pages, description and license), as in Qt's export
 * editor.
 */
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

    /** What the appliance says about one machine. */
    private static final class DetailsForm
    {
        final TextField name;
        final TextField product = new TextField();
        final TextField productUrl = new TextField();
        final TextField vendor = new TextField();
        final TextField vendorUrl = new TextField();
        final TextField version = new TextField();
        final TextArea description;
        final TextArea license = new TextArea();
        final GridPane grid = ToolsWindow.grid();

        DetailsForm(VmItem vm)
        {
            name = new TextField(vm.nameProperty().get());
            String text = vm.descriptionProperty().get();
            description = new TextArea(text == null ? "" : text);
            description.setPrefRowCount(2);
            description.setWrapText(true);
            license.setPrefRowCount(3);
            license.setWrapText(true);
            product.setPromptText("Such as My Server");
            productUrl.setPromptText("https://…");
            vendorUrl.setPromptText("https://…");
            int row = 0;
            ToolsWindow.row(grid, row++, "Name", name);
            ToolsWindow.row(grid, row++, "Product", product);
            ToolsWindow.row(grid, row++, "Product URL", productUrl);
            ToolsWindow.row(grid, row++, "Vendor", vendor);
            ToolsWindow.row(grid, row++, "Vendor URL", vendorUrl);
            ToolsWindow.row(grid, row++, "Version", version);
            ToolsWindow.row(grid, row++, "Description", description);
            ToolsWindow.row(grid, row, "License", license);
        }

        ExportSpec.Details details()
        {
            return new ExportSpec.Details(name.getText().strip(), product.getText(), productUrl.getText(),
                                          vendor.getText(), vendorUrl.getText(), version.getText(),
                                          description.getText(), license.getText());
        }
    }

    static Dialog<ExportSpec> create(Window owner, List<VmItem> machines, List<VmItem> selected)
    {
        Map<VmItem, BooleanProperty> chosen = new LinkedHashMap<>();
        for (VmItem vm : machines)
            chosen.put(vm, new SimpleBooleanProperty(selected.contains(vm)));
        ListView<VmItem> list = new ListView<>();
        list.getItems().setAll(machines);
        list.setPrefHeight(Math.min(8, Math.max(3, machines.size())) * 30 + 4);
        /* Otherwise the dialog's first opening squeezes the list to a sliver. */
        list.setMinHeight(Region.USE_PREF_SIZE);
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

        /* One form per machine; the chooser shows the form of one of the machines being exported. */
        Map<VmItem, DetailsForm> forms = new LinkedHashMap<>();
        for (VmItem vm : machines)
            forms.put(vm, new DetailsForm(vm));
        ComboBox<VmItem> which = new ComboBox<>();
        which.setConverter(new StringConverter<>()
        {
            @Override public String toString(VmItem vm) { return vm == null ? "" : vm.nameProperty().get(); }
            @Override public VmItem fromString(String s) { return null; }
        });
        StackPane shown = new StackPane();
        Runnable show = () ->
        {
            VmItem vm = which.getValue();
            shown.getChildren().setAll(vm == null ? List.of() : List.of(forms.get(vm).grid));
        };
        which.valueProperty().addListener(x -> show.run());
        Runnable chooseFrom = () ->
        {
            VmItem current = which.getValue();
            List<VmItem> ticked = machines.stream().filter(vm -> chosen.get(vm).get()).toList();
            /* Cleared first: replacing the items under a selection can leave the box showing another machine. */
            which.getSelectionModel().clearSelection();
            which.getItems().setAll(ticked);
            if (!ticked.isEmpty())
                which.getSelectionModel().select(ticked.contains(current) ? current : ticked.getFirst());
            show.run();
        };
        chooseFrom.run();
        chosen.values().forEach(b -> b.addListener(x -> chooseFrom.run()));
        HBox chooser = new HBox(10, new Label("Machine"), which);
        chooser.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        VBox detailsBox = new VBox(12, ToolsWindow.note("Written into the appliance for each machine; blank fields "
                                                        + "are left out."), chooser, shown);
        detailsBox.setPadding(new Insets(12, 0, 0, 0));

        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Machines", list);
        ToolsWindow.row(g, 1, "File", new HBox(8, path, browse));
        ToolsWindow.row(g, 2, "", ToolsWindow.note(".ova is one file; .ovf writes the disks beside it."));
        ToolsWindow.row(g, 3, "Format", format);
        ToolsWindow.row(g, 4, "MAC addresses", macs);
        ToolsWindow.row(g, 5, "", manifest);
        ToolsWindow.row(g, 6, "", isos);
        g.setPadding(new Insets(12, 0, 0, 0));
        /* Tabs share one height, so the details add none to a dialog that is tall already. */
        TabPane tabs = new TabPane(new Tab("General", g), new Tab("Appliance details", detailsBox));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.TABS_CLASSIC);
        tabs.setMinHeight(Region.USE_PREF_SIZE);
        GridPane page = new GridPane();
        page.add(tabs, 0, 0);
        GridPane.setHgrow(tabs, Priority.ALWAYS);

        List<Observable> inputs = new ArrayList<>(chosen.values());
        inputs.add(path.textProperty());
        forms.values().forEach(f -> inputs.add(f.name.textProperty()));
        Dialog<ExportSpec> d = ToolsWindow.form(
                owner, "Export Appliance", Material2OutlinedAL.FILE_UPLOAD, "Export", page,
                () ->
                {
                    List<String> p = new ArrayList<>(ApplianceCheck.export(path.getText(), ids(chosen).size(),
                                                                           exists(path.getText())));
                    p.addAll(ApplianceCheck.exportNames(names(chosen, forms)));
                    return p;
                },
                () -> new ExportSpec(ids(chosen), path.getText().strip(), format.getValue().id(), macs.getValue(),
                                     manifest.isSelected(), isos.isSelected(), details(chosen, forms)),
                inputs.toArray(Observable[]::new));
        return d;
    }

    /** The names the chosen machines get in the appliance. */
    private static List<String> names(Map<VmItem, BooleanProperty> chosen, Map<VmItem, DetailsForm> forms)
    {
        return chosen.entrySet().stream().filter(e -> e.getValue().get())
                     .map(e -> forms.get(e.getKey()).name.getText()).toList();
    }

    private static Map<String, ExportSpec.Details> details(Map<VmItem, BooleanProperty> chosen,
                                                           Map<VmItem, DetailsForm> forms)
    {
        Map<String, ExportSpec.Details> details = new LinkedHashMap<>();
        chosen.forEach((vm, on) ->
        {
            if (on.get())
                details.put(vm.id(), forms.get(vm).details());
        });
        return details;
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
