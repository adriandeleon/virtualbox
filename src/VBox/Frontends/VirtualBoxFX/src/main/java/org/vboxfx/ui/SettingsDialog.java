package org.vboxfx.ui;

import java.io.File;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import javafx.beans.Observable;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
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
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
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
import org.vboxfx.api.MachineSettings.BandwidthGroup;
import org.vboxfx.api.MachineSettings.Controller;
import org.vboxfx.api.MachineSettings.PortForward;
import org.vboxfx.api.MachineSettings.UsbFilter;
import org.vboxfx.api.MediumChoice;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.BandwidthCheck;
import org.vboxfx.model.SettingsCheck;
import org.vboxfx.model.SettingLabels;
import org.vboxfx.model.StorageCheck;

/**
 * Machine settings, laid out like the Qt settings dialog: sections on the left,
 * the page on the right, problems in words at the bottom. The dialog only edits
 * plain values; its result is the edited MachineSettings, which the caller hands
 * to VBoxClient.applySettings together with the original and access().
 *
 * For a running or saved machine only what Main allows in that state is
 * enabled (see SettingsOptions.Access and SettingsCheck.lockedChanges), with
 * a note above the pages saying so.
 */
final class SettingsDialog extends Dialog<MachineSettings>
{
    private static final Map<String, String> POINTING = labels(
            "PS2Mouse", "PS/2 Mouse", "USBMouse", "USB Mouse", "USBTablet", "USB Tablet",
            "ComboMouse", "PS/2 and USB Mouse", "USBMultiTouch", "USB Multi-Touch Tablet",
            "USBMultiTouchScreenPlusPad", "USB Multi-Touch Screen and Pad");
    private static final Map<String, String> KEYBOARDS = labels(
            "PS2Keyboard", "PS/2 Keyboard", "USBKeyboard", "USB Keyboard", "ComboKeyboard", "PS/2 and USB Keyboard",
            "None", "None");
    private static final Map<String, String> UARTS = labels("U16450", "16450", "U16550A", "16550A", "U16750",
                                                            "16750");
    private static final Map<String, String> ENGINES = labels(
            "Default", "Default", "HwVirt", "Hardware virtualization (VT-x/AMD-V)",
            "NativeApi", "Native API (the host's hypervisor, such as KVM)", "Interpreter", "Interpreter",
            "Recompiler", "Recompiler");
    private static final Map<String, String> SHARING = labels("Disabled", "Disabled", "HostToGuest", "Host to guest",
                                                              "GuestToHost", "Guest to host",
                                                              "Bidirectional", "Bidirectional");
    private static final List<String> PROMISC_POLICIES = List.of("Deny", "AllowNetwork", "AllowAll");
    private static final Map<String, String> PROMISC = labels("Deny", "Deny", "AllowNetwork", "Allow VMs",
                                                              "AllowAll", "Allow All");
    private static final Map<String, String> AUTH = labels("Null", "None", "External", "External (host)",
                                                           "Guest", "Guest");
    private static final Map<String, String> RECORDING_MODES = labels("VideoAudio", "Video and audio",
                                                                      "Video", "Video only", "Audio", "Audio only");
    private static final Map<String, String> REMOTE = labels("", "Any", "yes", "Yes", "no", "No");
    private static final Map<String, String> VRDE_SECURITY = labels("TLS", "TLS", "RDP", "RDP (not encrypted)",
                                                                    "NEGOTIATE", "Negotiate (TLS or RDP)");
    private static final Map<String, String> AUDIO_QUALITY = labels("low", "Low (8 kHz mono)",
                                                                    "med", "Medium (22 kHz stereo)",
                                                                    "high", "High (48 kHz stereo)");
    private static final Map<String, String> CIPHERS = labels("", "Leave unchanged",
                                                              "AES-XTS256-PLAIN64", "AES-XTS256-PLAIN64 (256 bits)",
                                                              "AES-XTS128-PLAIN64", "AES-XTS128-PLAIN64 (128 bits)");
    private static final String USER_DEFINED = "User-defined";
    /** The standard COM ports (IRQ, I/O port), as the Qt GUI offers them. */
    private static final List<long[]> COM_PORTS = List.of(new long[] { 4, 0x3F8 }, new long[] { 3, 0x2F8 },
                                                          new long[] { 4, 0x3E8 }, new long[] { 3, 0x2E8 });
    /** The order buses are offered in the Add Controller menu. */
    private static final List<String> BUS_ORDER = List.of("IDE", "SATA", "SCSI", "SAS", "PCIe", "VirtioSCSI", "USB",
                                                          "Floppy");
    private static final long GB = 1024L * 1024 * 1024;

    /** The bandwidth group choice for "in no group". */
    private static final String NO_GROUP = "None";

    private static final Map<String, String> DISK_FORMATS = Map.of(
            "VDI", "VDI (VirtualBox Disk Image)", "VMDK", "VMDK (Virtual Machine Disk)",
            "VHD", "VHD (Virtual Hard Disk)");
    /** Attachment types the user can pick, with HostOnlyNetwork and Generic; Cloud is shown only if already set. */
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
    private final ComboBox<String> clipboard;
    private final ComboBox<String> dragAndDrop;
    private final CheckBox encryptOn = new CheckBox("Enable disk encryption");
    private final ComboBox<String> cipher;
    private final PasswordField newPassword = new PasswordField();
    private final PasswordField confirmPassword = new PasswordField();
    /** For a machine whose disks are encrypted: a field for each password they take, by its id. */
    private final Map<String, PasswordField> currentPasswords = new LinkedHashMap<>();
    /* System */
    private final Spinner<Integer> memory;
    private final Spinner<Integer> cpus;
    private final ComboBox<String> firmware;
    private final List<ComboBox<String>> boot = new ArrayList<>();
    private final ComboBox<String> tpm;
    private final CheckBox utc = new CheckBox("Hardware clock in UTC time");
    private final ComboBox<String> chipset;
    private final ComboBox<String> pointing;
    private final ComboBox<String> keyboard;
    private final CheckBox ioApic = new CheckBox("Enable I/O APIC");
    private final CheckBox secureBoot = new CheckBox("Enable Secure Boot");
    private final Button resetKeys = new Button("Reset Keys to Default", Icons.of(Material2OutlinedAL.AUTORENEW));
    /** Set once the user confirmed Reset Keys to Default; the keys are enrolled on save. */
    private boolean resetSecureBootKeys;
    private final CheckBox cpuHotPlug = new CheckBox("Enable CPU hot-plug");
    /** One per processor the machine can have, with CPU hot-plug: whether it is attached. */
    private final List<CheckBox> cpuChecks = new ArrayList<>();
    private final FlowPane cpuBox = new FlowPane(10, 6);
    private final TextField paravirtDebug = new TextField();
    private final Spinner<Integer> executionCap;
    private final CheckBox pae = new CheckBox("Enable PAE/NX");
    private final CheckBox nestedHwVirt = new CheckBox("Enable nested VT-x/AMD-V");
    private final ComboBox<String> paravirt;
    private final CheckBox nestedPaging = new CheckBox("Enable nested paging");
    private final ComboBox<String> engine;
    /* Display */
    private final ComboBox<String> graphics;
    private final Spinner<Integer> vram;
    private final Spinner<Integer> monitors;
    private final CheckBox accel3d = new CheckBox("Enable 3D acceleration");
    /* Storage */
    private final List<StorageController> storage = new ArrayList<>();
    private final TreeView<Object> storageTree = new TreeView<>();
    private final VBox storageDetails = new VBox(12);
    /* Audio */
    private final CheckBox audioOn = new CheckBox("Enable audio");
    private final ComboBox<String> audioController;
    private final CheckBox audioOut = new CheckBox("Enable audio output");
    private final CheckBox audioIn = new CheckBox("Enable audio input");
    private final ComboBox<String> audioDriver;
    /* Network */
    private final List<NicControls> nics = new ArrayList<>();
    /** The bandwidth groups as the dialog has them; disks and adapters name theirs. */
    private final ObservableList<BandwidthGroup> bandwidth = FXCollections.observableArrayList();
    /** The media VirtualBox knows for a device type, for the picker; null: only files can be chosen. */
    private Function<String, CompletableFuture<List<MediumChoice>>> mediaSource;
    /* USB */
    private final ToggleGroup usb = new ToggleGroup();
    /* Shared folders */
    private final ObservableList<MachineSettings.SharedFolder> folders = FXCollections.observableArrayList();

    private final ObservableList<UsbFilter> usbFilters = FXCollections.observableArrayList();

    private final List<SerialControls> serials = new ArrayList<>();

    private final CheckBox vrdeOn = new CheckBox("Enable server");
    private final TextField vrdePorts = new TextField();
    private final ComboBox<String> vrdeAuth;
    private final Spinner<Integer> vrdeTimeout;
    private final CheckBox vrdeMulti = new CheckBox("Allow multiple connections");
    private final ComboBox<String> vrdeSecurity;
    private final TextField vrdeAddress = new TextField();
    private final CheckBox vrdeVideo = new CheckBox("Send video as a compressed stream");
    private final Spinner<Integer> vrdeQuality;

    private final CheckBox recordingOn = new CheckBox("Enable recording");
    private final ComboBox<String> recordingMode;
    private final String recordingModeAtOpen;
    private final TextField recordingFile = new TextField();
    private final Spinner<Integer> recordingWidth;
    private final Spinner<Integer> recordingHeight;
    private final Spinner<Integer> recordingFps;
    private final Spinner<Integer> recordingKbps;
    private final List<CheckBox> recordingScreens = new ArrayList<>();
    private final ComboBox<String> recordingAudio;
    private final Spinner<Integer> recordingMaxSeconds;
    private final Spinner<Integer> recordingMaxMb;

    private final WindowPage window;

    /** The tabs of the pages that have them, for showSection("PAGE/TAB"). */
    private final Map<String, TabPane> sectionTabs = new HashMap<>();

    /** A controller as the dialog has it: its settings so far and its devices. Compared by identity. */
    private static final class StorageController
    {
        private Controller base;
        private final ObservableList<Attachment> devices;

        StorageController(Controller base, List<Attachment> devices)
        {
            this.base = base;
            this.devices = FXCollections.observableArrayList(devices);
        }

        Controller base()
        {
            return base;
        }

        ObservableList<Attachment> devices()
        {
            return devices;
        }

        void edit(String newName, String type, long ports, boolean hostIoCache)
        {
            base = new Controller(newName, base.bus(), type, ports, hostIoCache, base.originalName(), List.of());
        }

        /** Puts the controller on another bus; the devices must already have slots there. */
        void rebus(String bus, String type, long ports)
        {
            base = new Controller(base.name(), bus, type, ports, base.hostIoCache(), base.originalName(), List.of());
        }
    }

    /** A device row in the storage tree. */
    private record Device(StorageController controller, Attachment attachment) {}

    /** A place for a device in the slot list: a controller, port and device, named as in Qt. */
    private record Slot(StorageController controller, int port, int device)
    {
        @Override
        public String toString()
        {
            return controller.base().name() + ": " + StorageCheck.slotLabel(controller.base().bus(), port, device);
        }
    }

    private record NicControls(long slot, CheckBox enabled, ComboBox<String> attachment, ComboBox<String> network,
                               ComboBox<String> type, TextField mac, CheckBox cable, ComboBox<String> promiscuous,
                               ObservableList<PortForward> rules, ComboBox<String> bandwidth,
                               TextArea properties) {}

    private record SerialControls(long slot, CheckBox enabled, ComboBox<String> number, TextField irq, TextField io,
                                  ComboBox<String> mode, CheckBox connect, TextField path, ComboBox<String> uart) {}

    SettingsDialog(Window owner, MachineSettings settings, SettingsOptions options, List<OsTypeInfo> osTypes,
                   Set<String> otherNames)
    {
        this.original = settings;
        this.options = options;
        this.otherNames = otherNames;
        initOwner(owner);
        setTitle(settings.general().name() + " - Settings");
        setResizable(true);

        clipboard = choice(options.clipboardModes(), SHARING, settings.general().clipboard());
        dragAndDrop = choice(options.dndModes(), SHARING, settings.general().dragAndDrop());
        MachineSettings.DiskEncryption enc = settings.encryption();
        encryptOn.setSelected(enc.enabled());
        List<String> ciphers = new ArrayList<>(MachineSettings.DiskEncryption.CIPHERS);
        /* Disks with different ciphers can keep theirs, as with the Qt GUI's "Leave Unchanged". */
        if (enc.enabled() && enc.cipher().isEmpty())
            ciphers.add(0, "");
        else if (enc.enabled() && !ciphers.contains(enc.cipher()))
            ciphers.add(enc.cipher());
        cipher = choice(ciphers, CIPHERS, enc.enabled() ? enc.cipher() : ciphers.getFirst());
        for (String id : enc.passwordIds())
            currentPasswords.put(id, new PasswordField());

        MachineSettings.SystemSettings sys = settings.system();
        memory = intSpinner(options.minMemoryMb(), options.maxMemoryMb(), sys.memoryMb(), 128);
        cpus = intSpinner(options.minCpus(), options.maxCpus(), sys.cpus(), 1);
        firmware = choice(options.firmwareTypes(), SettingLabels.FIRMWARE, sys.firmware());
        for (String device : sys.bootOrder())
        {
            ComboBox<String> c = choice(options.bootDevices(), SettingLabels.BOOT, device);
            c.setPrefWidth(120);
            boot.add(c);
        }
        tpm = choice(options.tpmTypes(), SettingLabels.TPM, sys.tpm());
        utc.setSelected(sys.rtcUseUtc());
        chipset = choice(options.chipsets(), SettingLabels.CHIPSET, sys.chipset());
        pointing = choice(options.pointingDevices(), POINTING, sys.pointingDevice());
        keyboard = choice(withCurrent(options.keyboards(), sys.keyboard()), KEYBOARDS, sys.keyboard());
        cpuHotPlug.setSelected(sys.cpuHotPlug());
        setCpuChecks(sys.cpus(), sys.attachedIds());
        paravirtDebug.setText(sys.paravirtDebug());
        ioApic.setSelected(sys.ioApic());
        secureBoot.setSelected(sys.secureBoot());
        executionCap = intSpinner(1, 100, sys.executionCap(), 10);
        pae.setSelected(sys.pae());
        nestedHwVirt.setSelected(sys.nestedHwVirt());
        paravirt = choice(options.paravirtProviders(), SettingLabels.PARAVIRT, sys.paravirt());
        nestedPaging.setSelected(sys.nestedPaging());
        engine = choice(options.executionEngines(), ENGINES, sys.executionEngine());

        MachineSettings.Display d = settings.display();
        graphics = choice(options.graphicsControllers(), Map.of(), d.controller());
        vram = intSpinner(1, 256, d.vramMb(), 8);
        monitors = intSpinner(1, options.maxMonitors(), d.monitors(), 1);
        accel3d.setSelected(d.accelerate3d());

        MachineSettings.Audio a = settings.audio();
        audioOn.setSelected(a.enabled());
        audioDriver = choice(options.audioDrivers(), SettingLabels.AUDIO_DRIVER, a.driver());
        audioController = choice(options.audioControllers(), SettingLabels.AUDIO, a.controller());
        audioOut.setSelected(a.output());
        audioIn.setSelected(a.input());

        bandwidth.setAll(settings.bandwidthGroups());
        for (Controller c : settings.storage())
            storage.add(new StorageController(c, c.attachments()));
        folders.setAll(settings.sharedFolders());
        usbFilters.setAll(settings.usbFilters());

        MachineSettings.RemoteDisplay rd = settings.remoteDisplay();
        vrdeOn.setSelected(rd.enabled());
        vrdePorts.setText(rd.ports());
        vrdeAuth = choice(options.authTypes(), AUTH, rd.authType());
        vrdeTimeout = intSpinner(0, 600_000, rd.authTimeoutMs(), 1000);
        vrdeMulti.setSelected(rd.multipleConnections());
        vrdeSecurity = choice(withCurrent(List.copyOf(VRDE_SECURITY.keySet()), rd.securityMethod()), VRDE_SECURITY,
                              rd.securityMethod());
        vrdeAddress.setText(rd.address());
        vrdeVideo.setSelected(rd.videoChannel());
        vrdeQuality = intSpinner(10, 100, rd.videoQuality(), 5);

        MachineSettings.Recording rec = settings.recording();
        recordingOn.setSelected(rec.enabled());
        boolean canVideo = options.recordingFeatures().contains("Video");
        boolean canAudio = options.recordingFeatures().contains("Audio");
        List<String> modes = new ArrayList<>();
        if (canVideo && canAudio)
            modes.add("VideoAudio");
        if (canVideo)
            modes.add("Video");
        if (canAudio)
            modes.add("Audio");
        recordingModeAtOpen = rec.video() && rec.audio() ? "VideoAudio" : rec.audio() ? "Audio" : "Video";
        recordingMode = choice(modes, RECORDING_MODES, recordingModeAtOpen);
        recordingFile.setText(rec.file());
        recordingWidth = intSpinner(16, 2880, rec.width(), 16);
        recordingHeight = intSpinner(16, 1800, rec.height(), 16);
        recordingFps = intSpinner(1, 30, rec.fps(), 1);
        recordingKbps = intSpinner(32, 2048, rec.videoKbps(), 32);
        recordingAudio = choice(withCurrent(List.copyOf(AUDIO_QUALITY.keySet()), rec.audioProfile()), AUDIO_QUALITY,
                                rec.audioProfile());
        recordingMaxSeconds = intSpinner(0, Integer.MAX_VALUE, rec.maxSeconds(), 60);
        recordingMaxMb = intSpinner(0, Integer.MAX_VALUE, rec.maxMb(), 100);
        for (int i = 0; i < rec.screens().size(); i++)
        {
            CheckBox c = new CheckBox("Screen " + (i + 1));
            c.setSelected(rec.screens().get(i));
            recordingScreens.add(c);
        }

        name.setText(settings.general().name());
        description.setText(settings.general().description());
        description.setPrefRowCount(4);
        description.setWrapText(true);
        fillOsTypes(osType, osTypes, options.architecture(), settings.general().osTypeId());
        window = new WindowPage(settings.window());

        /* Pages */
        Map<String, Node> pages = new LinkedHashMap<>();
        pages.put("General", generalPage());
        pages.put("System", systemPage());
        pages.put("Display", displayPage());
        pages.put("Storage", storagePage());
        pages.put("Audio", audioPage());
        pages.put("Network", networkPage(settings.network()));
        pages.put("Serial Ports", lockedUnless(serialPage(settings.serialPorts()), full(), "powered off"));
        pages.put("USB", usbPage(settings.usbController()));
        pages.put("Shared Folders", lockedUnless(sharedFoldersPage(), full() || running(), "powered off or running"));
        pages.put("User Interface", window);
        Map<String, Ikon> icons = Map.of("General", Material2OutlinedAL.INFO,
                                         "System", Material2OutlinedAL.DEVELOPER_BOARD,
                                         "Display", Material2OutlinedAL.DESKTOP_WINDOWS,
                                         "Storage", Material2OutlinedMZ.STORAGE,
                                         "Audio", Material2OutlinedMZ.VOLUME_UP,
                                         "Network", Material2OutlinedMZ.SETTINGS_ETHERNET,
                                         "Serial Ports", Material2OutlinedMZ.SETTINGS_INPUT_COMPONENT,
                                         "USB", Material2OutlinedMZ.USB,
                                         "Shared Folders", Material2OutlinedAL.FOLDER_SHARED,
                                         "User Interface", Material2OutlinedMZ.WEB_ASSET);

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
        if (!full())
        {
            boolean editable = options.editable();
            Label note = new Label(options.accessNote(),
                                   Icons.of(editable ? Material2OutlinedAL.INFO : Material2OutlinedMZ.WARNING));
            note.setWrapText(true);
            note.getStyleClass().add(editable ? "settings-partial" : "settings-read-only");
            note.setMaxWidth(Double.MAX_VALUE);
            content.setTop(note);
            pageHolder.setDisable(!editable);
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
        watch(name.textProperty(), osType.valueProperty(), description.textProperty(), clipboard.valueProperty(),
              dragAndDrop.valueProperty(), encryptOn.selectedProperty(), cipher.valueProperty(),
              newPassword.textProperty(), confirmPassword.textProperty(), memory.valueProperty(),
              cpus.valueProperty(), firmware.valueProperty(), tpm.valueProperty(), utc.selectedProperty(),
              chipset.valueProperty(), pointing.valueProperty(), keyboard.valueProperty(), ioApic.selectedProperty(),
              cpuHotPlug.selectedProperty(), paravirtDebug.textProperty(),
              secureBoot.selectedProperty(), executionCap.valueProperty(), pae.selectedProperty(),
              nestedHwVirt.selectedProperty(), paravirt.valueProperty(), nestedPaging.selectedProperty(),
              engine.valueProperty(),
              graphics.valueProperty(), vram.valueProperty(), monitors.valueProperty(), accel3d.selectedProperty(),
              audioOn.selectedProperty(), audioDriver.valueProperty(), audioController.valueProperty(),
              audioIn.selectedProperty(), audioOut.selectedProperty(), usb.selectedToggleProperty(), folders, usbFilters,
              vrdeOn.selectedProperty(), vrdePorts.textProperty(), vrdeAuth.valueProperty(),
              vrdeTimeout.valueProperty(), vrdeMulti.selectedProperty(), vrdeSecurity.valueProperty(),
              vrdeAddress.textProperty(), vrdeVideo.selectedProperty(), vrdeQuality.valueProperty(),
              recordingAudio.valueProperty(), recordingMaxSeconds.valueProperty(), recordingMaxMb.valueProperty(),
              recordingOn.selectedProperty(),
              recordingMode.valueProperty(), recordingFile.textProperty(), recordingWidth.valueProperty(),
              recordingHeight.valueProperty(), recordingFps.valueProperty(), recordingKbps.valueProperty(),
              window.valueProperty());
        recordingScreens.forEach(c -> watch(c.selectedProperty()));
        currentPasswords.values().forEach(f -> watch(f.textProperty()));
        for (SerialControls c : serials)
            watch(c.enabled().selectedProperty(), c.irq().textProperty(), c.io().textProperty(),
                  c.mode().valueProperty(), c.connect().selectedProperty(), c.path().textProperty(),
                  c.uart().valueProperty());
        boot.forEach(b -> watch(b.valueProperty()));
        storage.forEach(c -> watch(c.devices()));
        for (NicControls n : nics)
            watch(n.enabled().selectedProperty(), n.attachment().valueProperty(), n.network().valueProperty(),
                  n.network().getEditor().textProperty(), n.type().valueProperty(), n.mac().textProperty(),
                  n.cable().selectedProperty(), n.promiscuous().valueProperty(), n.rules(),
                  n.bandwidth().valueProperty(), n.properties().textProperty());
        watch(bandwidth);
        revalidate();

        setResultConverter(b -> b == save ? collect() : null);
    }

    /** The settings the dialog was opened with. */
    MachineSettings original()
    {
        return original;
    }

    /** What the dialog lets the user change, for VBoxClient.applySettings. */
    SettingsOptions.Access access()
    {
        return options.access();
    }

    /** Everything can change: the machine is powered off. */
    private boolean full()
    {
        return options.access() == SettingsOptions.Access.FULL;
    }

    /** The machine runs: only what Main changes on a running machine is enabled. */
    private boolean running()
    {
        return options.access() == SettingsOptions.Access.RUNNING;
    }

    /** The machine has a saved state. */
    private boolean saved()
    {
        return options.access() == SettingsOptions.Access.SAVED;
    }

    /**
     * Runs one storage edit through the page's own code; used by DevCapture.
     * Devices are named CONTROLLER@PORT.DEVICE. Ops: add:TYPE, rename:OLD=NEW,
     * type:NAME=TYPE, ports:NAME=N, cache:NAME=on|off, remove:NAME or
     * remove:DEVICE, newdisk:NAME=GB[,FORMAT][,fixed], dvd:NAME, attach:NAME=FILE (a hard
     * disk), mount:DEVICE=FILE, move:DEVICE=DEVICE, flag:DEVICE=ssd|live|hotplug (toggles),
     * bus:NAME=BUS, bw:GROUP=Disk|Network/MB (adds a bandwidth group), bwlimit:GROUP=MB,
     * bwdel:GROUP, bwdisk:DEVICE=GROUP and bwnic:SLOT=GROUP (GROUP empty for none),
     * select:NAME or select:DEVICE.
     *
     * @throws IllegalArgumentException if the op names nothing it can do
     */
    void storageOpForCapture(String op)
    {
        int colon = op.indexOf(':');
        String verb = op.substring(0, Math.max(0, colon));
        String arg = op.substring(colon + 1);
        String[] kv = arg.split("=", 2);
        String value = kv.length > 1 ? kv[1] : "";
        switch (verb)
        {
            case "add" ->
            {
                String bus = options.buses().entrySet().stream()
                                    .filter(e -> e.getValue().controllerTypes().contains(arg))
                                    .map(Map.Entry::getKey).findFirst()
                                    .orElseThrow(() -> new IllegalArgumentException("no bus has " + arg));
                if (!canAddController(bus))
                    throw new IllegalArgumentException("no more " + bus + " controllers allowed");
                addController(bus, arg);
            }
            case "rename", "type", "ports", "cache" ->
            {
                StorageController c = controllerNamed(kv[0]);
                Controller b = c.base();
                switch (verb)
                {
                    case "rename" -> c.edit(value, b.type(), b.portCount(), b.hostIoCache());
                    case "type" -> c.edit(b.name(), value, b.portCount(), b.hostIoCache());
                    case "ports" -> c.edit(b.name(), b.type(), Long.parseLong(value), b.hostIoCache());
                    default -> c.edit(b.name(), b.type(), b.portCount(), value.equals("on"));
                }
                rebuildStorageTree(c);
                revalidate();
            }
            case "remove" -> removeStorage(arg.contains("@") ? deviceNamed(arg) : controllerNamed(arg));
            case "newdisk", "dvd" ->
            {
                StorageController c = controllerNamed(kv[0]);
                String type = verb.equals("dvd") ? "DVD" : "HardDisk";
                int[] slot = freeSlot(c, type);
                if (slot == null)
                    throw new IllegalArgumentException("no free slot on " + kv[0]);
                Attachment a = type.equals("DVD") ? new Attachment(slot[0], slot[1], "DVD", "", "") : null;
                if (a == null)
                {
                    String[] parts = value.split(",");
                    String format = parts.length > 1 ? parts[1] : "VDI";
                    File f = new File(StorageCheck.newDiskPath(options.machineFolder(), name.getText(), format,
                                                               p -> new File(p).exists(), plannedDisks()));
                    a = new Attachment(slot[0], slot[1], "HardDisk", f.getPath(), f.getName(), false, false, false,
                                       Long.parseLong(parts[0]) * GB, value.endsWith(",fixed"), "");
                }
                rebuildStorageTree(place(c, a));
            }
            case "move" ->
            {
                Device d = deviceNamed(kv[0]);
                String[] to = value.split("@");
                String[] pd = to[1].split("\\.");
                move(d, new Slot(controllerNamed(to[0]), Integer.parseInt(pd[0]), Integer.parseInt(pd[1])));
            }
            case "mount" ->
            {
                Device d = deviceNamed(kv[0]);
                replace(d, d.attachment().withMedium(value, new File(value).getName()));
            }
            case "flag" ->
            {
                Device d = deviceNamed(kv[0]);
                Attachment a = d.attachment();
                replace(d, a.withFlags(a.nonRotational() ^ value.equals("ssd"), a.hotPluggable() ^ value.equals("hotplug"),
                                       a.tempEject() ^ value.equals("live")));
            }
            case "attach" ->
            {
                StorageController c = controllerNamed(kv[0]);
                int[] slot = freeSlot(c, "HardDisk");
                if (slot == null)
                    throw new IllegalArgumentException("no free slot on " + kv[0]);
                rebuildStorageTree(place(c, new Attachment(slot[0], slot[1], "HardDisk", value,
                                                           new File(value).getName())));
            }
            case "bus" -> changeBus(controllerNamed(kv[0]), value);
            case "bw", "bwlimit", "bwdel" ->
            {
                BandwidthGroup g = bandwidth.stream().filter(x -> x.name().equals(kv[0])).findFirst().orElse(null);
                String type = verb.equals("bw") ? value.split("/")[0] : g == null ? "" : g.type();
                if (!verb.equals("bw") && g == null)
                    throw new IllegalArgumentException("no bandwidth group " + kv[0]);
                List<BandwidthGroup> mine = new ArrayList<>(bandwidth.stream().filter(x -> x.type().equals(type))
                                                                     .toList());
                switch (verb)
                {
                    case "bw" -> mine.add(new BandwidthGroup(kv[0], type,
                                                             Long.parseLong(value.split("/")[1]) * BandwidthCheck.MB));
                    case "bwlimit" -> mine.set(mine.indexOf(g), g.withLimit(Long.parseLong(value) * BandwidthCheck.MB));
                    default -> mine.remove(g);
                }
                putBandwidthGroups(type, mine);
                rebuildStorageTree(selectedStorage());
            }
            case "bwdisk" ->
            {
                Device d = deviceNamed(kv[0]);
                replace(d, d.attachment().withBandwidthGroup(value));
            }
            case "bwnic" -> nics.get(Integer.parseInt(kv[0])).bandwidth().setValue(value.isEmpty() ? NO_GROUP : value);
            case "select" -> rebuildStorageTree(arg.contains("@") ? deviceNamed(arg) : controllerNamed(arg));
            default -> throw new IllegalArgumentException("unknown op " + op);
        }
    }

    private StorageController controllerNamed(String ctrlName)
    {
        return storage.stream().filter(c -> c.base().name().equals(ctrlName)).findFirst()
                      .orElseThrow(() -> new IllegalArgumentException("no controller " + ctrlName));
    }

    private Device deviceNamed(String spec)
    {
        String[] parts = spec.split("@");
        String[] pd = parts[1].split("\\.");
        StorageController c = controllerNamed(parts[0]);
        int port = Integer.parseInt(pd[0]), dev = Integer.parseInt(pd[1]);
        return c.devices().stream().filter(a -> a.port() == port && a.device() == dev).findFirst()
                .map(a -> new Device(c, a))
                .orElseThrow(() -> new IllegalArgumentException("no device at " + spec));
    }

    /** The problems the dialog shows now; used by DevCapture. */
    List<String> problemsForCapture()
    {
        return problems(collect());
    }

    /** What is wrong with s, and what it changes that cannot change in the machine's state. */
    private List<String> problems(MachineSettings s)
    {
        List<String> out = new ArrayList<>(SettingsCheck.lockedChanges(original, s, options.access(),
                                                                        options.buses()));
        List<String> found = new ArrayList<>(SettingsCheck.problems(s, options, otherNames));
        /* When only some settings can change, what was wrong already when the dialog opened may sit on a
           locked page, where it cannot be put right; Main took it, so it must not block saving the rest. */
        if (!full())
            found.removeAll(SettingsCheck.problems(original, options, otherNames));
        out.addAll(found);
        out.addAll(SettingsCheck.encryptionProblems(original.encryption(), s.encryption(), confirmPassword.getText(),
                                                    s.storage()));
        for (NicControls n : nics)
            out.addAll(SettingsCheck.propertyProblems("Network, Adapter " + (n.slot() + 1) + ": ",
                                                      n.properties().getText()));
        return out;
    }

    /** Shows the named section, or "section/tab". */
    void showSection(String section)
    {
        String[] parts = section.split("/", 2);
        if (getDialogPane().getContent() instanceof BorderPane b && b.getLeft() instanceof ListView<?> list)
            ((ListView<String>) list).getSelectionModel().select(parts[0]);
        TabPane tabs = sectionTabs.get(parts[0]);
        if (tabs != null)
            tabs.getTabs().stream().filter(t -> parts.length == 1 || t.getText().equals(parts[1])).findFirst()
                .ifPresent(t -> tabs.getSelectionModel().select(t));
    }

    /** The settings as the controls show them now. */
    MachineSettings collect()
    {
        OsTypeInfo os = osType.getValue();
        MachineSettings.General general = new MachineSettings.General(
                name.getText().strip(), os != null ? os.id() : original.general().osTypeId(), description.getText(),
                clipboard.getValue(), dragAndDrop.getValue());
        /* Secure boot exists only with EFI; on other firmware it is kept as it was, as in the Qt GUI. */
        boolean secure = isEfi(firmware.getValue()) ? secureBoot.isSelected() : original.system().secureBoot();
        MachineSettings.SystemSettings system = new MachineSettings.SystemSettings(
                memory.getValue(), cpus.getValue(), firmware.getValue(), boot.stream().map(ComboBox::getValue).toList(),
                tpm.getValue(), utc.isSelected(), chipset.getValue(), pointing.getValue(), ioApic.isSelected(), secure,
                executionCap.getValue(), pae.isSelected(), nestedHwVirt.isSelected(), paravirt.getValue(),
                nestedPaging.isSelected(), engine.getValue(), keyboard.getValue(), paravirtDebug.getText(),
                cpuHotPlug.isSelected(), cpuHotPlug.isSelected() ? attachedCpuIds() : List.of(),
                secure && isEfi(firmware.getValue()) && resetSecureBootKeys);
        MachineSettings.Display display = new MachineSettings.Display(vram.getValue(), monitors.getValue(),
                                                                      graphics.getValue(),
                                                                      accel3d.isSelected() && !accel3d.isDisabled());
        List<Controller> ctrls = storage.stream().map(c -> c.base().withAttachments(c.devices())).toList();
        MachineSettings.Audio audio = new MachineSettings.Audio(audioOn.isSelected(), audioDriver.getValue(),
                                                                audioController.getValue(), audioIn.isSelected(),
                                                                audioOut.isSelected());
        List<Adapter> network = nics.stream().map(this::collectNic).toList();
        String usbType = usb.getSelectedToggle() != null ? (String) usb.getSelectedToggle().getUserData()
                                                         : original.usbController();
        List<MachineSettings.SerialPort> serial = serials.stream().map(SettingsDialog::collectSerial).toList();
        MachineSettings.RemoteDisplay remote = new MachineSettings.RemoteDisplay(
                vrdeOn.isSelected(), vrdePorts.getText().strip(), vrdeAuth.getValue(), vrdeTimeout.getValue(),
                vrdeMulti.isSelected(), vrdeSecurity.getValue(), vrdeAddress.getText().strip(), vrdeVideo.isSelected(),
                vrdeQuality.getValue());
        return new MachineSettings(general, system, display, ctrls, audio, network, usbType, List.copyOf(folders),
                                   List.copyOf(usbFilters), serial, remote, collectRecording(), window.value(),
                                   List.copyOf(bandwidth), collectEncryption());
    }

    /** The disk encryption asked for; the original if nothing about it changes, so typing no password is no change. */
    private MachineSettings.DiskEncryption collectEncryption()
    {
        MachineSettings.DiskEncryption e0 = original.encryption();
        boolean on = encryptOn.isSelected();
        Map<String, String> current = new HashMap<>();
        currentPasswords.forEach((id, f) ->
        {
            if (!f.getText().isEmpty())
                current.put(id, f.getText());
        });
        String c = cipher.getValue() == null ? "" : cipher.getValue();
        MachineSettings.DiskEncryption e1 = new MachineSettings.DiskEncryption(
                on, on ? c : e0.cipher(), e0.passwordIds(), on ? newPassword.getText() : "", current);
        return e0.changedBy(e1) ? e1 : e0;
    }

    private static MachineSettings.SerialPort collectSerial(SerialControls c)
    {
        return new MachineSettings.SerialPort(c.slot(), c.enabled().isSelected(), number(c.irq().getText(), 10),
                                              number(c.io().getText(), 16), c.mode().getValue(),
                                              !c.connect().isSelected(), c.path().getText().strip(),
                                              c.uart().getValue());
    }

    private MachineSettings.Recording collectRecording()
    {
        MachineSettings.Recording r = original.recording();
        /* Kept as read unless the mode is changed: Main may report neither video nor audio. */
        String mode = recordingMode.getValue();
        boolean asRead = mode == null || mode.equals(recordingModeAtOpen);
        boolean video = asRead ? r.video() : !mode.equals("Audio");
        boolean audio = asRead ? r.audio() : !mode.equals("Video");
        /* One entry per monitor; a monitor added here is recorded, as Main's default. */
        List<Boolean> screens = new ArrayList<>();
        for (int i = 0; i < monitors.getValue(); i++)
            screens.add(i >= recordingScreens.size() || recordingScreens.get(i).isSelected());
        return new MachineSettings.Recording(recordingOn.isSelected(), video, audio, recordingFile.getText().strip(),
                                             recordingWidth.getValue(), recordingHeight.getValue(),
                                             recordingFps.getValue(), recordingKbps.getValue(),
                                             List.copyOf(screens), recordingAudio.getValue(),
                                             recordingMaxSeconds.getValue(), recordingMaxMb.getValue());
    }

    /** A typed whole number, or -1 if it is not one; base 16 also takes a 0x prefix. */
    private static long number(String text, int radix)
    {
        String t = text.strip();
        if (radix == 16 && (t.startsWith("0x") || t.startsWith("0X")))
            t = t.substring(2);
        try
        {
            return Long.parseLong(t, radix);
        }
        catch (NumberFormatException e)
        {
            return -1;
        }
    }

    private Adapter collectNic(NicControls n)
    {
        String net = n.network().isEditable() ? n.network().getEditor().getText() : n.network().getValue();
        /* Main reports MACs as 12 upper-case hex digits; accept typed separators and keep that form. */
        String mac = n.mac().getText().strip().replace(":", "").replace("-", "").toUpperCase();
        String group = n.bandwidth().getValue();
        return new Adapter(n.slot(), n.enabled().isSelected(), n.attachment().getValue(),
                           net == null ? "" : net.strip(), n.type().getValue(), mac, n.cable().isSelected(),
                           n.promiscuous().getValue(), List.copyOf(n.rules()),
                           group == null || group.equals(NO_GROUP) ? "" : group,
                           SettingsCheck.parseProperties(n.properties().getText()));
    }

    private void revalidate()
    {
        /* 3D depends on the controller; the VRAM limit depends on both. */
        boolean can3d = options.controllersWith3d().contains(graphics.getValue());
        accel3d.setDisable(!can3d || !full());
        SettingsOptions.VramRange r = options.vramRanges().get(graphics.getValue());
        if (r != null && vram.getValueFactory() instanceof SpinnerValueFactory.IntegerSpinnerValueFactory f)
        {
            f.setMin((int) r.min());
            f.setMax((int) (accel3d.isSelected() && can3d ? r.max3d() : r.max()));
        }
        audioDriver.setDisable(!audioOn.isSelected() || !(full() || saved()));
        audioController.setDisable(!audioOn.isSelected() || !full());
        audioIn.setDisable(!audioOn.isSelected());
        audioOut.setDisable(!audioOn.isSelected());

        List<String> found = options.editable() ? problems(collect()) : List.of();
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

    /** Basic and Disk Encryption tabs; the Qt GUI's Advanced and Description tabs are on Basic here. */
    private Node generalPage()
    {
        GridPane g = form();
        row(g, 0, "Name", name);
        row(g, 1, "Type and version", osType);
        row(g, 2, "Description", description);
        row(g, 3, "Shared clipboard", clipboard);
        row(g, 4, "Drag and drop", dragAndDrop);
        osType.setMaxWidth(Double.MAX_VALUE);
        /* Main's rules: the name also with a saved state, clipboard and drag and drop also while running. */
        name.setDisable(!(full() || saved()));
        osType.setDisable(!full());
        clipboard.setDisable(!(full() || running()));
        dragAndDrop.setDisable(!(full() || running()));
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(new Tab("Basic", padded(g)),
                              new Tab("Disk Encryption",
                                      padded(lockedUnless(encryptionForm(), full(), "powered off"))));
        sectionTabs.put("General", tabs);
        return tabs;
    }

    /**
     * As the Qt GUI's Disk Encryption tab: every hard disk of the machine is
     * encrypted with the cipher and password, or decrypted. A machine whose
     * disks are encrypted needs their current password for any change.
     */
    private Node encryptionForm()
    {
        MachineSettings.DiskEncryption e0 = original.encryption();
        GridPane g = form();
        int r = 0;
        row(g, r++, "", encryptOn);
        row(g, r++, "Cipher", cipher);
        newPassword.setPromptText(e0.enabled() ? "Leave empty to keep it" : "");
        confirmPassword.setPromptText(e0.enabled() ? "Leave empty to keep it" : "");
        row(g, r++, e0.enabled() ? "New password" : "Password", newPassword);
        row(g, r++, "Confirm password", confirmPassword);
        for (Map.Entry<String, PasswordField> e : currentPasswords.entrySet())
            row(g, r++, currentPasswords.size() == 1 ? "Current password" : "Current password \"" + e.getKey() + "\"",
                e.getValue());
        Runnable refresh = () ->
        {
            for (Node n : List.of(cipher, newPassword, confirmPassword))
                n.setDisable(!encryptOn.isSelected());
        };
        encryptOn.selectedProperty().addListener(x -> refresh.run());
        refresh.run();
        Label note = muted("Encrypting or decrypting rewrites every hard disk of the machine when you save, which "
                           + "takes about as long as copying them; the Activity panel shows how far it is. The "
                           + "machine then asks for the password each time it starts. There is no way into an "
                           + "encrypted disk without its password.");
        note.setWrapText(true);
        note.setMinHeight(Region.USE_PREF_SIZE);
        List<Node> parts = new ArrayList<>(List.of(g, note));
        if (e0.enabled())
        {
            Label current = muted(currentPasswords.size() == 1
                                  ? "Any change needs the current password, to read the disks."
                                  : "The disks take " + currentPasswords.size() + " passwords; any change needs "
                                    + "each of them, to read the disks.");
            current.setWrapText(true);
            current.setMinHeight(Region.USE_PREF_SIZE);
            parts.add(current);
        }
        return new VBox(14, parts.toArray(Node[]::new));
    }

    /**
     * Motherboard, Processor and Acceleration, as the Qt GUI's System page.
     * All of it changes only while the machine is powered off, except the
     * execution cap, which also changes while it runs.
     */
    private Node systemPage()
    {
        GridPane board = form();
        row(board, 0, "Base memory", withNote(memory, "MB  (the host has " + gigabytes(options.hostMemoryMb()) + ")"));
        HBox order = new HBox(8);
        for (int i = 0; i < boot.size(); i++)
            order.getChildren().add(new VBox(2, muted((i + 1) + "."), boot.get(i)));
        row(board, 1, "Boot order", order);
        row(board, 2, "Chipset", chipset);
        row(board, 3, "TPM", tpm);
        row(board, 4, "Pointing device", pointing);
        row(board, 5, "Keyboard", keyboard);
        resetKeys.getStyleClass().add(Styles.SMALL);
        resetKeys.setTooltip(new Tooltip("Enroll the default secure boot keys again when the settings are saved"));
        /* Secure boot is an EFI setting: it sits with the firmware. */
        HBox firmwareRow = new HBox(14, firmware, secureBoot, resetKeys);
        firmwareRow.setAlignment(Pos.CENTER_LEFT);
        row(board, 6, "Firmware", firmwareRow);
        row(board, 7, "Extended features", ioApic);
        row(board, 8, "", utc);
        resetKeys.setOnAction(e ->
        {
            Alert ask = new Alert(Alert.AlertType.CONFIRMATION,
                                  "Your current secure boot keys will be overwritten with the default ones when "
                                  + "you save. You may not be able to boot this machine anymore.",
                                  new ButtonType("Reset Keys", ButtonBar.ButtonData.OK_DONE), ButtonType.CANCEL);
            ask.initOwner(getDialogPane().getScene().getWindow());
            ask.setTitle("Reset Secure Boot Keys");
            ask.setHeaderText("Restore the default secure boot keys?");
            if (ask.showAndWait().filter(b -> b.getButtonData() == ButtonBar.ButtonData.OK_DONE).isEmpty())
                return;
            resetSecureBootKeys = true;
            resetKeys.setText("Keys Reset on Save");
            resetKeys.setDisable(true);
            revalidate();
        });

        GridPane cpu = form();
        Label cpusNote = muted("");
        HBox cpusRow = new HBox(8, cpus, cpusNote);
        cpusRow.setAlignment(Pos.CENTER_LEFT);
        row(cpu, 0, "Processors", cpusRow);
        Label capNote = muted("");
        capNote.setWrapText(true);
        capNote.setMaxWidth(420);
        row(cpu, 1, "Execution cap", new VBox(4, withNote(executionCap, "%"), capNote));
        row(cpu, 2, "Extended features", pae);
        row(cpu, 3, "", nestedHwVirt);
        cpuHotPlug.setTooltip(new Tooltip("Lets processors be attached and detached while the machine runs; the "
                                          + "guest needs to support it"));
        row(cpu, 4, "CPU hot-plug", cpuHotPlug);
        cpuBox.setPrefWrapLength(420);
        Label cpuBoxNote = muted("Detaching a processor from a running machine needs the guest's consent "
                                 + "(Guest Additions).");
        cpuBoxNote.setWrapText(true);
        cpuBoxNote.setMaxWidth(420);
        VBox attachedRow = new VBox(6, cpuBox, cpuBoxNote);
        Label attachedLabel = new Label("Attached");
        cpu.add(attachedLabel, 0, 5);
        cpu.add(attachedRow, 1, 5);

        GridPane accel = form();
        row(accel, 0, "Execution engine", engine);
        row(accel, 1, "Paravirtualization", paravirt);
        paravirtDebug.setPromptText("Such as enabled=1,port=50000");
        paravirtDebug.setPrefColumnCount(26);
        Label debugNote = muted("Key=value pairs for the Hyper-V interface's debugger: "
                                + String.join(", ", SettingsCheck.PARAVIRT_DEBUG_KEYS) + ". Leave empty for none.");
        debugNote.setWrapText(true);
        debugNote.setMaxWidth(420);
        row(accel, 2, "Debug options", new VBox(4, paravirtDebug, debugNote));
        row(accel, 3, "Hardware virtualization", nestedPaging);

        boolean x86 = options.architecture().equals("x86");
        Runnable rules = () ->
        {
            /* As the Qt GUI does on save, but shown: these need the I/O APIC or nested paging. */
            boolean needApic = cpus.getValue() > 1 || "ICH9".equals(chipset.getValue());
            if (needApic && full())
                ioApic.setSelected(true);
            ioApic.setDisable(needApic || !full());
            ioApic.setTooltip(needApic ? new Tooltip("Needed by more than one processor and by the ICH9 chipset")
                                       : null);
            boolean needPaging = nestedHwVirt.isSelected() && options.hostNestedPaging();
            if (needPaging && full())
                nestedPaging.setSelected(true);
            nestedPaging.setDisable(needPaging || !x86 || !full());
            nestedPaging.setTooltip(needPaging ? new Tooltip("Needed by nested VT-x/AMD-V (Processor)") : null);
            secureBoot.setDisable(!isEfi(firmware.getValue()) || !full());
            resetKeys.setDisable(resetSecureBootKeys || !isEfi(firmware.getValue()) || !secureBoot.isSelected()
                                 || !full());
            boolean hot = cpuHotPlug.isSelected();
            cpusNote.setText(hot ? "(the most it can have; the host has " + options.hostCpus() + ")"
                                 : "(the host has " + options.hostCpus() + ")");
            for (Node n : List.of(attachedLabel, attachedRow))
            {
                n.setVisible(hot);
                n.setManaged(hot);
            }
            int cap = executionCap.getValue();
            capNote.setText(cap < 40 ? "A cap this low may make the machine feel slow to respond."
                            : cap < 100 && cpus.getValue() > 1 ? "Fewer processors may serve better than a lower cap."
                            : "");
        };
        for (Observable o : List.<Observable>of(cpus.valueProperty(), chipset.valueProperty(),
                                                nestedHwVirt.selectedProperty(), firmware.valueProperty(),
                                                executionCap.valueProperty(), secureBoot.selectedProperty(),
                                                cpuHotPlug.selectedProperty()))
            o.addListener(x -> rules.run());
        /* A new maximum keeps what is attached below it. Hot-plug turned on attaches all, as Main does, or
           what was attached if the machine had it on already. */
        cpus.valueProperty().addListener((o, was, now) ->
        {
            if (now != null && cpuHotPlug.isSelected())
                setCpuChecks(now, attachedCpuIds());
        });
        cpuHotPlug.selectedProperty().addListener((o, was, on) ->
        {
            if (!on)
                return;
            MachineSettings.SystemSettings sys0 = original.system();
            List<Long> all = new ArrayList<>();
            for (long id = 0; id < cpus.getValue(); id++)
                all.add(id);
            setCpuChecks(cpus.getValue(), sys0.cpuHotPlug() ? sys0.attachedCpus() : all);
        });
        rules.run();
        /* What the host cannot do stays off, unless the machine already has it. */
        pae.setDisable(!x86 || !options.hostPae() && !pae.isSelected());
        nestedHwVirt.setDisable(!x86 || !options.hostNestedHwVirt() && !nestedHwVirt.isSelected());
        if (!options.hostNestedHwVirt())
            nestedHwVirt.setTooltip(new Tooltip("This host's processor cannot run nested hardware virtualization "
                                                + "for a guest (or another hypervisor holds it)"));

        Node processor;
        if (full() || !options.editable())
            processor = cpu;
        else if (running())
        {
            for (Node n : List.of(cpus, pae, nestedHwVirt, cpuHotPlug))
                n.setDisable(true);
            Label note = new Label(cpuHotPlug.isSelected()
                                   ? "Only the execution cap and the processors attached can be changed while the "
                                     + "machine runs."
                                   : "Only the execution cap can be changed while the machine runs.",
                                   Icons.of(Material2OutlinedAL.LOCK));
            note.setWrapText(true);
            note.getStyleClass().add(Styles.TEXT_MUTED);
            processor = new VBox(14, note, cpu);
        }
        else
            processor = lockedUnless(cpu, false, "powered off (the execution cap also while it runs)");

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(new Tab("Motherboard", padded(lockedUnless(board, full(), "powered off"))),
                              new Tab("Processor", padded(processor)),
                              new Tab("Acceleration", padded(lockedUnless(accel, full(), "powered off"))));
        sectionTabs.put("System", tabs);
        return tabs;
    }

    /** values, with current added at the end if Main does not offer it (so a machine keeps what it has). */
    private static List<String> withCurrent(List<String> values, String current)
    {
        if (values.contains(current))
            return values;
        List<String> all = new ArrayList<>(values);
        all.add(current);
        return all;
    }

    /** A box for each of count processors, those in attached ticked; processor 0 is always attached. */
    private void setCpuChecks(long count, List<Long> attached)
    {
        cpuChecks.clear();
        for (long id = 0; id < count; id++)
        {
            CheckBox c = new CheckBox(Long.toString(id));
            c.setSelected(id == 0 || attached.contains(id));
            c.setDisable(id == 0);
            if (id == 0)
                c.setTooltip(new Tooltip("Processor 0 cannot be detached"));
            c.selectedProperty().addListener(o -> revalidate());
            cpuChecks.add(c);
        }
        cpuBox.getChildren().setAll(cpuChecks);
    }

    private List<Long> attachedCpuIds()
    {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < cpuChecks.size(); i++)
            if (cpuChecks.get(i).isSelected())
                ids.add((long) i);
        return ids;
    }

    private static boolean isEfi(String firmware)
    {
        return firmware != null && firmware.startsWith("EFI");
    }

    /** Screen, Remote Display and Recording tabs, as in the Qt GUI; each is locked in its own way. */
    private Node displayPage()
    {
        GridPane g = form();
        row(g, 0, "Graphics controller", graphics);
        row(g, 1, "Video memory", withNote(vram, "MB"));
        row(g, 2, "Monitors", monitors);
        row(g, 3, "", accel3d);
        TabPane displayTabs = new TabPane();
        sectionTabs.put("Display", displayTabs);
        displayTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        displayTabs.getTabs().addAll(
                new Tab("Screen", padded(lockedUnless(g, full(), "powered off"))),
                new Tab("Remote Display", padded(remoteDisplayForm())),
                new Tab("Recording", padded(recordingForm())));
        return displayTabs;
    }

    private Node remoteDisplayForm()
    {
        GridPane g = form();
        vrdePorts.setPrefColumnCount(18);
        vrdePorts.setMaxWidth(Region.USE_PREF_SIZE);
        vrdePorts.setPromptText("3389, or a list such as 5000-5050");
        vrdeAddress.setPrefColumnCount(18);
        vrdeAddress.setMaxWidth(Region.USE_PREF_SIZE);
        vrdeAddress.setPromptText("Every host address");
        vrdeSecurity.setTooltip(new Tooltip("TLS encrypts the connection with a certificate VirtualBox makes; RDP "
                                            + "uses the protocol's own weak encryption, for old clients"));
        vrdeVideo.setTooltip(new Tooltip("Video playing in the guest is sent as compressed frames instead of screen "
                                         + "updates, which needs less bandwidth"));
        row(g, 0, "", vrdeOn);
        row(g, 1, "Server port", vrdePorts);
        row(g, 2, "Server address", vrdeAddress);
        row(g, 3, "Authentication", vrdeAuth);
        row(g, 4, "Authentication timeout", withNote(vrdeTimeout, "ms"));
        row(g, 5, "Security", vrdeSecurity);
        row(g, 6, "", vrdeMulti);
        row(g, 7, "", vrdeVideo);
        row(g, 8, "Video quality", withNote(vrdeQuality, "%"));
        for (Node child : g.getChildren())
            if (child != vrdeOn)
                child.disableProperty().bind(vrdeOn.selectedProperty().not());
        vrdeQuality.getParent().disableProperty().unbind();
        vrdeQuality.getParent().disableProperty().bind(vrdeOn.selectedProperty().not()
                                                       .or(vrdeVideo.selectedProperty().not()));
        String pack = options.remoteDisplayExtPack();
        Label note = pack.isEmpty()
                     ? new Label("No installed extension pack provides a remote display server, so the server will "
                                 + "not start until one is installed.", Icons.of(Material2OutlinedMZ.WARNING))
                     : new Label(pack.equals(VBoxClient.BUILT_IN_VRDP)
                                 ? "The server is the one installed with VirtualBox."
                                 : "The server comes from the " + pack + " extension pack.");
        note.setWrapText(true);
        note.getStyleClass().add(Styles.TEXT_MUTED);
        /* Main changes these in any state, also on a running machine (it restarts the server). */
        return new VBox(18, g, note);
    }

    private Node recordingForm()
    {
        GridPane g = form();
        Button browse = new Button("Browse…");
        browse.setOnAction(e ->
        {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Record to");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("WebM video", "*.webm"));
            File current = new File(recordingFile.getText().strip());
            if (current.getParentFile() != null && current.getParentFile().isDirectory())
            {
                chooser.setInitialDirectory(current.getParentFile());
                chooser.setInitialFileName(current.getName());
            }
            File f = chooser.showSaveDialog(getDialogPane().getScene().getWindow());
            if (f != null)
                recordingFile.setText(f.getAbsolutePath());
        });
        HBox fileRow = new HBox(6, recordingFile, browse);
        HBox.setHgrow(recordingFile, Priority.ALWAYS);
        for (Spinner<Integer> sp : List.of(recordingWidth, recordingHeight, recordingFps, recordingKbps))
            sp.setPrefWidth(110);
        HBox size = new HBox(8, recordingWidth, new Label("×"), recordingHeight);
        size.setAlignment(Pos.CENTER_LEFT);
        HBox screens = new HBox(14);
        screens.getChildren().addAll(recordingScreens);
        row(g, 0, "", recordingOn);
        row(g, 1, "Recording mode", recordingMode);
        /* Main adds -screenN.webm to the name it is given, one file per screen. */
        Label perScreen = muted("Each screen gets its own file: VirtualBox adds -screen0.webm, -screen1.webm… to "
                                + "the name.");
        perScreen.setWrapText(true);
        perScreen.setMinHeight(Region.USE_PREF_SIZE);
        row(g, 2, "File", new VBox(4, fileRow, perScreen));
        row(g, 3, "Frame size", size);
        row(g, 4, "Frame rate", withNote(recordingFps, "frames a second"));
        row(g, 5, "Video bitrate", withNote(recordingKbps, "kbps"));
        row(g, 6, "Audio quality", recordingAudio);
        row(g, 7, "Screens", screens);
        for (Spinner<Integer> sp : List.of(recordingMaxSeconds, recordingMaxMb))
            sp.setPrefWidth(110);
        HBox limits = new HBox(8, recordingMaxSeconds, muted("seconds,"), recordingMaxMb, muted("MB  (0: no limit)"));
        limits.setAlignment(Pos.CENTER_LEFT);
        row(g, 8, "Stop after", limits);
        /* Main takes no other options from a running machine while recording is on. */
        boolean fixed = running() && original.recording().enabled();
        Runnable refresh = () ->
        {
            boolean on = recordingOn.isSelected() && !fixed;
            boolean video = !"Audio".equals(recordingMode.getValue());
            for (Node child : g.getChildren())
                if (child != recordingOn)
                    child.setDisable(!on);
            size.setDisable(!on || !video);
            for (Node n : List.of(recordingFps, recordingKbps))
                n.getParent().setDisable(!on || !video);
            recordingAudio.setDisable(!on || "Video".equals(recordingMode.getValue()));
        };
        recordingOn.selectedProperty().addListener(x -> refresh.run());
        recordingMode.valueProperty().addListener(x -> refresh.run());
        refresh.run();
        if (options.recordingFeatures().isEmpty())
        {
            g.setDisable(true);
            return new VBox(14, muted("This build of VirtualBox cannot record."), g);
        }
        if (running())
        {
            Label note = muted(fixed
                               ? "Recording is on. Untick it and save to stop recording; the other options can "
                                 + "change after that."
                               : "Recording starts when you save and each time the machine starts, and replaces an "
                                 + "earlier file. To record only now, use the Machine menu.");
            note.setWrapText(true);
            note.setMinHeight(Region.USE_PREF_SIZE);
            return new VBox(10, g, note);
        }
        return g;
    }

    private static Node padded(Node n)
    {
        VBox box = new VBox(n);
        box.setPadding(new Insets(14, 0, 0, 0));
        VBox.setVgrow(n, Priority.ALWAYS);
        return box;
    }

    private Node storagePage()
    {
        storageTree.setShowRoot(false);
        storageTree.setCellFactory(v -> new StorageCell());

        MenuButton addController = new MenuButton("Controller", Icons.of(Material2OutlinedAL.ADD));
        for (String bus : BUS_ORDER)
        {
            SettingsOptions.Bus b = options.buses().get(bus);
            if (b == null)
                continue;
            for (String type : b.controllerTypes())
            {
                MenuItem item = new MenuItem(SettingLabels.CONTROLLER_TYPES.getOrDefault(type, type));
                item.setUserData(bus);
                item.setOnAction(e -> addController(bus, type));
                addController.getItems().add(item);
            }
        }
        /* A bus may have only so many controllers on this chipset; Main refuses more. */
        addController.setOnShowing(e -> addController.getItems().forEach(
                i -> i.setDisable(!canAddController((String) i.getUserData()))));
        Button addDvd = new Button("Optical", Icons.of(Material2OutlinedAL.ALBUM));
        Button addFloppy = new Button("Floppy", Icons.of(Material2OutlinedMZ.SAVE));
        addDvd.setTooltip(new Tooltip("Add an empty optical drive to the selected controller"));
        addFloppy.setTooltip(new Tooltip("Add an empty floppy drive to the selected controller"));
        MenuButton addDisk = new MenuButton("Hard Disk", Icons.of(Material2OutlinedMZ.STORAGE));
        MenuItem newDisk = new MenuItem("New Disk…");
        MenuItem existingDisk = new MenuItem("Existing Disk…");
        addDisk.getItems().addAll(newDisk, existingDisk);
        Button remove = new Button(null, Icons.of(Material2OutlinedAL.DELETE));
        for (ButtonBase b : new ButtonBase[] { addController, addDvd, addFloppy, addDisk, remove })
            b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        remove.getStyleClass().add(Styles.BUTTON_ICON);
        Label addLabel = muted("Add:");

        Runnable update = () ->
        {
            Object sel = selectedStorage();
            StorageController c = controllerOf(sel);
            addDvd.setDisable(c == null || freeSlot(c, "DVD") == null);
            addFloppy.setDisable(c == null || freeSlot(c, "Floppy") == null);
            addDisk.setDisable(c == null || freeSlot(c, "HardDisk") == null);
            remove.setDisable(!canRemove(sel));
            remove.setTooltip(new Tooltip(sel instanceof StorageController ? "Remove the controller and its devices"
                                                                           : "Remove the device"));
            showStorageDetails(sel);
        };
        storageTree.getSelectionModel().selectedItemProperty().subscribe(i -> update.run());
        rebuildStorageTree(null);

        addDvd.setOnAction(e -> addDrive("DVD"));
        addFloppy.setOnAction(e -> addDrive("Floppy"));
        newDisk.setOnAction(e ->
        {
            StorageController c = controllerOf(selectedStorage());
            int[] slot = c == null ? null : freeSlot(c, "HardDisk");
            if (slot != null)
                newDiskDialog(slot).ifPresent(a -> rebuildStorageTree(place(c, a)));
        });
        existingDisk.setOnAction(e ->
        {
            StorageController c = controllerOf(selectedStorage());
            int[] slot = c == null ? null : freeSlot(c, "HardDisk");
            if (slot == null)
                return;
            pickMedium("HardDisk", m -> rebuildStorageTree(place(c, new Attachment(slot[0], slot[1], "HardDisk",
                                                                                     m.location(), m.name()))));
        });
        remove.setOnAction(e -> removeStorage(selectedStorage()));
        addController.setDisable(!full());
        update.run();

        Label note = muted(full() ? "Removing a disk or a controller detaches its disks and keeps their files. "
                                    + "New disks and controllers are made when you save."
                           : running() ? "While the machine runs, you can change discs and floppies, and add or remove "
                                         + "hot-pluggable disks and drives on SATA and USB controllers with a free "
                                         + "port. Stop using a disk in the guest before you remove it. Power the "
                                         + "machine off to change the rest."
                           : "With a saved state, only Live CD/DVD can change. Power the machine off, or discard "
                             + "its saved state, to change the rest.");
        note.setWrapText(true);
        note.setMaxWidth(Double.MAX_VALUE);
        note.setMinHeight(Region.USE_PREF_SIZE);
        ToolBar bar = new ToolBar(addLabel, addController, addDisk, addDvd, addFloppy, new Spacer(), remove);
        bar.getStyleClass().add("settings-toolbar");
        storageDetails.setPadding(new Insets(4, 0, 0, 14));
        storageDetails.setMinWidth(250);
        storageDetails.setPrefWidth(290);
        storageTree.setMinWidth(260);
        HBox body = new HBox(storageTree, storageDetails);
        HBox.setHgrow(storageTree, Priority.ALWAYS);
        VBox box = new VBox(8, bar, body, note);
        VBox.setVgrow(body, Priority.ALWAYS);
        return box;
    }

    private Node audioPage()
    {
        GridPane g = form();
        row(g, 0, "", audioOn);
        row(g, 1, "Host audio driver", audioDriver);
        row(g, 2, "Audio controller", audioController);
        row(g, 3, "", audioOut);
        row(g, 4, "", audioIn);
        /* Input and output also change while the machine runs or is saved, the driver while it is saved. */
        audioOn.setDisable(!full());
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
            ComboBox<String> attachment = attachmentChoice(options, a.attachment());
            ComboBox<String> network = new ComboBox<>();
            network.setMaxWidth(Double.MAX_VALUE);
            ComboBox<String> type = choice(options.networkAdapterTypes(), SettingLabels.NIC, a.adapterType());
            TextField mac = new TextField(a.mac());
            mac.setPrefColumnCount(14);
            Button regenerate = new Button(null, Icons.of(Material2OutlinedAL.AUTORENEW));
            regenerate.getStyleClass().addAll(Styles.FLAT, Styles.BUTTON_ICON);
            regenerate.setTooltip(new javafx.scene.control.Tooltip("Generate a new MAC address"));
            regenerate.setOnAction(e -> mac.setText(randomMac()));
            CheckBox cable = new CheckBox("Cable connected");
            cable.setSelected(a.cableConnected());
            ComboBox<String> promiscuous = choice(PROMISC_POLICIES, PROMISC, a.promiscuous());
            promiscuous.setTooltip(new Tooltip("Whether the guest can see traffic meant for other machines"));
            ObservableList<PortForward> rules = FXCollections.observableArrayList(a.portForwards());
            ComboBox<String> group = new ComboBox<>();
            group.setTooltip(new Tooltip("A bandwidth group limits how fast the adapters in it send, together"));
            fillGroups(group, BandwidthCheck.NETWORK, a.bandwidthGroup());
            TextArea properties = new TextArea(SettingsCheck.formatProperties(a.genericProperties()));
            properties.setPrefRowCount(3);
            properties.setPromptText("One setting a line, as name=value");
            properties.setTooltip(new Tooltip("The driver's settings, such as dest=10.0.0.2 and dport=10001 for "
                                              + "UDPTunnel, or network=/tmp/switch for VDE"));
            NicControls n = new NicControls(a.slot(), enabled, attachment, network, type, mac, cable, promiscuous,
                                            rules, group, properties);
            nics.add(n);

            Label networkLabel = new Label("Name");
            attachment.valueProperty().subscribe((was, now) -> fillNetworkNames(options, now, network, networkLabel,
                                                                                 was == null ? a.networkName() : ""));
            fillNetworkNames(options, attachment.getValue(), network, networkLabel, a.networkName());

            GridPane g = form();
            row(g, 0, "", enabled);
            row(g, 1, "Attached to", attachment);
            g.add(networkLabel, 0, 2);
            g.add(network, 1, 2);
            row(g, 3, "Adapter type", type);
            row(g, 4, "MAC address", new HBox(6, mac, regenerate));
            row(g, 5, "", cable);
            /* Main changes the attachment and the cable of a running or saved machine, nothing else. */
            enabled.setDisable(!full());
            for (Node child : g.getChildren())
                if (child != enabled && GridPane.getColumnIndex(child) == 1)
                {
                    if (full() || child == attachment || child == network || child == cable)
                        child.disableProperty().bind(enabled.selectedProperty().not());
                    else
                        child.setDisable(true);
                }
            networkLabel.disableProperty().bind(enabled.selectedProperty().not());

            /* Main changes these two in any state; each fits only some attachments, as in the Qt GUI. */
            Button forwarding = new Button("Port Forwarding…", Icons.of(Material2OutlinedAL.ARROW_FORWARD));
            Label ruleCount = muted("");
            ruleCount.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
                    () -> rules.isEmpty() ? "No rules" : rules.size() == 1 ? "1 rule" : rules.size() + " rules",
                    rules));
            forwarding.setOnAction(e -> editPortForwards(a.slot(), rules));
            HBox forwardingRow = new HBox(10, forwarding, ruleCount);
            forwardingRow.setAlignment(Pos.CENTER_LEFT);
            row(g, 6, "Promiscuous mode", promiscuous);
            row(g, 7, "", forwardingRow);
            Button groups = new Button("Groups…");
            groups.setOnAction(e -> editBandwidthGroups(BandwidthCheck.NETWORK));
            groups.setDisable(options.access() == SettingsOptions.Access.READ_ONLY);
            group.setDisable(!full());
            HBox groupRow = new HBox(6, group, groups);
            groupRow.setAlignment(Pos.CENTER_LEFT);
            row(g, 8, "Bandwidth group", groupRow);
            Label propertiesLabel = new Label("Driver settings");
            g.add(propertiesLabel, 0, 9);
            g.add(properties, 1, 9);
            GridPane.setValignment(propertiesLabel, javafx.geometry.VPos.TOP);
            Runnable advanced = () ->
            {
                String kind = attachment.getValue() == null ? "Null" : attachment.getValue();
                boolean on = enabled.isSelected();
                promiscuous.setDisable(!on || kind.equals("Null") || kind.equals("Generic") || kind.equals("NAT"));
                forwardingRow.setDisable(!on || !kind.equals("NAT"));
                /* Main keeps the settings whatever the attachment, and changes them in any state it allows. */
                boolean generic = kind.equals("Generic");
                for (Node node : List.of(propertiesLabel, properties))
                {
                    node.setVisible(generic);
                    node.setManaged(generic);
                }
                properties.setDisable(!on);
            };
            enabled.selectedProperty().addListener(x -> advanced.run());
            attachment.valueProperty().addListener(x -> advanced.run());
            advanced.run();
            g.setPadding(new Insets(14, 0, 0, 0));
            tabs.getTabs().add(new Tab("Adapter " + (a.slot() + 1), g));
        }
        sectionTabs.put("Network", tabs);
        /* The page scrolls rather than squeezing the adapter: the generic driver's settings make it tall. */
        tabs.setMinHeight(Region.USE_PREF_SIZE);
        return tabs;
    }

    /**
     * The port-forwarding rules of an adapter's NAT, as the Qt GUI's Port
     * Forwarding Rules dialog: a table with Add, Copy, Edit and Remove.
     * OK puts the list back in rules; the main dialog checks it and saves it.
     */
    private void editPortForwards(long slot, ObservableList<PortForward> rules)
    {
        portForwardsDialog(slot, rules).showAndWait();
    }

    /** The first adapter's rules dialog, not shown, for DevCapture. */
    Dialog<ButtonType> firstPortForwardsDialog()
    {
        return portForwardsDialog(nics.get(0).slot(), nics.get(0).rules());
    }

    private Dialog<ButtonType> portForwardsDialog(long slot, ObservableList<PortForward> rules)
    {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(getDialogPane().getScene().getWindow());
        d.setTitle("Port Forwarding Rules, Adapter " + (slot + 1));
        ObservableList<PortForward> work = FXCollections.observableArrayList(rules);
        TableView<PortForward> table = new TableView<>(work);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(muted("No rules. A rule makes a port on the host reach a port in the guest."));
        table.getColumns().add(column("Name", 130, PortForward::name));
        table.getColumns().add(column("Protocol", 90, PortForward::protocol));
        table.getColumns().add(column("Host IP", 120, PortForward::hostIp));
        table.getColumns().add(column("Host Port", 100, r -> Integer.toString(r.hostPort())));
        table.getColumns().add(column("Guest IP", 120, PortForward::guestIp));
        table.getColumns().add(column("Guest Port", 105, r -> Integer.toString(r.guestPort())));
        table.setPrefHeight(260);

        Button add = new Button("Add", Icons.of(Material2OutlinedAL.ADD));
        Button copy = new Button("Copy", Icons.of(Material2OutlinedAL.CONTENT_COPY));
        Button edit = new Button("Edit…", Icons.of(Material2OutlinedAL.EDIT));
        Button remove = new Button("Remove", Icons.of(Material2OutlinedAL.DELETE));
        for (Button b : List.of(add, copy, edit, remove))
            b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        var selected = table.getSelectionModel().selectedIndexProperty();
        copy.disableProperty().bind(selected.lessThan(0));
        edit.disableProperty().bind(selected.lessThan(0));
        remove.disableProperty().bind(selected.lessThan(0));
        add.setOnAction(e -> editRule(d, new PortForward(newRuleName(work), "TCP", "", 0, "", 0)).ifPresent(r ->
        {
            work.add(r);
            table.getSelectionModel().select(work.size() - 1);
        }));
        copy.setOnAction(e ->
        {
            PortForward r = table.getSelectionModel().getSelectedItem();
            /* As in Qt, a copy keeps everything but the name, so it needs a new host port before it is valid. */
            work.add(new PortForward(newRuleName(work), r.protocol(), r.hostIp(), r.hostPort(), r.guestIp(),
                                     r.guestPort()));
            table.getSelectionModel().select(work.size() - 1);
        });
        edit.setOnAction(e ->
        {
            int i = table.getSelectionModel().getSelectedIndex();
            editRule(d, work.get(i)).ifPresent(r -> work.set(i, r));
        });
        remove.setOnAction(e -> work.remove(table.getSelectionModel().getSelectedIndex()));
        table.setRowFactory(v ->
        {
            javafx.scene.control.TableRow<PortForward> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(e ->
            {
                if (e.getClickCount() == 2 && !row.isEmpty())
                    edit.fire();
            });
            return row;
        });

        /* The same check as the main dialog's, shown here as the rules are edited. */
        Label problems = new Label();
        problems.setWrapText(true);
        problems.getStyleClass().add(Styles.DANGER);
        Runnable check = () -> problems.setText(String.join("\n", SettingsCheck.portForwardProblems(
                new Adapter(slot, true, "NAT", "", "", "", true, "Deny", List.copyOf(work)))));
        work.addListener((javafx.collections.ListChangeListener<PortForward>) c -> check.run());
        check.run();

        ToolBar bar = new ToolBar(add, copy, edit, new Spacer(), remove);
        bar.getStyleClass().add("settings-toolbar");
        Label hint = muted("An empty host IP listens on every host address; an empty guest IP forwards to the "
                           + "address the guest gets from NAT.");
        hint.setWrapText(true);
        VBox box = new VBox(8, bar, table, hint, problems);
        VBox.setVgrow(table, Priority.ALWAYS);
        /* Wide enough for every header; the table's own width does not size a dialog. */
        box.setMinWidth(700);
        d.getDialogPane().setContent(box);
        d.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        d.setResizable(true);
        d.setResultConverter(b ->
        {
            if (b == ButtonType.OK)
                rules.setAll(work);
            return b;
        });
        return d;
    }

    /** "Rule N", one past the highest N in use, as the Qt GUI names new rules. */
    private static String newRuleName(List<PortForward> rules)
    {
        int max = 0;
        for (PortForward r : rules)
            if (r.name().matches("Rule \\d{1,9}"))
                max = Math.max(max, Integer.parseInt(r.name().substring("Rule ".length())));
        return "Rule " + (max + 1);
    }

    private static java.util.Optional<PortForward> editRule(Dialog<?> owner, PortForward r)
    {
        Dialog<PortForward> d = new Dialog<>();
        d.initOwner(owner.getDialogPane().getScene().getWindow());
        d.setTitle("Port Forwarding Rule");
        TextField name = new TextField(r.name());
        name.setPrefColumnCount(22);
        ComboBox<String> protocol = new ComboBox<>(FXCollections.observableArrayList("TCP", "UDP"));
        protocol.setValue(r.protocol());
        TextField hostIp = new TextField(r.hostIp());
        hostIp.setPromptText("Any");
        TextField guestIp = new TextField(r.guestIp());
        guestIp.setPromptText("The guest's NAT address");
        TextField hostPort = new TextField(r.hostPort() == 0 ? "" : Integer.toString(r.hostPort()));
        TextField guestPort = new TextField(r.guestPort() == 0 ? "" : Integer.toString(r.guestPort()));
        hostPort.setPromptText("Such as 2222");
        guestPort.setPromptText("Such as 22");
        for (TextField t : List.of(hostPort, guestPort))
            t.setPrefColumnCount(8);
        GridPane g = form();
        row(g, 0, "Name", name);
        row(g, 1, "Protocol", protocol);
        row(g, 2, "Host IP", hostIp);
        row(g, 3, "Host port", hostPort);
        row(g, 4, "Guest IP", guestIp);
        row(g, 5, "Guest port", guestPort);
        d.getDialogPane().setContent(g);
        ButtonType ok = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().setAll(ok, ButtonType.CANCEL);
        /* Ports that are not numbers become 0, which the check reports. */
        d.setResultConverter(b -> b == ok ? new PortForward(name.getText().strip(), protocol.getValue(),
                                                            hostIp.getText().strip(), port(hostPort.getText()),
                                                            guestIp.getText().strip(), port(guestPort.getText()))
                                          : null);
        return d.showAndWait();
    }

    private static int port(String text)
    {
        long n = number(text, 10);
        return n < 0 || n > Integer.MAX_VALUE ? 0 : (int) n;
    }

    /** Offers the names that fit the attachment type; keeps current when it still fits. */
    static void fillNetworkNames(SettingsOptions options, String kind, ComboBox<String> combo, Label label,
                                 String current)
    {
        List<String> names = switch (kind == null ? "" : kind)
        {
            case "Bridged", "HostOnly" -> kind.equals("Bridged") ? options.bridgedInterfaces()
                                                                 : options.hostOnlyInterfaces();
            case "Internal" -> options.internalNetworks();
            case "NATNetwork" -> options.natNetworks();
            case "HostOnlyNetwork" -> options.hostOnlyNetworks();
            case "Generic" -> options.genericDrivers();
            default -> List.of();
        };
        label.setText(switch (kind == null ? "" : kind)
        {
            case "Bridged", "HostOnly" -> "Interface";
            case "Internal", "NATNetwork", "HostOnlyNetwork" -> "Network";
            case "Generic" -> "Driver";
            default -> "Name";
        });
        boolean needsName = !names.isEmpty() || "Internal".equals(kind) || "Bridged".equals(kind)
                            || "HostOnly".equals(kind) || "NATNetwork".equals(kind) || "HostOnlyNetwork".equals(kind)
                            || "Generic".equals(kind);
        /* Like the Qt GUI, a driver VirtualBox does not list can be typed: an extension pack may add one. */
        combo.setEditable("Internal".equals(kind) || "Generic".equals(kind));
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

    /** The controller (only while powered off) and the device filters (in any state Main allows, as in Qt). */
    private Node usbPage(String current)
    {
        VBox controllers = new VBox(10);
        for (String type : options.usbControllers())
        {
            RadioButton r = new RadioButton(SettingLabels.USB.getOrDefault(type, type));
            r.setUserData(type);
            r.setToggleGroup(usb);
            r.setSelected(type.equals(current));
            controllers.getChildren().add(r);
        }
        Label note = muted("USB 2.0 and 3.0 controllers may need the VirtualBox Extension Pack on release builds.");
        note.setWrapText(true);
        controllers.getChildren().add(note);
        Node filters = usbFiltersSection();
        /* Filters do nothing without a controller; the Qt GUI turns them off too. */
        Runnable noController = () -> filters.setDisable(usb.getSelectedToggle() == null || MachineSettings.USB_NONE
                .equals(usb.getSelectedToggle().getUserData()));
        usb.selectedToggleProperty().addListener(x -> noController.run());
        noController.run();
        VBox box = new VBox(22, lockedUnless(controllers, full(), "powered off"), filters);
        VBox.setVgrow(filters, Priority.ALWAYS);
        return box;
    }

    private Node usbFiltersSection()
    {
        Label title = new Label("Device filters");
        title.getStyleClass().add(Styles.TITLE_4);
        TableView<UsbFilter> table = new TableView<>(usbFilters);
        table.setEditable(true);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(muted("No filters. A filter attaches the host's matching USB devices to the machine."));
        TableColumn<UsbFilter, Boolean> active = new TableColumn<>("Active");
        active.setPrefWidth(70);
        active.setCellValueFactory(cd ->
        {
            UsbFilter f = cd.getValue();
            SimpleBooleanProperty on = new SimpleBooleanProperty(f.active());
            on.addListener((o, was, now) ->
            {
                int i = usbFilters.indexOf(f);
                if (i >= 0)
                    usbFilters.set(i, new UsbFilter(f.name(), now, f.vendorId(), f.productId(), f.revision(),
                                                    f.manufacturer(), f.product(), f.serialNumber(), f.port(),
                                                    f.remote()));
            });
            return on;
        });
        active.setCellFactory(CheckBoxTableCell.forTableColumn(active));
        table.getColumns().add(active);
        table.getColumns().add(column("Name", 250, UsbFilter::name));
        table.getColumns().add(column("Vendor ID", 100, UsbFilter::vendorId));
        table.getColumns().add(column("Product ID", 100, UsbFilter::productId));
        table.getColumns().add(column("Remote", 80, f -> REMOTE.getOrDefault(f.remote(), f.remote())));
        table.setPrefHeight(200);

        Button add = new Button("Add", Icons.of(Material2OutlinedAL.ADD));
        add.setTooltip(new Tooltip("Add a filter that matches every device"));
        MenuButton fromDevice = new MenuButton("Add from Device", Icons.of(Material2OutlinedMZ.USB));
        if (options.hostUsbDevices().isEmpty())
        {
            MenuItem none = new MenuItem("No USB devices found on the host");
            none.setDisable(true);
            fromDevice.getItems().add(none);
        }
        for (UsbFilter device : options.hostUsbDevices())
        {
            MenuItem item = new MenuItem(device.name());
            item.setOnAction(e ->
            {
                usbFilters.add(device);
                table.getSelectionModel().select(usbFilters.size() - 1);
            });
            fromDevice.getItems().add(item);
        }
        Button edit = new Button("Edit…", Icons.of(Material2OutlinedAL.EDIT));
        Button up = new Button(null, Icons.of(Material2OutlinedAL.ARROW_UPWARD));
        up.setTooltip(new Tooltip("Move up: filters are tried in this order"));
        Button down = new Button(null, Icons.of(Material2OutlinedAL.ARROW_DOWNWARD));
        down.setTooltip(new Tooltip("Move down"));
        Button remove = new Button("Remove", Icons.of(Material2OutlinedAL.DELETE));
        for (ButtonBase b : new ButtonBase[] { add, fromDevice, edit, up, down, remove })
            b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        var selected = table.getSelectionModel().selectedIndexProperty();
        edit.disableProperty().bind(selected.lessThan(0));
        remove.disableProperty().bind(selected.lessThan(0));
        up.disableProperty().bind(selected.lessThan(1));
        down.disableProperty().bind(selected.lessThan(0).or(selected.greaterThanOrEqualTo(
                javafx.beans.binding.Bindings.size(usbFilters).subtract(1))));
        add.setOnAction(e ->
        {
            usbFilters.add(new UsbFilter(newFilterName(), true, "", "", "", "", "", "", "", ""));
            table.getSelectionModel().select(usbFilters.size() - 1);
        });
        edit.setOnAction(e ->
        {
            int i = table.getSelectionModel().getSelectedIndex();
            editUsbFilter(usbFilters.get(i)).ifPresent(f -> usbFilters.set(i, f));
        });
        up.setOnAction(e -> moveFilter(table, -1));
        down.setOnAction(e -> moveFilter(table, 1));
        remove.setOnAction(e -> usbFilters.remove(table.getSelectionModel().getSelectedIndex()));
        table.setRowFactory(v ->
        {
            javafx.scene.control.TableRow<UsbFilter> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(e ->
            {
                if (e.getClickCount() == 2 && !row.isEmpty())
                    edit.fire();
            });
            return row;
        });
        ToolBar bar = new ToolBar(add, fromDevice, edit, up, down, new Spacer(), remove);
        bar.getStyleClass().add("settings-toolbar");
        VBox box = new VBox(8, title, bar, table);
        VBox.setVgrow(table, Priority.ALWAYS);
        return box;
    }

    /** "New Filter N", one past the highest N in use, as the Qt GUI names them. */
    private String newFilterName()
    {
        int max = 0;
        for (UsbFilter f : usbFilters)
            if (f.name().matches("New Filter \\d{1,9}"))
                max = Math.max(max, Integer.parseInt(f.name().substring("New Filter ".length())));
        return "New Filter " + (max + 1);
    }

    private void moveFilter(TableView<UsbFilter> table, int by)
    {
        int i = table.getSelectionModel().getSelectedIndex();
        int j = i + by;
        if (i < 0 || j < 0 || j >= usbFilters.size())
            return;
        UsbFilter f = usbFilters.remove(i);
        usbFilters.add(j, f);
        table.getSelectionModel().select(j);
    }

    private java.util.Optional<UsbFilter> editUsbFilter(UsbFilter f)
    {
        Dialog<UsbFilter> d = new Dialog<>();
        d.initOwner(getDialogPane().getScene().getWindow());
        d.setTitle("USB Filter Details");
        TextField filterName = new TextField(f.name());
        filterName.setPrefColumnCount(28);
        TextField vendor = new TextField(f.vendorId());
        TextField product = new TextField(f.productId());
        TextField revision = new TextField(f.revision());
        TextField manufacturer = new TextField(f.manufacturer());
        TextField productName = new TextField(f.product());
        TextField serial = new TextField(f.serialNumber());
        TextField port = new TextField(f.port());
        for (TextField t : List.of(vendor, product, revision, manufacturer, productName, serial, port))
            t.setPromptText("Any");
        /* Main's rule, not the Qt GUI's looser hint: inside ranges and lists, plain numbers are decimal. */
        Tooltip hexHint = new Tooltip("One hexadecimal number, such as 046D, or ranges joined by |, such as "
                                      + "0x10-0x1F|0x30; in ranges, numbers without 0x are decimal");
        for (TextField t : List.of(vendor, product, revision, port))
            t.setTooltip(hexHint);
        ComboBox<String> remote = choice(List.of("", "yes", "no"), REMOTE, f.remote());
        TextField masked = new TextField(SettingsCheck.formatMask(f.maskedInterfaces()));
        masked.setPromptText("None");
        masked.setTooltip(new Tooltip("Interfaces of the device the guest does not get, one bit each: 0x1 is "
                                      + "interface 0, 0x6 interfaces 1 and 2. VBoxManage calls these masked "
                                      + "interfaces"));
        GridPane g = form();
        row(g, 0, "Name", filterName);
        row(g, 1, "Vendor ID", vendor);
        row(g, 2, "Product ID", product);
        row(g, 3, "Revision", revision);
        row(g, 4, "Manufacturer", manufacturer);
        row(g, 5, "Product", productName);
        row(g, 6, "Serial number", serial);
        row(g, 7, "Port", port);
        row(g, 8, "Remote", remote);
        row(g, 9, "Hidden interfaces", masked);
        Label maskProblem = new Label("Hidden interfaces: a hexadecimal number of up to 8 digits, such as 0x6.",
                                      Icons.of(Material2OutlinedMZ.WARNING));
        maskProblem.getStyleClass().add(Styles.DANGER);
        maskProblem.setWrapText(true);
        javafx.beans.binding.BooleanBinding badMask = javafx.beans.binding.Bindings.createBooleanBinding(
                () -> SettingsCheck.parseMask(masked.getText()) < 0, masked.textProperty());
        maskProblem.visibleProperty().bind(badMask);
        maskProblem.managedProperty().bind(badMask);
        /* The dialog keeps its first size otherwise, and the line would push OK out of it. */
        badMask.addListener((o, was, now) -> Platform.runLater(
                () -> d.getDialogPane().getScene().getWindow().sizeToScene()));
        d.getDialogPane().setContent(new VBox(12, g, maskProblem));
        ButtonType ok = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().setAll(ok, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ok).disableProperty().bind(filterName.textProperty().isEmpty().or(badMask));
        d.setResultConverter(b -> b == ok ? new UsbFilter(filterName.getText().strip(), f.active(),
                                                          vendor.getText().strip(), product.getText().strip(),
                                                          revision.getText().strip(),
                                                          manufacturer.getText().strip(),
                                                          productName.getText().strip(), serial.getText().strip(),
                                                          port.getText().strip(), remote.getValue(),
                                                          SettingsCheck.parseMask(masked.getText()))
                                          : null);
        return d.showAndWait();
    }

    /** One tab per port: the port number (or IRQ and I/O port), and what it is connected to on the host. */
    private Node serialPage(List<MachineSettings.SerialPort> ports)
    {
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        List<String> numbers = List.of("COM1", "COM2", "COM3", "COM4", USER_DEFINED);
        for (MachineSettings.SerialPort p : ports)
        {
            CheckBox enabled = new CheckBox("Enable serial port");
            enabled.setSelected(p.enabled());
            ComboBox<String> number = new ComboBox<>(FXCollections.observableArrayList(numbers));
            number.setValue(comName(p.irq(), p.ioAddress()));
            TextField irq = new TextField(Long.toString(p.irq()));
            irq.setPrefColumnCount(4);
            TextField io = new TextField(hex(p.ioAddress()));
            io.setPrefColumnCount(7);
            ComboBox<String> mode = choice(options.portModes(), SettingLabels.PORT_MODES, p.hostMode());
            CheckBox connect = new CheckBox("Connect to an existing pipe or socket");
            connect.setSelected(!p.server());
            TextField path = new TextField(p.path());
            Label pathLabel = new Label();
            ComboBox<String> uart = choice(withCurrent(options.uartTypes(), p.uartType()), UARTS, p.uartType());
            uart.setTooltip(new Tooltip("The serial chip the guest sees; 16550A suits most guests"));
            serials.add(new SerialControls(p.slot(), enabled, number, irq, io, mode, connect, path, uart));

            number.valueProperty().addListener((o, was, now) ->
            {
                int i = numbers.indexOf(now);
                if (i >= 0 && i < COM_PORTS.size())
                {
                    irq.setText(Long.toString(COM_PORTS.get(i)[0]));
                    io.setText(hex(COM_PORTS.get(i)[1]));
                }
            });
            Runnable refresh = () ->
            {
                boolean on = enabled.isSelected();
                String m = mode.getValue() == null ? "Disconnected" : mode.getValue();
                boolean custom = USER_DEFINED.equals(number.getValue());
                number.setDisable(!on);
                irq.setDisable(!on || !custom);
                io.setDisable(!on || !custom);
                mode.setDisable(!on);
                uart.setDisable(!on);
                /* Only a pipe or a TCP socket can be created by VirtualBox or connected to. */
                connect.setVisible(m.equals("HostPipe") || m.equals("TCP"));
                connect.setDisable(!on);
                path.setDisable(!on || m.equals("Disconnected"));
                pathLabel.setDisable(path.isDisabled());
                pathLabel.setText(switch (m)
                {
                    case "HostPipe" -> "Pipe";
                    case "HostDevice" -> "Device";
                    case "RawFile" -> "File";
                    case "TCP" -> connect.isSelected() ? "Address" : "Port";
                    default -> "Path or address";
                });
                path.setPromptText(switch (m)
                {
                    case "TCP" -> connect.isSelected() ? "host:port" : "A port to listen on, such as 2023";
                    case "HostDevice" -> "Such as /dev/ttyS0";
                    default -> "";
                });
            };
            for (Observable o : List.<Observable>of(enabled.selectedProperty(), number.valueProperty(),
                                                    mode.valueProperty(), connect.selectedProperty()))
                o.addListener(x -> refresh.run());
            refresh.run();

            HBox numberRow = new HBox(10, number, new Label("IRQ"), irq, new Label("I/O port"), io);
            numberRow.setAlignment(Pos.CENTER_LEFT);
            GridPane g = form();
            row(g, 0, "", enabled);
            row(g, 1, "Port number", numberRow);
            row(g, 2, "UART type", uart);
            row(g, 3, "Port mode", mode);
            row(g, 4, "", connect);
            g.add(pathLabel, 0, 5);
            g.add(path, 1, 5);
            g.setPadding(new Insets(14, 0, 0, 0));
            tabs.getTabs().add(new Tab("Port " + (p.slot() + 1), g));
        }
        return tabs;
    }

    /** The standard port with this IRQ and I/O port, or User-defined. */
    private static String comName(long irq, long io)
    {
        for (int i = 0; i < COM_PORTS.size(); i++)
            if (COM_PORTS.get(i)[0] == irq && COM_PORTS.get(i)[1] == io)
                return "COM" + (i + 1);
        return USER_DEFINED;
    }

    private static String hex(long value)
    {
        return "0x" + Long.toHexString(value).toUpperCase(Locale.ROOT);
    }

    private Node sharedFoldersPage()
    {
        TableView<MachineSettings.SharedFolder> table = new TableView<>(folders);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(muted("No shared folders. Add one to see a host folder inside the guest."));
        boolean kept = running();
        /* With the Kept column the path gives way, so that every header still fits. */
        table.getColumns().add(column("Name", kept ? 80 : 100, f -> f.name()));
        table.getColumns().add(column("Path", kept ? 100 : 210, f -> f.hostPath()));
        table.getColumns().add(column("Access", 85, f -> f.writable() ? "Full" : "Read-only"));
        table.getColumns().add(column("Auto-mount", 115, f -> f.autoMount() ? "Yes" : "No"));
        table.getColumns().add(column("Mount point", 120, f -> f.mountPoint()));
        if (kept)
            table.getColumns().add(column("Kept", 120, f -> f.temporary() ? "Until power off" : "Permanent"));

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
        /* Like the Qt GUI: a running machine can also share a folder only until it powers off. */
        CheckBox permanent = new CheckBox("Make permanent");
        permanent.setSelected(f == null || !f.temporary());
        permanent.setTooltip(new Tooltip("Otherwise the folder is shared only until the machine powers off"));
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
        if (running())
            row(g, 5, "", permanent);
        d.getDialogPane().setContent(g);
        ButtonType ok = new ButtonType(f == null ? "Add" : "OK", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().setAll(ok, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ok).disableProperty().bind(path.textProperty().isEmpty()
                                                                      .or(folderName.textProperty().isEmpty()));
        d.setResultConverter(b -> b == ok ? new MachineSettings.SharedFolder(folderName.getText().strip(),
                                                                             path.getText().strip(),
                                                                             !readOnly.isSelected(),
                                                                             autoMount.isSelected(),
                                                                             mountPoint.getText().strip(),
                                                                             running() && !permanent.isSelected())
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

    /**
     * The first free {port, device} on c for the type, or null if it has none
     * or cannot take the type now. Looks past the current port count, which
     * place() raises, except on a running machine, whose ports are fixed.
     */
    private int[] freeSlot(StorageController c, String type)
    {
        SettingsOptions.Bus bus = options.buses().get(c.base().bus());
        if (bus == null || !bus.deviceTypes().contains(type))
            return null;
        if (!full() && !(running() && !type.equals("Floppy")
                         && SettingsCheck.canHotPlugOn(c.base(), options.buses())))
            return null;
        for (int[] slot : StorageCheck.slots(bus))
            if (isFree(c, slot[0], slot[1]) && (full() || slot[0] < c.base().portCount()))
                return slot;
        return null;
    }

    /** Anything when off; a hot-pluggable device while the machine runs. */
    private boolean canRemove(Object selected)
    {
        return full() ? selected != null
                      : running() && selected instanceof Device d && d.attachment().hotPluggable();
    }

    private static boolean isFree(StorageController c, int port, int device)
    {
        return c.devices().stream().noneMatch(a -> a.port() == port && a.device() == device);
    }

    private boolean canAddController(String bus)
    {
        SettingsOptions.Bus b = options.buses().get(bus);
        return b != null && storage.stream().filter(c -> c.base().bus().equals(bus)).count() < b.maxInstances();
    }

    private void addController(String bus, String type)
    {
        SettingsOptions.Bus b = options.buses().get(bus);
        if (b == null || !canAddController(bus))
            return;
        String newName = StorageCheck.newControllerName(type, storage.stream().map(c -> c.base().name()).toList());
        /* Main turns host I/O cache on for new IDE and floppy controllers only (StorageController::init). */
        boolean cache = bus.equals("IDE") || bus.equals("Floppy");
        StorageController c = new StorageController(
                new Controller(newName, bus, type, Math.max(1, b.minPorts()), cache, "", List.of()), List.of());
        storage.add(c);
        watch(c.devices());
        rebuildStorageTree(c);
        revalidate();
    }

    /** Moves c to another bus, as the Qt editor does: its devices keep their slots where they can. */
    private void changeBus(StorageController c, String busName)
    {
        SettingsOptions.Bus bus = options.buses().get(busName);
        List<Attachment> moved = bus == null ? null : StorageCheck.moveTo(List.copyOf(c.devices()), bus);
        if (moved == null)
            return;
        c.rebus(busName, bus.controllerTypes().get(0), StorageCheck.portsFor(moved, bus));
        /* A type that cannot hot-plug takes the flag off its devices. */
        c.devices().setAll(moved.stream().map(a -> a.hotPluggable() && !canHotPlug(c, a.type())
                                                   ? a.withFlags(a.nonRotational(), false, a.tempEject()) : a)
                                .toList());
        rebuildStorageTree(c);
        revalidate();
    }

    private void addDrive(String type)
    {
        StorageController c = controllerOf(selectedStorage());
        int[] slot = c == null ? null : freeSlot(c, type);
        if (slot != null)
            rebuildStorageTree(place(c, new Attachment(slot[0], slot[1], type, "", "")));
    }

    /** Adds a to c, raising c's port count to reach a's port; returns its row. */
    private Device place(StorageController c, Attachment added)
    {
        /* As Main marks a device attached to a running machine. */
        Attachment a = running() ? added.withFlags(added.nonRotational(), true, added.tempEject()) : added;
        if (a.port() >= c.base().portCount())
            c.edit(c.base().name(), c.base().type(), a.port() + 1L, c.base().hostIoCache());
        c.devices().add(a);
        return new Device(c, a);
    }

    private void removeStorage(Object selected)
    {
        if (selected instanceof Device d)
            d.controller().devices().remove(d.attachment());
        else if (selected instanceof StorageController c)
            storage.remove(c);
        else
            return;
        rebuildStorageTree(null);
        revalidate();
    }

    /** Moves a device to another slot, on its controller or another; hot-plugging goes if the new one lacks it. */
    private void move(Device d, Slot to)
    {
        Attachment a = d.attachment();
        boolean hotPlug = a.hotPluggable() && canHotPlug(to.controller(), a.type());
        d.controller().devices().remove(a);
        rebuildStorageTree(place(to.controller(), a.withSlot(to.port(), to.device())
                                                    .withFlags(a.nonRotational(), hotPlug, a.tempEject())));
    }

    /** Whether a device of this type on c may be marked hot-pluggable (USB devices always are). */
    private boolean canHotPlug(StorageController c, String type)
    {
        SettingsOptions.Bus bus = options.buses().get(c.base().bus());
        return bus != null && bus.hotplugTypes().contains(c.base().type()) && !c.base().type().equals("USB")
               && !type.equals("Floppy");
    }

    private void replace(Device d, Attachment now)
    {
        ObservableList<Attachment> list = d.controller().devices();
        list.set(list.indexOf(d.attachment()), now);
        rebuildStorageTree(new Device(d.controller(), now));
    }

    /** Rebuilds the tree and selects select: a controller, a device row, or (null) the first controller. */
    private void rebuildStorageTree(Object select)
    {
        TreeItem<Object> root = new TreeItem<>();
        TreeItem<Object> toSelect = null;
        for (StorageController c : storage)
        {
            TreeItem<Object> ci = new TreeItem<>(c);
            ci.setExpanded(true);
            if (select == c)
                toSelect = ci;
            List<Attachment> sorted = new ArrayList<>(c.devices());
            sorted.sort(Comparator.comparingInt(Attachment::port).thenComparingInt(Attachment::device));
            for (Attachment a : sorted)
            {
                TreeItem<Object> ai = new TreeItem<>(new Device(c, a));
                ci.getChildren().add(ai);
                if (select instanceof Device d && d.controller() == c && d.attachment().equals(a))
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

    private void showStorageDetails(Object selected)
    {
        Node form = selected instanceof StorageController c ? controllerForm(c)
                    : selected instanceof Device d ? deviceForm(d)
                    : muted(storage.isEmpty() ? "No storage controllers. Add one to attach disks and drives."
                                              : "Select a controller or a device.");
        storageDetails.getChildren().setAll(form);
    }

    private Node controllerForm(StorageController c)
    {
        Controller base = c.base();
        SettingsOptions.Bus bus = options.buses().get(base.bus());
        TextField ctrlName = new TextField(base.name());
        ComboBox<String> type = choice(bus == null ? List.of() : bus.controllerTypes(), SettingLabels.CONTROLLER_TYPES, base.type());
        type.setMaxWidth(Double.MAX_VALUE);
        Spinner<Integer> ports = intSpinner(bus == null ? base.portCount() : bus.minPorts(),
                                            bus == null ? base.portCount() : bus.maxPorts(), base.portCount(), 1);
        ports.setPrefWidth(100);
        ports.setDisable(bus == null || bus.minPorts() == bus.maxPorts());
        CheckBox cache = new CheckBox("Use host I/O cache");
        cache.setSelected(base.hostIoCache());
        ComboBox<String> busChoice = new ComboBox<>();
        for (String b : BUS_ORDER)
        {
            SettingsOptions.Bus other = options.buses().get(b);
            if (b.equals(base.bus())
                || other != null && canAddController(b) && StorageCheck.fits(List.copyOf(c.devices()), other))
                busChoice.getItems().add(b);
        }
        busChoice.setValue(base.bus());
        busChoice.setMaxWidth(Double.MAX_VALUE);
        busChoice.setTooltip(new Tooltip("Only the buses that can hold all of this controller's devices are listed"));
        busChoice.setDisable(!full() || busChoice.getItems().size() < 2);
        /* Later: the tree is rebuilt, and this form with it, while the list is still closing. */
        busChoice.valueProperty().addListener((o, was, now) ->
        {
            if (now != null && !now.equals(base.bus()))
                Platform.runLater(() -> changeBus(c, now));
        });
        Runnable apply = () ->
        {
            c.edit(ctrlName.getText(), type.getValue(), ports.getValue(), cache.isSelected());
            /* A type that cannot hot-plug takes the flag off its devices. */
            for (Attachment a : List.copyOf(c.devices()))
                if (a.hotPluggable() && !canHotPlug(c, a.type()))
                    c.devices().set(c.devices().indexOf(a), a.withFlags(a.nonRotational(), false, a.tempEject()));
            storageTree.refresh();
            revalidate();
        };
        ctrlName.textProperty().addListener(o -> apply.run());
        type.valueProperty().addListener(o -> apply.run());
        ports.valueProperty().addListener(o -> apply.run());
        cache.selectedProperty().addListener(o -> apply.run());

        GridPane g = form();
        row(g, 0, "Name", ctrlName);
        row(g, 1, "Bus", busChoice);
        row(g, 2, "Type", type);
        row(g, 3, "Ports", withNote(ports, bus == null ? "" : "up to " + bus.maxPorts()));
        row(g, 4, "", cache);
        boolean rebused = !base.isNew() && original.storage().stream()
                .anyMatch(o -> o.name().equals(base.originalName()) && !o.bus().equals(base.bus()));
        String about = c.devices().size() + (c.devices().size() == 1 ? " device" : " devices")
                       + (base.isNew() ? " · added when you save"
                          : rebused ? " · made anew on this bus when you save" : "");
        Label info = muted(about);
        info.setWrapText(true);
        g.setDisable(!full());
        return new VBox(12, g, info);
    }

    private Node deviceForm(Device d)
    {
        Attachment a = d.attachment();
        ComboBox<Slot> slot = new ComboBox<>();
        for (StorageController c : storage)
        {
            SettingsOptions.Bus bus = options.buses().get(c.base().bus());
            if (bus == null || !bus.deviceTypes().contains(a.type()))
                continue;
            for (int[] s : StorageCheck.slots(bus))
                if ((c == d.controller() && s[0] == a.port() && s[1] == a.device()) || isFree(c, s[0], s[1]))
                    slot.getItems().add(new Slot(c, s[0], s[1]));
        }
        Slot current = new Slot(d.controller(), a.port(), a.device());
        if (!slot.getItems().contains(current))
            slot.getItems().add(0, current);
        slot.setValue(current);
        slot.setVisibleRowCount(12);
        slot.setMaxWidth(Double.MAX_VALUE);
        slot.setDisable(!full());
        /* Later: the tree is rebuilt, and this form with it, while the list is still closing. */
        slot.valueProperty().addListener((o, was, now) ->
        {
            if (now != null && !now.equals(current))
                Platform.runLater(() -> move(d, now));
        });

        GridPane g = form();
        row(g, 0, "Slot", slot);
        String medium = a.isNewDisk() ? "New " + gigabytes(a.newDiskBytes() / (1024 * 1024)) + " "
                                        + StorageCheck.formatOf(a.mediumLocation())
                                        + (a.newDiskFixed() ? ", pre-allocated" : "") + ", made on save"
                        : a.mediumLocation().isEmpty() ? "Empty" : a.mediumName().isEmpty()
                                                                   ? new File(a.mediumLocation()).getName()
                                                                   : a.mediumName();
        Label mediumLabel = new Label(medium);
        mediumLabel.setWrapText(true);
        row(g, 1, a.type().equals("HardDisk") ? "Disk" : "Medium", mediumLabel);
        int r = 2;
        if (!a.type().equals("HardDisk"))
        {
            Button choose = new Button("Choose…", Icons.of(Material2OutlinedAL.INSERT_DRIVE_FILE));
            Button eject = new Button("Eject", Icons.of(Material2OutlinedAL.EJECT));
            choose.getStyleClass().add(Styles.SMALL);
            eject.getStyleClass().add(Styles.SMALL);
            /* Main mounts and unmounts media on a running machine too, but not with a saved state. */
            choose.setDisable(!(full() || running()));
            eject.setDisable(a.mediumLocation().isEmpty() || !(full() || running()));
            choose.setOnAction(e -> pickMedium(a.type(), m -> replace(d, a.withMedium(m.location(), m.name(),
                                                                                      m.hostDrive()))));
            eject.setOnAction(e -> replace(d, a.withMedium("", "")));
            row(g, r++, "", new HBox(6, choose, eject));
        }
        else if (full())
        {
            /* Another disk in the same slot: detached and attached when saved, the old one's file kept. */
            Button choose = new Button("Other Disk…", Icons.of(Material2OutlinedAL.INSERT_DRIVE_FILE));
            choose.getStyleClass().add(Styles.SMALL);
            choose.setOnAction(e -> pickMedium("HardDisk", m -> replace(d, a.withMedium(m.location(), m.name()))));
            row(g, r++, "", choose);
        }
        if (!a.mediumLocation().isEmpty())
        {
            Label where = muted(a.mediumLocation());
            where.setWrapText(true);
            row(g, r++, "", where);
        }
        CheckBox ssd = new CheckBox("Solid-state drive");
        CheckBox live = new CheckBox("Live CD/DVD");
        live.setTooltip(new Tooltip("The disc stays in the drive when the guest ejects it"));
        CheckBox hotPlug = new CheckBox("Hot-pluggable");
        ssd.setSelected(a.nonRotational());
        live.setSelected(a.tempEject());
        hotPlug.setSelected(a.hotPluggable());
        ssd.setDisable(!full());
        hotPlug.setDisable(!full());
        if (a.type().equals("HardDisk"))
            row(g, r++, "", ssd);
        if (a.type().equals("DVD"))
        {
            /* Main keeps this flag in the settings file only while a disc is in the drive. */
            live.setDisable(a.mediumLocation().isEmpty() && !a.tempEject());
            if (live.isDisabled())
                live.setTooltip(new Tooltip("Insert a disc first: VirtualBox keeps this only for a drive with a disc"));
            row(g, r++, "", live);
            /* As in the Qt GUI: only for a drive of the host, and only while powered off. */
            if (a.hostDrive())
            {
                CheckBox passthrough = new CheckBox("Passthrough");
                passthrough.setTooltip(new Tooltip("The guest talks to the host's drive directly, so it can write "
                                                   + "discs and play protected ones"));
                passthrough.setSelected(a.passthrough());
                passthrough.setDisable(!full());
                passthrough.selectedProperty().addListener((o, was, now) ->
                        Platform.runLater(() -> replace(d, a.withPassthrough(now))));
                row(g, r++, "", passthrough);
            }
        }
        if (canHotPlug(d.controller(), a.type()))
            row(g, r++, "", hotPlug);
        if (a.type().equals("HardDisk"))
        {
            ComboBox<String> group = new ComboBox<>();
            fillGroups(group, BandwidthCheck.DISK, a.bandwidthGroup());
            group.setTooltip(new Tooltip("A bandwidth group limits how fast the disks in it read and write, together"));
            group.setDisable(!full());
            group.valueProperty().addListener((o, was, now) ->
            {
                String name = now == null || now.equals(NO_GROUP) ? "" : now;
                if (!name.equals(a.bandwidthGroup()))
                    Platform.runLater(() -> replace(d, a.withBandwidthGroup(name)));
            });
            /* An icon only: the form column is narrow, and the group's name needs the room. */
            Button groups = new Button("", Icons.of(Material2OutlinedMZ.TUNE));
            groups.setTooltip(new Tooltip("Disk bandwidth groups…"));
            groups.setAccessibleText("Disk bandwidth groups");
            groups.getStyleClass().add(Styles.BUTTON_ICON);
            groups.setDisable(options.access() == SettingsOptions.Access.READ_ONLY);
            groups.setOnAction(e ->
            {
                editBandwidthGroups(BandwidthCheck.DISK);
                rebuildStorageTree(new Device(d.controller(), d.controller().devices().stream()
                        .filter(x -> x.sameSlot(a) && x.type().equals(a.type())).findFirst().orElse(a)));
            });
            group.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(group, Priority.ALWAYS);
            HBox groupRow = new HBox(6, group, groups);
            groupRow.setAlignment(Pos.CENTER_LEFT);
            row(g, r, "Bandwidth", groupRow);
        }
        Runnable apply = () -> replace(d, a.withFlags(ssd.isSelected(), hotPlug.isSelected(), live.isSelected()));
        for (CheckBox cb : new CheckBox[] { ssd, live, hotPlug })
            cb.selectedProperty().addListener(o -> apply.run());
        return g;
    }

    /** Asks for a new disk's file and size; the disk is made when the settings are saved. */
    private java.util.Optional<Attachment> newDiskDialog(int[] slot)
    {
        Dialog<Attachment> dlg = new Dialog<>();
        dlg.initOwner(getDialogPane().getScene().getWindow());
        dlg.setTitle("New Hard Disk");
        Set<String> planned = plannedDisks();
        TextField location = new TextField(StorageCheck.newDiskPath(options.machineFolder(), name.getText(),
                                                                    p -> new File(p).exists(), planned));
        ComboBox<String> format = choice(StorageCheck.DISK_FORMATS, DISK_FORMATS, "VDI");
        CheckBox fixed = new CheckBox("Pre-allocate full size");
        fixed.setTooltip(new Tooltip("The file takes its full size on the host at once, which takes a while to "
                                     + "write; the guest's writes can then be a little faster"));
        /* The file's extension says the format, as in the Qt wizard. */
        format.valueProperty().addListener((o, was, now) ->
                location.setText(StorageCheck.withFormat(location.getText().strip(), now)));
        location.setPrefColumnCount(32);
        Button browse = new Button("Browse…");
        browse.setOnAction(e ->
        {
            File now = new File(location.getText());
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save the new disk as");
            if (now.getParentFile() != null && now.getParentFile().isDirectory())
                chooser.setInitialDirectory(now.getParentFile());
            chooser.setInitialFileName(now.getName());
            String ext = StorageCheck.extension(format.getValue());
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(format.getValue() + " disk images",
                                                                              "*" + ext));
            File f = chooser.showSaveDialog(dlg.getDialogPane().getScene().getWindow());
            if (f != null)
                location.setText(StorageCheck.withFormat(f.getAbsolutePath(), format.getValue()));
        });
        OsTypeInfo os = osType.getValue();
        long recommended = os == null ? 0 : os.recommendedHddBytes();
        int gb = recommended > 0 ? (int) Math.max(1, (recommended + GB - 1) / GB) : 20;
        Spinner<Integer> size = intSpinner(1, 2048, gb, 1);
        Label problem = new Label();
        problem.getStyleClass().add(Styles.DANGER);
        problem.setWrapText(true);

        GridPane g = form();
        HBox pathRow = new HBox(6, location, browse);
        HBox.setHgrow(location, Priority.ALWAYS);
        row(g, 0, "File", pathRow);
        row(g, 1, "Format", format);
        row(g, 2, "Size", withNote(size, "GB"));
        row(g, 3, "", fixed);
        Label about = muted("");
        about.textProperty().bind(javafx.beans.binding.Bindings.when(fixed.selectedProperty())
                .then("The file takes the full size now. Making it takes as long as writing that much, "
                      + "while the settings are saved.")
                .otherwise("Dynamically allocated: the file grows as the guest writes to it, up to this size."));
        about.setWrapText(true);
        about.setMinHeight(Region.USE_PREF_SIZE);
        row(g, 4, "", about);
        row(g, 5, "", problem);
        dlg.getDialogPane().setContent(g);
        dlg.getDialogPane().setPrefWidth(560);
        ButtonType ok = new ButtonType("Add", ButtonBar.ButtonData.OK_DONE);
        dlg.getDialogPane().getButtonTypes().setAll(ok, ButtonType.CANCEL);
        Runnable check = () ->
        {
            String path = location.getText().strip();
            String ext = StorageCheck.extension(format.getValue());
            String text = !new File(path).isAbsolute() ? "Give the full path of the new file."
                          : !StorageCheck.formatOf(path).equals(format.getValue())
                            ? "The file name must end in " + ext + " for a " + format.getValue() + "."
                          : new File(path).exists() ? "That file already exists."
                          : planned.contains(path) ? "Another new disk already uses that file."
                          : format.getValue().equals("VHD") && size.getValue() * GB > StorageCheck.MAX_VHD_BYTES
                            ? "A VHD can be at most 2040 GB." : "";
            problem.setText(text);
            dlg.getDialogPane().lookupButton(ok).setDisable(!text.isEmpty());
        };
        location.textProperty().addListener(o -> check.run());
        format.valueProperty().addListener(o -> check.run());
        size.valueProperty().addListener(o -> check.run());
        check.run();
        dlg.setResultConverter(b ->
        {
            if (b != ok)
                return null;
            File f = new File(location.getText().strip());
            return new Attachment(slot[0], slot[1], "HardDisk", f.getPath(), f.getName(), false, false, false,
                                  size.getValue() * GB, fixed.isSelected(), "");
        });
        return dlg.showAndWait();
    }

    /** The files of the new disks the dialog has so far. */
    private Set<String> plannedDisks()
    {
        Set<String> out = new java.util.HashSet<>();
        for (StorageController c : storage)
            for (Attachment a : c.devices())
                if (a.isNewDisk())
                    out.add(a.mediumLocation());
        return out;
    }

    /** Sets the media the picker lists; without it, only files can be chosen. */
    void setMediaSource(Function<String, CompletableFuture<List<MediumChoice>>> source)
    {
        mediaSource = source;
    }

    /**
     * Lets the user choose a medium for a device of this type, as the Qt
     * GUI's medium selector: the host's drives and the images VirtualBox
     * knows, or a file. Hard disks that this dialog has attached already
     * are left out. then gets the choice; nothing happens on Cancel.
     */
    private void pickMedium(String type, java.util.function.Consumer<MediumChoice> then)
    {
        Window owner = getDialogPane().getScene().getWindow();
        if (mediaSource == null)
        {
            File f = chooseMedium(owner, type);
            if (f != null)
                then.accept(new MediumChoice(f.getAbsolutePath(), f.getName(), false));
            return;
        }
        Set<String> inUse = new java.util.HashSet<>();
        if (type.equals("HardDisk"))
            for (StorageController c : storage)
                for (Attachment a : c.devices())
                    if (a.type().equals("HardDisk"))
                        inUse.add(a.mediumLocation());

        Dialog<MediumChoice> dlg = new Dialog<>();
        dlg.initOwner(owner);
        dlg.setTitle(switch (type)
        {
            case "DVD" -> "Choose an Optical Disk";
            case "Floppy" -> "Choose a Floppy Disk";
            default -> "Choose a Hard Disk";
        });
        ObservableList<MediumChoice> all = FXCollections.observableArrayList();
        javafx.collections.transformation.FilteredList<MediumChoice> shown = new javafx.collections.transformation
                .FilteredList<>(all);
        TableView<MediumChoice> table = new TableView<>(shown);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(muted("Reading the media VirtualBox knows…"));
        table.getColumns().add(column("Name", 200, MediumChoice::name));
        table.getColumns().add(column("Size", 90, m -> m.hostDrive() ? "Host drive" : size(m.size())));
        table.getColumns().add(column("Format", 70, MediumChoice::format));
        table.getColumns().add(column("Location", 330, m -> m.hostDrive() ? "" : m.location()));
        table.setPrefHeight(320);
        atlantafx.base.controls.CustomTextField search = new atlantafx.base.controls.CustomTextField();
        search.setPromptText("Search by name or location");
        search.setLeft(Icons.of(Material2OutlinedMZ.SEARCH));
        search.textProperty().subscribe(t ->
        {
            String q = t == null ? "" : t.strip().toLowerCase(Locale.ROOT);
            shown.setPredicate(m -> q.isEmpty() || m.name().toLowerCase(Locale.ROOT).contains(q)
                                    || m.location().toLowerCase(Locale.ROOT).contains(q));
        });
        Label note = muted(type.equals("HardDisk")
                           ? "Disks in use by another machine, or by a snapshot, are not listed."
                           : "Images VirtualBox knows whose file is there.");
        VBox box = new VBox(8, search, table, note);
        VBox.setVgrow(table, Priority.ALWAYS);
        box.setPrefSize(740, 380);
        box.setMinWidth(740); /* Without it the dialog opens 600 wide. */
        dlg.getDialogPane().setContent(box);
        dlg.setResizable(true);

        ButtonType choose = new ButtonType("Choose", ButtonBar.ButtonData.OK_DONE);
        ButtonType file = new ButtonType("Add File…", ButtonBar.ButtonData.LEFT);
        dlg.getDialogPane().getButtonTypes().setAll(file, choose, ButtonType.CANCEL);
        Node chooseButton = dlg.getDialogPane().lookupButton(choose);
        chooseButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        /* Add File… asks for the file at once, and the dialog ends with it. */
        Button fileButton = (Button) dlg.getDialogPane().lookupButton(file);
        fileButton.addEventFilter(javafx.event.ActionEvent.ACTION, e ->
        {
            e.consume();
            File f = chooseMedium(dlg.getDialogPane().getScene().getWindow(), type);
            if (f != null)
            {
                dlg.setResult(new MediumChoice(f.getAbsolutePath(), f.getName(), false));
                dlg.close();
            }
        });
        table.setOnMouseClicked(e ->
        {
            if (e.getClickCount() == 2 && table.getSelectionModel().getSelectedItem() != null)
            {
                dlg.setResult(table.getSelectionModel().getSelectedItem());
                dlg.close();
            }
        });
        dlg.setResultConverter(b -> b == choose ? table.getSelectionModel().getSelectedItem() : null);

        mediaSource.apply(type).whenCompleteAsync((list, err) ->
        {
            if (err != null)
            {
                table.setPlaceholder(muted("The media could not be read: " + ManagerView.describe(err)));
                return;
            }
            all.setAll(list.stream().filter(m -> !inUse.contains(m.location())).toList());
            table.setPlaceholder(muted("No " + (type.equals("HardDisk") ? "free disks" : "images")
                                       + ". Add one from a file."));
        }, Platform::runLater);
        Platform.runLater(search::requestFocus);
        dlg.showAndWait().ifPresent(then);
    }

    private static String size(long bytes)
    {
        if (bytes <= 0)
            return "";
        if (bytes >= GB)
            return String.format("%.1f GB", bytes / (double) GB);
        return Math.max(1, bytes / (1024 * 1024)) + " MB";
    }

    /** Fills a group choice with NO_GROUP and the groups of this type, and selects current. */
    private void fillGroups(ComboBox<String> box, String type, String current)
    {
        List<String> items = new ArrayList<>();
        items.add(NO_GROUP);
        items.addAll(BandwidthCheck.namesOf(bandwidth, type));
        if (!current.isEmpty() && !items.contains(current))
            items.add(current);
        box.getItems().setAll(items);
        box.setValue(current.isEmpty() ? NO_GROUP : current);
    }

    /**
     * The bandwidth groups of one type: a table with their limits, which
     * change in any state, and while the machine is off Add and Remove. OK
     * puts them back; disks and adapters in a removed group leave it.
     */
    private void editBandwidthGroups(String type)
    {
        bandwidthDialog(type).showAndWait();
    }

    Dialog<ButtonType> bandwidthDialog(String type)
    {
        boolean disk = type.equals(BandwidthCheck.DISK);
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(getDialogPane().getScene().getWindow());
        d.setTitle(disk ? "Disk Bandwidth Groups" : "Network Bandwidth Groups");
        ObservableList<BandwidthGroup> work = FXCollections.observableArrayList(
                bandwidth.stream().filter(g -> g.type().equals(type)).toList());
        Map<String, Integer> uses = BandwidthCheck.uses(collect().storage(), collect().network());
        TableView<BandwidthGroup> table = new TableView<>(work);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Label empty = muted(disk ? "No groups. A group limits how fast the disks in it read and write, together."
                                 : "No groups. A group limits how fast the adapters in it send, together.");
        empty.setWrapText(true);
        empty.setMaxWidth(400);
        empty.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        table.setPlaceholder(empty);
        table.getColumns().add(column("Name", 180, BandwidthGroup::name));
        table.getColumns().add(column("Limit", 110, BandwidthCheck::describe));
        table.getColumns().add(column("Used by", 120, g ->
        {
            int n = uses.getOrDefault(g.name(), 0);
            String what = disk ? (n == 1 ? " disk" : " disks") : (n == 1 ? " adapter" : " adapters");
            return n == 0 ? "Nothing" : n + what;
        }));
        table.setPrefHeight(200);

        /* Limits in MB/s; for a network group 0 is no limit, a disk group needs at least 1. */
        Spinner<Integer> limit = intSpinner(disk ? 1 : 0, 100_000, disk ? 20 : 10, 1);
        limit.setPrefWidth(110);
        Label limitLabel = new Label("Limit");
        HBox limitRow = new HBox(8, limitLabel, withNote(limit, disk ? "MB/s" : "MB/s  (0: no limit)"));
        limitRow.setAlignment(Pos.CENTER_LEFT);
        limitRow.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        table.getSelectionModel().selectedItemProperty().subscribe(g ->
        {
            if (g != null)
                limit.getValueFactory().setValue((int) Math.min(100_000, g.maxBytesPerSec() / BandwidthCheck.MB));
        });
        limit.valueProperty().addListener((o, was, now) ->
        {
            BandwidthGroup g = table.getSelectionModel().getSelectedItem();
            if (g != null && now != null && g.maxBytesPerSec() != now * BandwidthCheck.MB)
            {
                int i = work.indexOf(g);
                work.set(i, g.withLimit(now * BandwidthCheck.MB));
                table.getSelectionModel().select(i);
            }
        });

        TextField newName = new TextField();
        newName.setPromptText("Name of a new group");
        newName.setPrefColumnCount(18);
        Button add = new Button("Add", Icons.of(Material2OutlinedAL.ADD));
        Button remove = new Button("Remove", Icons.of(Material2OutlinedAL.DELETE));
        Label problem = new Label();
        problem.getStyleClass().add(Styles.DANGER);
        problem.setWrapText(true);
        Runnable checkName = () ->
        {
            List<BandwidthGroup> others = new ArrayList<>(work);
            /* Names are shared between disk and network groups. */
            bandwidth.stream().filter(g -> !g.type().equals(type)).forEach(others::add);
            String bad = newName.getText().isEmpty() ? "" : BandwidthCheck.nameProblem(newName.getText(), type, others);
            problem.setText(bad);
            add.setDisable(newName.getText().isEmpty() || !bad.isEmpty()
                           || !disk && work.size() >= BandwidthCheck.MAX_NETWORK_GROUPS);
        };
        newName.textProperty().addListener(o -> checkName.run());
        work.addListener((javafx.collections.ListChangeListener<BandwidthGroup>) c -> checkName.run());
        checkName.run();
        add.setOnAction(e ->
        {
            work.add(new BandwidthGroup(newName.getText(), type, (disk ? 20L : 10L) * BandwidthCheck.MB));
            table.getSelectionModel().selectLast();
            newName.clear();
        });
        newName.setOnAction(e ->
        {
            if (!add.isDisabled())
                add.fire();
        });
        remove.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        remove.setOnAction(e -> work.remove(table.getSelectionModel().getSelectedItem()));
        HBox addRow = new HBox(8, newName, add, new Spacer(), remove);
        addRow.setAlignment(Pos.CENTER_LEFT);
        /* Main adds and removes groups only while the machine is off; limits change in any state. */
        addRow.setDisable(!full());
        Label note = muted(full() ? "Removing a group takes its " + (disk ? "disks" : "adapters") + " out of it."
                                  : "While the machine " + (running() ? "runs" : "is saved")
                                    + ", only the limits can change, and a running machine follows them at once.");
        note.setWrapText(true);
        note.setMinHeight(Region.USE_PREF_SIZE);
        VBox box = new VBox(10, table, limitRow, addRow, problem, note);
        d.getDialogPane().setContent(box);
        d.getDialogPane().setPrefWidth(520);
        d.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        if (!work.isEmpty())
            table.getSelectionModel().selectFirst();
        d.setResultConverter(b ->
        {
            if (b == ButtonType.OK)
                putBandwidthGroups(type, work);
            return b;
        });
        return d;
    }

    /** Replaces the groups of type with groups; what was in a group that went leaves it. */
    private void putBandwidthGroups(String type, List<BandwidthGroup> groups)
    {
        List<BandwidthGroup> now = new ArrayList<>(bandwidth.stream().filter(g -> !g.type().equals(type)).toList());
        now.addAll(groups);
        now.sort(Comparator.comparing(BandwidthGroup::name));
        Set<String> names = new java.util.HashSet<>(BandwidthCheck.namesOf(now, type));
        bandwidth.setAll(now);
        if (type.equals(BandwidthCheck.DISK))
            for (StorageController c : storage)
                for (Attachment a : List.copyOf(c.devices()))
                    if (!a.bandwidthGroup().isEmpty() && !names.contains(a.bandwidthGroup()))
                        c.devices().set(c.devices().indexOf(a), a.withBandwidthGroup(""));
        for (NicControls n : nics)
        {
            String current = n.bandwidth().getValue();
            fillGroups(n.bandwidth(), BandwidthCheck.NETWORK,
                       current == null || current.equals(NO_GROUP) || !names.contains(current)
                       && type.equals(BandwidthCheck.NETWORK) ? "" : current);
        }
        revalidate();
    }

    private static File chooseFile(Window owner, String title, String what, String... patterns)
    {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter(what, patterns),
                                             new FileChooser.ExtensionFilter("All files", "*"));
        return chooser.showOpenDialog(owner);
    }

    /** Asks for an image file for a drive ("DVD", "Floppy") or a hard disk; null if none was chosen. */
    static File chooseMedium(Window owner, String deviceType)
    {
        return switch (deviceType)
        {
            case "Floppy" -> chooseFile(owner, "Choose a floppy image", "Floppy images",
                                        "*.img", "*.ima", "*.dsk", "*.flp");
            case "DVD" -> chooseFile(owner, "Choose an optical disk image", "Disk images", "*.iso", "*.dmg", "*.cdr");
            default -> chooseFile(owner, "Choose a hard disk image", "Disk images",
                                  "*.vdi", "*.vmdk", "*.vhd", "*.vhdx", "*.hdd", "*.qcow", "*.qcow2", "*.qed");
        };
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
                String type = SettingLabels.CONTROLLER_TYPES.getOrDefault(c.base().type(), c.base().type());
                HBox box = new HBox(8, Icons.of(Material2OutlinedMZ.STORAGE), n,
                                    muted(type + (c.base().isNew() ? " · new" : "")));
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
            String slot = StorageCheck.slotLabel(((Device) item).controller().base().bus(), a.port(), a.device());
            String flags = (a.nonRotational() ? " · SSD" : "") + (a.tempEject() ? " · Live" : "")
                           + (a.hotPluggable() ? " · Hot-pluggable" : "");
            Label sub = muted(kind + " · " + slot + flags
                              + (a.isNewDisk() ? " · new, " + gigabytes(a.newDiskBytes() / (1024 * 1024))
                                 : a.mediumLocation().isEmpty() ? "" : " · " + a.mediumLocation()));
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

    /** The guest OS types of an architecture, family by family, with current chosen. */
    static void fillOsTypes(ComboBox<OsTypeInfo> box, List<OsTypeInfo> types, String architecture, String current)
    {
        box.getItems().setAll(types.stream().filter(t -> t.architecture().equals(architecture))
                                   .sorted(Comparator.comparing(OsTypeInfo::familyDescription)
                                                     .thenComparing(OsTypeInfo::description))
                                   .toList());
        box.getItems().stream().filter(t -> t.id().equals(current)).findFirst().ifPresent(box::setValue);
        box.setCellFactory(v -> new OsCell());
        box.setButtonCell(new OsCell());
        box.setVisibleRowCount(14);
    }

    /** The kinds of network to attach an adapter to. */
    static ComboBox<String> attachmentChoice(SettingsOptions options, String current)
    {
        List<String> kinds = new ArrayList<>(PICKABLE);
        if (!options.hostOnlyNetworks().isEmpty())
            kinds.add("HostOnlyNetwork");
        kinds.add("Generic");
        return choice(kinds, SettingLabels.ATTACH, current);
    }

    static GridPane form()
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

    static void row(GridPane g, int row, String key, Node value)
    {
        if (!key.isEmpty())
            g.add(new Label(key), 0, row);
        g.add(value, 1, row);
    }

    /**
     * The page, disabled under a note when the machine's state does not let
     * Main change it. A read-only dialog is disabled as a whole instead.
     */
    private Node lockedUnless(Node page, boolean allowed, String states)
    {
        if (allowed || !options.editable())
            return page;
        page.setDisable(true);
        Label note = new Label("These settings can be changed only while the machine is " + states + ".",
                               Icons.of(Material2OutlinedAL.LOCK));
        note.setWrapText(true);
        note.getStyleClass().add(Styles.TEXT_MUTED);
        return new VBox(14, note, page);
    }

    private static Node withNote(Node control, String note)
    {
        HBox box = new HBox(10, control, muted(note));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    static Label muted(String text)
    {
        Label l = new Label(text);
        l.getStyleClass().add(Styles.TEXT_MUTED);
        return l;
    }

    static <T> TableColumn<T, String> column(String title, double width,
                                                     java.util.function.Function<T, String> value)
    {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyStringWrapper(value.apply(cd.getValue())));
        return c;
    }

    /**
     * A spinner that also takes typed values as they are typed, not only on
     * Enter. One out of range may be the start of another (the 1 of 1024), so
     * it is only marked until then. Leaving the field or Enter makes it the
     * nearest; Enter does only that, so that what is saved was seen before.
     */
    static Spinner<Integer> intSpinner(long min, long max, long value, int step)
    {
        int lo = (int) Math.min(min, value), hi = (int) Math.max(max, value);
        Spinner<Integer> s = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(lo, hi, (int) value, step));
        s.setEditable(true);
        s.setPrefWidth(150);
        s.setMinWidth(Region.USE_PREF_SIZE);
        s.getEditor().textProperty().addListener((o, was, text) ->
        {
            boolean fits = fits(s);
            s.getEditor().pseudoClassStateChanged(Styles.STATE_DANGER, !fits);
            if (fits && Integer.parseInt(text.strip()) != s.getValue())
                s.getValueFactory().setValue(Integer.parseInt(text.strip()));
        });
        s.addEventFilter(KeyEvent.KEY_PRESSED, e ->
        {
            if (e.getCode() != KeyCode.ENTER || fits(s))
                return;
            if (s.getEditor().getText().strip().matches("-?\\d{1,9}"))
                s.commitValue();
            else
                s.getEditor().setText(String.valueOf(s.getValue()));
            e.consume();
        });
        return s;
    }

    /** Whether what is typed in a spinner from intSpinner is a number that it takes. */
    static boolean fits(Spinner<Integer> s)
    {
        var range = (SpinnerValueFactory.IntegerSpinnerValueFactory) s.getValueFactory();
        try
        {
            int v = Integer.parseInt(s.getEditor().getText().strip());
            return v >= range.getMin() && v <= range.getMax();
        }
        catch (NumberFormatException e)
        {
            return false;
        }
    }

    /** A combo box of Main enum names shown with friendly labels; keeps current even if not offered. */
    static ComboBox<String> choice(List<String> values, Map<String, String> names, String current)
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
