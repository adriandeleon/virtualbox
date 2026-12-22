package org.vboxfx.ui;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import javafx.beans.value.ObservableStringValue;
import javafx.collections.ObservableList;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import atlantafx.base.controls.Spacer;
import atlantafx.base.theme.Styles;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.vboxfx.api.NatNetworkInfo.Loopback;
import org.vboxfx.model.ToolsCheck;

/**
 * A NAT network's loopback mappings with Add, Edit and Remove: which host
 * loopback address the machines reach at which address of the network,
 * as `VBoxManage natnetwork modify --loopback-4` sets them (the Qt GUI has
 * no page for them). It edits the list it is given in place; the address
 * column follows the network's prefix as it is typed, and the dialog checks
 * the mappings.
 */
final class LoopbackEditor
{
    private LoopbackEditor() {}

    static VBox editor(ObservableList<Loopback> loopbacks, Supplier<Window> owner, ObservableStringValue cidr)
    {
        TableView<Loopback> table = new TableView<>(loopbacks);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(SettingsDialog.muted("No mappings. The machines cannot reach the host's loopback "
                                                  + "addresses."));
        table.getColumns().add(SettingsDialog.column("Host Address", 170, Loopback::address));
        table.getColumns().add(SettingsDialog.column("Offset", 90, l -> Integer.toString(l.offset())));
        table.getColumns().add(SettingsDialog.column("Machines Reach It At", 200,
                                                     l -> ToolsCheck.natAddress(cidr.get(), l.offset())));
        table.setPrefHeight(220);
        cidr.addListener((o, a, b) -> table.refresh());

        Button add = new Button("Add", Icons.of(Material2OutlinedAL.ADD));
        Button edit = new Button("Edit…", Icons.of(Material2OutlinedAL.EDIT));
        Button remove = new Button("Remove", Icons.of(Material2OutlinedAL.DELETE));
        for (Button b : List.of(add, edit, remove))
            b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        var selected = table.getSelectionModel().selectedIndexProperty();
        edit.disableProperty().bind(selected.lessThan(0));
        remove.disableProperty().bind(selected.lessThan(0));
        add.setOnAction(e -> editMapping(owner.get(), new Loopback("", freeOffset(loopbacks)), cidr.get())
                .ifPresent(l ->
                {
                    loopbacks.add(l);
                    table.getSelectionModel().select(loopbacks.size() - 1);
                }));
        edit.setOnAction(e ->
        {
            int i = table.getSelectionModel().getSelectedIndex();
            editMapping(owner.get(), loopbacks.get(i), cidr.get()).ifPresent(l -> loopbacks.set(i, l));
        });
        remove.setOnAction(e -> loopbacks.remove(table.getSelectionModel().getSelectedIndex()));
        table.setRowFactory(v ->
        {
            TableRow<Loopback> row = new TableRow<>();
            row.setOnMouseClicked(e ->
            {
                if (e.getClickCount() == 2 && !row.isEmpty())
                    edit.fire();
            });
            return row;
        });

        ToolBar bar = new ToolBar(add, edit, new Spacer(), remove);
        bar.getStyleClass().add("settings-toolbar");
        Label hint = SettingsDialog.muted("A machine on the network reaches the host's loopback address at the "
                                          + "network's address plus the offset, so a service that listens only on "
                                          + "127.0.0.1 is reachable from the guests. This version of Main keeps a "
                                          + "mapping that is removed.");
        hint.setWrapText(true);
        /* The dialog's own problem line says what ToolsCheck.natLoopbacks finds. */
        VBox box = new VBox(8, bar, table, hint);
        VBox.setVgrow(table, Priority.ALWAYS);
        /* The wrapped notes would ask for their whole length, and the dialog takes the widest tab. */
        box.setPrefWidth(640);
        return box;
    }

    /** The lowest offset from 4 that no mapping uses: 2 is Main's own for 127.0.0.1, and 3 is the DNS address. */
    static int freeOffset(List<Loopback> loopbacks)
    {
        int offset = 4;
        while (true)
        {
            int o = offset;
            if (loopbacks.stream().noneMatch(l -> l.offset() == o))
                return offset;
            offset++;
        }
    }

    private static Optional<Loopback> editMapping(Window owner, Loopback l, String cidr)
    {
        Dialog<Loopback> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle("Loopback Mapping");
        TextField address = new TextField(l.address());
        address.setPromptText("Such as 127.0.1.1");
        address.setPrefColumnCount(16);
        TextField offset = new TextField(Integer.toString(l.offset()));
        offset.setPrefColumnCount(6);
        Label at = SettingsDialog.muted("");
        Runnable show = () ->
        {
            String a = ToolsCheck.natAddress(cidr, number(offset.getText()));
            at.setText(a.isEmpty() ? "" : "The machines reach it at " + a + ".");
        };
        offset.textProperty().addListener((o, x, y) -> show.run());
        show.run();
        GridPane g = SettingsDialog.form();
        SettingsDialog.row(g, 0, "Host address", address);
        SettingsDialog.row(g, 1, "Offset", offset);
        SettingsDialog.row(g, 2, "", at);
        d.getDialogPane().setContent(g);
        ButtonType ok = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().setAll(ok, ButtonType.CANCEL);
        /* An offset that is not a number becomes 0, which the check reports. */
        d.setResultConverter(b -> b == ok ? new Loopback(address.getText().strip(), number(offset.getText())) : null);
        return d.showAndWait();
    }

    private static int number(String text)
    {
        try
        {
            long n = Long.parseLong(text.strip());
            return n < 0 || n > Integer.MAX_VALUE ? 0 : (int) n;
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }
}
