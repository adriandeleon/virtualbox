package org.vboxfx.ui;

import java.util.Map;
import java.util.function.Supplier;

import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import org.vboxfx.model.QtKeys;
import org.vboxfx.model.Shortcuts;

/**
 * The keys of a pane's own buttons, such as the snapshot pane's Take and the
 * media manager's Copy: Qt's actions of that pane (the Snapshot Pane and
 * Media Manager scopes of the shortcuts list), which work while the focus
 * is in the pane, with the keys the Preferences give them. Several panes
 * use the same keys, so they are not menu accelerators. An action's standard
 * keys (F5 for Refresh) work as well, as in Qt.
 */
final class PaneKeys
{
    private PaneKeys() {}

    /** buttons by Qt action ID; a key fires its button when it is shown and enabled. */
    static void install(Node pane, ObservableValue<Map<String, String>> shortcuts, Map<String, Button> buttons)
    {
        install(pane, shortcuts, () -> buttons);
    }

    /** As above, for a pane whose buttons depend on where the focus is, asked at each key. */
    static void install(Node pane, ObservableValue<Map<String, String>> shortcuts,
                        Supplier<Map<String, Button>> buttons)
    {
        pane.addEventFilter(KeyEvent.KEY_PRESSED, e ->
        {
            /* Typing in the pane's own fields is theirs. */
            if (pane.getScene() != null && pane.getScene().getFocusOwner() instanceof TextInputControl)
                return;
            Map<String, String> keys = shortcuts.getValue();
            for (Map.Entry<String, Button> b : buttons.get().entrySet())
            {
                Button button = b.getValue();
                boolean pressed = matches(e, keys.getOrDefault(b.getKey(), ""))
                                  || matches(e, STANDARD.getOrDefault(b.getKey(), ""));
                if (pressed && button.isVisible() && !button.isDisabled())
                {
                    e.consume();
                    button.fire();
                    return;
                }
            }
        });
    }

    /** The manager's actions' standard keys, by action ID. */
    private static final Map<String, String> STANDARD = Shortcuts.actions(Shortcuts.Pool.MANAGER).stream()
            .filter(a -> !a.standard().isEmpty())
            .collect(java.util.stream.Collectors.toUnmodifiableMap(Shortcuts.Action::id, Shortcuts.Action::standard));

    private static boolean matches(KeyEvent e, String keys)
    {
        KeyCombination k = QtKeys.combination(keys);
        return k != null && k.match(e);
    }
}
