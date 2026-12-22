package org.vboxfx.ui;

import java.util.Map;

import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import org.vboxfx.model.QtKeys;

/**
 * The keys of a pane's own buttons, such as the snapshot pane's Take and the
 * media manager's Copy: Qt's actions of that pane (the Snapshot Pane and
 * Media Manager scopes of the shortcuts list), which work while the focus
 * is in the pane, with the keys the Preferences give them. Several panes
 * use the same keys, so they are not menu accelerators.
 */
final class PaneKeys
{
    private PaneKeys() {}

    /** buttons by Qt action ID; a key fires its button when it is shown and enabled. */
    static void install(Node pane, ObservableValue<Map<String, String>> shortcuts, Map<String, Button> buttons)
    {
        pane.addEventFilter(KeyEvent.KEY_PRESSED, e ->
        {
            /* Typing in the pane's own fields is theirs. */
            if (pane.getScene() != null && pane.getScene().getFocusOwner() instanceof TextInputControl)
                return;
            Map<String, String> keys = shortcuts.getValue();
            for (Map.Entry<String, Button> b : buttons.entrySet())
            {
                KeyCombination k = QtKeys.combination(keys.getOrDefault(b.getKey(), ""));
                Button button = b.getValue();
                if (k != null && k.match(e) && button.isVisible() && !button.isDisabled())
                {
                    e.consume();
                    button.fire();
                    return;
                }
            }
        });
    }
}
