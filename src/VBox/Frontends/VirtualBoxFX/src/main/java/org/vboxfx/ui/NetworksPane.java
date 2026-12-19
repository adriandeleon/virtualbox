package org.vboxfx.ui;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import atlantafx.base.theme.Styles;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;
import org.vboxfx.api.HostOnlyInfo;
import org.vboxfx.api.NatNetworkInfo;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.ToolsCheck;

/**
 * The Networks tab: NAT networks (shared by the machines attached to them,
 * with outside access through the host) and host-only interfaces (vboxnetN,
 * a network between the host and its machines, with an optional DHCP
 * server). Creating a host-only interface needs the vboxnetadp driver.
 */
final class NetworksPane extends ToolsWindow.ToolPane
{
    private final VBoxClient client;
    private final ToolsWindow.Runner runner;

    private final TableView<NatNetworkInfo> nat = new TableView<>();
    private final TableView<HostOnlyInfo> hostOnly = new TableView<>();
    private final Button natEdit = button("Edit…", Material2OutlinedAL.EDIT, this::editNat);
    private final Button natRemove = button("Remove…", Material2OutlinedAL.DELETE, this::removeNat);
    private final Button hostEdit = button("Edit…", Material2OutlinedAL.EDIT, this::editHostOnly);
    private final Button hostRemove = button("Remove…", Material2OutlinedAL.DELETE, this::removeHostOnly);

    NetworksPane(VBoxClient client, ToolsWindow.Runner runner)
    {
        this.client = client;
        this.runner = runner;

        nat.getColumns().add(SettingsDialog.column("Name", 220, NatNetworkInfo::name));
        nat.getColumns().add(SettingsDialog.column("IPv4 Prefix", 160, NatNetworkInfo::cidr));
        nat.getColumns().add(SettingsDialog.column("Gateway", 140, NatNetworkInfo::gateway));
        nat.getColumns().add(SettingsDialog.column("DHCP Server", 120, n -> n.dhcp() ? "On" : "Off"));
        nat.getColumns().add(SettingsDialog.column("Enabled", 100, n -> n.enabled() ? "Yes" : "No"));
        nat.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        nat.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> updateActions());
        onDoubleClick(nat, natEdit);

        hostOnly.getColumns().add(SettingsDialog.column("Name", 140, HostOnlyInfo::name));
        hostOnly.getColumns().add(SettingsDialog.column("IPv4 Address", 150, HostOnlyInfo::ipAddress));
        hostOnly.getColumns().add(SettingsDialog.column("Mask", 140, HostOnlyInfo::networkMask));
        hostOnly.getColumns().add(SettingsDialog.column("DHCP Server", 280, h -> h.dhcpEnabled()
                ? h.dhcpServerIp() + ", hands out " + h.dhcpLower() + " – " + h.dhcpUpper() : "Off"));
        hostOnly.getColumns().add(SettingsDialog.column("Status", 90, h -> h.status().equals("Up") ? "Up" : "Down"));
        hostOnly.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        hostOnly.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> updateActions());
        onDoubleClick(hostOnly, hostEdit);

        VBox box = new VBox(8,
                section("NAT Networks", Material2OutlinedAL.DEVICE_HUB,
                        "Machines on the same NAT network reach each other, and the outside through the host."),
                ToolsWindow.toolbar(button("Create…", Material2OutlinedAL.ADD, this::createNat), natEdit, natRemove,
                                    null, button("Refresh", Material2OutlinedMZ.REFRESH, this::refresh)),
                nat,
                section("Host-only Networks", Material2OutlinedMZ.ROUTER,
                        "A network between the host and its machines only, with no outside access."),
                ToolsWindow.toolbar(button("Create", Material2OutlinedAL.ADD, this::createHostOnly), hostEdit,
                                    hostRemove),
                hostOnly);
        VBox.setVgrow(nat, Priority.ALWAYS);
        VBox.setVgrow(hostOnly, Priority.ALWAYS);
        box.setPadding(new Insets(12));
        setCenter(box);
        updateActions();
    }

    @Override
    CompletableFuture<Void> refresh()
    {
        nat.setPlaceholder(SettingsDialog.muted("Reading…"));
        hostOnly.setPlaceholder(SettingsDialog.muted("Reading…"));
        CompletableFuture<Void> a = ToolsWindow.onFx(client.natNetworks(), (list, t) ->
        {
            if (t != null)
            {
                ToolsWindow.showLoadError(nat, "NAT networks", t);
                return;
            }
            nat.setPlaceholder(SettingsDialog.muted("No NAT networks. Create one to connect machines to each other."));
            keepSelection(nat, list, NatNetworkInfo::name);
        });
        CompletableFuture<Void> b = ToolsWindow.onFx(client.hostOnlyInterfaces(), (list, t) ->
        {
            if (t != null)
            {
                ToolsWindow.showLoadError(hostOnly, "host-only networks", t);
                return;
            }
            hostOnly.setPlaceholder(SettingsDialog.muted("No host-only networks."));
            keepSelection(hostOnly, list, HostOnlyInfo::id);
        });
        return CompletableFuture.allOf(a, b).thenRun(() -> Platform.runLater(this::updateActions));
    }

    private static <T> void keepSelection(TableView<T> table, List<T> list, java.util.function.Function<T, String> key)
    {
        T was = table.getSelectionModel().getSelectedItem();
        table.getItems().setAll(list);
        if (was != null)
            list.stream().filter(x -> key.apply(x).equals(key.apply(was))).findFirst()
                .ifPresent(x -> table.getSelectionModel().select(x));
        if (table.getSelectionModel().isEmpty() && !list.isEmpty())
            table.getSelectionModel().select(0);
    }

    private void updateActions()
    {
        natEdit.setDisable(nat.getSelectionModel().isEmpty());
        natRemove.setDisable(nat.getSelectionModel().isEmpty());
        hostEdit.setDisable(hostOnly.getSelectionModel().isEmpty());
        hostRemove.setDisable(hostOnly.getSelectionModel().isEmpty());
    }

    /* ------------------------------------------------------------------ */
    /* NAT networks                                                       */
    /* ------------------------------------------------------------------ */

    private void createNat()
    {
        Set<String> names = nat.getItems().stream().map(NatNetworkInfo::name).collect(Collectors.toSet());
        String name = "NatNetwork";
        for (int i = 1; names.contains(name); i++)
            name = "NatNetwork" + i;
        /* Main's own default prefix, which the Qt GUI also suggests first. */
        natDialog(null, new NatNetworkInfo(name, "10.0.2.0/24", "", true, true), names);
    }

    private void editNat()
    {
        NatNetworkInfo n = nat.getSelectionModel().getSelectedItem();
        Set<String> others = nat.getItems().stream().map(NatNetworkInfo::name)
                                .filter(x -> !x.equals(n.name())).collect(Collectors.toSet());
        natDialog(n, n, others);
    }

    /** Creates a network when before is null, else changes it. */
    private void natDialog(NatNetworkInfo before, NatNetworkInfo start, Set<String> otherNames)
    {
        natDialog(start, otherNames, before == null)
                .showAndWait()
                .filter(after -> before == null || !sameNat(before, after))
                .ifPresent(after -> after(runner.run((before == null ? "Creating " : "Changing ")
                                                     + "the NAT network " + after.name(),
                                                     p -> client.saveNatNetwork(before == null ? null : before.name(),
                                                                                after))));
    }

    Dialog<NatNetworkInfo> natDialog(NatNetworkInfo start, Set<String> otherNames, boolean create)
    {
        TextField name = new TextField(start.name());
        TextField cidr = new TextField(start.cidr());
        CheckBox dhcp = new CheckBox("Run a DHCP server");
        dhcp.setSelected(start.dhcp());
        CheckBox enabled = new CheckBox("Enabled");
        enabled.setSelected(start.enabled());
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Name", name);
        ToolsWindow.row(g, 1, "IPv4 prefix", cidr);
        ToolsWindow.row(g, 2, "", ToolsWindow.note("The gateway is the network's first host address, "
                                                       + "such as 10.0.2.1."));
        ToolsWindow.row(g, 3, "", dhcp);
        ToolsWindow.row(g, 4, "", enabled);
        return ToolsWindow.form(window(), create ? "Create NAT Network" : "Edit NAT Network",
                                Material2OutlinedAL.DEVICE_HUB, create ? "Create" : "Save", g,
                                () -> ToolsCheck.natNetwork(name.getText(), cidr.getText(), otherNames),
                                () -> new NatNetworkInfo(name.getText().strip(), cidr.getText().strip(), "",
                                                         enabled.isSelected(), dhcp.isSelected()),
                                name.textProperty(), cidr.textProperty());
    }

    private static boolean sameNat(NatNetworkInfo a, NatNetworkInfo b)
    {
        return a.name().equals(b.name()) && a.cidr().equals(b.cidr()) && a.dhcp() == b.dhcp()
               && a.enabled() == b.enabled();
    }

    private void removeNat()
    {
        NatNetworkInfo n = nat.getSelectionModel().getSelectedItem();
        if (ToolsWindow.confirm(window(), Material2OutlinedAL.DELETE, "Remove", "Remove the NAT network " + n.name()
                                + "?", "Machines attached to it lose their network until you choose another one.",
                                "Remove"))
            after(runner.run("Removing the NAT network " + n.name(), p -> client.removeNatNetwork(n.name())));
    }

    /* ------------------------------------------------------------------ */
    /* Host-only interfaces                                               */
    /* ------------------------------------------------------------------ */

    private void createHostOnly()
    {
        after(runner.run("Creating a host-only network", client::createHostOnly));
    }

    private void editHostOnly()
    {
        HostOnlyInfo h = hostOnly.getSelectionModel().getSelectedItem();
        hostOnlyDialog(h).showAndWait()
                         .filter(after -> !after.equals(h))
                         .ifPresent(after -> after(runner.run("Changing " + h.name(),
                                                              p -> client.saveHostOnly(h, after))));
    }

    Dialog<HostOnlyInfo> hostOnlyDialog(HostOnlyInfo h)
    {
        TextField ip = new TextField(h.ipAddress());
        TextField mask = new TextField(h.networkMask());
        CheckBox dhcp = new CheckBox("Run a DHCP server");
        dhcp.setSelected(h.dhcpEnabled());
        TextField server = new TextField(h.dhcpServerIp());
        TextField lower = new TextField(h.dhcpLower());
        TextField upper = new TextField(h.dhcpUpper());
        for (TextField f : List.of(server, lower, upper))
            f.disableProperty().bind(dhcp.selectedProperty().not());
        /* Like the Qt GUI: .100 serves .101 to .254 of a /24 when nothing is set yet. */
        dhcp.selectedProperty().addListener((o, was, on) ->
        {
            long addr = ToolsCheck.ipv4(ip.getText());
            if (!on || addr < 0 || !server.getText().isBlank())
                return;
            long net = addr & 0xFFFFFF00L;
            server.setText(ToolsCheck.text(net + 100));
            lower.setText(ToolsCheck.text(net + 101));
            upper.setText(ToolsCheck.text(net + 254));
        });
        GridPane g = ToolsWindow.grid();
        ToolsWindow.row(g, 0, "Host address", ip);
        ToolsWindow.row(g, 1, "Network mask", mask);
        ToolsWindow.row(g, 2, "", dhcp);
        ToolsWindow.row(g, 3, "Server address", server);
        ToolsWindow.row(g, 4, "Lowest address", lower);
        ToolsWindow.row(g, 5, "Highest address", upper);
        return ToolsWindow.form(window(), "Edit " + h.name(), Material2OutlinedMZ.ROUTER, "Save", g,
                         () -> ToolsCheck.hostOnly(ip.getText(), mask.getText(), dhcp.isSelected(), server.getText(),
                                                   lower.getText(), upper.getText()),
                         () -> new HostOnlyInfo(h.id(), h.name(), ip.getText().strip(), mask.getText().strip(),
                                                h.status(), dhcp.isSelected(), server.getText().strip(),
                                                lower.getText().strip(), upper.getText().strip()),
                         ip.textProperty(), mask.textProperty(), dhcp.selectedProperty(), server.textProperty(),
                         lower.textProperty(), upper.textProperty());
    }

    private void removeHostOnly()
    {
        HostOnlyInfo h = hostOnly.getSelectionModel().getSelectedItem();
        if (ToolsWindow.confirm(window(), Material2OutlinedAL.DELETE, "Remove", "Remove " + h.name() + "?",
                                "Machines attached to it lose their network until you choose another one.",
                                "Remove"))
            after(runner.run("Removing " + h.name(), p -> client.removeHostOnly(h.id(), p)));
    }

    /* ------------------------------------------------------------------ */

    private void after(CompletableFuture<?> operation)
    {
        operation.whenComplete((v, t) -> Platform.runLater(this::refresh));
    }

    private Window window()
    {
        return getScene().getWindow();
    }

    private static <T> void onDoubleClick(TableView<T> table, Button action)
    {
        table.setOnMouseClicked(e ->
        {
            if (e.getClickCount() == 2 && !action.isDisabled())
                action.fire();
        });
    }

    private static VBox section(String title, Ikon icon, String note)
    {
        Label l = new Label(title, Icons.of(icon));
        l.getStyleClass().add(Styles.TITLE_4);
        l.setGraphicTextGap(8);
        VBox box = new VBox(2, l, SettingsDialog.muted(note));
        VBox.setMargin(box, new Insets(8, 0, 0, 0));
        return box;
    }

    private static Button button(String text, Ikon icon, Runnable action)
    {
        Button b = new Button(text, Icons.of(icon));
        b.getStyleClass().add(Styles.FLAT);
        b.setOnAction(e -> action.run());
        return b;
    }
}
