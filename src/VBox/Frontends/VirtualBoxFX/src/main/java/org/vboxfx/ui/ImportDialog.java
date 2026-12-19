package org.vboxfx.ui;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javafx.beans.Observable;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;

import atlantafx.base.theme.Styles;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;
import org.vboxfx.api.ApplianceInfo;
import org.vboxfx.api.ApplianceInfo.Item;
import org.vboxfx.api.ApplianceInfo.VirtualSystem;
import org.vboxfx.api.MacPolicy;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.model.ApplianceCheck;

/**
 * The Import Appliance dialog, shown once the file is read: per machine its
 * name, OS type, processors, memory, description and which devices and
 * disks to bring along; for all of them the base folder, MAC policy and
 * disk format, and the license if the appliance has one.
 */
final class ImportDialog
{
    /** What the dialog gives back. */
    record Choice(List<VirtualSystem> systems, MacPolicy macs, boolean toVdi) {}

    private static final long MB = 1024L * 1024;
    /** Dialog property holding the systems as read, for DevCapture's round-trip check. */
    static final String ORIGINAL = "vboxfx.import.original";
    /** Entries the user may leave out, as the Qt appliance editor allows. */
    private static final Set<String> OPTIONAL = Set.of("NetworkAdapter", "SoundCard", "USBController", "CDROM",
                                                       "Floppy", "HardDiskImage");

    private ImportDialog() {}

    static Dialog<Choice> create(Window owner, ApplianceInfo info, List<OsTypeInfo> osTypes, Set<String> existingNames)
    {
        TextField folder = new TextField(info.systems().isEmpty() ? "" : info.systems().getFirst().value("BaseFolder"));
        Button browse = new Button("Browse…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
        browse.setOnAction(e ->
        {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Folder for the Imported Machines");
            File current = new File(folder.getText());
            if (current.isDirectory())
                chooser.setInitialDirectory(current);
            File f = chooser.showDialog(owner);
            if (f != null)
                folder.setText(f.getPath());
        });
        HBox.setHgrow(folder, Priority.ALWAYS);
        ComboBox<MacPolicy> macs = new ComboBox<>();
        macs.getItems().setAll(MacPolicy.values());
        macs.getSelectionModel().select(MacPolicy.KEEP_NAT);
        CheckBox toVdi = new CheckBox("Convert disks to VDI");
        toVdi.setSelected(true);

        List<Observable> inputs = new ArrayList<>(List.of(folder.textProperty()));
        List<SystemForm> forms = new ArrayList<>();
        VBox content = new VBox(16);
        Label header = new Label("Import " + new File(info.path()).getName(), Icons.of(Material2OutlinedMZ.UNARCHIVE, 22));
        header.getStyleClass().add(Styles.TITLE_4);
        header.setGraphicTextGap(10);
        content.getChildren().add(header);
        for (String w : info.warnings())
            content.getChildren().add(warning(w));

        for (VirtualSystem system : info.systems())
        {
            SystemForm form = new SystemForm(system, osTypes, info.systems().size() > 1);
            forms.add(form);
            inputs.addAll(form.inputs());
            content.getChildren().addAll(form.title(), form.grid());
        }

        GridPane global = ToolsWindow.grid();
        ToolsWindow.row(global, 0, "Base folder", new HBox(8, folder, browse));
        ToolsWindow.row(global, 1, "MAC addresses", macs);
        ToolsWindow.row(global, 2, "", toVdi);
        ToolsWindow.row(global, 3, "", ToolsWindow.note("Each machine gets its own folder in the base folder, "
                                                        + "with its disks in it."));
        content.getChildren().addAll(new Separator(), global);

        String license = info.systems().stream().map(s -> s.value("License")).filter(l -> !l.isBlank())
                             .findFirst().orElse("");
        CheckBox accept = new CheckBox("I accept the license");
        if (!license.isBlank())
        {
            TextArea text = new TextArea(license);
            text.setEditable(false);
            text.setWrapText(true);
            text.setPrefRowCount(6);
            Label title = new Label("License");
            title.getStyleClass().add(Styles.TITLE_4);
            content.getChildren().addAll(new Separator(), title, text, accept);
            inputs.add(accept.selectedProperty());
        }

        VBox problems = new VBox(4);
        content.getChildren().add(problems);
        content.setPadding(new Insets(16, 20, 8, 20));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(560);
        scroll.setPrefViewportWidth(640);

        Dialog<Choice> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle("Import Appliance");
        ButtonType ok = new ButtonType("Import", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);
        d.getDialogPane().setContent(scroll);
        Node okButton = d.getDialogPane().lookupButton(ok);

        Supplier<List<String>> check = () ->
        {
            List<String> p = new ArrayList<>();
            List<String> names = forms.stream().map(SystemForm::name).toList();
            Set<String> twice = ApplianceCheck.duplicates(names);
            for (SystemForm f : forms)
            {
                Set<String> others = new HashSet<>(existingNames);
                if (twice.contains(f.name().strip()))
                    others.add(f.name().strip());
                p.addAll(ApplianceCheck.importedMachine(f.label(), f.name(), others, f.memoryMb(), f.cpus()));
            }
            if (!absolute(folder.getText()))
                p.add("The base folder needs a full path, starting with /.");
            if (!license.isBlank() && !accept.isSelected())
                p.add("Accept the license to import.");
            return p;
        };
        Runnable revalidate = () ->
        {
            List<String> p = check.get();
            problems.getChildren().setAll(p.stream().map(ToolsWindow::problem).toList());
            okButton.setDisable(!p.isEmpty());
        };
        for (Observable o : inputs)
            o.addListener(x -> revalidate.run());
        revalidate.run();
        d.getDialogPane().getProperties().put(ORIGINAL, info.systems());
        d.setResultConverter(b -> b == ok
                                  ? new Choice(forms.stream().map(f -> f.collect(folder.getText().strip())).toList(),
                                               macs.getValue(), toVdi.isSelected())
                                  : null);
        return d;
    }

    /** One machine of the appliance. */
    private static final class SystemForm
    {
        private final VirtualSystem system;
        private final String label;
        private final TextField name;
        private final ComboBox<OsTypeInfo> os = new ComboBox<>();
        private final Spinner<Integer> cpus;
        private final Spinner<Integer> memory;
        private final TextArea description;
        /** Check boxes for the optional entries, by position in system.items(). */
        private final Map<Integer, CheckBox> include = new java.util.LinkedHashMap<>();
        private final GridPane grid = ToolsWindow.grid();
        private final Label title;

        SystemForm(VirtualSystem system, List<OsTypeInfo> osTypes, boolean several)
        {
            this.system = system;
            this.label = several ? "Machine " + (system.index() + 1) : "The machine";
            name = new TextField(system.value("Name"));
            title = new Label(several ? label : "Machine", Icons.os(system.value("OS"), 20));
            title.getStyleClass().add(Styles.TITLE_4);
            title.setGraphicTextGap(8);

            os.getItems().setAll(osTypes);
            os.setCellFactory(v -> osCell());
            os.setButtonCell(osCell());
            os.setVisibleRowCount(14);
            osTypes.stream().filter(t -> t.id().equals(system.value("OS"))).findFirst()
                   .ifPresent(t -> os.getSelectionModel().select(t));
            os.valueProperty().addListener((o, was, now) ->
                    title.setGraphic(Icons.os(now == null ? "Other" : now.id(), 20)));
            os.setMaxWidth(Double.MAX_VALUE);

            cpus = SettingsDialog.intSpinner(1, 1024, number(system.value("CPU"), 1), 1);
            /* Main gives memory in bytes. */
            memory = SettingsDialog.intSpinner(1, 4L * 1024 * 1024, number(system.value("Memory"), 0) / MB, 128);
            boolean hasDescription = system.items().stream().anyMatch(i -> i.type().equals("Description"));
            description = new TextArea(system.value("Description"));
            description.setPrefRowCount(2);
            description.setWrapText(true);

            int row = 0;
            ToolsWindow.row(grid, row++, "Name", name);
            ToolsWindow.row(grid, row++, "Type", os);
            ToolsWindow.row(grid, row++, "Processors", cpus);
            ToolsWindow.row(grid, row++, "Memory", ToolsWindow.withUnit(memory, "MB"));
            if (hasDescription)
                ToolsWindow.row(grid, row++, "Description", description);
            VBox devices = new VBox(6);
            for (int i = 0; i < system.items().size(); i++)
            {
                Item item = system.items().get(i);
                if (!OPTIONAL.contains(item.type()))
                    continue;
                CheckBox box = new CheckBox(describe(item));
                box.setSelected(item.enabled());
                include.put(i, box);
                devices.getChildren().add(box);
            }
            if (!devices.getChildren().isEmpty())
                ToolsWindow.row(grid, row, "Include", devices);
        }

        Label title()
        {
            return title;
        }

        GridPane grid()
        {
            return grid;
        }

        String label()
        {
            return label;
        }

        String name()
        {
            return name.getText();
        }

        long memoryMb()
        {
            return memory.getValue() == null ? -1 : memory.getValue();
        }

        long cpus()
        {
            return cpus.getValue() == null ? -1 : cpus.getValue();
        }

        List<Observable> inputs()
        {
            return List.of(name.textProperty(), cpus.valueProperty(), memory.valueProperty());
        }

        /** The entries with the user's changes, in the same order. */
        VirtualSystem collect(String baseFolder)
        {
            List<Item> items = new ArrayList<>();
            for (int i = 0; i < system.items().size(); i++)
            {
                Item item = system.items().get(i);
                CheckBox box = include.get(i);
                items.add(switch (item.type())
                {
                    case "Name" -> item.with(name.getText().strip(), true);
                    case "OS" -> item.with(os.getValue() == null ? item.value() : os.getValue().id(), true);
                    case "CPU" -> item.with(String.valueOf(cpus.getValue()), true);
                    case "Memory" -> item.with(String.valueOf(memory.getValue() * MB), true);
                    case "Description" -> item.with(description.getText(), true);
                    case "BaseFolder" -> item.with(baseFolder, true);
                    default -> box == null ? item : item.with(item.value(), box.isSelected());
                });
            }
            return new VirtualSystem(system.index(), List.copyOf(items));
        }
    }

    /** An entry the user can leave out, in words. */
    private static String describe(Item item)
    {
        return switch (item.type())
        {
            case "NetworkAdapter" -> "Network adapter" + (item.original().isBlank() ? "" : " (" + item.original() + ")");
            case "SoundCard" -> "Sound card";
            case "USBController" -> "USB controller";
            case "CDROM" -> "Optical drive";
            case "Floppy" -> "Floppy drive";
            /* ISO images exported with "Include ISO images" come back as disk entries too. */
            case "HardDiskImage" -> (item.value().toLowerCase(java.util.Locale.ROOT).endsWith(".iso")
                                     ? "Disc image " : "Disk ") + item.value();
            default -> item.type();
        };
    }

    private static ListCell<OsTypeInfo> osCell()
    {
        return new ListCell<>()
        {
            @Override
            protected void updateItem(OsTypeInfo t, boolean empty)
            {
                super.updateItem(t, empty);
                setText(empty || t == null ? null : t.description());
                setGraphic(empty || t == null ? null : Icons.os(t.id(), 16));
            }
        };
    }

    private static Label warning(String text)
    {
        Label l = new Label(text, Icons.of(Material2OutlinedMZ.WARNING));
        l.setWrapText(true);
        l.getStyleClass().add(Styles.WARNING);
        return l;
    }

    private static long number(String s, long fallback)
    {
        try
        {
            return Long.parseLong(s.strip());
        }
        catch (NumberFormatException e)
        {
            return fallback;
        }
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
