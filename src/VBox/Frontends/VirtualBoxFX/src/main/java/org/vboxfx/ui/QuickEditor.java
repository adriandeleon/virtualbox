package org.vboxfx.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.beans.Observable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import org.kordamp.ikonli.material2.Material2OutlinedAL;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.MediumChoice;
import org.vboxfx.api.OsTypeInfo;
import org.vboxfx.api.SettingsOptions;
import org.vboxfx.model.QuickEdit;
import org.vboxfx.model.SettingLabels;

/**
 * Changes one value from the Details tab: a menu for a setting that is one of
 * a few and for a drive's disc, a small dialog for the others, as the Qt
 * manager's. What comes out are whole settings, saved and checked the same
 * way as the Settings dialog's.
 */
final class QuickEditor
{
    /** What an edit needs to know. osTypes and media are empty for the edits that do not ask for them. */
    record Input(MachineSettings settings, SettingsOptions options, List<OsTypeInfo> osTypes,
                 List<MediumChoice> media, Set<String> otherNames)
    {
        List<String> problems(MachineSettings after)
        {
            return QuickEdit.problems(settings, after, options, otherNames);
        }
    }

    /** So many images at most are offered in the menu; the others are a file chooser away. */
    private static final int MAX_IMAGES = 12;

    private final Window owner;
    private final QuickEdit edit;
    private final Input in;
    private final Consumer<MachineSettings> save;

    QuickEditor(Window owner, QuickEdit edit, Input in, Consumer<MachineSettings> save)
    {
        this.owner = owner;
        this.edit = edit;
        this.in = in;
        this.save = save;
    }

    /** Opens the editor: a menu at this place on the screen, or a dialog over the window. */
    void show(double x, double y)
    {
        if (takesMenu())
        {
            menu().show(owner, x, y);
            return;
        }
        dialog().showAndWait().ifPresent(this::done);
    }

    private boolean takesMenu()
    {
        return edit.kind() == QuickEdit.Kind.DISK || edit.kind() == QuickEdit.Kind.DRIVE
               || !edit.choices(in.settings(), in.options()).isEmpty();
    }

    private void done(MachineSettings after)
    {
        if (!after.equals(in.settings()))
            save.accept(after);
    }

    /* ------------------------------------------------------------------ */
    /* Menus                                                              */
    /* ------------------------------------------------------------------ */

    ContextMenu menu()
    {
        ContextMenu m = new ContextMenu();
        if (edit.kind() == QuickEdit.Kind.DISK || edit.kind() == QuickEdit.Kind.DRIVE)
            m.getItems().setAll(mediumItems());
        else
            m.getItems().setAll(choiceItems());
        return m;
    }

    /** One item per choice. One that would leave the settings wrong is disabled, with the reason at the end. */
    private List<MenuItem> choiceItems()
    {
        List<MenuItem> out = new ArrayList<>();
        Set<String> reasons = new java.util.LinkedHashSet<>();
        String now = edit.choice(in.settings());
        for (String choice : edit.choices(in.settings(), in.options()))
        {
            MachineSettings after = edit.with(in.settings(), in.options(), choice);
            RadioMenuItem item = new RadioMenuItem(edit.label(choice));
            item.setSelected(choice.equals(now));
            List<String> problems = choice.equals(now) ? List.of() : in.problems(after);
            reasons.addAll(problems);
            item.setDisable(!problems.isEmpty());
            item.setOnAction(e -> done(after));
            out.add(item);
        }
        if (!reasons.isEmpty())
            out.add(new SeparatorMenuItem());
        for (String r : reasons)
        {
            MenuItem why = new MenuItem(r, Icons.of(Material2OutlinedAL.INFO));
            why.setDisable(true);
            out.add(why);
        }
        return out;
    }

    private List<MenuItem> mediumItems()
    {
        List<MenuItem> out = new ArrayList<>();
        MachineSettings.Attachment now = edit.attachment(in.settings());
        if (now == null)
        {
            MenuItem gone = new MenuItem("This drive is not there any more");
            gone.setDisable(true);
            return List.of(gone);
        }
        boolean disk = now.type().equals("HardDisk");
        MenuItem choose = new MenuItem(disk ? "Choose a Disk File…" : "Choose a Disc File…",
                                       Icons.of(Material2OutlinedAL.INSERT_DRIVE_FILE));
        choose.setOnAction(e ->
        {
            File f = SettingsDialog.chooseMedium(owner, now.type());
            if (f != null)
                put(f.getAbsolutePath(), f.getName());
        });
        out.add(choose);
        List<MediumChoice> media = in.media().stream().filter(c -> c.hostDrive() || !isElsewhere(c, now))
                                     .limit(MAX_IMAGES).toList();
        if (!media.isEmpty())
            out.add(new SeparatorMenuItem());
        for (MediumChoice c : media)
        {
            RadioMenuItem item = new RadioMenuItem((c.hostDrive() ? "Host Drive " : "") + c.name());
            item.setMnemonicParsing(false);
            item.setSelected(c.location().equals(now.mediumLocation()));
            item.setOnAction(e -> put(c.location(), c.name()));
            out.add(item);
        }
        if (!disk)
        {
            MenuItem eject = new MenuItem("Remove Disc from Drive", Icons.of(Material2OutlinedAL.EJECT));
            eject.setDisable(now.mediumLocation().isEmpty());
            eject.setOnAction(e -> put("", ""));
            out.add(new SeparatorMenuItem());
            out.add(eject);
        }
        return out;
    }

    /** Whether a floppy image or disk is in another drive of this machine: only an optical one can be in two. */
    private boolean isElsewhere(MediumChoice c, MachineSettings.Attachment now)
    {
        return !now.type().equals("DVD") && !c.location().equals(now.mediumLocation())
               && in.settings().storage().stream().flatMap(s -> s.attachments().stream())
                    .anyMatch(a -> a.mediumLocation().equals(c.location()));
    }

    private void put(String location, String name)
    {
        done(edit.withMedium(in.settings(), location, name));
    }

    /* ------------------------------------------------------------------ */
    /* Dialogs                                                            */
    /* ------------------------------------------------------------------ */

    /** Set by the forms: what to check again when it changes. */
    private final List<Observable> inputs = new ArrayList<>();
    /** Set by amount(): nothing can be saved while the number typed there is out of range. */
    private Spinner<Integer> number;

    Dialog<MachineSettings> dialog()
    {
        Dialog<MachineSettings> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle(edit.kind().title());
        GridPane form = SettingsDialog.form();
        Supplier<MachineSettings> result = fill(form);

        Label problem = new Label();
        problem.setWrapText(true);
        problem.setMaxWidth(440);
        problem.getStyleClass().add(Styles.DANGER);
        VBox box = new VBox(12, form, problem);
        d.getDialogPane().setContent(box);
        d.getDialogPane().getStyleClass().add("quick-edit");
        ButtonType ok = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().setAll(ok, ButtonType.CANCEL);
        Runnable check = () ->
        {
            String text = String.join("\n", in.problems(result.get()));
            boolean shown = problem.isManaged();
            problem.setText(text);
            problem.setVisible(!text.isEmpty());
            problem.setManaged(!text.isEmpty());
            d.getDialogPane().lookupButton(ok).setDisable(!text.isEmpty()
                                                          || number != null && !SettingsDialog.fits(number));
            if (shown != problem.isManaged() && d.isShowing())
                d.getDialogPane().getScene().getWindow().sizeToScene();
        };
        inputs.forEach(i -> i.addListener(x -> check.run()));
        check.run();
        d.setResultConverter(b -> b == ok ? result.get() : null);
        return d;
    }

    /** Puts the kind's controls into form; the result gives the settings as they show them. */
    private Supplier<MachineSettings> fill(GridPane form)
    {
        MachineSettings s = in.settings();
        SettingsOptions o = in.options();
        return switch (edit.kind())
        {
            case NAME ->
            {
                TextField name = new TextField(s.general().name());
                name.setPrefColumnCount(26);
                SettingsDialog.row(form, 0, "Name", name);
                inputs.add(name.textProperty());
                javafx.application.Platform.runLater(name::requestFocus);
                yield () -> s.withGeneral(general(name.getText().strip(), s.general().osTypeId()));
            }
            case OS_TYPE ->
            {
                ComboBox<OsTypeInfo> type = new ComboBox<>();
                SettingsDialog.fillOsTypes(type, in.osTypes(), o.architecture(), s.general().osTypeId());
                SettingsDialog.row(form, 0, "Type", type);
                inputs.add(type.valueProperty());
                yield () -> s.withGeneral(general(s.general().name(), type.getValue() == null ? s.general().osTypeId()
                                                                      : type.getValue().id()));
            }
            case MEMORY ->
            {
                Spinner<Integer> mb = amount(form, "Base memory", o.minMemoryMb(), o.maxMemoryMb(),
                                             s.system().memoryMb(), 128);
                yield () -> s.withSystem(s.system().withMemoryMb(mb.getValue()));
            }
            case VIDEO_MEMORY ->
            {
                SettingsOptions.VramRange r = o.vramRanges().get(s.display().controller());
                long max = r == null ? 256 : s.display().accelerate3d() ? r.max3d() : r.max();
                Spinner<Integer> mb = amount(form, "Video memory", r == null ? 1 : r.min(), max,
                                             s.display().vramMb(), 8);
                yield () -> s.withDisplay(new MachineSettings.Display(mb.getValue(), s.display().monitors(),
                                                                      s.display().controller(),
                                                                      s.display().accelerate3d()));
            }
            case BOOT_ORDER ->
            {
                List<ComboBox<String>> devices = new ArrayList<>();
                HBox row = new HBox(8);
                for (String device : s.system().bootOrder())
                {
                    ComboBox<String> c = SettingsDialog.choice(o.bootDevices(), SettingLabels.BOOT, device);
                    c.setPrefWidth(120);
                    devices.add(c);
                    inputs.add(c.valueProperty());
                    row.getChildren().add(new VBox(2, SettingsDialog.muted(devices.size() + "."), c));
                }
                form.add(row, 0, 0, 2, 1);
                yield () -> s.withSystem(s.system().withBootOrder(devices.stream().map(ComboBox::getValue).toList()));
            }
            case NETWORK ->
            {
                MachineSettings.Adapter a = edit.adapter(s);
                ComboBox<String> attachment = SettingsDialog.attachmentChoice(o, a.attachment());
                ComboBox<String> network = new ComboBox<>();
                network.setPrefWidth(260);
                Label label = new Label("Name");
                SettingsDialog.fillNetworkNames(o, attachment.getValue(), network, label, a.networkName());
                attachment.valueProperty().addListener(x -> SettingsDialog.fillNetworkNames(
                        o, attachment.getValue(), network, label,
                        attachment.getValue().equals(a.attachment()) ? a.networkName() : ""));
                SettingsDialog.row(form, 0, "Attached to", attachment);
                form.add(label, 0, 1);
                form.add(network, 1, 1);
                inputs.addAll(List.of(attachment.valueProperty(), network.valueProperty(),
                                      network.getEditor().textProperty()));
                yield () ->
                {
                    String name = network.isEditable() ? network.getEditor().getText() : network.getValue();
                    MachineSettings.Adapter after = a.withAttachment(attachment.getValue(), name == null ? ""
                                                                                            : name.strip());
                    return s.withNetwork(s.network().stream().map(n -> n.slot() == a.slot() ? after : n).toList());
                };
            }
            default -> throw new IllegalStateException(edit.kind().name());
        };
    }

    private MachineSettings.General general(String name, String osTypeId)
    {
        MachineSettings.General g = in.settings().general();
        return new MachineSettings.General(name, osTypeId, g.description(), g.clipboard(), g.dragAndDrop());
    }

    /** A slider and a spinner for the same number of megabytes. */
    private Spinner<Integer> amount(GridPane form, String what, long min, long max, long value, int step)
    {
        Spinner<Integer> spinner = SettingsDialog.intSpinner(min, max, value, step);
        SpinnerValueFactory.IntegerSpinnerValueFactory f =
                (SpinnerValueFactory.IntegerSpinnerValueFactory) spinner.getValueFactory();
        Slider slider = new Slider(f.getMin(), f.getMax(), value);
        slider.setPrefWidth(260);
        slider.setBlockIncrement(step);
        /* The slider moves in steps; a typed value stays as it is, so it must not come back rounded. */
        slider.valueProperty().addListener((o, was, now) ->
        {
            if (Math.round(now.doubleValue()) != spinner.getValue())
                f.setValue((int) Math.clamp(Math.round(now.doubleValue() / step) * step, f.getMin(), f.getMax()));
        });
        spinner.valueProperty().addListener((o, was, now) ->
        {
            if (now != null && !slider.isValueChanging())
                slider.setValue(now);
        });
        Node unit = SettingsDialog.muted("MB");
        HBox row = new HBox(10, slider, spinner, unit);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(slider, Priority.ALWAYS);
        SettingsDialog.row(form, 0, what, row);
        Label range = SettingsDialog.muted(f.getMin() + " to " + f.getMax() + " MB"
                                           + (edit.kind() == QuickEdit.Kind.MEMORY
                                              ? "; the host has " + in.options().hostMemoryMb() + " MB" : ""));
        form.add(range, 1, 1);
        inputs.addAll(List.of(spinner.valueProperty(), spinner.getEditor().textProperty()));
        number = spinner;
        return spinner;
    }
}
