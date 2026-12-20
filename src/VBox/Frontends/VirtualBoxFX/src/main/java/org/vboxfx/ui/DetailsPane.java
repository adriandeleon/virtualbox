package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.geometry.VPos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import atlantafx.base.controls.Spacer;
import atlantafx.base.theme.Styles;

import org.vboxfx.api.MachineDetails;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.DetailsLayout;
import org.vboxfx.model.DetailsLayout.Section;
import org.vboxfx.model.DetailsSummary;
import org.vboxfx.model.DetailsSummary.Row;
import org.vboxfx.model.VmItem;

/**
 * Right-hand pane: the selected machine's settings in sections that fold up,
 * and a preview of its screen, as the Qt manager's details. What the manager
 * knows already shows at once; the rest is read from VBoxSVC, again after
 * every change to the machine.
 */
final class DetailsPane extends StackPane
{
    /** What the pane leaves to the manager. */
    interface Actions
    {
        /** Opens the machine's settings on a page. */
        void openSettings(VmItem vm, String page);

        /** Stores a global extra data value, for the Qt manager as well. */
        void store(String key, String value);
    }

    /** Below this width the preview goes under the header rather than beside it. */
    private static final double NARROW = 760;

    private static final Map<Section, Ikon> ICONS = new EnumMap<>(Map.of(
            Section.GENERAL, Material2OutlinedAL.COMPUTER,
            Section.SYSTEM, Material2OutlinedMZ.MEMORY,
            Section.DISPLAY, Material2OutlinedAL.DESKTOP_WINDOWS,
            Section.STORAGE, Material2OutlinedMZ.STORAGE,
            Section.AUDIO, Material2OutlinedMZ.VOLUME_UP,
            Section.NETWORK, Material2OutlinedMZ.SETTINGS_ETHERNET,
            Section.SERIAL_PORTS, Material2OutlinedMZ.SETTINGS_INPUT_HDMI,
            Section.USB, Material2OutlinedMZ.USB,
            Section.SHARED_FOLDERS, Material2OutlinedAL.FOLDER_OPEN,
            Section.DESCRIPTION, Material2OutlinedAL.DESCRIPTION));

    private final Supplier<VBoxClient> client;
    private final Actions actions;
    private final InvalidationListener changed = o -> { fillHeader(); read(); };
    private final InvalidationListener stateChanged = o -> onState();
    private VmItem current;
    private MachineTree.GroupNode group;

    private final Map<Section, SectionView> sections = new EnumMap<>(Section.class);
    private final ScreenPreview preview;
    private final ContextMenu intervalMenu = new ContextMenu();
    private final StackPane osIcon = new StackPane();
    private final Label name = new Label();
    private final Label state = new Label();
    private final HBox header = new HBox(16, osIcon, new VBox(6, name, state));
    private final VBox left = new VBox(18);
    private final VBox content = new VBox(18);
    private final ScrollPane scroll = new ScrollPane(content);
    private final Label problem = new Label();

    private DetailsLayout layout = DetailsLayout.parse(null);
    private int interval = 1000;
    private boolean tabSelected = true;
    private boolean narrow;
    /** What the sections show, null until the machine has been read. */
    private MachineDetails details;
    private boolean reading;
    private boolean readAgain;

    DetailsPane(Supplier<VBoxClient> client, Actions actions)
    {
        this.client = client;
        this.actions = actions;
        getStyleClass().add("details-pane");

        preview = new ScreenPreview(client);
        for (Section s : Section.values())
            sections.put(s, new SectionView(s));
        name.getStyleClass().add(Styles.TITLE_2);
        name.setWrapText(true);
        header.setAlignment(Pos.CENTER_LEFT);
        problem.setWrapText(true);
        problem.getStyleClass().add(Styles.DANGER);
        content.setPadding(new Insets(24));
        content.setFillWidth(true);
        HBox.setHgrow(left, Priority.ALWAYS);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("details-scroll");

        ContextMenu menu = new ContextMenu();
        menu.setOnShowing(e -> menu.getItems().setAll(sectionItems()));
        menu.getItems().add(new CheckMenuItem("")); /* An empty menu would not open, nor ask for its items. */
        scroll.setContextMenu(menu);
        for (int ms : DetailsLayout.INTERVALS)
        {
            RadioMenuItem item = new RadioMenuItem(DetailsLayout.intervalLabel(ms));
            item.setUserData(ms);
            item.setOnAction(e ->
            {
                setInterval(ms);
                actions.store(DetailsLayout.INTERVAL_KEY, DetailsLayout.intervalValue(ms));
            });
            intervalMenu.getItems().add(item);
        }
        setInterval(interval);
        preview.setOnContextMenuRequested(e ->
        {
            intervalMenu.show(preview, e.getScreenX(), e.getScreenY());
            e.consume();
        });

        widthProperty().addListener(o ->
        {
            boolean isNarrow = getWidth() > 0 && getWidth() < NARROW;
            if (isNarrow != narrow)
            {
                narrow = isNarrow;
                arrange();
            }
        });
        show(null);
    }

    void showGroup(MachineTree.GroupNode node)
    {
        show(null);
        group = node;
        arrange();
    }

    void show(VmItem item)
    {
        group = null;
        if (current != null)
        {
            current.revisionProperty().removeListener(changed);
            current.stateProperty().removeListener(stateChanged);
        }
        /* A refresh of the list makes new items; what is shown stays until it is read again. */
        boolean same = current != null && item != null && current.id().equals(item.id());
        current = item;
        if (!same)
        {
            details = null;
            scroll.setVvalue(0);
        }
        if (current != null)
        {
            current.revisionProperty().addListener(changed);
            current.stateProperty().addListener(stateChanged);
            fillHeader();
        }
        preview.show(current);
        arrange();
        read();
    }

    /** Which sections to show and which are open, from this app or the Qt manager. */
    void setLayout(DetailsLayout l)
    {
        if (l.value().equals(layout.value()))
            return;
        layout = l;
        arrange();
    }

    void setInterval(int ms)
    {
        interval = ms;
        intervalMenu.getItems().forEach(i -> ((RadioMenuItem) i).setSelected(i.getUserData().equals(ms)));
        preview.setInterval(ms);
    }

    /** Whether the Details tab is the one shown; without it the preview would go on unseen. */
    void setTabSelected(boolean selected)
    {
        tabSelected = selected;
        updatePreviewActive();
    }

    private void updatePreviewActive()
    {
        preview.setActive(tabSelected && layout.isOpen(Section.PREVIEW));
    }

    private void change(DetailsLayout l)
    {
        setLayout(l);
        actions.store(DetailsLayout.KEY, l.value());
    }

    private List<CheckMenuItem> sectionItems()
    {
        List<CheckMenuItem> items = new ArrayList<>();
        for (Section s : Section.values())
        {
            CheckMenuItem item = new CheckMenuItem(s.title());
            item.setSelected(layout.isShown(s));
            item.setDisable(!layout.canHide(s));
            item.setOnAction(e -> change(layout.withShown(s, item.isSelected())));
            items.add(item);
        }
        return items;
    }

    private void onState()
    {
        fillHeader();
        preview.show(current);
    }

    /** Reads the machine; a change that arrives meanwhile is read once this is done, however many there were. */
    private void read()
    {
        if (current == null || client.get() == null || !current.accessibleProperty().get())
            return;
        if (reading)
        {
            readAgain = true;
            return;
        }
        reading = true;
        VmItem vm = current;
        client.get().details(vm.id()).whenCompleteAsync((d, t) ->
        {
            reading = false;
            if (current != null && current.id().equals(vm.id()))
            {
                if (t == null)
                    details = d;
                problem.setText(t == null ? "" : "Could not read the settings: " + ManagerView.describe(t));
                fillSections();
            }
            if (readAgain)
            {
                readAgain = false;
                read();
            }
        }, Platform::runLater);
    }

    /* ------------------------------------------------------------------ */
    /* Contents                                                           */
    /* ------------------------------------------------------------------ */

    private void fillHeader()
    {
        name.setText(current.nameProperty().get());
        state.setText(current.stateProperty().get().label());
        state.getStyleClass().setAll("label", "state-chip", current.stateProperty().get().kind().name().toLowerCase());
        osIcon.getChildren().setAll(Icons.os(current.osTypeIdProperty().get(), 56));
        fillGeneral();
    }

    private void fillGeneral()
    {
        List<Row> rows = new ArrayList<>();
        if (current.accessibleProperty().get())
        {
            rows.add(row("Operating system", details != null ? details.osType() : current.osTypeIdProperty().get()));
            String groups = current.groupLabel();
            if (!groups.isEmpty())
                rows.add(row("Groups", groups));
            long snaps = current.snapshotCountProperty().get();
            rows.add(row("Snapshots", snaps == 0 ? "None" : snaps + " (current: "
                                                            + current.currentSnapshotNameProperty().get() + ")"));
        }
        else
            rows.add(new Row("Error", current.accessErrorProperty().get(), false, true));
        rows.add(row("Settings file", current.settingsFileProperty().get()));
        rows.add(row("UUID", current.id()));
        sections.get(Section.GENERAL).fill(rows);
    }

    private void fillSections()
    {
        fillGeneral();
        if (details != null)
            DetailsSummary.sections(details).forEach((s, rows) -> sections.get(s).fill(rows));
        arrange();
    }

    private static Row row(String label, String value)
    {
        return new Row(label, value == null ? "" : value, false, false);
    }

    /** Puts what is to be seen into the pane. */
    private void arrange()
    {
        updatePreviewActive();
        if (current == null)
        {
            getChildren().setAll(group != null ? groupBox() : hint());
            return;
        }
        boolean accessible = current.accessibleProperty().get();
        sections.get(Section.GENERAL).edit.setVisible(accessible);
        for (SectionView v : sections.values())
            v.setOpen(layout.isOpen(v.section));
        left.getChildren().setAll(header);
        if (layout.isShown(Section.GENERAL) || !accessible)
            left.getChildren().add(sections.get(Section.GENERAL));
        SectionView screen = sections.get(Section.PREVIEW);
        content.getChildren().clear();
        if (!accessible)
        {
            sections.get(Section.GENERAL).setOpen(true);
            content.getChildren().add(left);
        }
        else
        {
            if (!layout.isShown(Section.PREVIEW))
                content.getChildren().add(left);
            else if (narrow)
            {
                left.getChildren().add(1, screen);
                content.getChildren().add(left);
            }
            else
            {
                HBox top = new HBox(24, left, screen);
                content.getChildren().add(top);
            }
            if (!problem.getText().isEmpty())
                content.getChildren().add(problem);
            /* Until the machine has been read there is nothing to put under the titles. */
            for (SectionView v : sections.values())
                if (details != null && layout.isShown(v.section) && v.section != Section.GENERAL
                    && v.section != Section.PREVIEW)
                    content.getChildren().add(v);
        }
        getChildren().setAll(scroll);
    }

    private Label hint()
    {
        Label hint = new Label("Select a virtual machine");
        hint.getStyleClass().addAll(Styles.TITLE_4, Styles.TEXT_MUTED);
        return hint;
    }

    private VBox groupBox()
    {
        Label title = new Label(group.name(), Icons.of(Material2OutlinedAL.FOLDER_OPEN, 36));
        title.getStyleClass().addAll(Styles.TITLE_2, "details-title");
        title.setGraphicTextGap(12);
        Label count = new Label(group.machineCount() == 1 ? "1 virtual machine"
                                                          : group.machineCount() + " virtual machines");
        count.getStyleClass().add(Styles.TEXT_MUTED);
        Label path = new Label("Group " + group.path());
        path.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        VBox box = new VBox(8, title, count, path);
        box.setPadding(new Insets(24));
        StackPane.setAlignment(box, Pos.TOP_LEFT);
        return box;
    }

    /** A section's title, which folds it up, a button for its settings, and its lines. */
    private final class SectionView extends VBox
    {
        private final Section section;
        private final FontIcon arrow = Icons.of(Material2OutlinedAL.EXPAND_MORE);
        private final Button title;
        private final GridPane grid = new GridPane(16, 6);
        /** Opens the settings; null for the preview, which has none. */
        private Button edit;

        SectionView(Section section)
        {
            this.section = section;
            getStyleClass().add("details-section");
            title = new Button(section.title(), arrow);
            title.getStyleClass().addAll(Styles.FLAT, "details-section-title");
            title.setOnAction(e -> change(layout.withOpen(section, !layout.isOpen(section))));
            HBox bar = new HBox(title, new Spacer());
            bar.getStyleClass().add("details-section-bar");
            bar.setAlignment(Pos.CENTER_LEFT);
            getChildren().add(bar);

            if (section == Section.PREVIEW)
            {
                Button more = small(Material2OutlinedMZ.MORE_VERT, "Update interval");
                more.setOnAction(e -> intervalMenu.show(more, Side.BOTTOM, 0, 0));
                bar.getChildren().add(more);
                getChildren().add(preview);
                setMinWidth(ScreenPreview.WIDTH);
                setMaxWidth(ScreenPreview.WIDTH);
                return;
            }
            edit = small(Material2OutlinedMZ.SETTINGS, "Change these settings");
            edit.setOnAction(e -> actions.openSettings(current, section.settingsPage()));
            bar.getChildren().add(edit);
            ColumnConstraints keys = new ColumnConstraints(150);
            ColumnConstraints values = new ColumnConstraints();
            values.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().setAll(keys, values);
            grid.getStyleClass().add("details-rows");
            getChildren().add(grid);
        }

        private Button small(Ikon icon, String what)
        {
            Button b = new Button(null, Icons.of(icon));
            b.getStyleClass().addAll(Styles.FLAT, Styles.SMALL, Styles.BUTTON_ICON);
            b.setTooltip(new Tooltip(what));
            b.setAccessibleText(section.title() + ": " + what);
            return b;
        }

        void setOpen(boolean open)
        {
            arrow.setIconCode(open ? Material2OutlinedAL.EXPAND_MORE : Material2OutlinedAL.CHEVRON_RIGHT);
            var body = getChildren().get(1);
            body.setVisible(open);
            body.setManaged(open);
        }

        void fill(List<Row> rows)
        {
            grid.getChildren().clear();
            int n = 0;
            for (Row r : rows)
            {
                Label key = new Label(r.label());
                key.setWrapText(true);
                key.getStyleClass().add(Styles.TEXT_MUTED);
                GridPane.setValignment(key, VPos.TOP);
                if (r.under())
                    key.setPadding(new Insets(0, 0, 0, 16));
                Label value = new Label(r.value());
                value.setWrapText(true);
                if (r.problem())
                    value.getStyleClass().add(Styles.DANGER);
                if (r.label().isEmpty())
                    grid.add(value, 0, n++, 2, 1);
                else if (r.value().isEmpty())
                    grid.add(key, 0, n++, 2, 1);
                else
                    grid.addRow(n++, key, value);
            }
        }
    }

    /** For DevCapture: fold:SECTION, hide:SECTION, show:SECTION or interval:MS. */
    String opForCapture(String op)
    {
        String[] parts = op.split(":", 2);
        switch (parts[0])
        {
            case "fold" -> sections.get(Section.valueOf(parts[1])).title.fire();
            case "hide" -> change(layout.withShown(Section.valueOf(parts[1]), false));
            case "show" -> change(layout.withShown(Section.valueOf(parts[1]), true));
            case "interval" -> intervalMenu.getItems().stream().filter(i -> i.getUserData().toString().equals(parts[1]))
                                           .forEach(i -> i.fire());
            default -> throw new IllegalArgumentException(op);
        }
        return layout.value();
    }

    String previewForCapture()
    {
        return preview.stateForCapture();
    }
}
