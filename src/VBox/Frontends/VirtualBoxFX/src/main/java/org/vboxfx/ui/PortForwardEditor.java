package org.vboxfx.ui;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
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
import org.vboxfx.api.MachineSettings.PortForward;

/**
 * A table of NAT port-forwarding rules with Add, Copy, Edit and Remove,
 * shared by a machine's NAT adapter and the Tools window's NAT networks.
 * It edits the list it is given in place; its problems line shows what the
 * given check finds, as the rules change.
 */
final class PortForwardEditor
{
    private PortForwardEditor() {}

    /**
     * The editor for rules. owner gives the window that the one-rule dialog
     * belongs to; guestPrompt is the guest IP field's hint, which says what
     * an empty guest IP means (or that one is needed).
     */
    static VBox editor(ObservableList<PortForward> rules, Supplier<Window> owner,
                       Function<List<PortForward>, List<String>> check, String hint, String hostPrompt,
                       String guestPrompt)
    {
        TableView<PortForward> table = new TableView<>(rules);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(SettingsDialog.muted("No rules. A rule makes a port on the host reach a port in the "
                                                  + "guest."));
        /* The IP columns are the wider ones, for IPv6 addresses such as fd17:625c:f037:2::5. */
        table.getColumns().add(SettingsDialog.column("Name", 110, PortForward::name));
        table.getColumns().add(SettingsDialog.column("Protocol", 85, PortForward::protocol));
        table.getColumns().add(SettingsDialog.column("Host IP", 135, PortForward::hostIp));
        table.getColumns().add(SettingsDialog.column("Host Port", 95, r -> Integer.toString(r.hostPort())));
        table.getColumns().add(SettingsDialog.column("Guest IP", 170, PortForward::guestIp));
        table.getColumns().add(SettingsDialog.column("Guest Port", 100, r -> Integer.toString(r.guestPort())));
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
        add.setOnAction(e -> editRule(owner.get(), new PortForward(newRuleName(rules), "TCP", "", 0, "", 0),
                                      hostPrompt, guestPrompt).ifPresent(r ->
        {
            rules.add(r);
            table.getSelectionModel().select(rules.size() - 1);
        }));
        copy.setOnAction(e ->
        {
            PortForward r = table.getSelectionModel().getSelectedItem();
            /* As in Qt, a copy keeps everything but the name, so it needs a new host port before it is valid. */
            rules.add(new PortForward(newRuleName(rules), r.protocol(), r.hostIp(), r.hostPort(), r.guestIp(),
                                      r.guestPort()));
            table.getSelectionModel().select(rules.size() - 1);
        });
        edit.setOnAction(e ->
        {
            int i = table.getSelectionModel().getSelectedIndex();
            editRule(owner.get(), rules.get(i), hostPrompt, guestPrompt).ifPresent(r -> rules.set(i, r));
        });
        remove.setOnAction(e -> rules.remove(table.getSelectionModel().getSelectedIndex()));
        table.setRowFactory(v ->
        {
            TableRow<PortForward> row = new TableRow<>();
            row.setOnMouseClicked(e ->
            {
                if (e.getClickCount() == 2 && !row.isEmpty())
                    edit.fire();
            });
            return row;
        });

        Label problems = new Label();
        problems.setWrapText(true);
        problems.getStyleClass().add(Styles.DANGER);
        Runnable recheck = () -> problems.setText(String.join("\n", check.apply(List.copyOf(rules))));
        rules.addListener((ListChangeListener<PortForward>) c -> recheck.run());
        recheck.run();

        ToolBar bar = new ToolBar(add, copy, edit, new Spacer(), remove);
        bar.getStyleClass().add("settings-toolbar");
        Label hintLabel = SettingsDialog.muted(hint);
        hintLabel.setWrapText(true);
        VBox box = new VBox(8, bar, table, hintLabel, problems);
        VBox.setVgrow(table, Priority.ALWAYS);
        /*
         * Wide enough for every header; the table's own width does not size a
         * dialog, and its placeholder would ask for more than the columns.
         */
        box.setMinWidth(700);
        box.setPrefWidth(720);
        return box;
    }

    /** "Rule N", one past the highest N in use, as the Qt GUI names new rules. */
    static String newRuleName(List<PortForward> rules)
    {
        int max = 0;
        for (PortForward r : rules)
            if (r.name().matches("Rule \\d{1,9}"))
                max = Math.max(max, Integer.parseInt(r.name().substring("Rule ".length())));
        return "Rule " + (max + 1);
    }

    private static Optional<PortForward> editRule(Window owner, PortForward r, String hostPrompt,
                                                  String guestPrompt)
    {
        Dialog<PortForward> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle("Port Forwarding Rule");
        TextField name = new TextField(r.name());
        name.setPrefColumnCount(22);
        ComboBox<String> protocol = new ComboBox<>(FXCollections.observableArrayList("TCP", "UDP"));
        protocol.setValue(r.protocol());
        TextField hostIp = new TextField(r.hostIp());
        hostIp.setPromptText(hostPrompt);
        TextField guestIp = new TextField(r.guestIp());
        guestIp.setPromptText(guestPrompt);
        TextField hostPort = new TextField(r.hostPort() == 0 ? "" : Integer.toString(r.hostPort()));
        TextField guestPort = new TextField(r.guestPort() == 0 ? "" : Integer.toString(r.guestPort()));
        hostPort.setPromptText("Such as 2222");
        guestPort.setPromptText("Such as 22");
        for (TextField t : List.of(hostPort, guestPort))
            t.setPrefColumnCount(8);
        GridPane g = SettingsDialog.form();
        SettingsDialog.row(g, 0, "Name", name);
        SettingsDialog.row(g, 1, "Protocol", protocol);
        SettingsDialog.row(g, 2, "Host IP", hostIp);
        SettingsDialog.row(g, 3, "Host port", hostPort);
        SettingsDialog.row(g, 4, "Guest IP", guestIp);
        SettingsDialog.row(g, 5, "Guest port", guestPort);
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
