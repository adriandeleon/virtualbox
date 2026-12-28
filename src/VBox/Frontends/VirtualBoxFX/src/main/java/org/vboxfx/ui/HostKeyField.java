package org.vboxfx.ui;

import java.util.List;
import java.util.Map;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;

import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2OutlinedAL;

import atlantafx.base.theme.Styles;

import org.vboxfx.model.HostKey;

/**
 * The host key combination: a button per key that removes it, and a menu to
 * add one. The keys are picked by name, not pressed as in the Qt GUI, because
 * JavaFX does not tell the left Ctrl, Alt or Shift from the right one.
 */
final class HostKeyField extends FlowPane
{
    private final HostKey.Host host = HostKey.Host.current();
    private final ObjectProperty<List<Integer>> keys = new SimpleObjectProperty<>(List.of());
    private final MenuButton add = new MenuButton("Add Key", Icons.of(Material2OutlinedAL.ADD));
    private final Button reset = new Button("Default");

    HostKeyField(String raw)
    {
        super(8, 8);
        setPrefWrapLength(500);
        setAlignment(Pos.CENTER_LEFT);
        add.setMinWidth(Region.USE_PREF_SIZE);
        reset.setMinWidth(Region.USE_PREF_SIZE);
        reset.getStyleClass().add(Styles.FLAT);
        List<Integer> usual = HostKey.parse(host, "");
        reset.setTooltip(new Tooltip("Use " + HostKey.describe(host, usual)));
        reset.setOnAction(e -> keys.set(usual));
        add.setOnShowing(e -> fillMenu());
        fillMenu();
        keys.subscribe(k ->
        {
            getChildren().clear();
            if (k.isEmpty())
                getChildren().add(SettingsDialog.muted("None"));
            for (int i = 0; i < k.size(); i++)
            {
                if (i > 0)
                    getChildren().add(SettingsDialog.muted("+"));
                getChildren().add(chip(k.get(i)));
            }
            add.setDisable(k.size() >= HostKey.MAX_KEYS);
            reset.setVisible(!k.equals(usual));
            getChildren().addAll(add, reset);
        });
        keys.set(HostKey.parse(host, raw));
    }

    ObjectProperty<List<Integer>> keysProperty()
    {
        return keys;
    }

    private Button chip(int code)
    {
        String name = HostKey.name(host, code);
        Button b = new Button(name, Icons.of(Material2AL.CLOSE, 14));
        b.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        b.getStyleClass().add("chip");
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setTooltip(new Tooltip("Remove " + name));
        b.setOnAction(e ->
        {
            keys.set(keys.get().stream().filter(c -> c != code).toList());
            add.requestFocus();
        });
        return b;
    }

    private void fillMenu()
    {
        add.getItems().clear();
        boolean first = true;
        for (Map.Entry<String, Map<Integer, String>> group : HostKey.choices(host).entrySet())
        {
            List<MenuItem> items = group.getValue().entrySet().stream()
                    .filter(k -> !keys.get().contains(k.getKey()))
                    .map(k ->
                    {
                        MenuItem item = new MenuItem(k.getValue());
                        item.setOnAction(e -> keys.set(HostKey.with(keys.get(), k.getKey())));
                        return item;
                    }).toList();
            /* The usual keys at once, the rest in submenus. */
            if (first)
                add.getItems().addAll(items);
            else
                add.getItems().add(new Menu(group.getKey(), null, items.toArray(MenuItem[]::new)));
            first = false;
        }
    }
}
