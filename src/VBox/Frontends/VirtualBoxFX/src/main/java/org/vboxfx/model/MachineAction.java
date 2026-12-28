package org.vboxfx.model;

import java.util.List;
import java.util.Locale;

import org.vboxfx.api.VmState;

/**
 * The actions that can be used on several machines at once, with the states
 * each is possible in. As in the Qt manager, an action is offered when one of
 * the selected machines can take it, and leaves the others alone.
 */
public enum MachineAction
{
    START("Start"),
    SHOW("Show"),
    PAUSE("Pause"),
    RESUME("Resume"),
    RESET("Reset"),
    SHUT_DOWN("Shut Down"),
    SAVE("Save State"),
    POWER_OFF("Power Off"),
    DISCARD("Discard Saved State"),
    REMOVE("Remove");

    /** How many names a question lists before it only counts the rest. */
    static final int NAMES_SHOWN = 10;

    private final String label;

    MachineAction(String label)
    {
        this.label = label;
    }

    public String label() { return label; }

    /** Whether a machine in this state can take the action; only Remove works on an inaccessible one. */
    public boolean appliesTo(VmState state, boolean accessible)
    {
        if (!accessible)
            return this == REMOVE;
        return switch (this)
        {
            case START, REMOVE -> state.canStart();
            case SHOW -> state.canShow();
            case PAUSE, RESET, SHUT_DOWN -> state == VmState.RUNNING;
            case RESUME -> state.isPaused();
            case SAVE -> state.canShow();
            case POWER_OFF -> state.isOnline();
            case DISCARD -> state.hasSavedState();
        };
    }

    public boolean appliesTo(VmItem vm)
    {
        return appliesTo(vm.stateProperty().get(), vm.accessibleProperty().get());
    }

    /**
     * Whether to ask first. Reset, Discard and Remove always do. For a group
     * or several selected machines, so do Shut Down and Power Off, as it is
     * easy to have more selected than one thinks, and Start when it would
     * start more than one.
     *
     * @param several a group or more than one machine is selected
     * @param count   how many of them the action is for
     */
    public boolean asks(boolean several, int count)
    {
        return switch (this)
        {
            case RESET, DISCARD, REMOVE -> true;
            case SHUT_DOWN, POWER_OFF -> several;
            case START -> count > 1;
            default -> false;
        };
    }

    /** "Reset "web"?" or "Reset 3 machines?". */
    public String question(List<String> names)
    {
        String what = names.size() == 1 ? "\"" + names.get(0) + "\"" : names.size() + " machines";
        return switch (this)
        {
            case DISCARD -> "Discard the saved state of " + what + "?";
            case SAVE -> "Save the state of " + what + "?";
            default -> label.charAt(0) + label.substring(1).toLowerCase(Locale.ROOT) + " " + what + "?";
        };
    }

    /**
     * The names for a question about several machines, and how many selected
     * ones it is not about; "" for a single selected machine, whose name is in
     * the question.
     *
     * @param selected how many machines are selected
     */
    public static String listed(List<String> names, int selected)
    {
        StringBuilder out = new StringBuilder();
        if (names.size() > 1)
        {
            out.append(String.join(", ", names.subList(0, Math.min(names.size(), NAMES_SHOWN))));
            if (names.size() > NAMES_SHOWN)
                out.append(" and ").append(names.size() - NAMES_SHOWN).append(" more");
        }
        int left = selected - names.size();
        if (left > 0)
            out.append(out.isEmpty() ? "" : "\n\n").append(left == 1 ? "1 other selected machine is" : left
                       + " other selected machines are").append(" in a state where this is not possible, and stay")
               .append(left == 1 ? "s" : "").append(" as ").append(left == 1 ? "it is." : "they are.");
        return out.toString();
    }
}
