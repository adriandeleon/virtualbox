package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import atlantafx.base.theme.Styles;

import org.vboxfx.api.VBoxClient;
import org.vboxfx.api.VmState;
import org.vboxfx.model.VmItem;

/**
 * The details of a group or of several selected machines: how many are in
 * which state, then a card for each with the main facts and a small preview
 * of its screen. Like the Qt manager, it leaves the other sections out.
 */
final class SelectionPane extends ScrollPane
{
    private static final int PREVIEW_WIDTH = 144, PREVIEW_HEIGHT = 90;
    /**
     * A picture takes VBoxSVC and the machine some 10 to 30 ms, and all of them
     * come through one thread: with many machines each is renewed less often.
     */
    private static final int MS_PER_PICTURE = 100;

    private final Supplier<VBoxClient> client;
    private final Consumer<VmItem> open;
    private final Label title = new Label();
    private final Label summary = new Label();
    private final VBox cards = new VBox(10);
    private final List<Card> shown = new ArrayList<>();
    private int intervalMs = 1000;
    private boolean previews = true;
    private boolean active;

    /** @param open selects a machine whose name was clicked */
    SelectionPane(Supplier<VBoxClient> client, Consumer<VmItem> open)
    {
        this.client = client;
        this.open = open;
        title.getStyleClass().addAll(Styles.TITLE_2, "details-title");
        title.setGraphicTextGap(12);
        title.setWrapText(true);
        summary.getStyleClass().add(Styles.TEXT_MUTED);
        summary.setWrapText(true);
        VBox box = new VBox(6, title, summary, cards);
        VBox.setMargin(cards, new Insets(14, 0, 0, 0));
        box.setPadding(new Insets(24));
        setContent(box);
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().add("details-scroll");
    }

    /** Shows these machines; cards of machines shown already stay, so that their pictures do not flicker. */
    void show(String name, Node icon, List<VmItem> machines)
    {
        if (!name.equals(title.getText()))
            setVvalue(0);
        title.setText(name);
        title.setGraphic(icon);
        if (!machines.equals(shown.stream().map(c -> c.vm).toList()))
        {
            Map<VmItem, Card> old = shown.stream().collect(Collectors.toMap(c -> c.vm, c -> c));
            shown.clear();
            for (VmItem vm : machines)
            {
                Card known = old.remove(vm);
                shown.add(known != null ? known : new Card(vm));
            }
            old.values().forEach(Card::dispose);
            cards.getChildren().setAll(shown);
        }
        summarise();
        updatePreviews();
    }

    /** Lets go of the machines, when something else is shown. */
    void clear()
    {
        shown.forEach(Card::dispose);
        shown.clear();
        cards.getChildren().clear();
        setVvalue(0);
    }

    void setInterval(int ms)
    {
        intervalMs = ms;
        updatePreviews();
    }

    /** Whether the cards have a preview at all, and whether it can be seen now. */
    void setPreviews(boolean wanted, boolean visible)
    {
        previews = wanted;
        active = visible;
        updatePreviews();
    }

    private void updatePreviews()
    {
        long live = shown.stream().filter(c -> c.vm.stateProperty().get() == VmState.RUNNING).count();
        int ms = intervalMs == 0 ? 0 : (int) Math.max(intervalMs, live * MS_PER_PICTURE);
        shown.forEach(c -> c.updatePreview(ms));
    }

    private void summarise()
    {
        Map<String, Integer> states = new LinkedHashMap<>();
        for (Card c : shown)
            states.merge(c.vm.stateProperty().get().label().toLowerCase(), 1, Integer::sum);
        String text = shown.size() == 1 ? "1 virtual machine" : shown.size() + " virtual machines";
        if (!shown.isEmpty())
            text += ": " + states.entrySet().stream().map(e -> e.getValue() + " " + e.getKey())
                                 .collect(Collectors.joining(", "));
        summary.setText(text);
    }

    /** For DevCapture: the summary and each card's preview. */
    String stateForCapture()
    {
        return summary.getText() + shown.stream().map(c -> "; " + c.vm.nameProperty().get() + " "
                                                           + (previews ? c.preview.stateForCapture() : "-"))
                                        .collect(Collectors.joining());
    }

    private final class Card extends HBox
    {
        private final VmItem vm;
        private final StackPane icon = new StackPane();
        private final Hyperlink name = new Hyperlink();
        private final Label state = new Label();
        private final Label facts = new Label();
        private final ScreenPreview preview = new ScreenPreview(client, PREVIEW_WIDTH, PREVIEW_HEIGHT);
        private final InvalidationListener changed = o -> fill();
        private final InvalidationListener stateChanged = o -> onState();
        private int interval = -1;

        Card(VmItem vm)
        {
            super(14);
            this.vm = vm;
            getStyleClass().add("machine-card");
            setAlignment(Pos.CENTER_LEFT);
            name.getStyleClass().add(Styles.TEXT_BOLD);
            name.setOnAction(e ->
            {
                name.setVisited(false);
                open.accept(vm);
            });
            facts.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            facts.setWrapText(true);
            VBox text = new VBox(6, name, state, facts);
            text.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(text, Priority.ALWAYS);
            getChildren().setAll(icon, text, preview);
            vm.revisionProperty().addListener(changed);
            vm.stateProperty().addListener(stateChanged);
            fill();
            preview.setActive(false);
            preview.show(vm);
        }

        private void onState()
        {
            fill();
            summarise();
            preview.show(vm);
            updatePreviews();
        }

        private void fill()
        {
            VmState s = vm.stateProperty().get();
            icon.getChildren().setAll(Icons.os(vm.osTypeIdProperty().get(), 40));
            name.setText(vm.nameProperty().get());
            state.setText(s.label());
            state.getStyleClass().setAll("label", "state-chip", s.kind().name().toLowerCase());
            if (!vm.accessibleProperty().get())
            {
                facts.setText(vm.accessErrorProperty().get());
                return;
            }
            long cpus = vm.cpuCountProperty().get(), snapshots = vm.snapshotCountProperty().get();
            facts.setText(MachineTree.formatMemory(vm.memoryMbProperty().get()) + "  ·  " + cpus
                          + (cpus == 1 ? " CPU" : " CPUs")
                          + (snapshots == 0 ? "" : "  ·  " + snapshots + (snapshots == 1 ? " snapshot" : " snapshots")));
        }

        /** Only a machine with a screen to show has a preview; the box would be empty otherwise. */
        private void updatePreview(int ms)
        {
            VmState s = vm.stateProperty().get();
            boolean has = previews && ms > 0 && vm.accessibleProperty().get()
                          && (s.canShow() || s.hasSavedState() || s.isBusy());
            preview.setVisible(has);
            preview.setManaged(has);
            preview.setActive(active && has);
            if (ms != interval)
            {
                interval = ms;
                preview.setInterval(ms);
            }
        }

        void dispose()
        {
            vm.revisionProperty().removeListener(changed);
            vm.stateProperty().removeListener(stateChanged);
            preview.setActive(false);
            preview.show(null);
        }
    }
}
