package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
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
import org.vboxfx.api.SettingsOptions.Access;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.DetailsLayout;
import org.vboxfx.model.DetailsLayout.Section;
import org.vboxfx.model.DetailsSummary;
import org.vboxfx.model.DetailsSummary.Row;
import org.vboxfx.model.QuickEdit;
import org.vboxfx.model.QuickEdit.Kind;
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

        /** Changes one value; the editor opens at this place on the screen. */
        void quickEdit(VmItem vm, QuickEdit edit, double x, double y);

        /** Stores a global extra data value, for the Qt manager as well. */
        void store(String key, String value);

        /** Selects one machine, from the list of several. */
        void select(VmItem vm);
    }

    /** Below this width the preview goes under the header rather than beside it. */
    private static final double NARROW = 760;

    private final Supplier<VBoxClient> client;
    private final Actions actions;
    private final InvalidationListener changed = o -> { fillHeader(); read(); };
    private final InvalidationListener stateChanged = o -> onState();
    /** What can be changed depends on the session too: another program may have the machine open. */
    private final InvalidationListener sessionChanged = o -> fillSections();
    private VmItem current;
    /** For a group or several machines, instead of one machine's sections. */
    private final SelectionPane selection;
    private boolean several;

    private final Map<Section, SectionView> sections = new EnumMap<>(Section.class);
    private final ScreenPreview preview;
    private final ContextMenu intervalMenu = new ContextMenu();
    private final StackPane osIcon = new StackPane();
    private final Label name = new Label();
    /** The name while it can be changed. */
    private final Hyperlink rename = new Hyperlink();
    private final Label state = new Label();
    private final VBox titles = new VBox(6, name, state);
    private final HBox header = new HBox(16, osIcon, titles);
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
        selection = new SelectionPane(client, actions::select);
        for (Section s : Section.values())
            sections.put(s, new SectionView(s));
        name.getStyleClass().add(Styles.TITLE_2);
        name.setWrapText(true);
        editLink(rename, "name", QuickEdit.of(Kind.NAME)).getStyleClass().add(Styles.TITLE_2);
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

    /** Shows a group's machines or several selected ones. */
    void showSeveral(String title, Node icon, List<VmItem> machines)
    {
        if (current != null)
            show(null);
        several = true;
        selection.show(title, icon, machines);
        arrange();
    }

    void show(VmItem item)
    {
        if (several)
            selection.clear();
        several = false;
        if (current != null)
        {
            current.revisionProperty().removeListener(changed);
            current.stateProperty().removeListener(stateChanged);
            current.sessionStateProperty().removeListener(sessionChanged);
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
            current.sessionStateProperty().addListener(sessionChanged);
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
        selection.setInterval(ms);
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
        selection.setPreviews(layout.isOpen(Section.PREVIEW), tabSelected);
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
        fillSections();
        preview.show(current);
    }

    /** The machine's extra data changed, which says nothing to its revision. */
    void windowSettingsChanged(String machineId)
    {
        if (current != null && (machineId.isEmpty() || machineId.equals(current.id())))
            read();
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
        rename.setText(current.nameProperty().get());
        Labeled title = canEdit(QuickEdit.of(Kind.NAME)) ? rename : name;
        if (titles.getChildren().get(0) != title)
        {
            boolean focused = titles.getChildren().get(0).isFocused();
            titles.getChildren().set(0, title);
            if (focused)
                title.requestFocus();
        }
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
            rows.add(new Row("Operating system", details != null ? details.osType() : current.osTypeIdProperty().get(),
                             Kind.OS_TYPE));
            String groups = current.groupLabel();
            if (!groups.isEmpty())
                rows.add(row("Groups", groups));
            long snaps = current.snapshotCountProperty().get();
            rows.add(row("Snapshots", snaps == 0 ? "None" : snaps + " (current: "
                                                            + current.currentSnapshotNameProperty().get() + ")"));
        }
        else
            rows.add(new Row("Error", current.accessErrorProperty().get(), false, true));
        String file = current.settingsFileProperty().get();
        rows.add(current.accessibleProperty().get() && file != null ? new Row("Settings file", file, Kind.LOCATION)
                                                                    : row("Settings file", file));
        rows.add(row("UUID", current.id()));
        sections.get(Section.GENERAL).fill(rows);
    }

    private void fillSections()
    {
        if (current == null)
            return;
        fillHeader();
        if (details != null)
            DetailsSummary.sections(details).forEach((s, rows) -> sections.get(s).fill(rows));
        arrange();
    }

    /** Whether the machine's state lets this be changed now. */
    private boolean canEdit(QuickEdit e)
    {
        return current != null && current.accessibleProperty().get()
               && e.allowedIn(Access.of(current.stateProperty().get(),
                                        "Unlocked".equals(current.sessionStateProperty().get())));
    }

    /** Makes a click on the link change what e names. */
    private Hyperlink editLink(Hyperlink link, String what, QuickEdit e)
    {
        link.setWrapText(true);
        link.getStyleClass().add("details-link");
        link.setTooltip(new Tooltip("Change"));
        link.setAccessibleHelp("Change the " + what);
        link.setUserData(e);
        link.setOnAction(a ->
        {
            link.setVisited(false);
            Point2D at = link.localToScreen(0, link.getHeight());
            actions.quickEdit(current, e, at.getX(), at.getY());
        });
        return link;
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
            getChildren().setAll(several ? selection : hint());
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
            /* The value just changed keeps the focus, for the keyboard: also while it is no link because the
               machine is locked to save it, or the focus would go to some button. */
            Node owner = getScene() == null ? null : getScene().getFocusOwner();
            Object focused = owner != null && owner.getParent() == grid ? owner.getUserData() : null;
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
                Labeled value = r.edit() != null && canEdit(r.edit())
                                ? editLink(new Hyperlink(r.value()), r.label().isEmpty() ? section.title() : r.label(),
                                           r.edit())
                                : new Label(r.value());
                value.setWrapText(true);
                value.setUserData(r.edit());
                if (r.problem())
                    value.getStyleClass().add(Styles.DANGER);
                if (r.label().isEmpty())
                    grid.add(value, 0, n++, 2, 1);
                else if (r.value().isEmpty())
                    grid.add(key, 0, n++, 2, 1);
                else
                    grid.addRow(n++, key, value);
                if (focused != null && focused.equals(value.getUserData()))
                    value.requestFocus();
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

    /** For DevCapture: clicks the value of this kind; controller, port and device as in QuickEdit. */
    void clickForCapture(QuickEdit e)
    {
        if (e.kind() == Kind.NAME)
        {
            rename.fire();
            return;
        }
        for (SectionView v : sections.values())
            for (Node n : List.copyOf(v.grid.getChildren()))
                if (n instanceof Hyperlink h && e.equals(h.getUserData()))
                {
                    h.fire();
                    return;
                }
        throw new IllegalArgumentException("no link for " + e);
    }

    String previewForCapture()
    {
        return several ? selection.stateForCapture() : preview.stateForCapture();
    }
}
