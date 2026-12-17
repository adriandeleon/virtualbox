package org.vboxfx.ui;

import java.io.File;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.NewVmSpec;
import org.vboxfx.api.OsTypeInfo;

/**
 * One-page New VM dialog: name, folder, OS, memory, CPUs, disk, ISO. Memory,
 * CPUs and disk follow the OS type's recommendations until the user edits them.
 */
final class NewVmDialog extends Dialog<NewVmSpec>
{
    private static final long GIB = 1024L * 1024 * 1024;
    private static final String DEFAULT_TYPE = "Debian_64";

    private final TextField name = new TextField();
    private final TextField folder = new TextField();
    private final ComboBox<String> family = new ComboBox<>();
    private final ComboBox<OsTypeInfo> type = new ComboBox<>();
    private final Spinner<Integer> memory = new Spinner<>(4, 1024 * 1024, 2048, 256);
    private final Spinner<Integer> cpus = new Spinner<>(1, 64, 1);
    private final CheckBox createDisk = new CheckBox("Create a virtual hard disk");
    private final Spinner<Integer> diskGb = new Spinner<>(1, 64 * 1024, 20);
    private final TextField iso = new TextField();
    private final Label problem = new Label();

    NewVmDialog(Window owner, List<OsTypeInfo> osTypes, String defaultFolder, Set<String> existingNames)
    {
        initOwner(owner);
        setTitle("New Virtual Machine");
        setHeaderText("Create a virtual machine");

        /* Only offer guests this host's CPU architecture can run. */
        String hostArch = System.getProperty("os.arch", "").matches("aarch64|arm64") ? "ARM" : "x86";
        List<OsTypeInfo> types = osTypes.stream().filter(t -> t.architecture().equals(hostArch)).toList();

        family.setItems(FXCollections.observableArrayList(
                types.stream().map(OsTypeInfo::familyDescription).distinct().sorted().toList()));
        family.valueProperty().subscribe(f ->
        {
            type.setItems(FXCollections.observableArrayList(
                    types.stream().filter(t -> t.familyDescription().equals(f))
                         .sorted(Comparator.comparing(OsTypeInfo::description)).toList()));
            if (!type.getItems().isEmpty() && (type.getValue() == null || !type.getItems().contains(type.getValue())))
                type.setValue(type.getItems().getFirst());
        });
        type.valueProperty().subscribe(t ->
        {
            if (t == null)
                return;
            setGraphic(Icons.os(t.id(), 48));
            memory.getValueFactory().setValue((int) Math.max(4, t.recommendedRamMb()));
            cpus.getValueFactory().setValue((int) Math.max(1, t.recommendedCpus()));
            diskGb.getValueFactory().setValue((int) Math.max(1, t.recommendedHddBytes() / GIB));
        });
        OsTypeInfo initial = types.stream().filter(t -> t.id().equals(DEFAULT_TYPE)).findFirst()
                                  .orElse(types.isEmpty() ? null : types.getFirst());
        if (initial != null)
        {
            family.setValue(initial.familyDescription());
            type.setValue(initial);
        }

        folder.setText(defaultFolder);
        for (Spinner<Integer> s : List.of(memory, cpus, diskGb))
        {
            s.setEditable(true);
            s.setPrefWidth(130);
        }
        diskGb.disableProperty().bind(createDisk.selectedProperty().not());
        createDisk.setSelected(true);
        iso.setPromptText("Optional: an installer ISO to insert");
        name.setPromptText("For example: Debian 13");

        Button browseFolder = new Button("Browse…");
        browseFolder.setOnAction(e ->
        {
            DirectoryChooser chooser = new DirectoryChooser();
            File start = new File(folder.getText());
            if (start.isDirectory())
                chooser.setInitialDirectory(start);
            File picked = chooser.showDialog(getDialogPane().getScene().getWindow());
            if (picked != null)
                folder.setText(picked.getPath());
        });
        Button browseIso = new Button("Browse…");
        browseIso.setOnAction(e ->
        {
            FileChooser chooser = new FileChooser();
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Disk images", "*.iso", "*.ISO"));
            File picked = chooser.showOpenDialog(getDialogPane().getScene().getWindow());
            if (picked != null)
                iso.setText(picked.getPath());
        });

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(16, 20, 8, 20));
        ColumnConstraints keys = new ColumnConstraints();
        keys.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setMinWidth(320);
        grid.getColumnConstraints().setAll(keys, values);
        int row = 0;
        grid.addRow(row++, new Label("Name"), name);
        grid.addRow(row++, new Label("Folder"), grow(folder, browseFolder));
        grid.addRow(row++, new Label("OS family"), family);
        grid.addRow(row++, new Label("OS type"), type);
        grid.addRow(row++, new Label("Memory (MB)"), memory);
        grid.addRow(row++, new Label("Processors"), cpus);
        HBox disk = new HBox(12, createDisk, diskGb, new Label("GB"));
        disk.setAlignment(Pos.CENTER_LEFT);
        grid.addRow(row++, new Label("Hard disk"), disk);
        grid.addRow(row++, new Label("ISO image"), grow(iso, browseIso));
        problem.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.DANGER);
        grid.add(problem, 1, row);
        family.setMaxWidth(Double.MAX_VALUE);
        type.setMaxWidth(Double.MAX_VALUE);

        getDialogPane().setContent(grid);
        ButtonType create = new ButtonType("Create", ButtonType.OK.getButtonData());
        getDialogPane().getButtonTypes().setAll(create, ButtonType.CANCEL);

        /* Say what is wrong in words, and only once the user has typed something. */
        problem.textProperty().bind(Bindings.createStringBinding(() ->
        {
            String n = name.getText().trim();
            if (n.isEmpty())
                return "";
            if (n.contains("/") || n.contains("\\"))
                return "The name cannot contain / or \\.";
            if (existingNames.contains(n.toLowerCase()))
                return "A virtual machine called \"" + n + "\" already exists.";
            if (!new File(folder.getText()).isAbsolute())
                return "Choose a folder with a full path.";
            String isoPath = iso.getText().trim();
            if (!isoPath.isEmpty() && !new File(isoPath).isFile())
                return "The ISO image does not exist.";
            return "";
        }, name.textProperty(), folder.textProperty(), iso.textProperty()));
        BooleanBinding invalid = name.textProperty().isEmpty().or(problem.textProperty().isNotEmpty())
                                     .or(type.valueProperty().isNull());
        getDialogPane().lookupButton(create).disableProperty().bind(invalid);

        setResultConverter(bt -> bt != create ? null
                : new NewVmSpec(name.getText().trim(), folder.getText().trim(), type.getValue(),
                                memory.getValue(), cpus.getValue(),
                                createDisk.isSelected() ? diskGb.getValue() * GIB : 0, iso.getText().trim()));
        setOnShown(e -> name.requestFocus());
    }

    private static HBox grow(TextField field, Button button)
    {
        HBox.setHgrow(field, Priority.ALWAYS);
        return new HBox(8, field, button);
    }
}
