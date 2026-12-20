package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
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

    /**
     * A drop the user made: put the dragged machine or group into group "to",
     * just before "before" (at the end when null). "from" is the group the
     * dragged row was in; a copy keeps it there too (machines only).
     */
    record Drop(Object dragged, String from, String to, Child before, boolean copy, boolean expanded) {}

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
    /** The row being dragged, while a drag started in this tree is going on. */
    private TreeItem<Object> dragging;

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
        addEventFilter(KeyEvent.KEY_PRESSED, e ->
        {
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
        for (TreeItem<Object> p = found.getParent(); p != null; p = p.getParent())
            p.setExpanded(true);
        getSelectionModel().select(found);
        return true;
    }

    void selectFirstMachine()
    {
        TreeItem<Object> first = firstMachine(getRoot());
        if (first != null)
            getSelectionModel().select(first);
    }

    /** The selection in Qt LastItemSelected form, or null. */
    String selectedDefinition()
    {
        TreeItem<Object> item = getSelectionModel().getSelectedItem();
        if (item == null)
            return null;
        if (item.getValue() instanceof VmItem vm)
            return GroupDefinitions.itemDefinition(false, vm.id());
        return GroupDefinitions.itemDefinition(true, ((GroupNode) item.getValue()).path());
    }

    VmItem selectedMachine()
    {
        TreeItem<Object> item = getSelectionModel().getSelectedItem();
        return item != null && item.getValue() instanceof VmItem vm ? vm : null;
    }

    GroupNode selectedGroup()
    {
        TreeItem<Object> item = getSelectionModel().getSelectedItem();
        return item != null && item.getValue() instanceof GroupNode g ? g : null;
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

    /** The group of the selected row's parent: where a selected machine is shown. */
    String selectedParentGroup()
    {
        TreeItem<Object> item = getSelectionModel().getSelectedItem();
        return item != null && item.getParent() != null ? ((GroupNode) item.getParent().getValue()).path() : "/";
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

    private record Target(Zone zone, String to, Child before) {}

    /**
     * The drop target for the dragged row over row "over" (null for the empty
     * space below the rows), or null if it may not go there. Over a group's
     * upper quarter it goes before the group, elsewhere into it; over a
     * machine, before or after it in its group.
     */
    private Target target(TreeItem<Object> over, double y, double height)
    {
        if (dragging == null)
            return null;
        Object d = dragging.getValue();
        if (over == null)
            return allowed(d, "/") ? new Target(Zone.INTO, "/", null) : null;
        if (over == dragging)
            return null;
        String parent = over.getParent() == null ? "/" : ((GroupNode) over.getParent().getValue()).path();
        Target t;
        if (over.getValue() instanceof GroupNode g)
        {
            /* A machine is always listed after the groups, so it can only go into one. */
            t = d instanceof GroupNode && y < height / 4 ? new Target(Zone.BEFORE, parent, child(over))
                                                         : new Target(Zone.INTO, g.path(), null);
        }
        else if (y < height / 2)
            t = new Target(Zone.BEFORE, parent, d instanceof GroupNode ? null : child(over));
        else
            t = new Target(Zone.AFTER, parent, d instanceof GroupNode ? null : nextMachine(over));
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

    private static Child nextMachine(TreeItem<Object> item)
    {
        List<TreeItem<Object>> siblings = item.getParent().getChildren();
        int i = siblings.indexOf(item);
        return i + 1 < siblings.size() ? child(siblings.get(i + 1)) : null;
    }

    private void startDrag(TreeCell<Object> cell)
    {
        TreeItem<Object> item = cell.getTreeItem();
        /* While searching, rows are missing, so "before" and "after" would mean little. */
        if (item == null || dropHandler == null || isFiltered() || !dropHandler.canDrag(item.getValue()))
            return;
        dragging = item;
        boolean machine = item.getValue() instanceof VmItem;
        Dragboard db = cell.startDragAndDrop(machine ? TransferMode.COPY_OR_MOVE : new TransferMode[] { TransferMode.MOVE });
        ClipboardContent content = new ClipboardContent();
        content.put(TREE_ITEM, machine ? GroupDefinitions.itemDefinition(false, ((VmItem) item.getValue()).id())
                                       : GroupDefinitions.itemDefinition(true, ((GroupNode) item.getValue()).path()));
        db.setContent(content);
        db.setDragView(cell.snapshot(null, null));
    }

    private void dragOver(TreeCell<Object> cell, DragEvent e)
    {
        Target t = e.getDragboard().hasContent(TREE_ITEM) ? target(cellItem(cell), e.getY(), cell.getHeight()) : null;
        mark(cell, t);
        if (t == null)
            return;
        if (dragging.getValue() instanceof VmItem)
            e.acceptTransferModes(TransferMode.COPY_OR_MOVE);
        else
            e.acceptTransferModes(TransferMode.MOVE);
        e.consume();
    }

    private void dropped(TreeCell<Object> cell, DragEvent e)
    {
        Target t = target(cellItem(cell), e.getY(), cell.getHeight());
        mark(cell, null);
        if (t == null || dragging == null)
            return;
        String from = dragging.getParent() == null ? "/" : ((GroupNode) dragging.getParent().getValue()).path();
        boolean copy = e.getTransferMode() == TransferMode.COPY && dragging.getValue() instanceof VmItem;
        Drop drop = new Drop(dragging.getValue(), from, t.to(), t.before(), copy, dragging.isExpanded());
        dragging = null;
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
        String selected = selectedDefinition();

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

        if (selected == null || !select(selected))
            selectFirstMachine();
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
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && getItem() instanceof VmItem)
                    activated.run();
            });
            setOnDragDetected(e ->
            {
                startDrag(this);
                e.consume();
            });
            setOnDragOver(e -> dragOver(this, e));
            setOnDragExited(e -> mark(this, null));
            setOnDragDropped(e -> dropped(this, e));
            setOnDragDone(e -> dragging = null);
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
