package org.vboxfx.ui;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.imageio.ImageIO;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.MenuBar;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import org.vboxfx.api.HostOnlyInfo;
import org.vboxfx.api.MachineSettings;
import org.vboxfx.api.NatNetworkInfo;
import org.vboxfx.api.NewVmSpec;
import org.vboxfx.api.VmState;
import org.vboxfx.model.VmItem;

/**
 * Development aid behind -Dvboxfx.snapshot=PREFIX: renders the main screens to
 * PREFIX-main.png, -snapshots.png, -activity.png and -newvm.png, the Settings
 * dialog of the selected machine to -settings-<section>.png, then opens
 * the Machine menu, prints "vboxfx: menu open" and waits a few seconds, so a
 * screen grabber outside the app can capture the real window with its title
 * bar buttons and the open menu (scene snapshots show neither). Last it
 * toggles View > Menus in Title Bar, prints "vboxfx: switched", and toggles it
 * back (so the saved choice is unchanged), then exits. The activity capture powers off the selected machine when it is
 * not running, which fails harmlessly and shows the failure path. Not for users.
 */
public final class DevCapture
{
    private DevCapture() {}

    /** One step and how long to wait after it. */
    private record Step(Runnable action, long pauseMs) {}

    public static void run(ManagerView view, String prefix, long firstDelayMs)
    {
        Scene scene = view.getScene();
        /*
         * -Dvboxfx.snapshotActions="MACHINE|op;op;…" presses only those machine
         * actions, as the user would, writes -action-N.png after each, then
         * exits. It starts, stops and moves the machine: use it only with test
         * machines.
         */
        String actions = System.getProperty("vboxfx.snapshotActions", "");
        if (!actions.isEmpty())
        {
            String[] parts = actions.split("\\|", 2);
            VmItem vm = view.machineNamed(parts[0]);
            if (vm == null)
            {
                System.out.println("vboxfx: actions: no machine " + parts[0]);
                Platform.exit();
                return;
            }
            view.selectForCapture(vm);
            pause(firstDelayMs, () -> machineOps(view, prefix, vm, List.of(parts[1].split(";")), 0));
            return;
        }
        List<Step> steps = new ArrayList<>();
        steps.add(new Step(() -> write(scene.snapshot(null), prefix + "-main.png"), 1200));
        steps.add(new Step(() -> view.selectTab(1), 1200));
        steps.add(new Step(() -> write(scene.snapshot(null), prefix + "-snapshots.png"), 1200));
        /* -Dvboxfx.snapshotPick=NAME selects that snapshot: its details to -snapshot-details.png and the
           Clone dialog from it to -snapshot-clone.png (nothing is cloned). */
        String pick = System.getProperty("vboxfx.snapshotPick", "");
        if (!pick.isBlank())
        {
            steps.add(new Step(() ->
            {
                if (view.selectSnapshot(pick) == null)
                    System.out.println("vboxfx: no snapshot named " + pick);
            }, 2000));
            steps.add(new Step(() -> write(scene.snapshot(null), prefix + "-snapshot-details.png"), 600));
            steps.add(new Step(() ->
            {
                var snapshot = view.selectSnapshot(pick);
                if (snapshot != null && view.selectedMachine() != null)
                    view.prepareCloneDialog(view.selectedMachine(), snapshot)
                        .thenAccept(d -> Platform.runLater(() -> captureDialog(d, prefix + "-snapshot-clone.png")));
            }, 1500));
        }
        steps.add(new Step(() ->
        {
            view.selectTab(0);
            if (view.canDemoFailure())
                view.powerOffSelectedUnchecked();
        }, 1200));
        steps.add(new Step(() -> write(scene.snapshot(null), prefix + "-activity.png"), 1200));
        /* The New VM step finishes asynchronously; give it room. */
        steps.add(new Step(() -> view.prepareNewVmDialog().thenAccept(dialog ->
        {
            dialog.show();
            pause(900, () ->
            {
                write(dialog.getDialogPane().getScene().snapshot(null), prefix + "-newvm.png");
                /* With an installer ISO: VBoxSVC reads it and the installation side fills in. Nothing is created. */
                String iso = System.getProperty("vboxfx.snapshotIso", "");
                if (iso.isEmpty())
                {
                    dialog.close();
                    return;
                }
                /* With -Dvboxfx.snapshotInstall=NAME this one is really created, installed and started headless. */
                String install = System.getProperty("vboxfx.snapshotInstall", "");
                dialog.fillForCapture(install.isEmpty() ? "Debian Trixie" : install);
                dialog.setIsoForCapture(iso);
                pause(2000, () ->
                {
                    write(dialog.getDialogPane().getScene().snapshot(null), prefix + "-newvm-install.png");
                    if (install.isEmpty())
                    {
                        dialog.close();
                        return;
                    }
                    NewVmSpec spec = dialog.pressCreateForCapture();
                    System.out.println("vboxfx: install " + spec);
                    if (spec != null)
                        view.create(spec);
                });
            });
        }), 4500));
        steps.add(new Step(() ->
        {
            if (view.selectedMachine() == null)
                return;
            view.prepareSettingsDialog(view.selectedMachine()).thenAccept(dialog ->
            {
                dialog.show();
                /* An untouched dialog must give back exactly what it was opened with, or Save would write. */
                System.out.println("vboxfx: settings round trip " + (dialog.collect().equals(dialog.original())
                                                                    ? "unchanged" : "CHANGED:\n  " + dialog.original()
                                                                                    + "\n  " + dialog.collect()));
                captureSections(dialog, prefix, SETTINGS_SECTIONS, 0);
            });
        }, 1500L + 900L * SETTINGS_SECTIONS.size()));
        steps.add(new Step(() -> captureTools(view, prefix, TOOL_TABS, 0), 1000L + 1500L * TOOL_TABS.size() + 2500L));
        steps.add(new Step(() ->
        {
            if (view.selectedMachine() != null)
                view.prepareCloneDialog(view.selectedMachine())
                    .thenAccept(d -> Platform.runLater(() -> captureDialog(d, prefix + "-clone.png")));
        }, 1500));
        steps.add(new Step(() -> captureDialog(view.exportDialog(), prefix + "-export.png"), 1500));
        /* -Dvboxfx.snapshotOva=FILE renders the Import dialog for that appliance (nothing is imported). */
        String ova = System.getProperty("vboxfx.snapshotOva", "");
        if (!ova.isBlank())
            steps.add(new Step(() -> view.prepareImportDialog(ova, "Reading " + new File(ova).getName())
                                         .thenAccept(p -> Platform.runLater(() ->
                                         {
                                             checkImportRoundTrip(p);
                                             captureDialog(p.dialog(), prefix + "-import.png");
                                         }))
                                         .exceptionally(t ->
                                         {
                                             System.out.println("vboxfx: import failed: " + t);
                                             return null;
                                         }), 3000));
        steps.add(new Step(() -> view.preparePreferencesDialog().thenAccept(dialog -> Platform.runLater(() ->
        {
            dialog.show();
            /* As for Settings: an untouched dialog must not write anything. */
            System.out.println("vboxfx: preferences round trip " + (dialog.collect().equals(dialog.original())
                                                                   ? "unchanged" : "CHANGED:\n  " + dialog.original()
                                                                                   + "\n  " + dialog.collect()));
            capturePreferences(dialog, prefix, PREFERENCES_SECTIONS, 0);
        })), 1500L + 800L * PREFERENCES_SECTIONS.size()));
        steps.add(new Step(() ->
        {
            if (view.selectedMachine() != null)
                view.openLog(view.selectedMachine()).whenComplete((v, t) -> Platform.runLater(() ->
                {
                    if (t != null)
                    {
                        System.out.println("vboxfx: log failed: " + t);
                        return;
                    }
                    captureLog(v, prefix);
                }));
        }, 4500));
        /*
         * -Dvboxfx.snapshotDrop=NAME=GROUP moves machine NAME into GROUP as a
         * drop would, then writes the tree. This changes the machine: use it
         * only with test machines.
         */
        String drop = System.getProperty("vboxfx.snapshotDrop", "");
        if (drop.contains("="))
            steps.add(new Step(() -> view.moveForCapture(drop.substring(0, drop.indexOf('=')),
                                                         drop.substring(drop.indexOf('=') + 1))
                                         .whenComplete((v, t) -> Platform.runLater(() ->
                                         {
                                             System.out.println("vboxfx: drop " + (t == null ? "done" : "failed: " + t));
                                             pause(1500, () -> write(scene.snapshot(null), prefix + "-drop.png"));
                                         })), 4000));
        /*
         * -Dvboxfx.snapshotGroups="op;op;…" runs each through the manager's own
         * code, then writes the tree as -groups-N.png. Ops: search:TEXT,
         * rename:/PATH=NAME, ungroup:/PATH, sort:/PATH. All but search change
         * machines or the stored layout: use them only with test machines.
         */
        String ops = System.getProperty("vboxfx.snapshotGroups", "");
        int n = 0;
        for (String op : ops.isEmpty() ? new String[0] : ops.split(";"))
        {
            int index = ++n;
            steps.add(new Step(() -> view.groupOpForCapture(op).whenComplete((v, t) -> Platform.runLater(() ->
            {
                System.out.println("vboxfx: " + op + " " + (t == null ? "done" : "failed: " + t));
                pause(1500, () -> write(scene.snapshot(null), prefix + "-groups-" + index + ".png"));
            })), 3500));
        }
        /*
         * -Dvboxfx.snapshotStorage="MACHINE|op;op;…" opens that machine's
         * Settings on the Storage page, runs each op (see
         * SettingsDialog.storageOpForCapture) and writes -storage-N.png after
         * each, then saves through the manager's own path, reopens the dialog
         * and prints the storage Main now reports. It changes the machine and
         * may create disks: use it only with test machines.
         */
        /*
         * vboxfx.snapshotSettings=NAME captures every Settings page of that
         * machine, for a machine that is running or saved; it changes nothing.
         */
        String settingsOf = System.getProperty("vboxfx.snapshotSettings", "");
        if (!settingsOf.isEmpty())
            steps.add(new Step(() ->
            {
                VmItem vm = view.machineNamed(settingsOf);
                if (vm == null)
                {
                    System.out.println("vboxfx: settings: no machine " + settingsOf);
                    return;
                }
                view.prepareSettingsDialog(vm).thenAccept(dialog ->
                {
                    dialog.show();
                    System.out.println("vboxfx: settings of " + settingsOf + " open as " + dialog.access()
                                       + "; folders " + dialog.original().sharedFolders());
                    captureSections(dialog, prefix + "-" + settingsOf, SETTINGS_SECTIONS, 0);
                });
            }, 1500L + 900L * SETTINGS_SECTIONS.size()));
        String storage = System.getProperty("vboxfx.snapshotStorage", "");
        if (!storage.isEmpty())
            steps.add(new Step(() -> captureStorage(view, prefix, storage), 6000L + 1500L * storage.split(";").length));
        /* No javafx.scene.robot here: on a Wayland desktop it asks the user for screen-sharing permission. */
        steps.add(new Step(() ->
        {
            if (scene.lookup(".app-menu-bar") instanceof MenuBar bar && bar.getMenus().size() > 1)
                bar.getMenus().get(1).show();
        }, 800));
        steps.add(new Step(() ->
        {
            System.out.println("vboxfx: menu open");
            for (Window w : Window.getWindows())
                if (w instanceof PopupWindow popup && popup.isShowing())
                    write(popup.getScene().snapshot(null), prefix + "-menu.png");
        }, 4000));
        steps.add(new Step(() ->
        {
            closeMenus(view);
            toggleTitleBarMenus(view);
        }, 2000));
        steps.add(new Step(() -> System.out.println("vboxfx: switched"), 4000));
        steps.add(new Step(() -> toggleTitleBarMenus(view), 2000));
        steps.add(new Step(Platform::exit, 0));

        pause(firstDelayMs, () -> next(steps, 0));
    }

    private static void captureStorage(ManagerView view, String prefix, String spec)
    {
        String[] parts = spec.split("\\|", 2);
        VmItem vm = view.machineNamed(parts[0]);
        if (vm == null)
        {
            System.out.println("vboxfx: storage: no machine " + parts[0]);
            return;
        }
        List<String> ops = parts.length > 1 && !parts[1].isEmpty() ? List.of(parts[1].split(";")) : List.of();
        view.prepareSettingsDialog(vm).thenAccept(dialog ->
        {
            dialog.show();
            dialog.showSection("Storage");
            pause(800, () -> storageStep(view, vm, dialog, prefix, ops, 0));
        });
    }

    private static void storageStep(ManagerView view, VmItem vm, SettingsDialog dialog, String prefix,
                                    List<String> ops, int i)
    {
        if (i < ops.size())
        {
            String op = ops.get(i);
            try
            {
                dialog.storageOpForCapture(op);
                System.out.println("vboxfx: storage " + op + " done");
            }
            catch (RuntimeException e)
            {
                System.out.println("vboxfx: storage " + op + " failed: " + e.getMessage());
            }
            pause(700, () ->
            {
                write(dialog.getDialogPane().getScene().snapshot(null), prefix + "-storage-" + (i + 1) + ".png");
                storageStep(view, vm, dialog, prefix, ops, i + 1);
            });
            return;
        }
        List<String> problems = dialog.problemsForCapture();
        MachineSettings before = dialog.original();
        MachineSettings after = dialog.collect();
        dialog.close();
        if (!problems.isEmpty())
        {
            System.out.println("vboxfx: storage not saved: " + problems);
            return;
        }
        System.out.println("vboxfx: storage saving " + after.storage());
        answerLocked(prefix, 20);
        view.saveSettings(vm, before, after, dialog.access()).whenComplete((v, t) -> Platform.runLater(() ->
        {
            System.out.println("vboxfx: storage save " + (t == null ? "done" : "failed: " + t));
            pause(1500, () -> view.prepareSettingsDialog(vm).thenAccept(again ->
            {
                again.show();
                again.showSection("Storage");
                System.out.println("vboxfx: storage now " + again.original().storage());
                pause(900, () ->
                {
                    write(again.getDialogPane().getScene().snapshot(null), prefix + "-storage-after.png");
                    again.close();
                });
            }));
        }));
    }

    /** If the save asks about a disc the guest has locked, captures the question and answers Force. */
    private static void answerLocked(String prefix, int tries)
    {
        answer("Disc Locked", prefix + "-storage-locked.png", tries);
    }

    /** Waits for the question with this title, writes it to file and presses its first button. */
    private static void answer(String title, String file, int tries)
    {
        pause(300, () ->
        {
            for (Window w : List.copyOf(Window.getWindows()))
                if (w instanceof Stage stage && title.equals(stage.getTitle())
                    && stage.getScene().getRoot() instanceof DialogPane pane)
                {
                    write(stage.getScene().snapshot(null), file);
                    ((Button) pane.lookupButton(pane.getButtonTypes().getFirst())).fire();
                    return;
                }
            if (tries > 0)
                answer(title, file, tries - 1);
        });
    }

    /** Runs ops[i…] on vm (see ManagerView.machineOpForCapture), each once the one before has settled, then exits. */
    private static void machineOps(ManagerView view, String prefix, VmItem vm, List<String> ops, int i)
    {
        if (i == ops.size())
        {
            Platform.exit();
            return;
        }
        String op = ops.get(i);
        String file = prefix + "-action-" + (i + 1);
        if (op.equals("menu") || op.equals("menubar"))
        {
            if (op.equals("menu"))
                view.showContextMenuForCapture();
            else if (view.getScene().lookup(".app-menu-bar") instanceof MenuBar bar)
                bar.getMenus().get(1).show();
            pause(700, () ->
            {
                for (Window w : List.copyOf(Window.getWindows()))
                    if (w instanceof PopupWindow popup && popup.isShowing())
                    {
                        write(popup.getScene().snapshot(null), file + "-menu.png");
                        popup.hide();
                    }
                machineOps(view, prefix, vm, ops, i + 1);
            });
            return;
        }
        if (op.startsWith("wait:"))
        {
            pause(Integer.parseInt(op.substring(5)), () -> machineOps(view, prefix, vm, ops, i + 1));
            return;
        }
        if (op.equals("overview"))
        {
            view.openTools(ToolsWindow.ACTIVITY).thenAccept(window -> Platform.runLater(() ->
            {
                System.out.println("vboxfx: overview " + window.activity().stateForCapture());
                write(window.getScene().snapshot(null), file + ".png");
                machineOps(view, prefix, vm, ops, i + 1);
            }));
            return;
        }
        if (op.equals("reset"))
            answer("Reset Virtual Machine", file + "-question.png", 20);
        if (op.equals("discard"))
            answer("Discard Saved State", file + "-question.png", 20);
        /* Not from the timer itself: a question cannot open there. */
        Platform.runLater(() -> view.machineOpForCapture(op));
        settle(view, vm, 100, () ->
        {
            System.out.println("vboxfx: " + op + " -> " + vm.stateProperty().get().label() + ", "
                               + vm.settingsFileProperty().get());
            write(view.getScene().snapshot(null), file + ".png");
            machineOps(view, prefix, vm, ops, i + 1);
        });
    }

    private static void settle(ManagerView view, VmItem vm, int tries, Runnable then)
    {
        pause(300, () ->
        {
            if (tries > 0 && !(view.idleForCapture() && vm.stateProperty().get().kind() != VmState.Kind.BUSY))
                settle(view, vm, tries - 1, then);
            else
                then.run();
        });
    }

    /** Sections to capture; "Display/Recording" is a tab of a section. */
    private static final List<String> SETTINGS_SECTIONS = List.of("General", "General/Disk Encryption", "System",
                                                                  "System/Processor", "System/Acceleration", "Display",
                                                                  "Display/Remote Display", "Display/Recording",
                                                                  "Storage", "Audio", "Network", "Network/Adapter 2",
                                                                  "Network/Port Forwarding", "Serial Ports",
                                                                  "USB", "Shared Folders", "User Interface",
                                                                  "User Interface/Behaviour");

    private static void captureSections(SettingsDialog dialog, String prefix, List<String> sections, int i)
    {
        if (i >= sections.size())
        {
            dialog.close();
            return;
        }
        String file = sections.get(i).toLowerCase().replace(' ', '-').replace('/', '-');
        if (sections.get(i).equals("Network/Port Forwarding"))
        {
            /* The first adapter's rules, in their own dialog; Cancel leaves the settings as they were. */
            dialog.showSection("Network");
            Dialog<?> rules = dialog.firstPortForwardsDialog();
            rules.show();
            pause(800, () ->
            {
                write(rules.getDialogPane().getScene().snapshot(null), prefix + "-settings-" + file + ".png");
                rules.close();
                captureSections(dialog, prefix, sections, i + 1);
            });
            return;
        }
        dialog.showSection(sections.get(i));
        pause(800, () ->
        {
            write(dialog.getDialogPane().getScene().snapshot(null), prefix + "-settings-" + file + ".png");
            captureSections(dialog, prefix, sections, i + 1);
        });
    }

    private static void closeMenus(ManagerView view)
    {
        if (view.getScene().lookup(".app-menu-bar") instanceof MenuBar bar)
            bar.getMenus().forEach(m -> m.hide());
    }

    /** Flips View > Menus in Title Bar in the current window, as a click would. */
    private static void toggleTitleBarMenus(ManagerView view)
    {
        if (!(view.getScene().lookup(".app-menu-bar") instanceof MenuBar bar))
            return;
        bar.getMenus().stream().flatMap(m -> m.getItems().stream())
           .filter(i -> i instanceof CheckMenuItem && "Menus in Title Bar".equals(i.getText()))
           .map(CheckMenuItem.class::cast)
           .findFirst()
           .ifPresent(c -> c.setSelected(!c.isSelected()));
    }

    private static final List<String> PREFERENCES_SECTIONS = List.of("General", "Update", "Language", "Display",
                                                                     "Input", "Shortcuts", "Proxy");

    private static void capturePreferences(PreferencesDialog dialog, String prefix, List<String> sections, int i)
    {
        if (i >= sections.size())
        {
            dialog.close();
            return;
        }
        dialog.showSection(sections.get(i));
        pause(700, () ->
        {
            write(dialog.getDialogPane().getScene().snapshot(null),
                  prefix + "-prefs-" + sections.get(i).toLowerCase(java.util.Locale.ROOT) + ".png");
            capturePreferences(dialog, prefix, sections, i + 1);
        });
    }

    /** The log as opened, searched for "VMM", with only those lines, then filtered; then closed. */
    private static void captureLog(LogViewer v, String prefix)
    {
        pause(800, () ->
        {
            write(v.getScene().snapshot(null), prefix + "-log.png");
            v.findText("VMM");
            System.out.println("vboxfx: log " + v.lines().size() + " lines, " + v.matches().size() + " with VMM");
            pause(600, () ->
            {
                write(v.getScene().snapshot(null), prefix + "-log-find.png");
                v.setOnlyMatching(true);
                pause(600, () ->
                {
                    write(v.getScene().snapshot(null), prefix + "-log-only.png");
                    v.setOnlyMatching(false);
                    v.findText("");
                    v.addTerm("PGM");
                    v.addTerm("NAT");
                    v.toggleBookmark(3);
                    pause(600, () ->
                    {
                        write(v.getScene().snapshot(null), prefix + "-log-filter.png");
                        v.close();
                    });
                });
            });
        });
    }

    private static final List<String> TOOL_TABS = List.of(ToolsWindow.MEDIA, ToolsWindow.NETWORKS,
                                                          ToolsWindow.EXTENSION_PACKS, ToolsWindow.ACTIVITY);

    /** Shows each Tools tab once its list is read, writes -tools-<tab>.png, then closes the window. */
    private static void captureTools(ManagerView view, String prefix, List<String> tabs, int i)
    {
        view.openTools(tabs.get(i)).whenComplete((window, t) -> Platform.runLater(() ->
        {
            if (t != null)
            {
                System.out.println("vboxfx: tools failed: " + t);
                return;
            }
            pause(600, () ->
            {
                String file = tabs.get(i).toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
                write(window.getScene().snapshot(null), prefix + "-tools-" + file + ".png");
                if (i + 1 < tabs.size())
                    captureTools(view, prefix, tabs, i + 1);
                else
                    captureToolDialogs(window, prefix, 0);
            });
        }));
    }

    /** The Tools form dialogs; the NAT one with two mistakes, to show how problems are listed. Nothing is saved. */
    private static void captureToolDialogs(ToolsWindow window, String prefix, int i)
    {
        List<Supplier<Dialog<?>>> dialogs = List.of(
                () -> window.media().createDialog(),
                () -> window.media().selectedForCapture().map(m -> (Dialog<?>) window.media().copyDialog(m))
                            .orElse(null),
                () -> window.media().selectedForCapture().map(m -> (Dialog<?>) window.media().moveDialog(m))
                            .orElse(null),
                () -> window.networks().natDialog(new NatNetworkInfo("Lab", "10.9.8.5/24", "", true, true),
                                                  java.util.Set.of("Lab"), true),
                () -> natRulesDialog(window),
                () -> window.networks().hostOnlyDialog(new HostOnlyInfo("-", "vboxnet0", "192.168.56.1",
                                                                        "255.255.255.0", "Up", true,
                                                                        "192.168.56.100", "192.168.56.101",
                                                                        "192.168.56.254")));
        List<String> names = List.of("newdisk", "copydisk", "movedisk", "natnetwork", "natrules", "hostonly");
        if (i >= dialogs.size())
        {
            window.close();
            return;
        }
        Dialog<?> d = dialogs.get(i).get();
        if (d == null)
        {
            captureToolDialogs(window, prefix, i + 1); /* Nothing selected to copy or move. */
            return;
        }
        d.show();
        pause(700, () ->
        {
            write(d.getDialogPane().getScene().snapshot(null), prefix + "-tools-" + names.get(i) + ".png");
            d.close();
            captureToolDialogs(window, prefix, i + 1);
        });
    }

    /** A NAT network with IPv6 and rules, one without a guest IP, on its Port Forwarding tab. */
    private static Dialog<?> natRulesDialog(ToolsWindow window)
    {
        var rules = List.of(new MachineSettings.PortForward("ssh", "TCP", "", 2222, "10.0.2.15", 22),
                            new MachineSettings.PortForward("web", "TCP", "127.0.0.1", 8080, "", 80));
        Dialog<?> d = window.networks().natDialog(
                new NatNetworkInfo("Lab", "10.0.2.0/24", "10.0.2.1", true, true, true, "fd17:625c:f037:2::/64", true,
                                   rules, List.of(), List.of(new NatNetworkInfo.Loopback("127.0.0.1", 2))),
                java.util.Set.of(), false);
        d.getDialogPane().lookupAll(".tab-pane").stream().findFirst()
         .ifPresent(t -> ((javafx.scene.control.TabPane) t).getSelectionModel().select(1));
        return d;
    }

    /**
     * What Import would send for an untouched dialog must equal what Main
     * read, apart from the settings file, which VBoxClient recomputes. The
     * result converter is called directly, so nothing is imported.
     */
    private static void checkImportRoundTrip(ManagerView.PreparedImport p)
    {
        var ok = p.dialog().getDialogPane().getButtonTypes().stream()
                  .filter(b -> b.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.OK_DONE)
                  .findFirst().orElseThrow();
        var choice = p.dialog().getResultConverter().call(ok);
        var original = p.dialog().getDialogPane().getProperties().get(ImportDialog.ORIGINAL);
        System.out.println("vboxfx: import round trip "
                           + (choice.systems().equals(original) ? "unchanged" : "CHANGED:\n  " + original
                                                                                + "\n  " + choice.systems()));
    }

    /** Shows a dialog, writes it to path and closes it, so nothing it would do happens. */
    private static void captureDialog(Dialog<?> d, String path)
    {
        d.show();
        pause(700, () ->
        {
            write(d.getDialogPane().getScene().snapshot(null), path);
            d.close();
        });
    }

    private static void next(List<Step> steps, int i)
    {
        if (i >= steps.size())
            return;
        steps.get(i).action().run();
        pause(steps.get(i).pauseMs(), () -> next(steps, i + 1));
    }

    private static void pause(long ms, Runnable then)
    {
        PauseTransition p = new PauseTransition(Duration.millis(ms));
        p.setOnFinished(e -> then.run());
        p.play();
    }

    private static void write(WritableImage image, String path)
    {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                out.setRGB(x, y, reader.getArgb(x, y));
        try
        {
            ImageIO.write(out, "png", new File(path));
            System.out.println("snapshot written to " + path);
        }
        catch (Exception e)
        {
            System.err.println("snapshot failed: " + e);
        }
    }
}
