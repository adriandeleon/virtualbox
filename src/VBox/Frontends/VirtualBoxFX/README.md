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
- **Settings** (Phase 2): General (name, OS type, description), System
  (memory, CPUs, firmware, boot order, TPM, UTC clock), Display (controller,
  VRAM, monitors, 3D), Storage (add optical drives and existing hard disks,
  choose or eject images, remove devices), Audio, Network (four adapters:
  attachment, interface or network name, adapter type, MAC, cable), USB
  controller, Shared Folders. Choices and limits come from the machine's
  platform and the host (`IPlatformProperties`, `ISystemProperties`, `IHost`).
  Problems are listed in words at the bottom, by page, and block Save.
  Only the settings that changed are written, under one write lock; if
  VBoxSVC refuses any of them, none is kept (`discardSettings`). A machine
  that is running, saved or locked opens read-only, with the reason.
- **Tools** (Phase 3), a separate window from the toolbar or the Tools menu
  (Ctrl+D, Ctrl+H, Ctrl+T as in the Qt manager):
  - *Media*: hard disks, optical and floppy images, with snapshot
    differencing disks under their parent and the machines using each.
    Add an existing image, create a disk (VDI, VMDK or VHD by extension,
    dynamic or pre-allocated), grow a disk, release it from the machines
    using it now (snapshots keep theirs), remove it from the list or delete
    its file. Media are checked (`refreshState`) when listed, as the Qt GUI
    does; Main reports them inaccessible until then.
  - *Networks*: create, change and remove NAT networks (name, IPv4 prefix,
    DHCP); create, change (address, mask, DHCP server) and remove host-only
    interfaces.
  - *Extension Packs*: the installed packs and whether they are usable.
  Mistakes are listed in words before anything is sent. Results show in the
  window's status line and the Activity panel.
- **Clone, export, import** (Phase 4), with the Qt manager's shortcuts:
  - *Machine > Clone…* (Ctrl+O, also in the context menu): name, folder,
    full or linked clone, which snapshots to copy, MAC address policy, keep
    disk names or hardware UUIDs. A linked clone first takes a "Linked Base
    for A and B" snapshot of the source, as the Qt GUI does.
  - *File > Export Appliance…* (Ctrl+E): one or more machines to .ova or
    .ovf, OVF 0.9 / 1.0 / 2.0, MAC policy, manifest, ISO images.
  - *File > Import Appliance…* (Ctrl+I): the file is read as an Activity
    operation, then each machine's name, OS type, processors, memory,
    description and devices or disks to leave out can be changed; base
    folder, MAC policy and conversion to VDI apply to all. A license, if
    the appliance has one, must be accepted. Each machine's settings file
    follows its new name and the base folder.
- **Remove**: Remove Only, or Delete All Files (settings, logs, snapshots, hard
  disks, and ISO or floppy images inside the machine's own folder; images
  elsewhere are kept, as in the Qt GUI). Running machines cannot be removed.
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
                   NewVmSpec / MachineSettings / SettingsOptions / MediumInfo /
                   MediaList / NatNetworkInfo / HostOnlyInfo / ExtPackInfo /
                   CloneSpec / ExportSpec / ApplianceInfo / MacPolicy
                   are plain values for the UI.
org.vboxfx.model   VmItem / VmListModel / Operation: observable view-models (FX thread only)
                   GroupDefinitions: the Qt group layout format (unit-tested)
                   SettingsCheck: settings validation, in words (unit-tested)
                   ToolsCheck: disk, NAT and host-only validation (unit-tested)
                   ApplianceCheck: clone, export, import validation (unit-tested)
org.vboxfx.ui      ManagerView, MachineTree, DetailsPane, SnapshotsPane,
                   OperationsPane, NewVmDialog, SettingsDialog, ToolsWindow,
                   MediaPane, NetworksPane, CloneDialog, ExportDialog,
                   ImportDialog, DevCapture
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

Phase 2 (2026-12-17), same method:

| Check | Result |
|---|---|
| Read settings + options | ~100 ms |
| Change something on every page at once | Applied in 46 ms; read back equal on every page |
| Refused change (VRAM 99999) together with a rename | Refused with Main's text ("Invalid VRAM size … [2, 256] MB"); nothing kept, not even the rename |
| Eject an ISO, add a second DVD drive, then remove it | Correct; renaming moved the VM folder, as in the Qt GUI |
| USB controller and shared folder add / remove | Correct |
| Untouched dialog | Gives back exactly the settings it opened with, so Save writes nothing |
| Running machine | Opens read-only: "The machine is in use. Shut it down to change its settings." |
| Machine with the settings above | Boots (EFI, TPM 2.0) |
| `mvn test` | 9 tests pass (4 for SettingsCheck) |

Phase 3 (2026-12-17), same method:

| Check | Result |
|---|---|
| List all media (none registered) | 5 ms |
| Create 1 GB VDI / 8 MB pre-allocated VMDK | 22 ms / 108 ms |
| Grow to 2 GB / shrink | 3 ms / refused: "Shrinking is not yet supported" |
| Same file name again | Refused (`VERR_ALREADY_EXISTS`) |
| After a snapshot | Base shows "fxp3-Media (snapshot)", the differencing disk under it shows "fxp3-Media" |
| Remove a disk still in use | Refused: "… still attached to 1 virtual machines" |
| Release an ISO also used by a snapshot | Ejected, drive kept; the snapshot still lists it |
| Release a hard disk, then delete it | Detached; file gone and unregistered |
| Remove a floppy image | Unregistered; file kept |
| NAT network create / rename + new prefix + DHCP off | 9 ms; read back equal, gateway follows the prefix |
| NAT network with a name already in use | Refused by `VBoxClient` (Main accepts it, see below) |
| Create a host-only interface | Fails here: "failed to open /dev/vboxnetctl: Permission denied" (driverless build) |
| Extension packs | Lists the build's VBoxDTrace pack as usable |
| `mvn test` | 13 tests pass (4 for ToolsCheck) |

Main accepts a second NAT network with an existing name unless a running
machine uses the first one: `VirtualBox::i_registerNATNetwork` tests the
name's reference count, not whether the name exists. `VBoxClient` checks
the name itself.

Main also reports a resized disk's old size until `refreshState()`, so
`resizeMedium` calls it, as VBoxManage does before showing a medium.

Phase 4 (2026-12-17), same method:

| Check | Result |
|---|---|
| Full clone (1 GB disk) | 110 ms; same memory, CPUs, OS; own disk in its own folder; new MAC |
| Linked clone | 217 ms; "Linked Base for …" snapshot on the source; one differencing disk; MAC kept when asked |
| Clone to a name in use | Refused: "Machine settings file … already exists" |
| Export one machine to OVA 1.0 with manifest | 106 ms |
| Export two machines to OVF 2.0 with ISO images | Disks and ISOs written beside the .ovf |
| Export over an existing file | Refused (`VERR_ALREADY_EXISTS`); the dialog says so first |
| Read an OVA / a missing file | 114 ms / refused (`VERR_FILE_NOT_FOUND`) |
| Import, renamed, sound card left out | 104 ms; new name and folder, no audio |
| Import two machines renamed, 1 GB each, converted to VDI | Each in its own folder; VDI disks; ISOs back in the DVD drives |
| Untouched Import dialog | Gives back exactly what Main read |
| Import the same token twice | Refused: "The appliance is no longer open; read it again." |
| `mvn test` | 17 tests pass (4 for ApplianceCheck) |

The appliance reports memory in bytes. Main imports a machine with 0 MB if
given a small number (found by giving it MB), so the dialog works in MB,
converts, and refuses less than 4 MB.

Delete All Files now uses the Qt GUI's cleanup mode
(`DetachAllReturnHardDisksAndVMRemovable`): before Phase 4 it left behind
ISO images that an imported appliance had put in the machine's folder.

This dev build runs without the vboxdrv kernel driver, so a VM with a bridged
adapter does not start here ("Cannot attach to 'HostInterfaceNetworking-…'
in driverless mode"); internal networking uses the same driver. The dialog
still sets both correctly.

The Qt manager writes `GUI/LastItemSelected` on every selection change, not
only on exit. If it is open while machines are added or regrouped, its own
selection moves and is saved, and this app restores that on its next start.
That is expected, and it explains a "wrong" restored selection seen during
testing.

Not tested: clicking through the dialogs by hand (they were rendered, not
operated; Settings changes went through `VBoxClient` directly, not through
the dialog's controls); a Qt manager and this one changing the layout at the same time
(last writer wins, as between two Qt managers); macOS and Windows.

## Open questions

- Is the bridge safe to call from several threads? All calls stay on one thread.
- `finalize()`-based cleanup in the bridge will break once the JDK removes
  finalization; it needs `Cleaner` or explicit release before that.
- Windows needs the JMSCOM (Jacob) variant of the glue; untested.
- Settings not yet: creating disks or adding/removing storage controllers,
  serial ports, USB device filters, remote display, recording, disk
  encryption, CPU and acceleration details, changes while the VM runs
  (the Qt GUI allows some, such as shared folders and network attachment).
- Tools not yet: copying, moving or compacting disks, changing a disk's type
  (normal, immutable, …), NAT port forwarding and IPv6, host-only networks
  on macOS (`IHostOnlyNetwork`), installing extension packs (it needs
  administrator rights through a helper), cloud profiles.
- Host-only interface changes (create, edit, remove) are untested here: this
  build cannot load the vboxnetadp driver.
- Clone, export, import not yet: cloning from a chosen snapshot (only the
  current state), appliance metadata on export (product, vendor, version,
  license), editing controllers or disk paths on import, cloud
  import/export, signed appliances and their certificate.
- Not yet: drag and drop between groups, translations, packaging (jlink).
