# VirtualBoxFX

A JavaFX + AtlantaFX VM manager that talks to VBoxSVC through the in-tree
Java/XPCOM bridge. It replaces only the **manager**; starting a VM still
launches the existing Qt `VirtualBoxVM` window via
`IMachine::launchVMProcess(session, "gui", …)`, exactly like the Qt manager.

## What it does

- **Machine tree** with VM groups (`IMachine::groups`). Order, open/closed
  groups and the last selection are read from and saved to the same global
  extradata as the Qt manager (`GUI/GroupDefinitions*`, `GUI/LastItemSelected`),
  on exit like Qt does, so both managers agree. Entries it does not
  understand (cloud providers, …) are kept.
- **Details** of the selected machine or group, updated live from events.
- **Start** (Qt VM window), **Shut Down** (ACPI), **Save State**, **Power Off**.
- **Snapshots** tab: tree with Current State, **Take / Restore / Delete**.
- **New VM** dialog: name, folder, OS family/type (host architecture only),
  memory, CPUs, optional new VDI and installer ISO. Uses
  `IMachine::applyDefaults`, then attaches the disk and ISO on the OS type's
  recommended buses.
- **Remove**: Remove Only, or Delete All Files (settings, logs, snapshots, hard
  disks; ISO images are kept). Running machines cannot be removed.
- **Activity** panel: every operation with its progress; failures show their
  error text there instead of a modal dialog.
- Light/dark Primer theme; the choice is remembered (Java preferences).
- Menus (File, Machine, View, Help) in the window's title bar, using JavaFX's
  `StageStyle.EXTENDED` and `HeaderBar` (final API in JavaFX 27, no preview
  flag). The window's minimise/maximise/close buttons are drawn by JavaFX and
  follow the app theme. **View > Menus in Title Bar** switches to a normal
  title bar with the menus under it; the window is reopened in place, since a
  stage's style is fixed once shown. Machine menu items fire the toolbar
  buttons and share their enabled state.
- Icons: Material Design 2 (outlined) icons from Ikonli for actions, tabs,
  detail rows, snapshots and activity status; they follow the theme's colours.
  Machines show the Qt GUI's own guest OS images, with a state badge.

## Prerequisites

- A kmk build of this tree (Linux, `KBUILD_TYPE=debug` by default).
- The Java XPCOM bridge, which is off by default. Add to `LocalConfig.kmk`
  (local only, not committed):

  ```
  VBOX_WITH_JXPCOM := 1
  ```

  then build just that part:

  ```bash
  source env.sh && export KBUILD_TYPE=debug && kmk -C src/libs/xpcom18a4
  ```

  This produces `out/linux.amd64/debug/bin/libvboxjxpcom.so` and
  `out/linux.amd64/debug/bin/sdk/bindings/xpcom/java/vboxjxpcom.jar`.
  The bridge is compiled by kmk with the JDK that `Config.kmk` detects
  (here the system JDK 21 at `/usr/lib/jvm/default-java`).
- JDK 25 and Maven 3.9+ to build and run the app.

## Build, test, run

```bash
mvn -q test              # unit tests (group definitions format)
mvn -q compile exec:exec # run the manager
```

The app runs as the named module `org.vboxfx` on the module path, with
`vboxjxpcom` as an automatic module.

Options (Maven properties passed through to the app):

| Property | Default | Meaning |
|---|---|---|
| `vbox.bin` | `../../../../out/linux.amd64/debug/bin` | VirtualBox binaries + SDK jar |
| `vboxfx.theme` | *(empty: last choice)* | `light` or `dark` |
| `vboxfx.titleBarMenus` | *(empty: last choice, default `true`)* | menus in the title bar, or under a normal one |
| `vboxfx.trace` | `false` | print every Main event with a timestamp |
| `vboxfx.snapshot` | *(empty)* | development aid: write `<value>-main/-snapshots/-activity/-newvm.png`, open the Machine menu, switch the menu mode and back, then exit |
| `vboxfx.snapshotDelayMs` | `1500` | delay before the first of those captures |

Scene captures cannot show the title bar buttons or open menus. The capture
run prints `vboxfx: menu open` and `vboxfx: switched` and pauses at each, so
the real windows can be grabbed from outside, e.g. with
`import -window $(xdotool search --name '^VirtualBoxFX$')` (XWayland). It
does not use `javafx.scene.robot`, which on a Wayland desktop asks the user
for screen-sharing permission.

The `-activity` capture powers off the selected machine when it is not
running, which fails harmlessly and shows an error in the Activity panel.

Guest OS icons are not copied: Maven packages `../VirtualBox/images/os_*.png`
directly, and `src/main/resources/org/vboxfx/os/os-icons.properties` maps each
OS type id to its image. That map is generated from the Qt GUI's
`UIIconPool.cpp`; regenerate it when that file changes:

```bash
python3 scripts/gen-os-icons.py
```

Unknown types, and the one image `UIIconPool.cpp` names that the tree does not
have (`os_linux22.png`), fall back to `os_other.png`.

`vboxjxpcom.jar` is a `system`-scoped dependency pointing into `out/`, so a
`kmk` rebuild is picked up without a reinstall; Maven warns about the scope.

## Layout

```
org.vboxfx.api     VBoxClient: the only code that touches org.virtualbox_7_3.*
                   (versioned package: it changes with every API bump).
                   VmInfo / VmEvent / VmState / SnapshotInfo / OsTypeInfo /
                   NewVmSpec are plain values for the UI.
org.vboxfx.model   VmItem / VmListModel / Operation: observable view-models (FX thread only)
                   GroupDefinitions: the Qt group layout format (unit-tested)
org.vboxfx.ui      ManagerView, MachineTree, DetailsPane, SnapshotsPane,
                   OperationsPane, NewVmDialog, DevCapture
```

Threading: every Main call, including event polling, runs on one
`vbox-api` thread. Events come from a passive listener drained every 50 ms
(the Qt GUI's `UIMainEventListener` uses the same passive model on its own
thread). `IProgress` is followed by polling every 100 ms, so the API thread is
never blocked for a whole operation. Results reach the FX thread through
`Platform.runLater`; COM objects never leave the api package.

## Test results

Debian 13, dev build 7.2.97 r175268, JDK 25, JavaFX 27.0.1, AtlantaFX 3.0.0.

Phase 0 (2026-12-17):

| Check | Result |
|---|---|
| Bridge builds with JDK 21 / runs on JDK 25 | Yes |
| Connect / list VMs | ~50 ms / ~2 ms |
| Event latency (call → event in client) | 25–55 ms |
| Start headless / save / restore / power off | 0.4 s / 0.4 s / 0.8 s / 0.1 s |
| Start `gui` → Qt `VirtualBoxVM` window | Works |

Phase 1 (2026-12-17), driven through `VBoxClient` from a separate test program
while the app was checked with `vboxfx.snapshot` captures:

| Check | Result |
|---|---|
| Create VM with 2 GB VDI + ISO / without disk | 88 ms / 10 ms; ISO in the existing IDE DVD drive, disk on SATA 0 |
| Create with a duplicate name | Refused: "Machine settings file … already exists" |
| Take / restore / take (offline) | ~105 ms each; tree and Current State correct |
| Take snapshot while running | 208 ms, marked online |
| Remove while running | Refused: "… while it is locked" |
| Delete snapshot / Delete All Files | ~110 ms; VM folders gone, ISO kept |
| Qt group layout: Linux stored closed, last item inside it | Restored the selection, opened Linux, saved `go=Linux` + `Lab/Linux` on exit; unknown entries kept |
| Failure path | Error text and result code in the Activity panel |
| `mvn test` | 5 tests pass |

The Qt manager writes `GUI/LastItemSelected` on every selection change, not
only on exit. If it is open while machines are added or regrouped, its own
selection moves and is saved, and this app restores that on its next start.
That is expected, and it explains a "wrong" restored selection seen during
testing.

Not tested: clicking through the dialogs by hand (they were rendered, not
operated); a Qt manager and this one changing the layout at the same time
(last writer wins, as between two Qt managers); macOS and Windows.

## Open questions

- Is the bridge safe to call from several threads? All calls stay on one thread.
- `finalize()`-based cleanup in the bridge will break once the JDK removes
  finalization; it needs `Cleaner` or explicit release before that.
- Windows needs the JMSCOM (Jacob) variant of the glue; untested.
- Not yet: settings, media manager, network manager, import/export, drag and
  drop between groups, keyboard shortcuts, translations, packaging (jlink).
