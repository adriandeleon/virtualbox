package org.vboxfx.ui;

import java.io.File;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.vboxfx.api.ExtPackFileInfo;
import org.vboxfx.api.ExtPackInfo;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.ExtPackChoice;
import org.vboxfx.model.LicenseText;

/**
 * The Tools window's Extension Packs tab: the installed packs, and Install and Uninstall as the Qt
 * Extension Pack Manager has them. Installing opens the file through Main first, refuses one Main
 * cannot use, asks to install, upgrade, downgrade or reinstall with both versions shown, and shows
 * the pack's license to accept when it has one; then Main installs it, through its helper program
 * (which asks for administrator rights unless this VirtualBox is a build of the user's own).
 */
final class ExtPacksPane extends ToolsWindow.ToolPane
{
    private final VBoxClient client;
    private final ToolsWindow.Runner runner;
    private final TableView<ExtPackInfo> table = new TableView<>();
    private final Button installBtn = button("Install…", Material2OutlinedAL.ADD, this::chooseAndInstall);
    private final Button uninstallBtn = button("Uninstall…", Material2OutlinedAL.DELETE, this::uninstall);

    ExtPacksPane(VBoxClient client, ToolsWindow.Runner runner)
    {
        this.client = client;
        this.runner = runner;
        table.getColumns().add(SettingsDialog.column("Name", 260, ExtPackInfo::name));
        table.getColumns().add(SettingsDialog.column("Version", 160, e -> e.version() + " r" + e.revision()
                + (e.edition().isEmpty() ? "" : " (" + e.edition() + ")")));
        table.getColumns().add(withTooltips(SettingsDialog.column("Status", 140,
                                                                  e -> e.usable() ? "Usable" : e.whyUnusable())));
        table.getColumns().add(withTooltips(SettingsDialog.column("Description", 340, ExtPackInfo::description)));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((o, was, now) ->
                uninstallBtn.setDisable(now == null));
        uninstallBtn.setDisable(true);
        Label note = SettingsDialog.muted("Installing and removing run VirtualBox's helper program, which asks for "
                                          + "administrator rights unless this VirtualBox is a build of your own.");
        note.setWrapText(true);
        VBox top = new VBox(8, ToolsWindow.toolbar(installBtn, uninstallBtn), note);
        top.setPadding(new Insets(12, 12, 8, 12));
        setTop(top);
        setMargin(table, new Insets(0, 12, 12, 12));
        setCenter(table);
    }

    /** The buttons of Qt's Extension Pack Manager actions, for PaneKeys. */
    Map<String, Button> keyedButtons()
    {
        return Map.of("InstallExtension", installBtn, "UninstallExtension", uninstallBtn);
    }

    @Override
    CompletableFuture<Void> refresh()
    {
        table.setPlaceholder(SettingsDialog.muted("Reading…"));
        return ToolsWindow.onFx(client.extensionPacks(), (list, t) ->
        {
            if (t != null)
            {
                ToolsWindow.showLoadError(table, "extension packs", t);
                return;
            }
            String selected = table.getSelectionModel().getSelectedItem() == null
                              ? null : table.getSelectionModel().getSelectedItem().name();
            table.setPlaceholder(SettingsDialog.muted("No extension packs are installed."));
            table.getItems().setAll(list);
            list.stream().filter(e -> e.name().equals(selected)).findFirst()
                .ifPresent(e -> table.getSelectionModel().select(e));
        });
    }

    private void chooseAndInstall()
    {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Install Extension Pack");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Extension packs (*.vbox-extpack)", "*.vbox-extpack"),
                new FileChooser.ExtensionFilter("All files", "*"));
        File file = chooser.showOpenDialog(window());
        if (file != null)
            install(file.getPath());
    }

    /** Opens the file through Main, asks as Qt does, then installs it. Completes once the questions are answered. */
    CompletableFuture<Void> install(String path)
    {
        return ToolsWindow.onFx(client.openExtPackFile(path), (pack, t) ->
        {
            if (t != null)
            {
                error("Could not open " + new File(path).getName(), ManagerView.describe(t));
                return;
            }
            if (!pack.usable())
            {
                error(new File(path).getName() + " cannot be installed", pack.whyUnusable());
                return;
            }
            if (!ask(pack) || (pack.showLicense() && !acceptLicense(pack)))
            {
                client.forgetExtPackFile(pack.id());
                return;
            }
            boolean replace = pack.installed() != null;
            after(runner.run((replace ? "Replacing" : "Installing") + " the extension pack " + pack.name(),
                             p -> client.installExtPack(pack.id(), replace, p)));
        });
    }

    /** Qt's Install, Upgrade, Downgrade or Reinstall question. */
    private boolean ask(ExtPackFileInfo pack)
    {
        String version = ExtPackChoice.fullVersion(pack.version(), pack.revision(), pack.edition());
        ExtPackInfo old = pack.installed();
        String oldVersion = old == null ? null
                            : ExtPackChoice.fullVersion(old.version(), old.revision(), old.edition());
        ExtPackChoice choice = ExtPackChoice.of(version, oldVersion);
        String header = switch (choice)
        {
            case INSTALL -> "Install the extension pack " + pack.name() + "?";
            case UPGRADE -> "Upgrade the installed extension pack " + pack.name() + "?";
            case DOWNGRADE -> "A newer version of " + pack.name() + " is installed. Downgrade it?";
            case REINSTALL -> "This version of " + pack.name() + " is installed. Reinstall it?";
        };
        String versions = switch (choice)
        {
            case UPGRADE, DOWNGRADE -> "New version: " + version + "\nInstalled version: " + oldVersion;
            default -> "Version: " + version;
        };
        String text = "Extension packs add to what VirtualBox does and can contain system-level software that could "
                      + "harm this computer. Go on only if the pack comes from a source you trust.\n\n" + versions
                      + (pack.description().isEmpty() ? "" : "\nDescription: " + pack.description());
        Ikon icon = choice == ExtPackChoice.INSTALL ? Material2OutlinedAL.EXTENSION : Material2OutlinedAL.AUTORENEW;
        return ToolsWindow.confirm(window(), icon, choice.verb() + " Extension Pack", header, text, choice.verb());
    }

    /** The pack's license, to agree to once read to its end, as Qt's license viewer asks. */
    private boolean acceptLicense(ExtPackFileInfo pack)
    {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(window());
        d.setTitle(pack.name() + " License");
        TextArea text = new TextArea(pack.licenseHtml() ? LicenseText.fromHtml(pack.license()) : pack.license());
        text.setEditable(false);
        text.setWrapText(true);
        text.setPrefSize(640, 420);
        Label hint = SettingsDialog.muted("Read the license to its end to agree to it.");
        VBox box = new VBox(8, text, hint);
        box.setPadding(new Insets(12, 12, 0, 12));
        d.getDialogPane().setContent(box);
        ButtonType agree = new ButtonType("I Agree", ButtonBar.ButtonData.OK_DONE);
        ButtonType disagree = new ButtonType("I Disagree", ButtonBar.ButtonData.CANCEL_CLOSE);
        d.getDialogPane().getButtonTypes().addAll(agree, disagree);
        Button agreeButton = (Button) d.getDialogPane().lookupButton(agree);
        agreeButton.setDisable(true);
        d.setOnShown(e -> Platform.runLater(() ->
        {
            /* The text's own scroll bar says when the end was reached; none when it all fits. */
            ScrollBar bar = text.lookupAll(".scroll-bar").stream()
                                .filter(n -> n instanceof ScrollBar s && s.getOrientation() == Orientation.VERTICAL)
                                .map(n -> (ScrollBar) n).findFirst().orElse(null);
            Runnable check = () ->
            {
                boolean end = bar == null || !bar.isVisible() || bar.getValue() >= bar.getMax() - 1e-6;
                if (end)
                {
                    agreeButton.setDisable(false);
                    hint.setText("");
                }
            };
            if (bar != null)
            {
                bar.valueProperty().addListener(o -> check.run());
                bar.visibleProperty().addListener(o -> check.run());
            }
            check.run();
        }));
        return d.showAndWait().filter(b -> b == agree).isPresent();
    }

    private void uninstall()
    {
        ExtPackInfo pack = table.getSelectionModel().getSelectedItem();
        if (pack == null)
            return;
        if (ToolsWindow.confirm(window(), Material2OutlinedAL.DELETE, "Uninstall Extension Pack",
                                "Remove the extension pack " + pack.name() + "?",
                                "What it adds to VirtualBox goes with it; machines that use it need it installed "
                                + "again.", "Remove"))
            after(runner.run("Removing the extension pack " + pack.name(),
                             p -> client.uninstallExtPack(pack.name(), p)));
    }

    private void error(String header, String text)
    {
        Alert a = new Alert(Alert.AlertType.ERROR, text, ButtonType.OK);
        a.initOwner(window());
        a.setTitle("Install Extension Pack");
        a.setHeaderText(header);
        a.showAndWait();
    }

    private void after(CompletableFuture<?> operation)
    {
        operation.whenComplete((v, t) -> Platform.runLater(this::refresh));
    }

    private Window window()
    {
        return getScene() == null ? null : getScene().getWindow();
    }

    /** Main's reasons and the descriptions are long: the whole text shows when the pointer rests on a cell. */
    private static TableColumn<ExtPackInfo, String> withTooltips(TableColumn<ExtPackInfo, String> column)
    {
        column.setCellFactory(c -> new TableCell<>()
        {
            @Override
            protected void updateItem(String item, boolean empty)
            {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setTooltip(empty || item == null || item.isEmpty() ? null : new Tooltip(item));
                if (getTooltip() != null)
                {
                    getTooltip().setWrapText(true);
                    getTooltip().setMaxWidth(560);
                }
            }
        });
        return column;
    }

    private static Button button(String text, Ikon icon, Runnable action)
    {
        Button b = new Button(text, Icons.of(icon));
        b.getStyleClass().add(atlantafx.base.theme.Styles.FLAT);
        b.setOnAction(e -> action.run());
        return b;
    }
}
