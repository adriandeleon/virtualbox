package org.vboxfx.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;

import javafx.animation.PauseTransition;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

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
import javafx.scene.control.PasswordField;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.geometry.Orientation;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Duration;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.IsoInfo;
import org.vboxfx.api.NewVmSpec;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.api.UnattendedSpec;
import org.vboxfx.model.UnattendedCheck;

/**
 * One-page New VM dialog: name, folder, OS, memory, CPUs, disk, ISO on the
 * left; on the right the unattended installation of the guest OS, as in the
 * Qt wizard. Memory, CPUs and disk follow the OS type's recommendations. An
 * ISO is read by VBoxSVC as soon as it is chosen: the OS it holds becomes the
 * OS type, and if VirtualBox can install it the right side is filled in.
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
    private final Label isoNote = ToolsWindow.note("");
    private final Label problem = new Label();

    /* Unattended installation. */
    private final CheckBox unattended = new CheckBox("Install the guest OS for me");
    private final TextField user = new TextField();
    private final PasswordField password = new PasswordField();
    private final PasswordField repeat = new PasswordField();
    private final TextField hostname = new TextField();
    private final TextField domain = new TextField(UnattendedCheck.DEFAULT_DOMAIN);
    private final ComboBox<String> edition = new ComboBox<>();
    private final TextField productKey = new TextField();
    private final CheckBox installAdditions = new CheckBox("Install the Guest Additions");
    private final TextField additionsIso = new TextField();
    private final CheckBox headless = new CheckBox("Start the machine without a window");
    private final Label unattendedNote = ToolsWindow.note("");
    /* More options; "" keeps IUnattended's default, the host's for locale, country and time zone. */
    private final TextField fullName = new TextField();
    private final TextField locale = new TextField();
    private final TextField country = new TextField();
    private final ComboBox<String> timeZone = new ComboBox<>();
    private final TextField proxy = new TextField();
    private final TextField postInstall = new TextField();
    private final CheckBox minimal = new CheckBox("Minimal installation");
    private final CheckBox avoidUpdates = new CheckBox("No updates from the network");
    /* Windows Setup's language, of those on the ISO; none picked keeps the ISO's first. */
    private final ComboBox<String> language = new ComboBox<>();
    private final TextField kernelParameters = new TextField();
    /* The answers on one tab and these on another: shown together they are taller than some screens. */
    private final Tab more = new Tab("More options");
    /** The host's values, which VirtualBox uses when a field is left empty. */
    private static final String HOST_LOCALE = hostLocale();
    private static final String HOST_ZONE = java.util.TimeZone.getDefault().getID();
    private final ObjectProperty<IsoInfo> detected = new SimpleObjectProperty<>();
    private final Function<String, CompletableFuture<IsoInfo>> detector;
    private final PauseTransition detectDelay = new PauseTransition(Duration.millis(350));
    private final List<OsTypeInfo> types;
    /** The host name follows the machine name until it is edited. */
    private boolean hostnameEdited;
    private boolean settingHostname;
    private static final Predicate<String> READABLE = path -> Files.isReadable(Path.of(path)) && new File(path).isFile();

    NewVmDialog(Window owner, List<OsTypeInfo> osTypes, String defaultFolder, Set<String> existingNames,
                Function<String, CompletableFuture<IsoInfo>> detector)
    {
        this.detector = detector;
        initOwner(owner);
        setTitle("New Virtual Machine");
        setHeaderText("Create a virtual machine");

        /* Only offer guests this host's CPU architecture can run. */
        String hostArch = System.getProperty("os.arch", "").matches("aarch64|arm64") ? "ARM" : "x86";
        types = osTypes.stream().filter(t -> t.architecture().equals(hostArch)).toList();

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
        iso.setPromptText("Optional: an installer ISO");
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
        grid.setMinWidth(Region.USE_PREF_SIZE);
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
        grid.add(isoNote, 1, row++);
        isoNote.setMaxWidth(420);
        family.setMaxWidth(Double.MAX_VALUE);
        type.setMaxWidth(Double.MAX_VALUE);

        VBox install = installPane();
        problem.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.DANGER);
        problem.setWrapText(true);
        HBox columns = new HBox(20, grid, new Separator(Orientation.VERTICAL), install);
        HBox.setHgrow(install, Priority.ALWAYS);
        VBox content = new VBox(6, columns, problem);
        content.setPadding(new Insets(0, 20, 0, 0));
        VBox.setMargin(problem, new Insets(0, 0, 0, 20));
        getDialogPane().setContent(content);
        getDialogPane().setPrefWidth(1080);
        ButtonType create = new ButtonType("Create", ButtonType.OK.getButtonData());
        getDialogPane().getButtonTypes().setAll(create, ButtonType.CANCEL);
        Button createButton = (Button) getDialogPane().lookupButton(create);
        createButton.textProperty().bind(Bindings.when(installing()).then("Create and Install").otherwise("Create"));
        /* The button bar sizes its buttons alike, from their first text: let this one grow. */
        javafx.scene.control.ButtonBar.setButtonUniformSize(createButton, false);
        createButton.setMinWidth(Region.USE_PREF_SIZE);

        name.textProperty().subscribe(n ->
        {
            if (hostnameEdited)
                return;
            settingHostname = true;
            hostname.setText(n.isBlank() ? "" : UnattendedCheck.defaultHostname(n.trim()));
            settingHostname = false;
        });
        hostname.textProperty().subscribe(h -> hostnameEdited |= !settingHostname && !h.isEmpty());
        detectDelay.setOnFinished(e -> detect());
        iso.textProperty().subscribe(t ->
        {
            detected.set(null);
            isoNote.setText("");
            detectDelay.playFromStart();
        });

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
            if (!installing().get())
                return "";
            IsoInfo info = detected.get();
            String familyId = type.getValue() == null ? "" : type.getValue().familyId();
            List<String> problems = new java.util.ArrayList<>(UnattendedCheck.problems(
                    user.getText(), familyId,
                    password.getText(), repeat.getText(), hostname.getText(), domain.getText(),
                    productKey.getText(), info.productKeyRequired(),
                    installAdditions.isSelected(), additionsIso.getText().trim(), READABLE));
            problems.addAll(UnattendedCheck.moreProblems(fullName.getText().strip(), locale.getText().strip(),
                                                         country.getText().strip(), zone(), HOST_ZONE, familyId,
                                                         proxy.getText().strip(), postInstall.getText().strip()));
            if (!kernelParameters.isDisabled())
                problems.addAll(UnattendedCheck.kernelParametersProblem(kernelParameters.getText().strip()));
            return problems.isEmpty() ? "" : problems.getFirst();
        }, name.textProperty(), folder.textProperty(), iso.textProperty(), detected, unattended.selectedProperty(),
           user.textProperty(), password.textProperty(), repeat.textProperty(), hostname.textProperty(),
           domain.textProperty(), productKey.textProperty(), installAdditions.selectedProperty(),
           additionsIso.textProperty(), type.valueProperty(), fullName.textProperty(), locale.textProperty(),
           country.textProperty(), timeZone.getEditor().textProperty(), timeZone.valueProperty(),
           proxy.textProperty(), postInstall.textProperty(), kernelParameters.textProperty()));
        BooleanBinding invalid = name.textProperty().isEmpty().or(problem.textProperty().isNotEmpty())
                                     .or(type.valueProperty().isNull());
        getDialogPane().lookupButton(create).disableProperty().bind(invalid);

        setResultConverter(bt -> bt != create ? null
                : new NewVmSpec(name.getText().trim(), folder.getText().trim(), type.getValue(),
                                memory.getValue(), cpus.getValue(),
                                createDisk.isSelected() ? diskGb.getValue() * GIB : 0, iso.getText().trim(),
                                installing().get() ? unattendedSpec() : null));
        setOnShown(e -> name.requestFocus());
    }

    /** True when the unattended installation is available and chosen. */
    private javafx.beans.binding.BooleanBinding installing()
    {
        return Bindings.createBooleanBinding(() -> available() && unattended.isSelected(),
                                             detected, unattended.selectedProperty());
    }

    private boolean available()
    {
        IsoInfo info = detected.get();
        return info != null && info.supported();
    }

    private VBox installPane()
    {
        Label title = new Label("Guest OS installation");
        title.getStyleClass().add(Styles.TITLE_4);
        GridPane g = ToolsWindow.grid();
        g.setVgap(10);
        int row = 0;
        ToolsWindow.row(g, row++, "User name", user);
        ToolsWindow.row(g, row++, "Password", password);
        ToolsWindow.row(g, row++, "Repeat password", repeat);
        ToolsWindow.row(g, row++, "Host name", hostname);
        ToolsWindow.row(g, row++, "Domain", domain);
        Label editionLabel = new Label("Edition");
        g.add(editionLabel, 0, row);
        ToolsWindow.row(g, row++, "", edition);
        Label keyLabel = new Label("Product key");
        g.add(keyLabel, 0, row);
        ToolsWindow.row(g, row++, "", productKey);
        Button browseAdditions = new Button("Browse…");
        browseAdditions.setMinWidth(Region.USE_PREF_SIZE);
        browseAdditions.setOnAction(e ->
        {
            FileChooser chooser = new FileChooser();
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Disk images", "*.iso", "*.ISO"));
            File picked = chooser.showOpenDialog(getDialogPane().getScene().getWindow());
            if (picked != null)
                additionsIso.setText(picked.getPath());
        });
        ToolsWindow.row(g, row++, "", installAdditions);
        ToolsWindow.row(g, row++, "", grow(additionsIso, browseAdditions));
        ToolsWindow.row(g, row, "", headless);
        edition.setMaxWidth(Double.MAX_VALUE);
        productKey.setPromptText("XXXXX-XXXXX-XXXXX-XXXXX-XXXXX");
        additionsIso.setPromptText("VBoxGuestAdditions.iso");
        productKey.focusedProperty().subscribe(f ->
        {
            if (!f && UnattendedCheck.productKeyProblem(productKey.getText(), false).isEmpty())
                productKey.setText(UnattendedCheck.formatKey(productKey.getText()));
        });

        /* Edition: only for an ISO with several (Windows). Product key: Windows, or when the edition needs one. */
        edition.visibleProperty().bind(Bindings.isNotEmpty(edition.getItems()));
        editionLabel.visibleProperty().bind(edition.visibleProperty());
        productKey.visibleProperty().bind(Bindings.createBooleanBinding(() ->
                (type.getValue() != null && type.getValue().familyId().toLowerCase().contains("windows"))
                || (detected.get() != null && detected.get().productKeyRequired()), type.valueProperty(), detected));
        keyLabel.visibleProperty().bind(productKey.visibleProperty());
        for (javafx.scene.Node n : List.of(edition, editionLabel, productKey, keyLabel))
            n.managedProperty().bind(n.visibleProperty());
        unattendedNote.textProperty().bind(Bindings.createStringBinding(() ->
        {
            IsoInfo info = detected.get();
            if (info == null)
                return "Choose an installer ISO. If VirtualBox can install the OS on it, it does so with these "
                     + "answers, then the machine starts by itself.";
            if (!info.supported())
                return "VirtualBox cannot install the OS on this ISO by itself.";
            return "VirtualBox installs the OS with these answers and starts the machine. The password is for "
                 + "the user and for the administrator.";
        }, detected));

        unattended.disableProperty().bind(Bindings.createBooleanBinding(() -> !available(), detected));
        additionsIso.disableProperty().bind(installAdditions.selectedProperty().not());
        browseAdditions.disableProperty().bind(installAdditions.selectedProperty().not());

        GridPane moreGrid = morePane();
        more.setContent(moreGrid);
        Tab basics = new Tab("Basics", g);
        TabPane tabs = new TabPane(basics, more);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        /* The tab pane sets its tabs' content disabled with the tabs: disable it whole. */
        tabs.disableProperty().bind(installing().not());
        for (Tab t : List.of(basics, more))
            t.getContent().setStyle("-fx-padding: 12 0 0 0;");
        VBox box = new VBox(12, title, unattended, unattendedNote, tabs);
        box.setMinWidth(420);
        return box;
    }

    /** The further IUnattended options, empty for VirtualBox's defaults, which the prompts show. */
    private GridPane morePane()
    {
        GridPane g = ToolsWindow.grid();
        g.setVgap(10);
        int row = 0;
        ToolsWindow.row(g, row++, "Full name", fullName);
        ToolsWindow.row(g, row++, "Locale", locale);
        ToolsWindow.row(g, row++, "Country", country);
        ToolsWindow.row(g, row++, "Time zone", timeZone);
        ToolsWindow.row(g, row++, "Proxy", proxy);
        ToolsWindow.row(g, row++, "Run at the end", postInstall);
        ToolsWindow.row(g, row++, "Language", language);
        ToolsWindow.row(g, row++, "Kernel parameters", kernelParameters);
        ToolsWindow.row(g, row++, "", minimal);
        ToolsWindow.row(g, row, "", avoidUpdates);
        language.setMaxWidth(Double.MAX_VALUE);
        /* Only Windows Setup's answer file names a language, and there it must be one the ISO has. */
        language.disableProperty().bind(Bindings.createBooleanBinding(
                () -> !windows() || language.getItems().size() < 2, type.valueProperty(), language.getItems()));
        kernelParameters.disableProperty().bind(Bindings.createBooleanBinding(
                () -> type.getValue() == null || !type.getValue().familyId().equals("Linux"), type.valueProperty()));
        kernelParameters.setPromptText("None added, or such as nomodeset");
        fullName.promptTextProperty().bind(Bindings.createStringBinding(
                () -> user.getText().isEmpty() ? "The user name" : user.getText(), user.textProperty()));
        locale.setPromptText(HOST_LOCALE.isEmpty() ? "en_US" : HOST_LOCALE);
        country.setPromptText(HOST_LOCALE.length() == 5 ? HOST_LOCALE.substring(3) : "US");
        timeZone.setEditable(true);
        timeZone.getItems().setAll(UnattendedCheck.timeZoneNames());
        timeZone.setPromptText(HOST_ZONE);
        timeZone.setMaxWidth(Double.MAX_VALUE);
        timeZone.setVisibleRowCount(14);
        proxy.setPromptText("None, or such as http://proxy:3128");
        postInstall.setPromptText("Nothing");
        fullName.setTooltip(new Tooltip("The user's full name, which the guest shows at login"));
        locale.setTooltip(new Tooltip("Language and region of the guest, such as en_US or de_DE; empty for "
                                      + "this host's"));
        country.setTooltip(new Tooltip("Two capitals, such as US or DE; empty for this host's. Of VirtualBox's "
                                       + "answer files only Ubuntu's uses it."));
        timeZone.setTooltip(new Tooltip("A place's name such as Europe/Berlin; empty for this host's"));
        proxy.setTooltip(new Tooltip("Used by the installer and the guest's package manager, where the "
                                     + "installation scripts set one"));
        postInstall.setTooltip(new Tooltip("Runs last, after the Guest Additions are installed, and its output "
                                           + "goes to the guest's installation log. On Debian and Ubuntu it runs "
                                           + "in the installer as root, with the new system under /target; on "
                                           + "Windows as a cmd line."));
        minimal.setTooltip(new Tooltip("Fewer packages, where the guest's installer offers that (Red Hat, Oracle "
                                       + "Linux, Fedora and Debian)"));
        avoidUpdates.setTooltip(new Tooltip("Installs the packages on the ISO only, where the installer can (Debian "
                                            + "and Oracle Linux)"));
        language.setTooltip(new Tooltip("The language Windows is installed in, of those on the ISO; none chosen "
                                        + "keeps the ISO's first. Other guests take the locale."));
        kernelParameters.setTooltip(new Tooltip("Added to VirtualBox's own parameters on the installer's boot "
                                                + "menu (Debian, Ubuntu, Red Hat and the like); they apply to the "
                                                + "installer only"));
        return g;
    }

    private boolean windows()
    {
        return type.getValue() != null && type.getValue().familyId().toLowerCase().contains("windows");
    }

    /** The time zone typed or picked; an editable list's value lags its editor until Enter. */
    private String zone()
    {
        String typed = timeZone.getEditor().getText();
        return (typed == null ? "" : typed).strip();
    }

    /** "de_DE" for this host's locale, or "" when it has no country. */
    private static String hostLocale()
    {
        java.util.Locale l = java.util.Locale.getDefault();
        return l.getLanguage().length() == 2 && l.getCountry().length() == 2 ? l.getLanguage() + "_" + l.getCountry()
                                                                             : "";
    }

    /** Reads the ISO in VBoxSVC; a late answer for a path no longer in the field is dropped. */
    private void detect()
    {
        String path = iso.getText().trim();
        if (path.isEmpty() || !new File(path).isFile())
            return;
        isoNote.setText("Reading the ISO…");
        ToolsWindow.onFx(detector.apply(path), (info, t) ->
        {
            if (!path.equals(iso.getText().trim()))
                return;
            if (t != null)
            {
                isoNote.setText("Could not read the ISO: " + ManagerView.describe(t));
                return;
            }
            applyDetection(info);
        });
    }

    private void applyDetection(IsoInfo info)
    {
        if (info.recognised())
            types.stream().filter(t -> t.id().equals(info.osTypeId())).findFirst().ifPresent(t ->
            {
                family.setValue(t.familyDescription());
                type.setValue(t);
            });
        String os = describeOs(info);
        if (!info.recognised())
            isoNote.setText("VirtualBox does not recognise the OS on this ISO. It is inserted for you to install by hand.");
        else if (!info.supported())
            isoNote.setText("Found " + os + ". VirtualBox cannot install this one by itself; "
                          + "the ISO is inserted for you to install by hand.");
        else
            isoNote.setText("Found " + os + ". VirtualBox can install it for you.");

        if (user.getText().isEmpty())
            user.setText(info.defaultUser());
        if (additionsIso.getText().isEmpty() && !info.defaultAdditionsIso().isBlank())
        {
            additionsIso.setText(info.defaultAdditionsIso());
            installAdditions.setSelected(READABLE.test(info.defaultAdditionsIso()));
        }
        edition.getItems().setAll(info.imageNames());
        List<String> languages = info.osLanguages().isBlank() ? List.of()
                                                              : List.of(info.osLanguages().strip().split("\\s+"));
        language.getItems().setAll(languages);
        language.setValue(null);
        language.setPromptText(languages.isEmpty() ? "The ISO's" : "The ISO's: " + languages.getFirst());
        /* IUnattended's default image is index 1. */
        int first = info.imageIndices().indexOf(1L);
        if (!edition.getItems().isEmpty())
            edition.getSelectionModel().select(Math.max(0, first));
        unattended.setSelected(info.supported());
        detected.set(info);
    }

    /** "Fedora (64-bit), version 45 (WS Live)": the type's name, then what the ISO says. */
    private String describeOs(IsoInfo info)
    {
        String desc = types.stream().filter(t -> t.id().equals(info.osTypeId())).map(OsTypeInfo::description)
                           .findFirst().orElse(info.osTypeId());
        String version = info.osVersion().trim();
        String flavor = info.osFlavor().trim();
        String out = desc + (version.isEmpty() ? "" : ", version " + version);
        if (!flavor.isEmpty() && !desc.contains(flavor.split("\\s+")[0]))
            out += " (" + flavor + ")";
        return out;
    }

    private UnattendedSpec unattendedSpec()
    {
        IsoInfo info = detected.get();
        int pick = edition.getSelectionModel().getSelectedIndex();
        long index = pick >= 0 && pick < info.imageIndices().size() ? info.imageIndices().get(pick) : 0;
        String key = UnattendedCheck.normaliseKey(productKey.getText());
        return new UnattendedSpec(user.getText(), password.getText(),
                                  hostname.getText() + "." + domain.getText(),
                                  key.isEmpty() ? "" : UnattendedCheck.formatKey(key),
                                  installAdditions.isSelected(), additionsIso.getText().trim(), index,
                                  headless.isSelected(), fullName.getText().strip(), locale.getText().strip(),
                                  country.getText().strip(), canonicalZone(zone()), proxy.getText().strip(),
                                  postInstall.getText().strip(), minimal.isSelected(), avoidUpdates.isSelected(),
                                  language.isDisabled() || language.getValue() == null ? "" : language.getValue(),
                                  kernelParameters.isDisabled() ? "" : kernelParameters.getText().strip());
    }

    /** The zone as VirtualBox spells it (its lookup ignores capitals; the answer files take the name as given). */
    private static String canonicalZone(String zone)
    {
        return UnattendedCheck.timeZoneNames().stream().filter(z -> z.equalsIgnoreCase(zone)).findFirst()
                              .orElse(zone);
    }

    /** Fills in the installer ISO, which is then read as if it had been chosen. */
    void setIso(String path)
    {
        iso.setText(path);
    }

    /* Hooks for DevCapture. */

    void fillForCapture(String machineName)
    {
        name.setText(machineName);
        password.setText("capture-only");
        repeat.setText("capture-only");
        headless.setSelected(true);
    }

    /** Presses the default button as a user would; null if it was disabled. */
    NewVmSpec pressCreateForCapture()
    {
        Button ok = (Button) getDialogPane().lookupButton(getDialogPane().getButtonTypes().getFirst());
        if (ok.isDisabled())
            return null;
        ok.fire();
        return getResult();
    }

    private static HBox grow(TextField field, Button button)
    {
        HBox.setHgrow(field, Priority.ALWAYS);
        return new HBox(8, field, button);
    }
}
