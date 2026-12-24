package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javafx.beans.Observable;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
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
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import atlantafx.base.theme.Styles;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;
import org.vboxfx.api.ApplianceInfo;
import org.vboxfx.api.ApplianceInfo.Certificate;
import org.vboxfx.api.ApplianceInfo.DeviceType;
import org.vboxfx.api.ApplianceInfo.Item;
import org.vboxfx.api.ApplianceInfo.VirtualSystem;
import org.vboxfx.api.MacPolicy;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.model.ApplianceCheck;
import org.vboxfx.model.SettingLabels;

/**
 * The Import Appliance dialog, shown once the file is read: who signed the
 * appliance; per machine its name, OS type, processors, memory,
 * description, group, product information, which devices to bring along
 * and their types, the storage controllers' types, and each disk's file
 * and port; for all of them the base folder, MAC policy and disk format,
 * and the license if the appliance has one.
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
    /** Controller types Main's import accepts for each kind of controller entry (ApplianceImplImport). */
    private static final Map<String, List<String>> CONTROLLER_CHOICES =
            Map.of("HardDiskControllerIDE", List.of("PIIX3", "PIIX4", "ICH6"),
                   "HardDiskControllerSCSI", List.of("LsiLogic", "BusLogic"));
    /** The product information an appliance can carry, shown as it is. */
    private static final Map<String, String> ABOUT = new java.util.LinkedHashMap<>();
    static
    {
        ABOUT.put("Product", "Product");
        ABOUT.put("Version", "Version");
        ABOUT.put("Vendor", "Vendor");
        ABOUT.put("ProductUrl", "Product URL");
        ABOUT.put("VendorUrl", "Vendor URL");
    }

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

        List<Observable> inputs = new ArrayList<>(List.of(folder.textProperty(), toVdi.selectedProperty()));
        List<SystemForm> forms = new ArrayList<>();
        VBox content = new VBox(16);
        Label header = new Label("Import " + new File(info.path()).getName(), Icons.of(Material2OutlinedMZ.UNARCHIVE, 22));
        header.getStyleClass().add(Styles.TITLE_4);
        header.setGraphicTextGap(10);
        content.getChildren().add(header);
        for (String w : info.warnings())
            content.getChildren().add(warning(w));
        content.getChildren().add(signature(owner, info.certificate()));

        for (VirtualSystem system : info.systems())
        {
            SystemForm form = new SystemForm(system, info, osTypes, info.systems().size() > 1);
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
            String base = folder.getText();
            List<String> files = forms.stream().flatMap(f -> f.disks(base, toVdi.isSelected()).stream())
                                      .map(ApplianceCheck.Disk::finalPath).toList();
            Set<String> filesTwice = ApplianceCheck.duplicates(files);
            for (SystemForm f : forms)
            {
                Set<String> others = new HashSet<>(existingNames);
                if (twice.contains(f.name().strip()))
                    others.add(f.name().strip());
                p.addAll(ApplianceCheck.importedMachine(f.label(), f.name(), others, f.memoryMb(), f.cpus()));
                if (f.group() != null)
                    p.addAll(ApplianceCheck.primaryGroup(f.label(), f.group(), existingNames));
                p.addAll(ApplianceCheck.disks(f.label(), f.disks(base, toVdi.isSelected()), filesTwice));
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
        /** The primary group, or null when the appliance has no such entry. */
        private final ComboBox<String> group;
        /** Check boxes for the optional entries, by position in system.items(). */
        private final Map<Integer, CheckBox> include = new java.util.LinkedHashMap<>();
        /** Network adapter and sound card types, by position. */
        private final Map<Integer, ComboBox<DeviceType>> types = new java.util.LinkedHashMap<>();
        /**
         * Controller types that can change, by position. An OVF lists
         * VirtualBox's IDE controller as two entries, and Main takes the
         * type from the first; every entry of a kind shares one choice.
         */
        private final Map<Integer, ComboBox<String>> controllers = new java.util.LinkedHashMap<>();
        private final List<DiskRow> diskRows = new ArrayList<>();
        private final Map<String, Long> maxPorts;
        /** Exported by VirtualBox with its own settings: Main keeps the controllers' types then. */
        private final boolean keepsControllers;
        private final GridPane grid = ToolsWindow.grid();
        private final Label title;

        SystemForm(VirtualSystem system, ApplianceInfo info, List<OsTypeInfo> osTypes, boolean several)
        {
            this.system = system;
            this.maxPorts = info.maxPorts();
            this.keepsControllers = info.fromVirtualBox().contains(system.index());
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
            boolean hasDescription = has("Description");
            description = new TextArea(system.value("Description"));
            description.setPrefRowCount(2);
            description.setWrapText(true);
            if (has("PrimaryGroup"))
            {
                group = new ComboBox<>();
                group.setEditable(true);
                Set<String> groups = new java.util.TreeSet<>(info.groups());
                groups.add("/");
                group.getItems().setAll(groups);
                group.getEditor().setText(system.value("PrimaryGroup"));
                group.setMaxWidth(Double.MAX_VALUE);
            }
            else
                group = null;

            int row = 0;
            ToolsWindow.row(grid, row++, "Name", name);
            ToolsWindow.row(grid, row++, "Type", os);
            ToolsWindow.row(grid, row++, "Processors", cpus);
            ToolsWindow.row(grid, row++, "Memory", ToolsWindow.withUnit(memory, "MB"));
            if (hasDescription)
                ToolsWindow.row(grid, row++, "Description", description);
            if (group != null)
                ToolsWindow.row(grid, row++, "Group", group);
            for (Map.Entry<String, String> about : ABOUT.entrySet())
            {
                String value = system.value(about.getKey());
                if (value.isBlank())
                    continue;
                Label text = new Label(value);
                text.setWrapText(true);
                ToolsWindow.row(grid, row++, about.getValue(), text);
            }

            VBox devices = new VBox(6);
            VBox storage = new VBox(10);
            List<Integer> controllerPositions = new ArrayList<>();
            for (int i = 0; i < system.items().size(); i++)
                if (system.items().get(i).type().startsWith("HardDiskController"))
                    controllerPositions.add(i);
            Map<Integer, String> controllerNames = new java.util.LinkedHashMap<>();
            Map<Integer, String> controllerTypes = new java.util.LinkedHashMap<>();
            for (int c : controllerPositions)
            {
                controllerNames.put(c, controllerName(system, c, controllerPositions));
                controllerTypes.put(c, system.items().get(c).type());
            }
            int disks = 0;
            int discs = 0;
            /* The first entry of each kind of controller, which gets the row. */
            Map<String, Integer> firstOfKind = new java.util.HashMap<>();
            for (int i = 0; i < system.items().size(); i++)
            {
                Item item = system.items().get(i);
                if (item.type().startsWith("HardDiskController"))
                {
                    Integer first = firstOfKind.putIfAbsent(item.type(), i);
                    if (first == null)
                        storage.getChildren().add(controller(i, item, BUS.getOrDefault(item.type(), item.type())));
                    else if (controllers.containsKey(first) && controllers.get(first).getItems().contains(item.value()))
                        controllers.put(i, controllers.get(first));
                    continue;
                }
                if (!OPTIONAL.contains(item.type()))
                    continue;
                boolean isDisk = item.type().equals("HardDiskImage");
                CheckBox box = new CheckBox(isDisk ? "Include" : describe(item));
                box.setSelected(item.enabled());
                include.put(i, box);
                if (isDisk)
                {
                    /* ISO images exported with "Include ISO images" come back as disk entries too. */
                    boolean disc = item.value().toLowerCase(java.util.Locale.ROOT).endsWith(".iso");
                    String what = disc ? "Disc image " + ++discs : "Disk " + ++disks;
                    DiskRow d = new DiskRow(i, what, item, box, controllerNames, controllerTypes);
                    diskRows.add(d);
                    storage.getChildren().add(d.node());
                    continue;
                }
                List<DeviceType> choices = item.type().equals("NetworkAdapter") ? info.nicTypes()
                                     : item.type().equals("SoundCard") ? info.soundCards() : List.of();
                if (choices.isEmpty())
                {
                    devices.getChildren().add(box);
                    continue;
                }
                ComboBox<DeviceType> type = choiceBox(choices, item.value(), item.type().equals("NetworkAdapter")
                                                                         ? SettingLabels.NIC : SettingLabels.AUDIO);
                type.disableProperty().bind(box.selectedProperty().not());
                types.put(i, type);
                HBox line = new HBox(10, box, type);
                line.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                devices.getChildren().add(line);
            }
            if (!devices.getChildren().isEmpty())
                ToolsWindow.row(grid, row++, "Include", devices);
            if (keepsControllers && !firstOfKind.isEmpty())
                storage.getChildren().add(firstOfKind.size(), ToolsWindow.note(
                        "VirtualBox exported this machine, so it keeps its controllers' types."));
            if (!storage.getChildren().isEmpty())
                ToolsWindow.row(grid, row, "Storage", storage);
        }

        private boolean has(String type)
        {
            return system.items().stream().anyMatch(i -> i.type().equals(type));
        }

        /** A controller: its type to choose where Main allows a change, else as it is. */
        private Node controller(int position, Item item, String bus)
        {
            List<String> choices = keepsControllers ? List.of()
                                 : CONTROLLER_CHOICES.getOrDefault(item.type(), List.of());
            if (!choices.contains(item.value()))
                return new Label(bus + " controller: " + SettingLabels.CONTROLLER_TYPES.getOrDefault(item.value(),
                                                                                                   item.value()));
            ComboBox<String> type = new ComboBox<>();
            type.getItems().setAll(choices);
            type.setValue(item.value());
            type.setConverter(new StringConverter<>()
            {
                @Override public String toString(String t) { return SettingLabels.CONTROLLER_TYPES.getOrDefault(t, t); }
                @Override public String fromString(String s) { return s; }
            });
            controllers.put(position, type);
            HBox line = new HBox(10, new Label(bus + " controller"), type);
            line.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            return line;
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

        /** The primary group as typed, or null when there is none to set. */
        String group()
        {
            return group == null ? null : group.getEditor().getText();
        }

        long memoryMb()
        {
            return memory.getValue() == null ? -1 : memory.getValue();
        }

        long cpus()
        {
            return cpus.getValue() == null ? -1 : cpus.getValue();
        }

        /** The disks that will be imported, for ApplianceCheck; baseFolder as typed. */
        List<ApplianceCheck.Disk> disks(String baseFolder, boolean toVdi)
        {
            String machine = ApplianceCheck.machineFolder(baseFolder, group == null ? "/" : group(), name());
            return diskRows.stream().filter(d -> d.include.isSelected()).map(d -> d.check(machine, toVdi, maxPorts))
                           .toList();
        }

        List<Observable> inputs()
        {
            List<Observable> inputs = new ArrayList<>(List.of(name.textProperty(), cpus.valueProperty(),
                                                              memory.valueProperty()));
            if (group != null)
                inputs.add(group.getEditor().textProperty());
            for (DiskRow d : diskRows)
                inputs.addAll(List.of(d.include.selectedProperty(), d.path.textProperty(), d.port.valueProperty()));
            return inputs;
        }

        /** The entries with the user's changes, in the same order. */
        VirtualSystem collect(String baseFolder)
        {
            List<Item> items = new ArrayList<>();
            for (int i = 0; i < system.items().size(); i++)
            {
                Item item = system.items().get(i);
                CheckBox box = include.get(i);
                ComboBox<DeviceType> type = types.get(i);
                ComboBox<String> controller = controllers.get(i);
                int position = i;
                DiskRow disk = diskRows.stream().filter(d -> d.position == position).findFirst().orElse(null);
                items.add(switch (item.type())
                {
                    case "Name" -> item.with(name.getText().strip(), true);
                    case "OS" -> item.with(os.getValue() == null ? item.value() : os.getValue().id(), true);
                    case "CPU" -> item.with(String.valueOf(cpus.getValue()), true);
                    case "Memory" -> item.with(String.valueOf(memory.getValue() * MB), true);
                    case "Description" -> item.with(description.getText(), true);
                    case "BaseFolder" -> item.with(baseFolder, true);
                    case "PrimaryGroup" -> group == null ? item : item.with(group().strip(), true);
                    default -> disk != null ? disk.collect()
                             : type != null ? item.with(type.getValue().value(), box.isSelected())
                             : controller != null ? item.with(controller.getValue(), true)
                             : box == null ? item : item.with(item.value(), box.isSelected());
                });
            }
            return new VirtualSystem(system.index(), List.copyOf(items));
        }
    }

    /**
     * A disk: whether to bring it, the file it is written to, and the port
     * it goes on. Main reads the latter from the entry's extra configuration,
     * "controller=N;channel=P", N being the controller entry's position; it
     * moves the disk only when that text changes. Only the port is offered:
     * moving a disk of an appliance VirtualBox wrote to another controller
     * makes VBoxSVC use a list entry it has just removed
     * (Appliance::i_importVBoxMachine), which ends the process.
     */
    private static final class DiskRow
    {
        final int position;
        final String label;
        final Item item;
        final CheckBox include;
        final TextField path;
        final Spinner<Integer> port;
        private final String controllerName;
        /** Controller position and port as read, or null when Main gave none. */
        final int[] original;
        /** The controller entries' kinds (HardDiskControllerSATA), by position. */
        private final Map<Integer, String> controllerTypes;

        DiskRow(int position, String label, Item item, CheckBox include, Map<Integer, String> controllerNames,
                Map<Integer, String> controllerTypes)
        {
            this.position = position;
            this.label = label;
            this.item = item;
            this.include = include;
            this.controllerTypes = controllerTypes;
            int[] read = attachment(item.extra());
            this.original = read != null && controllerNames.containsKey(read[0]) ? read : null;
            this.controllerName = original == null ? "" : controllerNames.get(original[0]);
            path = new TextField(item.value());
            HBox.setHgrow(path, Priority.ALWAYS);
            port = SettingsDialog.intSpinner(0, 1023, original == null ? 0 : original[1], 1);
            port.setPrefWidth(90);
        }

        Node node()
        {
            Label what = new Label(label);
            what.getStyleClass().add(Styles.TEXT_BOLD);
            Button browse = new Button("Choose…", Icons.of(Material2OutlinedAL.FOLDER_OPEN));
            browse.setOnAction(e ->
            {
                FileChooser chooser = new FileChooser();
                chooser.setTitle("File for " + label);
                File current = new File(path.getText().strip());
                if (current.getParentFile() != null && current.getParentFile().isDirectory())
                    chooser.setInitialDirectory(current.getParentFile());
                chooser.setInitialFileName(current.getName());
                File f = chooser.showSaveDialog(browse.getScene().getWindow());
                if (f != null)
                    path.setText(f.getPath());
            });
            HBox file = new HBox(8, path, browse);
            file.disableProperty().bind(include.selectedProperty().not());
            VBox box = new VBox(6, new HBox(12, what, include), file);
            if (original != null)
            {
                HBox where = new HBox(10, new Label("On " + controllerName + ", port"), port);
                where.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                where.disableProperty().bind(include.selectedProperty().not());
                box.getChildren().add(where);
            }
            return box;
        }

        boolean moved()
        {
            return original != null && port.getValue() != null && port.getValue() != original[1];
        }

        ApplianceCheck.Disk check(String machineFolder, boolean toVdi, Map<String, Long> maxPorts)
        {
            String target = ApplianceCheck.targetPath(machineFolder, path.getText(), toVdi);
            int c = original == null ? -1 : original[0];
            long max = maxPorts.getOrDefault(controllerTypes.getOrDefault(c, ""), 0L);
            return new ApplianceCheck.Disk(label, path.getText(), target, exists(target), c,
                                           port.getValue() == null ? -1 : port.getValue(), max, moved());
        }

        Item collect()
        {
            Item changed = item.with(path.getText().strip(), include.isSelected());
            return moved() ? changed.withExtra("controller=" + original[0] + ";channel=" + port.getValue()) : changed;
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
            default -> item.type();
        };
    }

    private static final Map<String, String> BUS = Map.of("HardDiskControllerIDE", "IDE",
                                                          "HardDiskControllerSATA", "SATA",
                                                          "HardDiskControllerSCSI", "SCSI",
                                                          "HardDiskControllerSAS", "SAS",
                                                          "HardDiskControllerVirtioSCSI", "virtio-scsi",
                                                          "HardDiskControllerNVMe", "NVMe");

    /** A controller entry's bus, numbered when the machine has two of that kind (OVF's two IDE controllers). */
    private static String controllerName(VirtualSystem system, int position, List<Integer> positions)
    {
        String type = system.items().get(position).type();
        String bus = BUS.getOrDefault(type, type);
        List<Integer> same = positions.stream().filter(p -> system.items().get(p).type().equals(type)).toList();
        return same.size() > 1 ? bus + " " + (same.indexOf(position) + 1) : bus;
    }

    /**
     * A choice of device type, showing labels's text for the enum name. A
     * value Main read that is not among the choices stays first, as in Qt.
     */
    private static ComboBox<DeviceType> choiceBox(List<DeviceType> choices, String value, Map<String, String> labels)
    {
        ComboBox<DeviceType> box = new ComboBox<>();
        box.getItems().setAll(choices);
        DeviceType current = choices.stream().filter(c -> c.value().equals(value)).findFirst().orElse(null);
        if (current == null)
        {
            current = new DeviceType(value, "Type " + value);
            box.getItems().addFirst(current);
        }
        box.setValue(current);
        box.setConverter(new StringConverter<>()
        {
            @Override
            public String toString(DeviceType c)
            {
                return c == null ? "" : labels.getOrDefault(c.name(), c.name());
            }
            @Override public DeviceType fromString(String s) { return null; }
        });
        return box;
    }

    /** Controller position and port from a disk's "controller=N;channel=P", or null. */
    static int[] attachment(String extra)
    {
        Integer controller = null;
        Integer channel = null;
        for (String part : extra.split(";"))
        {
            String[] kv = part.strip().split("=", 2);
            if (kv.length != 2)
                continue;
            try
            {
                if (kv[0].strip().equals("controller"))
                    controller = Integer.parseInt(kv[1].strip());
                else if (kv[0].strip().equals("channel"))
                    channel = Integer.parseInt(kv[1].strip());
            }
            catch (NumberFormatException e)
            {
                return null;
            }
        }
        return controller == null || channel == null ? null : new int[] { controller, channel };
    }

    private static boolean exists(String path)
    {
        try
        {
            return !path.isBlank() && Files.exists(Path.of(path));
        }
        catch (InvalidPathException e)
        {
            return false;
        }
    }

    /** Who signed the appliance, in Qt's terms, with its certificate a click away. */
    private static Node signature(Window owner, Certificate cert)
    {
        if (cert == null)
            return new Label("The appliance is not signed.", Icons.of(Material2OutlinedAL.LOCK_OPEN));
        String by = cert.friendlyName();
        String text;
        if (!cert.trusted())
            text = cert.selfSigned() ? "Unverified self-signed signature by " + by + "."
                                     : "Unverified signature by " + by + ".";
        else if (cert.expired())
            text = (cert.selfSigned() ? "Self-signed by " : "Signed by ") + by + " (expired).";
        else
            text = (cert.selfSigned() ? "Self-signed by " : "Signed by ") + by + " (trusted).";
        boolean good = cert.trusted() && !cert.expired();
        Label label = new Label(text, Icons.of(good ? Material2OutlinedMZ.VERIFIED_USER : Material2OutlinedMZ.WARNING));
        label.setWrapText(true);
        if (!good)
            label.getStyleClass().add(Styles.WARNING);
        Button show = new Button("Certificate…");
        show.getStyleClass().add(Styles.SMALL);
        show.setOnAction(e ->
        {
            Alert a = new Alert(Alert.AlertType.INFORMATION);
            a.initOwner(owner);
            a.setTitle("Certificate");
            a.setHeaderText(text);
            a.getDialogPane().setContent(certificateDetails(cert));
            a.showAndWait();
        });
        HBox line = new HBox(12, label, show);
        line.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return line;
    }

    /** A validity time as Main gives it (ISO 8601, nanoseconds), to the minute in UTC; as given if unreadable. */
    static String validity(String time)
    {
        try
        {
            return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC)
                                    .format(Instant.parse(time));
        }
        catch (DateTimeParseException e)
        {
            return time;
        }
    }

    /** The certificate's fields, as Qt's certificate viewer lists them. */
    static GridPane certificateDetails(Certificate cert)
    {
        GridPane g = ToolsWindow.grid();
        String[][] rows = { { "Issuer", String.join(", ", cert.issuer()) },
                            { "Subject", String.join(", ", cert.subject()) },
                            { "Not valid before", validity(cert.notBefore()) },
                            { "Not valid after", validity(cert.notAfter()) },
                            { "Serial number", cert.serialNumber() },
                            { "Self-signed", cert.selfSigned() ? "Yes" : "No" },
                            { "Authority (CA)", cert.authority() ? "Yes" : "No" },
                            { "Public key algorithm", cert.publicKeyAlgorithm() },
                            { "Signature algorithm", cert.signatureAlgorithm() },
                            { "X.509 version", cert.version() } };
        for (int i = 0; i < rows.length; i++)
        {
            Label value = new Label(rows[i][1]);
            value.setWrapText(true);
            value.setMaxWidth(440);
            ToolsWindow.row(g, i, rows[i][0], value);
        }
        return g;
    }

    /**
     * Asks, as Qt does, whether to go on with an appliance whose signature
     * Main could not verify; true to go on. An unsigned or verified
     * appliance needs no question.
     */
    static boolean acceptSignature(Window owner, Certificate cert)
    {
        if (cert == null || cert.trusted())
            return true;
        Alert a = new Alert(Alert.AlertType.WARNING);
        a.initOwner(owner);
        a.setTitle("Unverifiable Certificate");
        a.setHeaderText((cert.selfSigned() ? "The appliance is signed by an unverified self-signed certificate "
                                             + "issued by " : "The appliance is signed by an unverified certificate "
                                                              + "issued to ")
                        + cert.friendlyName() + ".");
        Label advice = new Label("Import it only if you are sure you can trust whoever signed it.");
        advice.setWrapText(true);
        a.getDialogPane().setContent(new VBox(12, advice, certificateDetails(cert)));
        ButtonType go = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        a.getButtonTypes().setAll(go, ButtonType.CANCEL);
        return a.showAndWait().filter(b -> b == go).isPresent();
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
