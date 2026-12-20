package org.vboxfx.ui;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;

import org.vboxfx.model.QtKeys;
import org.vboxfx.model.Shortcuts;
import org.vboxfx.model.Shortcuts.Action;
import org.vboxfx.model.Shortcuts.Pool;

/**
 * The shortcuts of the manager or of machine windows: a table to find an
 * action in, and a field below it that takes the keys pressed for the
 * selected one. Changed shortcuts are bold, ones used twice are red.
 */
final class ShortcutsEditor extends VBox
{
    private static final PseudoClass CHANGED = PseudoClass.getPseudoClass("changed");
    private static final PseudoClass CLASH = PseudoClass.getPseudoClass("clash");

    private final Pool pool;
    private final ObjectProperty<Map<String, String>> keys = new SimpleObjectProperty<>();
    private Set<String> clashes = Set.of();

    private final CustomTextField search = new CustomTextField();
    private final FilteredList<Action> shown;
    private final TableView<Action> table = new TableView<>();
    private final Label name = new Label();
    private final TextField field = new TextField();
    private final Button usual = new Button("Default");
    private final Button none = new Button("None");
    private final Label hint = new Label();

    ShortcutsEditor(Pool pool, String raw)
    {
        super(10);
        this.pool = pool;
        keys.set(Shortcuts.read(pool, raw));
        shown = new FilteredList<>(FXCollections.observableArrayList(Shortcuts.actions(pool)));

        search.setPromptText("Search actions or keys");
        search.setLeft(Icons.of(Material2OutlinedMZ.SEARCH));
        search.textProperty().addListener((o, was, now) -> filter(now));
        search.setOnKeyPressed(e ->
        {
            if (e.getCode() == KeyCode.ESCAPE && !search.getText().isEmpty())
            {
                search.clear();
                e.consume();
            }
        });
        HBox.setHgrow(search, Priority.ALWAYS);
        Button all = new Button("Restore Defaults");
        all.setMinWidth(Region.USE_PREF_SIZE);
        all.setOnAction(e ->
        {
            Map<String, String> m = new LinkedHashMap<>();
            Shortcuts.actions(pool).forEach(a -> m.put(a.id(), a.defaults()));
            keys.set(m);
        });

        TableColumn<Action, String> action = new TableColumn<>("Action");
        action.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().label()));
        action.setPrefWidth(230);
        TableColumn<Action, String> where = new TableColumn<>("Works in");
        where.setCellValueFactory(c -> new ReadOnlyStringWrapper(place(c.getValue())));
        where.setPrefWidth(180);
        TableColumn<Action, String> shortcut = new TableColumn<>("Shortcut");
        shortcut.setCellValueFactory(c -> new ReadOnlyStringWrapper(display(keys.get().get(c.getValue().id()))));
        shortcut.setCellFactory(c -> new KeysCell());
        shortcut.setPrefWidth(150);
        table.getColumns().add(action);
        if (pool == Pool.MANAGER)
            table.getColumns().add(where);
        table.getColumns().add(shortcut);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getStyleClass().addAll(Styles.DENSE, "shortcuts-table");
        SortedList<Action> sorted = new SortedList<>(shown);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.setPlaceholder(SettingsDialog.muted("No action matches."));
        table.setPrefHeight(260);
        VBox.setVgrow(table, Priority.ALWAYS);
        table.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> showSelected());
        table.setOnMouseClicked(e ->
        {
            if (e.getClickCount() == 2 && selected() != null)
                field.requestFocus();
        });
        table.addEventFilter(KeyEvent.KEY_PRESSED, e ->
        {
            if (e.getCode() == KeyCode.ENTER && selected() != null)
            {
                field.requestFocus();
                e.consume();
            }
        });

        field.setPrefColumnCount(12);
        field.setEditable(false);
        field.addEventFilter(KeyEvent.KEY_PRESSED, this::record);
        field.addEventFilter(KeyEvent.KEY_TYPED, KeyEvent::consume);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        usual.setOnAction(e -> set(selected().defaults()));
        none.setOnAction(e -> set(""));
        for (Region r : new Region[] { usual, none, field })
            r.setMinWidth(Region.USE_PREF_SIZE);
        HBox edit = new HBox(8, name, field, usual, none);
        edit.setAlignment(Pos.CENTER_LEFT);
        hint.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);

        HBox top = new HBox(8, search, all);
        getChildren().addAll(top, table, edit, hint);
        keys.subscribe(k ->
        {
            clashes = Shortcuts.duplicates(pool, k);
            all.setDisable(Shortcuts.actions(pool).stream().allMatch(a -> a.defaults().equals(k.get(a.id()))));
            table.refresh();
            showSelected();
        });
        table.getSelectionModel().selectFirst();
    }

    /** The keys of every action, by ID. */
    ObjectProperty<Map<String, String>> keysProperty()
    {
        return keys;
    }

    /** For DevCapture: selects an action by ID. */
    void select(String id)
    {
        shown.stream().filter(a -> a.id().equals(id)).findFirst().ifPresent(a ->
        {
            table.getSelectionModel().select(a);
            table.scrollTo(a);
        });
    }

    private Action selected()
    {
        return table.getSelectionModel().getSelectedItem();
    }

    private void filter(String text)
    {
        Action keep = selected();
        String q = text.strip().toLowerCase(Locale.ROOT);
        shown.setPredicate(a -> q.isEmpty() || a.fullName().toLowerCase(Locale.ROOT).contains(q)
                                || display(keys.get().get(a.id())).toLowerCase(Locale.ROOT).contains(q));
        if (keep != null && shown.contains(keep))
            table.getSelectionModel().select(keep);
        else
            table.getSelectionModel().selectFirst();
    }

    private void record(KeyEvent e)
    {
        /* These move on, close the dialog or select a row, as in the Qt editor. */
        if (e.getCode() == KeyCode.TAB || e.getCode() == KeyCode.ESCAPE || e.getCode().isArrowKey())
            return;
        e.consume();
        if (selected() == null)
            return;
        String pressed = QtKeys.record(e, pool == Pool.MANAGER);
        if (pressed == null)
        {
            if (!e.getCode().isModifierKey())
                hint.setText("That key cannot be used in a shortcut.");
            return;
        }
        if (pool == Pool.MANAGER && QtKeys.isTyping(pressed))
        {
            hint.setText(pressed + " would run the action while you type. Add Ctrl or Alt, or use a function key.");
            return;
        }
        set(pressed);
    }

    private void set(String value)
    {
        Map<String, String> m = new LinkedHashMap<>(keys.get());
        m.put(selected().id(), value);
        keys.set(m);
    }

    private void showSelected()
    {
        Action a = selected();
        field.setDisable(a == null);
        none.setDisable(a == null || keys.get().get(a.id()).isEmpty());
        usual.setDisable(a == null || keys.get().get(a.id()).equals(a.defaults()));
        name.setText(a == null ? "" : a.fullName());
        field.setText(a == null ? "" : display(keys.get().get(a.id())));
        field.setPromptText("Press the keys");
        usual.setText(a == null || a.defaults().isEmpty() ? "Default" : "Default: " + display(a.defaults()));
        hint.setText(pool == Pool.MACHINE ? "Click the field and press one key. It works together with the host key."
                                          : "Click the field and press the keys.");
    }

    private String place(Action a)
    {
        return a.scope().isEmpty() ? "Everywhere" : a.scope();
    }

    private String display(String k)
    {
        return k == null || k.isEmpty() ? "" : pool == Pool.MACHINE ? "Host+" + k : k;
    }

    private final class KeysCell extends TableCell<Action, String>
    {
        KeysCell()
        {
            getStyleClass().add("shortcut-keys");
        }

        @Override
        protected void updateItem(String value, boolean empty)
        {
            super.updateItem(value, empty);
            Action a = empty ? null : getTableRow().getItem();
            /* refresh() reuses the row's value, so read the keys again. */
            String now = a == null ? null : keys.get().get(a.id());
            setText(a == null ? null : display(now));
            pseudoClassStateChanged(CHANGED, a != null && !a.defaults().equals(now));
            pseudoClassStateChanged(CLASH, a != null && clashes.contains(a.id()));
        }
    }
}
