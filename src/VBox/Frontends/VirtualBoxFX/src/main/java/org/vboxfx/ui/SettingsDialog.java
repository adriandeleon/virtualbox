package org.vboxfx.ui;

import java.io.File;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.beans.Observable;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.controls.Spacer;
import atlantafx.base.theme.Styles;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.MachineSettings.Adapter;
import org.vboxfx.api.MachineSettings.Attachment;
import org.vboxfx.api.MachineSettings.Controller;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.model.SettingsCheck;

/**
 * Machine settings, laid out like the Qt settings dialog: sections on the left,
 * the page on the right, problems in words at the bottom. The dialog only edits
 * plain values; its result is the edited MachineSettings, which the caller hands
 * to VBoxClient.applySettings together with the original.
 */
final class SettingsDialog extends Dialog<MachineSettings>
{
    private static final Map<String, String> FIRMWARE = labels("BIOS", "BIOS", "EFI", "EFI", "EFI32", "EFI (32-bit)",
                                                               "EFI64", "EFI (64-bit)", "EFIDUAL", "EFI (dual)");
    private static final Map<String, String> BOOT = labels("Null", "—", "Floppy", "Floppy", "DVD", "Optical",
                                                           "HardDisk", "Hard Disk", "Network", "Network");
    private static final Map<String, String> TPM = labels("None", "None", "v1_2", "TPM 1.2", "v2_0", "TPM 2.0",
                                                          "Host", "Host TPM", "Swtpm", "Software TPM");
    private static final Map<String, String> AUDIO = labels("AC97", "ICH AC97", "SB16", "SoundBlaster 16",
                                                            "HDA", "Intel HD Audio", "VirtioSound", "Virtio Sound");
    private static final Map<String, String> ATTACH = labels("Null", "Not attached", "NAT", "NAT",
                                                             "Bridged", "Bridged Adapter",
                                                             "Internal", "Internal Network",
                                                             "HostOnly", "Host-only Adapter",
                                                             "NATNetwork", "NAT Network",
                                                             "HostOnlyNetwork", "Host-only Network",
                                                             "Generic", "Generic Driver", "Cloud", "Cloud Network");
    private static final Map<String, String> NIC = labels(
            "Am79C970A", "PCnet-PCI II (Am79C970A)", "Am79C973", "PCnet-FAST III (Am79C973)",
            "I82540EM", "Intel PRO/1000 MT Desktop (82540EM)", "I82543GC", "Intel PRO/1000 T Server (82543GC)",
            "I82545EM", "Intel PRO/1000 MT Server (82545EM)", "I82583V", "Intel 82583V", "I82574", "Intel 82574L",
            "Virtio", "Paravirtualized Network (virtio-net)", "UsbNet", "USB Network");
    private static final Map<String, String> USB = labels("None", "No USB controller", "OHCI", "USB 1.1 (OHCI)",
                                                          "EHCI", "USB 2.0 (OHCI + EHCI)", "XHCI", "USB 3.0 (xHCI)");
    /** Attachment types the user can pick; Generic and Cloud are shown only if already set. */
    private static final List<String> PICKABLE = List.of("Null", "NAT", "Bridged", "Internal", "HostOnly",
                                                         "NATNetwork");

    private final MachineSettings original;
    private final SettingsOptions options;
    private final Set<String> otherNames;
    private final ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
    private final VBox problems = new VBox(4);

    /* General */
    private final TextField name = new TextField();
    private final ComboBox<OsTypeInfo> osType = new ComboBox<>();
    private final TextArea description = new TextArea();
    /* System */
    private final Spinner<Integer> memory;
    private final Spinner<Integer> cpus;
    private final ComboBox<String> firmware;
    private final List<ComboBox<String>> boot = new ArrayList<>();
    private final ComboBox<String> tpm;
    private final CheckBox utc = new CheckBox("Hardware clock in UTC time");
    /* Display */
    private final ComboBox<String> graphics;
    private final Spinner<Integer> vram;
    private final Spinner<Integer> monitors;
    private final CheckBox accel3d = new CheckBox("Enable 3D acceleration");
    /* Storage */
    private final List<StorageController> storage = new ArrayList<>();
    private final TreeView<Object> storageTree = new TreeView<>();
    /* Audio */
    private final CheckBox audioOn = new CheckBox("Enable audio");
    private final ComboBox<String> audioController;
    private final CheckBox audioOut = new CheckBox("Enable audio output");
    private final CheckBox audioIn = new CheckBox("Enable audio input");
    /* Network */
    private final List<NicControls> nics = new ArrayList<>();
    /* USB */
    private final ToggleGroup usb = new ToggleGroup();
    /* Shared folders */
    private final ObservableList<MachineSettings.SharedFolder> folders = FXCollections.observableArrayList();

    /** A controller with an editable device list. */
    private record StorageController(Controller base, ObservableList<Attachment> devices) {}

    /** A device row in the storage tree. */
    private record Device(StorageController controller, Attachment attachment) {}

    private record NicControls(long slot, CheckBox enabled, ComboBox<String> attachment, ComboBox<String> network,
                               ComboBox<String> type, TextField mac, CheckBox cable) {}

    SettingsDialog(Window owner, MachineSettings settings, SettingsOptions options, List<OsTypeInfo> osTypes,
                   Set<String> otherNames)
    {
        this.original = settings;
        this.options = options;
        this.otherNames = otherNames;
        initOwner(owner);
        setTitle(settings.general().name() + " - Settings");
        setResizable(true);

        MachineSettings.SystemSettings sys = settings.system();
        memory = intSpinner(options.minMemoryMb(), options.maxMemoryMb(), sys.memoryMb(), 128);
        cpus = intSpinner(options.minCpus(), options.maxCpus(), sys.cpus(), 1);
        firmware = choice(options.firmwareTypes(), FIRMWARE, sys.firmware());
        for (String device : sys.bootOrder())
        {
            ComboBox<String> c = choice(options.bootDevices(), BOOT, device);
            c.setPrefWidth(120);
            boot.add(c);
        }
        tpm = choice(options.tpmTypes(), TPM, sys.tpm());
        utc.setSelected(sys.rtcUseUtc());

        MachineSettings.Display d = settings.display();
        graphics = choice(options.graphicsControllers(), Map.of(), d.controller());
        vram = intSpinner(1, 256, d.vramMb(), 8);
        monitors = intSpinner(1, options.maxMonitors(), d.monitors(), 1);
        accel3d.setSelected(d.accelerate3d());

        MachineSettings.Audio a = settings.audio();
        audioOn.setSelected(a.enabled());
        audioController = choice(options.audioControllers(), AUDIO, a.controller());
        audioOut.setSelected(a.output());
        audioIn.setSelected(a.input());

        for (Controller c : settings.storage())
            storage.add(new StorageController(c, FXCollections.observableArrayList(c.attachments())));
        folders.setAll(settings.sharedFolders());

        name.setText(settings.general().name());
        description.setText(settings.general().description());
        description.setPrefRowCount(4);
        description.setWrapText(true);
        osType.getItems().setAll(osTypes.stream()
                                        .filter(t -> t.architecture().equals(options.architecture()))
                                        .sorted(Comparator.comparing(OsTypeInfo::familyDescription)
                                                          .thenComparing(OsTypeInfo::description))
                                        .toList());
        osType.getItems().stream().filter(t -> t.id().equals(settings.general().osTypeId())).findFirst()
              .ifPresent(osType::setValue);
        osType.setCellFactory(v -> new OsCell());
        osType.setButtonCell(new OsCell());
        osType.setVisibleRowCount(14);

        /* Pages */
        Map<String, Node> pages = new LinkedHashMap<>();
        pages.put("General", generalPage());
        pages.put("System", systemPage());
        pages.put("Display", displayPage());
        pages.put("Storage", storagePage());
        pages.put("Audio", audioPage());
        pages.put("Network", networkPage(settings.network()));
        pages.put("USB", usbPage(settings.usbController()));
        pages.put("Shared Folders", sharedFoldersPage());
        Map<String, Ikon> icons = Map.of("General", Material2OutlinedAL.INFO,
                                         "System", Material2OutlinedAL.DEVELOPER_BOARD,
                                         "Display", Material2OutlinedAL.DESKTOP_WINDOWS,
                                         "Storage", Material2OutlinedMZ.STORAGE,
                                         "Audio", Material2OutlinedMZ.VOLUME_UP,
                                         "Network", Material2OutlinedMZ.SETTINGS_ETHERNET,
                                         "USB", Material2OutlinedMZ.USB,
                                         "Shared Folders", Material2OutlinedAL.FOLDER_SHARED);

        ListView<String> sections = new ListView<>(FXCollections.observableArrayList(pages.keySet()));
        sections.getStyleClass().add("settings-sections");
        sections.setPrefWidth(180);
        sections.setCellFactory(v -> new ListCell<>()
        {
            @Override
            protected void updateItem(String item, boolean empty)
            {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setGraphic(empty ? null : Icons.of(icons.get(item)));
                setGraphicTextGap(10);
            }
        });

        StackPane pageHolder = new StackPane();
        pageHolder.setPadding(new Insets(16, 20, 16, 20));
        Label pageTitle = new Label();
        pageTitle.getStyleClass().add(Styles.TITLE_3);
        sections.getSelectionModel().selectedItemProperty().subscribe(s ->
        {
            if (s == null)
                return;
            pageTitle.setText(s);
            Node page = pages.get(s);
            ScrollPane scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            scroll.setFitToHeight(true);
            scroll.getStyleClass().add("edge-to-edge");
            pageHolder.getChildren().setAll(new VBox(14, pageTitle, scroll));
            VBox.setVgrow(scroll, Priority.ALWAYS);
        });
        sections.getSelectionModel().selectFirst();

        BorderPane content = new BorderPane(pageHolder);
        content.setLeft(sections);
        if (!options.editable())
        {
            Label readOnly = new Label(options.readOnlyReason(), Icons.of(Material2OutlinedMZ.WARNING));
            readOnly.setWrapText(true);
            readOnly.getStyleClass().addAll("settings-read-only", Styles.WARNING);
            readOnly.setMaxWidth(Double.MAX_VALUE);
            content.setTop(readOnly);
            pageHolder.setDisable(true);
        }
        problems.getStyleClass().add("settings-problems");
        content.setBottom(problems);

        getDialogPane().setContent(content);
        /* A minimum, not only a preference: the dialog window otherwise opens at its default width. */
        getDialogPane().setMinSize(880, 620);
        getDialogPane().setPrefSize(880, 620);
        getDialogPane().getStyleClass().add("settings-dialog");
        if (options.editable())
            getDialogPane().getButtonTypes().setAll(save, ButtonType.CANCEL);
        else
            getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);

        /* Revalidate whenever anything changes. */
        watch(name.textProperty(), osType.valueProperty(), description.textProperty(), memory.valueProperty(),
              cpus.valueProperty(), firmware.valueProperty(), tpm.valueProperty(), utc.selectedProperty(),
              graphics.valueProperty(), vram.valueProperty(), monitors.valueProperty(), accel3d.selectedProperty(),
              audioOn.selectedProperty(), audioController.valueProperty(), audioIn.selectedProperty(),
              audioOut.selectedProperty(), usb.selectedToggleProperty(), folders);
        boot.forEach(b -> watch(b.valueProperty()));
        storage.forEach(c -> watch(c.devices()));
        for (NicControls n : nics)
            watch(n.enabled().selectedProperty(), n.attachment().valueProperty(), n.network().valueProperty(),
                  n.network().getEditor().textProperty(), n.type().valueProperty(), n.mac().textProperty(),
                  n.cable().selectedProperty());
        revalidate();

        setResultConverter(b -> b == save ? collect() : null);
    }

    /** The settings the dialog was opened with. */
    MachineSettings original()
    {
        return original;
    }

    /** Shows the named section; used by DevCapture. */
    void showSection(String section)
    {
        if (getDialogPane().getContent() instanceof BorderPane b && b.getLeft() instanceof ListView<?> list)
            ((ListView<String>) list).getSelectionModel().select(section);
    }

    /** The settings as the controls show them now. */
    MachineSettings collect()
    {
        OsTypeInfo os = osType.getValue();
        MachineSettings.General general = new MachineSettings.General(
                name.getText().strip(), os != null ? os.id() : original.general().osTypeId(), description.getText());
        MachineSettings.SystemSettings system = new MachineSettings.SystemSettings(
                memory.getValue(), cpus.getValue(), firmware.getValue(), boot.stream().map(ComboBox::getValue).toList(),
                tpm.getValue(), utc.isSelected());
        MachineSettings.Display display = new MachineSettings.Display(vram.getValue(), monitors.getValue(),
                                                                      graphics.getValue(),
                                                                      accel3d.isSelected() && !accel3d.isDisabled());
        List<Controller> ctrls = storage.stream()
                                        .map(c -> new Controller(c.base().name(), c.base().bus(), c.base().type(),
                                                                 c.base().portCount(), List.copyOf(c.devices())))
                                        .toList();
        MachineSettings.Audio audio = new MachineSettings.Audio(audioOn.isSelected(), audioController.getValue(),
                                                                audioIn.isSelected(), audioOut.isSelected());
        List<Adapter> network = nics.stream().map(this::collectNic).toList();
        String usbType = usb.getSelectedToggle() != null ? (String) usb.getSelectedToggle().getUserData()
                                                         : original.usbController();
        return new MachineSettings(general, system, display, ctrls, audio, network, usbType, List.copyOf(folders));
    }

    private Adapter collectNic(NicControls n)
    {
        String net = n.network().isEditable() ? n.network().getEditor().getText() : n.network().getValue();
        /* Main reports MACs as 12 upper-case hex digits; accept typed separators and keep that form. */
        String mac = n.mac().getText().strip().replace(":", "").replace("-", "").toUpperCase();
        return new Adapter(n.slot(), n.enabled().isSelected(), n.attachment().getValue(),
                           net == null ? "" : net.strip(), n.type().getValue(), mac, n.cable().isSelected());
    }

    private void revalidate()
    {
        /* 3D depends on the controller; the VRAM limit depends on both. */
        boolean can3d = options.controllersWith3d().contains(graphics.getValue());
        accel3d.setDisable(!can3d);
        SettingsOptions.VramRange r = options.vramRanges().get(graphics.getValue());
        if (r != null && vram.getValueFactory() instanceof SpinnerValueFactory.IntegerSpinnerValueFactory f)
        {
            f.setMin((int) r.min());
            f.setMax((int) (accel3d.isSelected() && can3d ? r.max3d() : r.max()));
        }
        audioController.setDisable(!audioOn.isSelected());
        audioIn.setDisable(!audioOn.isSelected());
        audioOut.setDisable(!audioOn.isSelected());

        List<String> found = options.editable() ? SettingsCheck.problems(collect(), options, otherNames) : List.of();
        problems.getChildren().clear();
        int shown = Math.min(found.size(), 4);
        for (int i = 0; i < shown; i++)
        {
            Label l = new Label(found.get(i), Icons.of(Material2OutlinedMZ.WARNING));
            l.setWrapText(true);
            l.getStyleClass().add(Styles.DANGER);
            problems.getChildren().add(l);
        }
        if (found.size() > shown)
            problems.getChildren().add(new Label("… and " + (found.size() - shown) + " more."));
        problems.setVisible(!found.isEmpty());
        problems.setManaged(!found.isEmpty());
        Node saveButton = getDialogPane().lookupButton(save);
        if (saveButton != null)
            saveButton.setDisable(!found.isEmpty());
    }

    private void watch(Observable... observables)
    {
        for (Observable o : observables)
            o.addListener(x -> revalidate());
    }

    /* ------------------------------------------------------------------ */
    /* Pages                                                              */
    /* ------------------------------------------------------------------ */

    private Node generalPage()
    {
        GridPane g = form();
        row(g, 0, "Name", name);
        row(g, 1, "Type and version", osType);
        row(g, 2, "Description", description);
        osType.setMaxWidth(Double.MAX_VALUE);
        return g;
    }

    private Node systemPage()
    {
        GridPane g = form();
        row(g, 0, "Base memory", withNote(memory, "MB  (the host has " + gigabytes(options.hostMemoryMb()) + ")"));
        row(g, 1, "Processors", withNote(cpus, "(the host has " + options.hostCpus() + ")"));
        row(g, 2, "Firmware", firmware);
        HBox order = new HBox(8);
        for (int i = 0; i < boot.size(); i++)
            order.getChildren().add(new VBox(2, muted((i + 1) + "."), boot.get(i)));
        row(g, 3, "Boot order", order);
        row(g, 4, "TPM", tpm);
        row(g, 5, "", utc);
        return g;
    }

    private Node displayPage()
    {
        GridPane g = form();
        row(g, 0, "Graphics controller", graphics);
        row(g, 1, "Video memory", withNote(vram, "MB"));
        row(g, 2, "Monitors", monitors);
        row(g, 3, "", accel3d);
        return g;
    }

    private Node storagePage()
    {
        storageTree.setShowRoot(false);
        storageTree.setCellFactory(v -> new StorageCell());
        rebuildStorageTree(null);

        Button addDvd = new Button("Optical Drive", Icons.of(Material2OutlinedAL.ALBUM));
        Button addDisk = new Button("Hard Disk…", Icons.of(Material2OutlinedMZ.STORAGE));
        Button choose = new Button("Choose Disk Image…", Icons.of(Material2OutlinedAL.INSERT_DRIVE_FILE));
        Button eject = new Button("Eject", Icons.of(Material2OutlinedAL.EJECT));
        Button remove = new Button("Remove", Icons.of(Material2OutlinedAL.DELETE));
        for (Button b : new Button[] { addDvd, addDisk, choose, eject, remove })
            b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        Label addLabel = muted("Add:");

        Runnable update = () ->
        {
            Object sel = selectedStorage();
            StorageController c = controllerOf(sel);
            addDvd.setDisable(c == null || freeSlot(c, "DVD") == null);
            addDisk.setDisable(c == null || freeSlot(c, "HardDisk") == null);
            boolean removable = sel instanceof Device dev && !dev.attachment().type().equals("HardDisk");
            choose.setDisable(!removable);
            eject.setDisable(!(removable && !((Device) sel).attachment().mediumLocation().isEmpty()));
            remove.setDisable(!(sel instanceof Device));
        };
        storageTree.getSelectionModel().selectedItemProperty().subscribe(i -> update.run());

        addDvd.setOnAction(e ->
        {
            StorageController c = controllerOf(selectedStorage());
            int[] slot = freeSlot(c, "DVD");
            Attachment a = new Attachment(slot[0], slot[1], "DVD", "", "");
            c.devices().add(a);
            rebuildStorageTree(new Device(c, a));
        });
        addDisk.setOnAction(e ->
        {
            StorageController c = controllerOf(selectedStorage());
            File f = chooseFile("Choose a hard disk image", "Disk images", "*.vdi", "*.vmdk", "*.vhd", "*.vhdx",
                                "*.hdd", "*.qcow", "*.qcow2", "*.qed");
            if (f == null)
                return;
            int[] slot = freeSlot(c, "HardDisk");
            Attachment a = new Attachment(slot[0], slot[1], "HardDisk", f.getAbsolutePath(), f.getName());
            c.devices().add(a);
            rebuildStorageTree(new Device(c, a));
        });
        choose.setOnAction(e ->
        {
            if (!(selectedStorage() instanceof Device d))
                return;
            boolean floppy = d.attachment().type().equals("Floppy");
            File f = floppy ? chooseFile("Choose a floppy image", "Floppy images", "*.img", "*.ima", "*.dsk", "*.flp")
                            : chooseFile("Choose an optical disk image", "Disk images", "*.iso", "*.dmg", "*.cdr");
            if (f != null)
                replace(d, new Attachment(d.attachment().port(), d.attachment().device(), d.attachment().type(),
                                          f.getAbsolutePath(), f.getName()));
        });
        eject.setOnAction(e ->
        {
            if (selectedStorage() instanceof Device d)
                replace(d, new Attachment(d.attachment().port(), d.attachment().device(), d.attachment().type(),
                                          "", ""));
        });
        remove.setOnAction(e ->
        {
            if (selectedStorage() instanceof Device d)
            {
                d.controller().devices().remove(d.attachment());
                rebuildStorageTree(null);
            }
        });
        update.run();

        Label note = muted("Hard Disk… attaches an existing disk file. Remove detaches a disk and keeps its file.");
        note.setWrapText(true);
        note.setMaxWidth(Double.MAX_VALUE);
        note.setMinHeight(Region.USE_PREF_SIZE);
        ToolBar bar = new ToolBar(addLabel, addDvd, addDisk, new javafx.scene.control.Separator(
                javafx.geometry.Orientation.VERTICAL), choose, eject, new Spacer(), remove);
        bar.getStyleClass().add("settings-toolbar");
        VBox box = new VBox(8, bar, storageTree, note);
        VBox.setVgrow(storageTree, Priority.ALWAYS);
        return box;
    }

    private Node audioPage()
    {
        GridPane g = form();
        row(g, 0, "", audioOn);
        row(g, 1, "Audio controller", audioController);
        row(g, 2, "", audioOut);
        row(g, 3, "", audioIn);
        return g;
    }

    private Node networkPage(List<Adapter> adapters)
    {
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        for (Adapter a : adapters)
        {
            CheckBox enabled = new CheckBox("Enable network adapter");
            enabled.setSelected(a.enabled());
            List<String> kinds = new ArrayList<>(PICKABLE);
            if (!options.hostOnlyNetworks().isEmpty())
                kinds.add("HostOnlyNetwork");
            ComboBox<String> attachment = choice(kinds, ATTACH, a.attachment());
            ComboBox<String> network = new ComboBox<>();
            network.setMaxWidth(Double.MAX_VALUE);
            ComboBox<String> type = choice(options.networkAdapterTypes(), NIC, a.adapterType());
            TextField mac = new TextField(a.mac());
            mac.setPrefColumnCount(14);
            Button regenerate = new Button(null, Icons.of(Material2OutlinedAL.AUTORENEW));
            regenerate.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_ICON);
            regenerate.setTooltip(new javafx.scene.control.Tooltip("Generate a new MAC address"));
            regenerate.setOnAction(e -> mac.setText(randomMac()));
            CheckBox cable = new CheckBox("Cable connected");
            cable.setSelected(a.cableConnected());
            NicControls n = new NicControls(a.slot(), enabled, attachment, network, type, mac, cable);
            nics.add(n);

            Label networkLabel = new Label("Name");
            attachment.valueProperty().subscribe((was, now) -> fillNetworkNames(n, networkLabel,
                                                                                 was == null ? a.networkName() : ""));
            fillNetworkNames(n, networkLabel, a.networkName());

            GridPane g = form();
            row(g, 0, "", enabled);
            row(g, 1, "Attached to", attachment);
            g.add(networkLabel, 0, 2);
            g.add(network, 1, 2);
            row(g, 3, "Adapter type", type);
            row(g, 4, "MAC address", new HBox(6, mac, regenerate));
            row(g, 5, "", cable);
            for (Node child : g.getChildren())
                if (child != enabled && GridPane.getColumnIndex(child) == 1)
                    child.disableProperty().bind(enabled.selectedProperty().not());
            networkLabel.disableProperty().bind(enabled.selectedProperty().not());
            g.setPadding(new Insets(14, 0, 0, 0));
            tabs.getTabs().add(new Tab("Adapter " + (a.slot() + 1), g));
        }
        return tabs;
    }

    /** Offers the names that fit the attachment type; keeps current when it still fits. */
    private void fillNetworkNames(NicControls n, Label label, String current)
    {
        String kind = n.attachment().getValue();
        List<String> names = switch (kind == null ? "" : kind)
        {
            case "Bridged", "HostOnly" -> kind.equals("Bridged") ? options.bridgedInterfaces()
                                                                 : options.hostOnlyInterfaces();
            case "Internal" -> options.internalNetworks();
            case "NATNetwork" -> options.natNetworks();
            case "HostOnlyNetwork" -> options.hostOnlyNetworks();
            default -> List.of();
        };
        label.setText(switch (kind == null ? "" : kind)
        {
            case "Bridged", "HostOnly" -> "Interface";
            case "Internal", "NATNetwork", "HostOnlyNetwork" -> "Network";
            default -> "Name";
        });
        boolean needsName = !names.isEmpty() || "Internal".equals(kind) || "Bridged".equals(kind)
                            || "HostOnly".equals(kind) || "NATNetwork".equals(kind) || "HostOnlyNetwork".equals(kind);
        ComboBox<String> combo = n.network();
        combo.setEditable("Internal".equals(kind));
        combo.getItems().setAll(names);
        String value = current != null && !current.isEmpty() ? current
                       : "Internal".equals(kind) ? (names.isEmpty() ? "intnet" : names.get(0))
                       : names.isEmpty() ? "" : names.get(0);
        if (!value.isEmpty() && !combo.getItems().contains(value) && !combo.isEditable())
            combo.getItems().add(0, value);
        combo.setValue(value.isEmpty() ? null : value);
        if (combo.isEditable())
            combo.getEditor().setText(value);
        combo.setPromptText(needsName && names.isEmpty() && !combo.isEditable() ? "None available on this host" : "");
        combo.setVisible(needsName);
        label.setVisible(needsName);
    }

    private Node usbPage(String current)
    {
        VBox box = new VBox(10);
        for (String type : options.usbControllers())
        {
            RadioButton r = new RadioButton(USB.getOrDefault(type, type));
            r.setUserData(type);
            r.setToggleGroup(usb);
            r.setSelected(type.equals(current));
            box.getChildren().add(r);
        }
        Label note = muted("USB 2.0 and 3.0 controllers may need the VirtualBox Extension Pack on release builds.");
        note.setWrapText(true);
        box.getChildren().add(note);
        return box;
    }

    private Node sharedFoldersPage()
    {
        TableView<MachineSettings.SharedFolder> table = new TableView<>(folders);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(muted("No shared folders. Add one to see a host folder inside the guest."));
        table.getColumns().add(column("Name", 110, f -> f.name()));
        table.getColumns().add(column("Path", 250, f -> f.hostPath()));
        table.getColumns().add(column("Access", 80, f -> f.writable() ? "Full" : "Read-only"));
        table.getColumns().add(column("Auto-mount", 95, f -> f.autoMount() ? "Yes" : "No"));
        table.getColumns().add(column("Mount point", 110, f -> f.mountPoint()));

        Button add = new Button("Add…", Icons.of(Material2OutlinedAL.ADD));
        Button edit = new Button("Edit…", Icons.of(Material2OutlinedAL.EDIT));
        Button remove = new Button("Remove", Icons.of(Material2OutlinedAL.DELETE));
        for (Button b : new Button[] { add, edit, remove })
            b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        edit.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        remove.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        add.setOnAction(e -> editFolder(null).ifPresent(folders::add));
        edit.setOnAction(e ->
        {
            MachineSettings.SharedFolder f = table.getSelectionModel().getSelectedItem();
            editFolder(f).ifPresent(n -> folders.set(folders.indexOf(f), n));
        });
        table.setRowFactory(v ->
        {
            javafx.scene.control.TableRow<MachineSettings.SharedFolder> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(e ->
            {
                if (e.getClickCount() == 2 && !row.isEmpty())
                    edit.fire();
            });
            return row;
        });
        remove.setOnAction(e -> folders.remove(table.getSelectionModel().getSelectedItem()));

        ToolBar bar = new ToolBar(add, edit, new Spacer(), remove);
        bar.getStyleClass().add("settings-toolbar");
        VBox box = new VBox(8, bar, table);
        VBox.setVgrow(table, Priority.ALWAYS);
        return box;
    }

    private java.util.Optional<MachineSettings.SharedFolder> editFolder(MachineSettings.SharedFolder f)
    {
        Dialog<MachineSettings.SharedFolder> d = new Dialog<>();
        d.initOwner(getDialogPane().getScene().getWindow());
        d.setTitle(f == null ? "Add Shared Folder" : "Edit Shared Folder");
        TextField path = new TextField(f == null ? "" : f.hostPath());
        path.setPrefColumnCount(28);
        TextField folderName = new TextField(f == null ? "" : f.name());
        CheckBox readOnly = new CheckBox("Read-only");
        readOnly.setSelected(f != null && !f.writable());
        CheckBox autoMount = new CheckBox("Auto-mount");
        autoMount.setSelected(f == null || f.autoMount());
        TextField mountPoint = new TextField(f == null ? "" : f.mountPoint());
        mountPoint.setPromptText("Default for the guest");
        Button browse = new Button("Browse…");
        browse.setOnAction(e ->
        {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Choose a folder to share");
            File dir = chooser.showDialog(d.getDialogPane().getScene().getWindow());
            if (dir == null)
                return;
            path.setText(dir.getAbsolutePath());
            if (folderName.getText().isBlank())
                folderName.setText(dir.getName());
        });
        GridPane g = form();
        HBox pathRow = new HBox(6, path, browse);
        HBox.setHgrow(path, Priority.ALWAYS);
        row(g, 0, "Folder path", pathRow);
        row(g, 1, "Folder name", folderName);
        row(g, 2, "Mount point", mountPoint);
        row(g, 3, "", readOnly);
        row(g, 4, "", autoMount);
        d.getDialogPane().setContent(g);
        ButtonType ok = new ButtonType(f == null ? "Add" : "OK", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().setAll(ok, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ok).disableProperty().bind(path.textProperty().isEmpty()
                                                                      .or(folderName.textProperty().isEmpty()));
        d.setResultConverter(b -> b == ok ? new MachineSettings.SharedFolder(folderName.getText().strip(),
                                                                             path.getText().strip(),
                                                                             !readOnly.isSelected(),
                                                                             autoMount.isSelected(),
                                                                             mountPoint.getText().strip())
                                          : null);
        return d.showAndWait();
    }

    /* ------------------------------------------------------------------ */
    /* Storage helpers                                                    */
    /* ------------------------------------------------------------------ */

    private Object selectedStorage()
    {
        TreeItem<Object> item = storageTree.getSelectionModel().getSelectedItem();
        return item == null ? null : item.getValue();
    }

    private static StorageController controllerOf(Object selected)
    {
        if (selected instanceof StorageController c)
            return c;
        if (selected instanceof Device d)
            return d.controller();
        return null;
    }

    /** The first free {port, device} on c for the type, or null if it has none or cannot take the type. */
    private int[] freeSlot(StorageController c, String type)
    {
        SettingsOptions.Bus bus = options.buses().get(c.base().bus());
        if (bus == null || !bus.deviceTypes().contains(type))
            return null;
        for (int port = 0; port < bus.maxPorts(); port++)
            for (int dev = 0; dev < bus.devicesPerPort(); dev++)
            {
                final int p = port, d = dev;
                if (c.devices().stream().noneMatch(a -> a.port() == p && a.device() == d))
                    return new int[] { port, dev };
            }
        return null;
    }

    private void replace(Device d, Attachment now)
    {
        ObservableList<Attachment> list = d.controller().devices();
        list.set(list.indexOf(d.attachment()), now);
        rebuildStorageTree(new Device(d.controller(), now));
    }

    private void rebuildStorageTree(Device select)
    {
        TreeItem<Object> root = new TreeItem<>();
        TreeItem<Object> toSelect = null;
        for (StorageController c : storage)
        {
            TreeItem<Object> ci = new TreeItem<>(c);
            ci.setExpanded(true);
            List<Attachment> sorted = new ArrayList<>(c.devices());
            sorted.sort(Comparator.comparingInt(Attachment::port).thenComparingInt(Attachment::device));
            for (Attachment a : sorted)
            {
                TreeItem<Object> ai = new TreeItem<>(new Device(c, a));
                ci.getChildren().add(ai);
                if (select != null && select.controller() == c && select.attachment().equals(a))
                    toSelect = ai;
            }
            root.getChildren().add(ci);
        }
        storageTree.setRoot(root);
        if (toSelect != null)
            storageTree.getSelectionModel().select(toSelect);
        else if (!root.getChildren().isEmpty())
            storageTree.getSelectionModel().select(root.getChildren().get(0));
    }

    private File chooseFile(String title, String what, String... patterns)
    {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter(what, patterns),
                                             new FileChooser.ExtensionFilter("All files", "*"));
        return chooser.showOpenDialog(getDialogPane().getScene().getWindow());
    }

    private final class StorageCell extends TreeCell<Object>
    {
        @Override
        protected void updateItem(Object item, boolean empty)
        {
            super.updateItem(item, empty);
            if (empty || item == null)
            {
                setText(null);
                setGraphic(null);
                return;
            }
            if (item instanceof StorageController c)
            {
                Label n = new Label("Controller: " + c.base().name());
                n.getStyleClass().add(Styles.TEXT_BOLD);
                HBox box = new HBox(8, Icons.of(Material2OutlinedMZ.STORAGE), n, muted(c.base().type()));
                box.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(box);
                return;
            }
            Attachment a = ((Device) item).attachment();
            Ikon icon = switch (a.type())
            {
                case "DVD" -> Material2OutlinedAL.ALBUM;
                case "Floppy" -> Material2OutlinedMZ.SAVE;
                default -> Material2OutlinedMZ.STORAGE;
            };
            String label = a.mediumLocation().isEmpty() ? "Empty" : a.mediumName().isEmpty()
                                                                    ? new File(a.mediumLocation()).getName()
                                                                    : a.mediumName();
            String kind = switch (a.type())
            {
                case "DVD" -> "Optical drive";
                case "Floppy" -> "Floppy drive";
                default -> "Hard disk";
            };
            Label main = new Label(label);
            Label sub = muted(kind + " · port " + a.port() + ", device " + a.device()
                              + (a.mediumLocation().isEmpty() ? "" : " · " + a.mediumLocation()));
            HBox box = new HBox(8, Icons.of(icon), new VBox(1, main, sub));
            box.setAlignment(Pos.CENTER_LEFT);
            setText(null);
            setGraphic(box);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Small helpers                                                      */
    /* ------------------------------------------------------------------ */

    private static final class OsCell extends ListCell<OsTypeInfo>
    {
        @Override
        protected void updateItem(OsTypeInfo t, boolean empty)
        {
            super.updateItem(t, empty);
            setText(empty || t == null ? null : t.description());
            setGraphic(empty || t == null ? null : Icons.os(t.id(), 18));
        }
    }

    private static GridPane form()
    {
        GridPane g = new GridPane();
        g.setHgap(14);
        g.setVgap(12);
        ColumnConstraints keys = new ColumnConstraints();
        keys.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(keys, values);
        return g;
    }

    private static void row(GridPane g, int row, String key, Node value)
    {
        if (!key.isEmpty())
            g.add(new Label(key), 0, row);
        g.add(value, 1, row);
    }

    private static Node withNote(Node control, String note)
    {
        HBox box = new HBox(10, control, muted(note));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static Label muted(String text)
    {
        Label l = new Label(text);
        l.getStyleClass().add(Styles.TEXT_MUTED);
        return l;
    }

    private static <T> TableColumn<T, String> column(String title, double width,
                                                     java.util.function.Function<T, String> value)
    {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyStringWrapper(value.apply(cd.getValue())));
        return c;
    }

    /** A spinner that also takes typed values as they are typed, not only on Enter. */
    private static Spinner<Integer> intSpinner(long min, long max, long value, int step)
    {
        int lo = (int) Math.min(min, value), hi = (int) Math.max(max, value);
        Spinner<Integer> s = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(lo, hi, (int) value, step));
        s.setEditable(true);
        s.setPrefWidth(150);
        s.setMinWidth(Region.USE_PREF_SIZE);
        s.getEditor().textProperty().addListener((o, was, text) ->
        {
            try
            {
                int v = Integer.parseInt(text.strip());
                if (v != s.getValue())
                    s.getValueFactory().setValue(v);
            }
            catch (NumberFormatException ignored)
            {
                /* Wait for a number. */
            }
        });
        return s;
    }

    /** A combo box of Main enum names shown with friendly labels; keeps current even if not offered. */
    private static ComboBox<String> choice(List<String> values, Map<String, String> names, String current)
    {
        ComboBox<String> c = new ComboBox<>();
        c.getItems().setAll(values);
        if (current != null && !c.getItems().contains(current))
            c.getItems().add(current);
        c.setValue(current);
        c.setConverter(new StringConverter<>()
        {
            @Override public String toString(String s) { return s == null ? "" : names.getOrDefault(s, s); }
            @Override public String fromString(String s) { return s; }
        });
        return c;
    }

    private static Map<String, String> labels(String... pairs)
    {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2)
            m.put(pairs[i], pairs[i + 1]);
        return m;
    }

    private static String gigabytes(long mb)
    {
        return String.format(java.util.Locale.ROOT, "%.1f GB", mb / 1024.0);
    }

    /** A random MAC with the VirtualBox prefix 08:00:27, as the Qt GUI generates them. */
    private static String randomMac()
    {
        byte[] b = new byte[3];
        new SecureRandom().nextBytes(b);
        return "080027" + HexFormat.of().withUpperCase().formatHex(b);
    }
}
