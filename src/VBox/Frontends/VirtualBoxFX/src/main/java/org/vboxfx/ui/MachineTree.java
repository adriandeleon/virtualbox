package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.Image;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;

import atlantafx.base.theme.Styles;

import org.vboxfx.VBoxFxApp;
import org.vboxfx.model.GroupDefinitions;
import org.vboxfx.model.GroupDefinitions.Child;
import org.vboxfx.model.MachineFilter;
import org.vboxfx.model.VmItem;
import org.vboxfx.model.VmListModel;

/**
 * The machine list as a tree of VM groups (IMachine::groups), ordered and
 * opened/closed like the Qt manager via GroupDefinitions. Groups come before
 * machines, as in the Qt chooser. A machine in several groups appears in each.
 */
final class MachineTree extends TreeView<Object>
{
    /** A group row. */
    record GroupNode(String path, String name, int machineCount) {}

    /** A row to move: a machine or group, the group it is shown in, and whether a group is open. */
    record Row(Object item, String from, boolean expanded) {}

    /**
     * A drop the user made: put the dragged group, or machines, into group
     * "to", just before "before" (at the end when null). With "with", a machine
     * in "to", they and it go into a new group there instead. A copy keeps the
     * dragged machines where they were too.
     */
    record Drop(List<Row> rows, String to, Child before, VmItem with, boolean copy) {}

    /** What the manager decides and does about drags. */
    interface DropHandler
    {
        /** Whether this machine or group may be dragged now; the Qt manager keeps running machines in place. */
        boolean canDrag(Object item);

        void drop(Drop drop);
    }

    private static final DataFormat TREE_ITEM = new DataFormat("application/x-vboxfx-tree-item");
    private static final PseudoClass DROP_INTO = PseudoClass.getPseudoClass("drop-into");
    private static final PseudoClass DROP_BEFORE = PseudoClass.getPseudoClass("drop-before");
    private static final PseudoClass DROP_AFTER = PseudoClass.getPseudoClass("drop-after");

    private DropHandler dropHandler;
    private Runnable activated = () -> {};
    private Runnable addMachine = () -> {};
    /** The rows being dragged, while a drag started in this tree is going on: one, or several machines. */
    private List<TreeItem<Object>> dragging = List.of();
    /** Counts changes of the selection, and of what the selected rows stand for. */
    private final ReadOnlyIntegerWrapper selectionVersion = new ReadOnlyIntegerWrapper();
    private boolean selectionChanging;

    private final VmListModel model;
    private GroupDefinitions defs = GroupDefinitions.empty();
    /** Groups the user opened or closed in this session; these win over the stored definitions. */
    private final Map<String, Boolean> expandedOverride = new HashMap<>();
    private String signature = "";
    /**
     * The whole tree, filtered or not. Layout questions (what to save, which
     * groups exist) are answered from it, so a search never loses the order
     * of rows it hides. The view shows it, or a filtered copy while searching.
     */
    private TreeItem<Object> fullRoot = new TreeItem<>(new GroupNode("/", "", 0));
    private MachineFilter filter = new MachineFilter("");
    private final javafx.beans.property.IntegerProperty shownMachines = new javafx.beans.property.SimpleIntegerProperty();

    MachineTree(VmListModel model)
    {
        this.model = model;
        getStyleClass().add("machine-tree");
        setShowRoot(false);
        setCellFactory(tv -> new MachineTreeCell());
        model.items().addListener((ListChangeListener<VmItem>) c -> onModelChanged());
        setRoot(new TreeItem<>(new GroupNode("/", "", 0)));
        getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        getSelectionModel().getSelectedItems().addListener((ListChangeListener<TreeItem<Object>>) c -> selectionChanged());
        addEventFilter(KeyEvent.KEY_PRESSED, e ->
        {
            /* The tree would take Ctrl+A to select all rows; in the Qt manager and the File menu it adds a machine. */
            if (e.getCode() == KeyCode.A && e.isShortcutDown() && !e.isShiftDown() && !e.isAltDown())
            {
                addMachine.run();
                e.consume();
                return;
            }
            if (e.getCode() != KeyCode.ENTER || e.isShortcutDown() || e.isAltDown() || selectedMachine() == null)
                return;
            activated.run();
            e.consume();
        });
    }

    /** Runs action when the selected machine is double-clicked, or Enter is pressed on it. */
    void setOnMachineActivated(Runnable action)
    {
        activated = action;
    }

    /** Runs action for Ctrl+A. */
    void setOnAddMachine(Runnable action)
    {
        addMachine = action;
    }

    /** Changes after the selection did, once for a whole step such as reading a new list of machines. */
    ReadOnlyIntegerProperty selectionVersionProperty()
    {
        return selectionVersion.getReadOnlyProperty();
    }

    private void selectionChanged()
    {
        if (selectionChanging)
            return;
        selectionChanging = true;
        Platform.runLater(() ->
        {
            selectionChanging = false;
            selectionVersion.set(selectionVersion.get() + 1);
        });
    }

    void setDefinitions(GroupDefinitions definitions)
    {
        defs = definitions;
        rebuild();
    }

    /** Selects a Qt-style item definition ("m=uuid" / "g=/path"); returns false if not found. */
    boolean select(String definition)
    {
        if (definition == null || definition.length() < 3)
            return false;
        boolean group = definition.startsWith("g=");
        String key = definition.substring(2);
        TreeItem<Object> found = find(getRoot(), group, key);
        if (found == null)
            return false;
        selectRows(List.of(found));
        return true;
    }

    void selectFirstMachine()
    {
        TreeItem<Object> first = firstMachine(getRoot());
        if (first != null)
            selectRows(List.of(first));
    }

    private void selectRows(List<TreeItem<Object>> rows)
    {
        for (TreeItem<Object> row : rows)
            for (TreeItem<Object> p = row.getParent(); p != null; p = p.getParent())
                p.setExpanded(true);
        getSelectionModel().clearSelection();
        for (TreeItem<Object> row : rows)
            getSelectionModel().select(row);
    }

    /** For DevCapture: selects several items by their definitions, see select. */
    void selectAll(List<String> definitions)
    {
        selectRows(definitions.stream().map(d -> find(getRoot(), d.startsWith("g="), d.substring(2)))
                              .filter(java.util.Objects::nonNull).toList());
    }

    /** The selected rows from top to bottom. */
    private List<TreeItem<Object>> selectedRows()
    {
        return getSelectionModel().getSelectedItems().stream().filter(java.util.Objects::nonNull)
                                  .sorted(Comparator.comparingInt(this::getRow)).toList();
    }

    /** The selection in Qt LastItemSelected form (the first one of several, as Qt does), or null. */
    String selectedDefinition()
    {
        List<TreeItem<Object>> rows = selectedRows();
        return rows.isEmpty() ? null : definition(rows.get(0));
    }

    private static String definition(TreeItem<Object> item)
    {
        if (item.getValue() instanceof VmItem vm)
            return GroupDefinitions.itemDefinition(false, vm.id());
        return GroupDefinitions.itemDefinition(true, ((GroupNode) item.getValue()).path());
    }

    /** The selected machine; null for a group or several machines. */
    VmItem selectedMachine()
    {
        return onlyMachines() && selectedMachines().size() == 1 ? selectedMachines().get(0) : null;
    }

    /** The selected group, if nothing else is selected with it. */
    GroupNode selectedGroup()
    {
        List<TreeItem<Object>> rows = selectedRows();
        return rows.size() == 1 && rows.get(0).getValue() instanceof GroupNode g ? g : null;
    }

    /** Whether machines, and no groups, are selected. */
    boolean onlyMachines()
    {
        List<TreeItem<Object>> rows = selectedRows();
        return !rows.isEmpty() && rows.stream().allMatch(r -> r.getValue() instanceof VmItem);
    }

    /**
     * The machines that an action is for, each once, from top to bottom: the
     * selected ones and those in selected groups and their subgroups. While
     * searching, only those that are shown.
     */
    List<VmItem> selectedMachines()
    {
        LinkedHashSet<VmItem> out = new LinkedHashSet<>();
        selectedRows().forEach(r -> collectMachines(r, out));
        return List.copyOf(out);
    }

    private static void collectMachines(TreeItem<Object> row, LinkedHashSet<VmItem> out)
    {
        if (row.getValue() instanceof VmItem vm)
            out.add(vm);
        row.getChildren().forEach(c -> collectMachines(c, out));
    }

    /** The selected rows, to move them to another group. */
    List<Row> rowsToMove()
    {
        return selectedRows().stream().map(MachineTree::row).toList();
    }

    private static Row row(TreeItem<Object> item)
    {
        return new Row(item.getValue(), parentPath(item), item.isExpanded());
    }

    private static String parentPath(TreeItem<Object> item)
    {
        return item.getParent() == null ? "/" : ((GroupNode) item.getParent().getValue()).path();
    }

    /**
     * The layout, per group path, for GroupDefinitions.changedValues: as the
     * tree shows it, or would without the search.
     */
    Map<String, List<Child>> currentLayout()
    {
        Map<String, List<Child>> layout = new LinkedHashMap<>();
        collectLayout(fullRoot, layout);
        return layout;
    }

    /** Shows only machines that match query (see MachineFilter); "" shows all. */
    void setFilter(String query)
    {
        MachineFilter f = new MachineFilter(query);
        boolean wasEmpty = filter.isEmpty();
        filter = f;
        if (!(wasEmpty && f.isEmpty()))
            rebuild();
    }

    boolean isFiltered()
    {
        return !filter.isEmpty();
    }

    /** How many machines the tree shows (each once, though one can be in several groups). */
    javafx.beans.property.ReadOnlyIntegerProperty shownMachinesProperty()
    {
        return shownMachines;
    }

    private boolean shown(VmItem vm)
    {
        return filter.matches(vm.nameProperty().get(), vm.osTypeIdProperty().get(),
                              vm.stateProperty().get() == null ? "" : vm.stateProperty().get().label(),
                              vm.groupPaths());
    }

    GroupDefinitions definitions()
    {
        return defs;
    }

    void setDropHandler(DropHandler handler)
    {
        dropHandler = handler;
    }

    /** The group that all selected rows are shown in, or null if they are in different ones. */
    String selectedParentGroup()
    {
        List<String> parents = selectedRows().stream().map(MachineTree::parentPath).distinct().toList();
        return parents.size() == 1 ? parents.get(0) : null;
    }

    /** The children of group path as shown now, or none for a group not in the tree. */
    List<Child> layoutOf(String path)
    {
        return currentLayout().getOrDefault(path, List.of());
    }

    /** Every group path in the tree, root first, in display order. */
    List<String> groupPaths()
    {
        List<String> out = new ArrayList<>();
        out.add("/");
        collectGroups(fullRoot, out);
        return out;
    }

    /** Whether the group row for path is open. */
    boolean isExpanded(String path)
    {
        TreeItem<Object> item = find(fullRoot, true, path);
        return item == null || item.isExpanded();
    }

    /** The machines in group path and its subgroups, each once. */
    List<VmItem> machinesUnder(String path)
    {
        String prefix = path + "/";
        return model.items().stream()
                    .filter(vm -> vm.groupPaths().stream().anyMatch(p -> p.equals(path) || p.startsWith(prefix)))
                    .toList();
    }

    private static void collectGroups(TreeItem<Object> from, List<String> out)
    {
        for (TreeItem<Object> c : from.getChildren())
            if (c.getValue() instanceof GroupNode g)
            {
                out.add(g.path());
                collectGroups(c, out);
            }
    }

    /* ------------------------------------------------------------------ */
    /* Drag and drop                                                      */
    /* ------------------------------------------------------------------ */

    /** Where a drop over a row would go. */
    private enum Zone { BEFORE, INTO, AFTER }

    /** "with": the machine to make a new group with, see Drop. */
    private record Target(Zone zone, String to, Child before, VmItem with) {}

    /**
     * The drop target for the dragged rows over row "over" (null for the empty
     * space below the rows), or null if they may not go there. Over a group's
     * upper quarter a group goes before it, elsewhere into it. Over the upper
     * or lower quarter of a machine they go before or after it in its group,
     * and in between, machines go into a new group with it.
     */
    private Target target(TreeItem<Object> over, double y, double height)
    {
        if (dragging.isEmpty())
            return null;
        Object d = dragging.get(0).getValue();
        if (over == null)
            return allowed(d, "/") ? new Target(Zone.INTO, "/", null, null) : null;
        if (dragging.contains(over))
            return null;
        String parent = parentPath(over);
        if (d instanceof VmItem && over.getValue() instanceof VmItem vm && y >= height / 4 && y < height * 3 / 4
            && dragging.stream().noneMatch(i -> i.getValue() == vm) && dropHandler.canDrag(vm))
            return new Target(Zone.INTO, parent, null, vm);
        Target t;
        if (over.getValue() instanceof GroupNode g)
        {
            /* A machine is always listed after the groups, so it can only go into one. */
            t = d instanceof GroupNode && y < height / 4 ? new Target(Zone.BEFORE, parent, child(over), null)
                                                         : new Target(Zone.INTO, g.path(), null, null);
        }
        else if (y < height / 2)
            t = new Target(Zone.BEFORE, parent, d instanceof GroupNode ? null : child(over), null);
        else
            t = new Target(Zone.AFTER, parent, d instanceof GroupNode ? null : nextMachine(over), null);
        return allowed(d, t.to()) ? t : null;
    }

    /** A group cannot go into itself or below itself. */
    private static boolean allowed(Object dragged, String to)
    {
        return !(dragged instanceof GroupNode g) || !(to.equals(g.path()) || to.startsWith(g.path() + "/"));
    }

    private static Child child(TreeItem<Object> item)
    {
        if (item.getValue() instanceof GroupNode g)
            return new Child(true, g.name(), item.isExpanded());
        return new Child(false, ((VmItem) item.getValue()).id(), false);
    }

    /** The machine after item that stays where it is, not being dragged itself. */
    private Child nextMachine(TreeItem<Object> item)
    {
        List<TreeItem<Object>> siblings = item.getParent().getChildren();
        return siblings.subList(siblings.indexOf(item) + 1, siblings.size()).stream()
                       .filter(i -> !dragging.contains(i)).findFirst().map(MachineTree::child).orElse(null);
    }

    /**
     * Drags cell's row, or all selected machines if it is one of them; with
     * copy (Ctrl held), machines also stay where they are. That is settled
     * here, with one transfer mode offered, as drag events do not tell which
     * keys are held and JavaFX on Linux proposes a copy without Ctrl, too.
     */
    private void startDrag(TreeCell<Object> cell, boolean copy)
    {
        TreeItem<Object> item = cell.getTreeItem();
        /* While searching, rows are missing, so "before" and "after" would mean little. */
        if (item == null || dropHandler == null || isFiltered())
            return;
        boolean machine = item.getValue() instanceof VmItem;
        /* All selected machines go together; a group goes alone. */
        List<TreeItem<Object>> rows = machine && onlyMachines() && selectedRows().contains(item) ? selectedRows()
                                                                                                  : List.of(item);
        if (!rows.stream().allMatch(r -> dropHandler.canDrag(r.getValue())))
            return;
        dragging = rows;
        Dragboard db = cell.startDragAndDrop(machine && copy ? TransferMode.COPY : TransferMode.MOVE);
        ClipboardContent content = new ClipboardContent();
        content.put(TREE_ITEM, definition(item));
        db.setContent(content);
        db.setDragView(rows.size() == 1 ? cell.snapshot(null, null) : countImage(rows.size()));
    }

    private static Image countImage(int machines)
    {
        Label l = new Label(machines + " machines");
        l.getStyleClass().addAll("drag-count");
        Scene scene = new Scene(new Group(l));
        scene.getStylesheets().add(VBoxFxApp.class.getResource("app.css").toExternalForm());
        return l.snapshot(null, null);
    }

    private void dragOver(TreeCell<Object> cell, DragEvent e)
    {
        Target t = e.getDragboard().hasContent(TREE_ITEM) ? target(cellItem(cell), e.getY(), cell.getHeight()) : null;
        mark(cell, t);
        if (t == null)
            return;
        if (dragging.get(0).getValue() instanceof VmItem)
            e.acceptTransferModes(TransferMode.COPY_OR_MOVE);
        else
            e.acceptTransferModes(TransferMode.MOVE);
        e.consume();
    }

    private void dropped(TreeCell<Object> cell, DragEvent e)
    {
        if (!e.getDragboard().hasContent(TREE_ITEM))
            return; /* Files: the window takes them. */
        Target t = target(cellItem(cell), e.getY(), cell.getHeight());
        mark(cell, null);
        if (t == null)
            return;
        boolean copy = e.getTransferMode() == TransferMode.COPY && dragging.get(0).getValue() instanceof VmItem;
        Drop drop = new Drop(dragging.stream().map(MachineTree::row).toList(), t.to(), t.before(), t.with(), copy);
        dragging = List.of();
        e.setDropCompleted(true);
        e.consume();
        dropHandler.drop(drop);
    }

    private static TreeItem<Object> cellItem(TreeCell<Object> cell)
    {
        return cell.isEmpty() ? null : cell.getTreeItem();
    }

    private static void mark(TreeCell<Object> cell, Target t)
    {
        cell.pseudoClassStateChanged(DROP_INTO, t != null && t.zone() == Zone.INTO && !cell.isEmpty());
        cell.pseudoClassStateChanged(DROP_BEFORE, t != null && t.zone() == Zone.BEFORE);
        cell.pseudoClassStateChanged(DROP_AFTER, t != null && t.zone() == Zone.AFTER);
    }

    /* ------------------------------------------------------------------ */

    private void onModelChanged()
    {
        /* While searching, a change of state can show or hide a machine ("running"). */
        String sig = model.items().stream()
                          .sorted(Comparator.comparing(VmItem::id))
                          .map(i -> i.id() + "|" + i.nameProperty().get() + "|" + i.groupPaths()
                                    + (filter.isEmpty() ? "" : "|" + i.stateProperty().get()))
                          .collect(Collectors.joining(";"));
        if (sig.equals(signature))
        {
            refresh(); /* Only state or details changed: redraw rows. */
            return;
        }
        signature = sig;
        rebuild();
    }

    private void rebuild()
    {
        record Selected(boolean group, String key, String parent) {}
        int firstRow = selectedRows().stream().mapToInt(this::getRow).findFirst().orElse(-1);
        List<Selected> selected = selectedRows().stream().map(r ->
        {
            String d = definition(r);
            return new Selected(d.startsWith("g="), d.substring(2), parentPath(r));
        }).toList();

        TreeSet<String> paths = new TreeSet<>();
        paths.add("/");
        for (VmItem vm : model.items())
            for (String p : vm.groupPaths())
                for (String q = p; !q.equals("/"); q = parentOf(q))
                    paths.add(q);

        fullRoot = new TreeItem<>(new GroupNode("/", "", model.items().size()));
        build(fullRoot, "/", paths, null);
        fullRoot.setExpanded(true);
        TreeItem<Object> root = fullRoot;
        if (!filter.isEmpty())
        {
            List<VmItem> matching = model.items().stream().filter(this::shown).toList();
            root = new TreeItem<>(new GroupNode("/", "", matching.size()));
            build(root, "/", paths, matching);
            root.setExpanded(true);
            shownMachines.set(matching.size());
        }
        else
            shownMachines.set(model.items().size());
        setRoot(root);

        List<TreeItem<Object>> rows = new ArrayList<>();
        for (Selected s : selected)
        {
            /* A machine in several groups: the row that was selected, if it is still there. */
            TreeItem<Object> parent = s.group() ? null
                                      : s.parent().equals("/") ? root : find(root, true, s.parent());
            TreeItem<Object> row = parent == null ? null : parent.getChildren().stream()
                    .filter(c -> c.getValue() instanceof VmItem vm && vm.id().equals(s.key())).findFirst().orElse(null);
            if (row == null)
                row = find(root, s.group(), s.key());
            if (row != null && !rows.contains(row))
                rows.add(row);
        }
        if (!rows.isEmpty())
            selectRows(rows);
        else if (firstRow >= 0 && filter.isEmpty() && getExpandedItemCount() > 0)
            /* What was selected is gone: the row in its place, which leaves closed groups closed. */
            getSelectionModel().clearAndSelect(Math.min(firstRow, getExpandedItemCount() - 1));
        else
            selectFirstMachine();
        selectionChanged(); /* The rows are new, and a group may have other machines now. */
    }

    /**
     * Adds group path's subgroups and machines under parent. With only set
     * (searching), just those machines and the groups that lead to them,
     * all open, and opening or closing them is not remembered.
     */
    private void build(TreeItem<Object> parent, String path, TreeSet<String> paths, List<VmItem> only)
    {
        List<String> subgroups = paths.stream().filter(p -> !p.equals("/") && parentOf(p).equals(path))
                                      .map(MachineTree::nameOf)
                                      .sorted(Comparator.comparingInt((String n) -> orderOf(defs.groupPosition(path, n)))
                                                        .thenComparing(String.CASE_INSENSITIVE_ORDER))
                                      .toList();
        for (String name : subgroups)
        {
            String childPath = path.equals("/") ? "/" + name : path + "/" + name;
            if (only != null && only.stream().noneMatch(vm -> under(vm, childPath)))
                continue;
            TreeItem<Object> item = new TreeItem<>(new GroupNode(childPath, name, countMachines(childPath)));
            Boolean stored = defs.isOpened(path, name);
            item.setExpanded(only != null || expandedOverride.getOrDefault(childPath, stored == null || stored));
            item.expandedProperty().addListener((o, was, open) ->
            {
                if (only == null)
                    expandedOverride.put(childPath, open);
                refresh(); /* Swap the open/closed folder icon. */
            });
            build(item, childPath, paths, only);
            parent.getChildren().add(item);
        }

        List<VmItem> machines = new ArrayList<>((only == null ? model.items() : only).stream()
                                                     .filter(vm -> vm.groupPaths().contains(path)).toList());
        machines.sort(Comparator.comparingInt((VmItem vm) -> orderOf(defs.machinePosition(path, vm.id())))
                                .thenComparing(vm -> vm.nameProperty().get(), String.CASE_INSENSITIVE_ORDER));
        for (VmItem vm : machines)
            parent.getChildren().add(new TreeItem<>(vm));
    }

    private static boolean under(VmItem vm, String path)
    {
        return vm.groupPaths().stream().anyMatch(p -> p.equals(path) || p.startsWith(path + "/"));
    }

    private int countMachines(String path)
    {
        String prefix = path + "/";
        return (int) model.items().stream()
                          .filter(vm -> vm.groupPaths().stream().anyMatch(p -> p.equals(path) || p.startsWith(prefix)))
                          .count();
    }

    private static void collectLayout(TreeItem<Object> group, Map<String, List<Child>> layout)
    {
        GroupNode node = (GroupNode) group.getValue();
        List<Child> children = new ArrayList<>();
        for (TreeItem<Object> c : group.getChildren())
        {
            if (c.getValue() instanceof GroupNode g)
            {
                children.add(new Child(true, g.name(), c.isExpanded()));
                collectLayout(c, layout);
            }
            else
                children.add(new Child(false, ((VmItem) c.getValue()).id(), false));
        }
        layout.put(node.path(), children);
    }

    private static TreeItem<Object> find(TreeItem<Object> from, boolean group, String key)
    {
        for (TreeItem<Object> c : from.getChildren())
        {
            if (group && c.getValue() instanceof GroupNode g && g.path().equals(key))
                return c;
            if (!group && c.getValue() instanceof VmItem vm && vm.id().equalsIgnoreCase(key))
                return c;
            TreeItem<Object> deeper = find(c, group, key);
            if (deeper != null)
                return deeper;
        }
        return null;
    }

    private static TreeItem<Object> firstMachine(TreeItem<Object> from)
    {
        for (TreeItem<Object> c : from.getChildren())
        {
            if (c.getValue() instanceof VmItem)
                return c;
            TreeItem<Object> deeper = firstMachine(c);
            if (deeper != null)
                return deeper;
        }
        return null;
    }

    private static int orderOf(int position)
    {
        return position < 0 ? Integer.MAX_VALUE : position;
    }

    static String parentOf(String path)
    {
        int i = path.lastIndexOf('/');
        return i <= 0 ? "/" : path.substring(0, i);
    }

    private static String nameOf(String path)
    {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** Group rows show name and machine count; machine rows a state dot, name, and state. */
    private final class MachineTreeCell extends TreeCell<Object>
    {
        private final StackPane osHolder = new StackPane();
        private final Label name = new Label();
        private final Label detail = new Label();
        private final HBox vmBox;
        private final FontIcon folder = Icons.of(Material2OutlinedAL.FOLDER);
        private final Label groupName = new Label();
        private final Label groupCount = new Label();
        private final HBox groupBox;

        MachineTreeCell()
        {
            name.getStyleClass().add(Styles.TEXT_BOLD);
            detail.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            vmBox = new HBox(osHolder, new VBox(2, name, detail));
            vmBox.getStyleClass().add("vm-cell");

            groupName.getStyleClass().add(Styles.TEXT_BOLD);
            groupCount.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
            folder.getStyleClass().add("group-icon");
            groupBox = new HBox(8, folder, groupName, groupCount);
            groupBox.getStyleClass().add("group-cell");

            setOnMouseClicked(e ->
            {
                /* With Ctrl or Shift the clicks select rows. */
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && getItem() instanceof VmItem vm
                    && !e.isShortcutDown() && !e.isShiftDown() && selectedMachine() == vm)
                    activated.run();
            });
            setOnDragDetected(e ->
            {
                startDrag(this, e.isShortcutDown());
                e.consume();
            });
            setOnDragOver(e -> dragOver(this, e));
            setOnDragExited(e -> mark(this, null));
            setOnDragDropped(e -> dropped(this, e));
            setOnDragDone(e -> dragging = List.of());
        }

        @Override
        protected void updateItem(Object value, boolean empty)
        {
            super.updateItem(value, empty);
            if (empty || value == null)
            {
                setGraphic(null);
                return;
            }
            if (value instanceof GroupNode g)
            {
                TreeItem<Object> ti = getTreeItem();
                folder.setIconCode(ti != null && ti.isExpanded() ? Material2OutlinedAL.FOLDER_OPEN
                                                                 : Material2OutlinedAL.FOLDER);
                groupName.setText(g.name());
                groupCount.setText(g.machineCount() == 1 ? "1 machine" : g.machineCount() + " machines");
                setGraphic(groupBox);
                return;
            }
            VmItem vm = (VmItem) value;
            name.setText(vm.nameProperty().get());
            String detailText = vm.stateProperty().get().label();
            if (vm.accessibleProperty().get())
                detailText += "  ·  " + formatMemory(vm.memoryMbProperty().get()) + "  ·  "
                              + vm.cpuCountProperty().get() + (vm.cpuCountProperty().get() == 1 ? " CPU" : " CPUs");
            detail.setText(detailText);
            osHolder.getChildren().setAll(Icons.machine(vm, 30));
            setGraphic(vmBox);
        }
    }

    static String formatMemory(long mb)
    {
        if (mb >= 1024 && mb % 512 == 0)
        {
            double gb = mb / 1024.0;
            return (gb == Math.rint(gb) ? String.valueOf((long) gb) : String.valueOf(gb)) + " GB";
        }
        return mb + " MB";
    }
}
