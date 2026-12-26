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
- **Details** of the selected machine (Phase 17), as the Qt manager shows
  them, read again after every change:
  - Sections for General, System, Display, Storage, Audio, Network, Serial
    Ports, USB, Shared Folders and the Description. Usual values are left
    out, as Qt does. A disk is shown by its base image, in red if its file or
    that of an image below it is missing.
  - A click on a title folds the section, its gear opens Settings on that
    page, and the context menu shows and hides sections. This is kept in
    `GUI/Details/Elements`, which the Qt manager uses too; FX keeps the
    entries it does not know.
  - **Quick edits** (Phase 20): values that the machine's state lets you
    change are links, as in Qt. Name, OS type, memory, video memory, boot
    order and network open a small dialog; graphics, audio and USB
    controller, host audio driver, hard disk, disc and the window's settings
    a menu. A hard disk can be changed while the machine is off, a disc also
    while it runs. Only the value that was changed is written.
  - The *User Interface* section (how the machine's window opens and which
    bars it has) is hidden at first, as in Qt; the context menu shows it.
  - A **preview** of the first screen: live while the machine runs, dimmed
    while it is paused or saved. Its menu sets how often it is renewed
    (`GUI/Details/Elements/Preview/UpdateInterval`). Nothing is asked for
    while it cannot be seen: another tab, folded, or the window minimised.
  - Reading the details takes no lock on the machine. The preview of a
    running or paused one takes a shared lock for each picture.
- A **double click** or Enter on a machine starts it, or shows its window.
- **Start** (Qt VM window), **Shut Down** (ACPI), **Save State**, **Power Off**.
- **More machine actions** (Phase 16), in the Machine and context menus, with
  the Qt manager's rules for when each is possible:
  - *Start* becomes *Show* while the machine runs: it brings the VM window to
    the front. A machine started headless gets a separate window. Main only
    reports the window (`showConsoleWindow`); raising it is up to the caller
    and JavaFX cannot, so `WindowActivator` asks the window manager through
    libX11 (X11 and XWayland; elsewhere FX says that it could not).
  - *Start Headless* and *Start Detachable* (a window that can be closed
    while the machine goes on), also under the arrow of the toolbar's *Start*.
    A window opens on FX's own X display, as Qt does it, not on the one
    VBoxSVC was started on.
  - *Pause* / *Resume*, *Reset…* and *Discard Saved State…*; the last two
    ask first.
  - *Move…*: the machine's folder goes into another folder, with its
    settings, logs, snapshots and the disks in it that only it uses (Main's
    `basic` move). FX checks the target first: Main refuses a folder that
    is taken, but with "Rollback scenario: can't delete new destination
    folder".
  - *Show in File Manager*, and *File > Add Machine…* (Ctrl+A) for an
    existing `.vbox` file.
  - *Create Shortcut on Desktop* (Phase 29, Linux and other X11 hosts): a
    `.desktop` file in the desktop folder (`XDG_DESKTOP_DIR` from
    `user-dirs.dirs`, else `~/Desktop`) that starts the machine as Qt's does,
    `VirtualBoxVM --comment "name" --startvm "uuid"`, with quotes, `$`, `` ` ``,
    `\` and `%` escaped. A file of that name for another machine is kept, and
    the shortcut is named "name (2)" instead.
- **Snapshots** tab: tree with Current State, **Take / Restore / Delete /
  Clone** and the selected snapshot's details (Phase 14, below). Phase 29:
  the Qt *Snapshot Pane* shortcuts (Ctrl+Shift+T, D, R, C) work there.
- **New VM** dialog: name, folder, OS family/type (host architecture only),
  memory, CPUs, optional new VDI and installer ISO. Uses
  `IMachine::applyDefaults`, then attaches the disk and ISO on the OS type's
  recommended buses.
- **Unattended installation** (Phase 6, in the New VM dialog): a chosen ISO
  is read by VBoxSVC at once (`IUnattended::detectIsoOS`); the OS it holds
  becomes the OS type and the dialog says whether VirtualBox can install
  it. If it can, the right side is filled in: user name, password (asked
  twice), host name and domain, the edition on a Windows ISO, a product key
  for Windows, the Guest Additions and their ISO, and starting without a
  window. *Create and Install* creates the machine, then runs `prepare`,
  `constructMedia` and `reconfigureVM` and starts the machine, the order
  the Qt manager uses. The fields are checked as the Qt wizard checks them
  (user names by guest family, host name, domain, product key).
  - Phase 28, a *More options* tab with what only `VBoxManage unattended`
    offered: the full name, locale, country, time zone (VirtualBox's own
    list, with the place's names), a proxy, a command to run at the end,
    a minimal installation and no updates from the network. Left empty, each
    keeps Main's default, which the field shows: the user name, and this
    host's locale, country and time zone. Main sets most of them into the
    answer files without quoting, so quotes, `$`, `\` and line breaks are
    refused before it is asked. A Windows guest gets GMT for a zone Windows
    has no name for (136 of the 594, Asia/Kolkata and UTC among them); the
    dialog says so and, for 128 of them, names the same place's other name
    that Windows has (Asia/Calcutta).
  - Phase 29 adds the installer's language, for a Windows ISO with several
    (`IUnattended::language`, which only the Windows answer file uses), and
    kernel parameters for a Linux installer. Main's `extraInstallKernelParameters`
    replaces the installer's own, which it knows only after `prepare`, so FX
    prepares a first time to read them and adds what was typed before the
    trailing `--`. Characters that would break the boot menus are refused.
  - Following the installation (Phase 28): with the Guest Additions chosen,
    the Activity panel keeps an entry until they report from the new system
    (`IGuest::additionsRunLevel` Userland or Desktop), the one sign the host
    gets that the installation is done; it fails if the machine stops first,
    and gives up after four hours. Without the Guest Additions there is
    nothing to follow: the installer's own log is inside the guest.
- **Settings** (Phase 2): General (name, OS type, description, shared
  clipboard, drag and drop), System
  (memory, CPUs, firmware, boot order, TPM, UTC clock), Display (controller,
  VRAM, monitors, 3D), Storage (see Phase 8), Audio, Network (four adapters:
  attachment, interface or network name, adapter type, MAC, cable), USB
  controller, Shared Folders. Choices and limits come from the machine's
  platform and the host (`IPlatformProperties`, `ISystemProperties`, `IHost`).
  Problems are listed in words at the bottom, by page, and block Save.
  Only the settings that changed are written, under one write lock; if
  VBoxSVC refuses any of them, none is kept (`discardSettings`). A machine
  that is busy, stuck or locked by another client opens read-only, with
  the reason.
- **Tools** (Phase 3), a separate window from the toolbar or the Tools menu
  (Ctrl+D, Ctrl+H, Ctrl+T as in the Qt manager):
  - *Media*: hard disks, optical and floppy images, with snapshot
    differencing disks under their parent and the machines using each.
    Add an existing image, create a disk (VDI, VMDK or VHD by extension,
    dynamic or pre-allocated), grow a disk, release it from the machines
    using it now (snapshots keep theirs; a running machine gives up images
    and hot-pluggable disks too, Phase 34, which Qt's manager does not try),
    remove it from the list or delete
    its file. Media are checked (`refreshState`) when listed, as the Qt GUI
    does; Main reports them inaccessible until then. Phase 9 adds, as in
    the Qt Virtual Media Manager:
    - *Copy…*: a hard disk to a new VDI, VMDK or VHD (by extension),
      dynamic or pre-allocated; a snapshot image is copied with its
      parents merged into one base disk. Phase 26 adds, as Qt's copy
      wizard: *Split into files of up to 2 GB* (VMDK only, also when a
      disk is created), *Make the copy bigger* (Main's
      `resizeAndCloneTo`; the extra space is unpartitioned), and copies of
      optical and floppy images, byte for byte into a RAW image with a
      new UUID (`.iso` or `.cdr`; `.img`, `.ima`, `.dsk`, `.flp` or
      `.vfd`).
    - *Move…*: any image to a new folder or name; machines keep it.
    - *Compact…*: VDI and VHD disks (Main's only formats that compact)
      give zeroed blocks back to the host.
    - *Type* and *Description* in the details, with *Apply*: Normal,
      Immutable, Writethrough, Shareable, Multi-attach for disks
      (Writethrough or Read-only for floppies). Each type says what it
      does, and a type Main would refuse says why first: a differencing
      image, a disk used by several machines, Immutable or Multi-attach
      while attached, Writethrough or Shareable with snapshots, Shareable
      on a dynamic disk.
    - Phase 29: the Qt *Media Manager* shortcuts (Ctrl+Shift+A, C, O, M, R,
      L and F) work in this tab, not while a text field has the focus.
      Phase 31: F5 as well, Qt's second key for *Refresh*.
  - *Networks*: create, change and remove NAT networks (name, IPv4 prefix,
    DHCP); create, change (address, mask, DHCP server) and remove host-only
    interfaces. Phase 26 adds, as Qt's network manager: a NAT network's
    IPv6 (on or off, the /64 prefix, *Advertise the default IPv6 route*)
    on its *General* tab, and its port-forwarding rules, IPv4 and IPv6, on
    a *Port Forwarding* tab, with the same Add, Copy, Edit and Remove as a
    NAT adapter's rules. On a NAT network each rule needs the guest's
    address (in the network, for IPv4); the IPv6 prefix is checked as Main
    checks it (/64, unicast, its last 64 bits zero). An empty prefix is the
    one derived from the IPv4 prefix, shown as the field's hint (see Open
    questions). The list shows each network's IPv6 prefix and rule count.
    Phase 29 adds a *Loopback* tab: the host loopback addresses machines on
    the network reach at the network's address plus an offset
    (`addLocalMapping`, VBoxManage's `--loopback-4`; Qt has no page for
    them). Offsets 1 (the gateway) and 3 (the DNS proxy) and offsets outside
    the network are refused in words. A Main before fork PR #120 cannot remove a mapping (see
    Open questions); FX says which it kept.
    Phase 31: the Qt *Network Manager* shortcuts (Ctrl+Shift+C, R, P and F,
    and F5) work in this tab, on the NAT or the host-only section, whichever
    had the focus last; *Properties* opens the editor.
  - *Extension Packs*: the installed packs and whether they are usable (the
    whole reason, and a long description, show when the pointer rests on
    them). Phase 32 adds *Install…* (Ctrl+Shift+I) and *Uninstall…*
    (Ctrl+Shift+U), as Qt's Extension Pack Manager has them. Installing
    opens the `.vbox-extpack` file through Main first and refuses one Main
    cannot use, with Main's reason; then it asks, as Qt does, to install,
    upgrade, downgrade or reinstall, with both versions (compared as IPRT's
    `RTStrVersionCompare` does); then it shows the pack's license, which can
    be agreed to once read to its end. It shows the license's plain text
    version where the pack has one, else its HTML one as text (Qt shows the
    HTML). Main installs and removes packs through its helper program, which
    asks for administrator rights (pkexec, gksu or kdesudo) unless the
    VirtualBox is a build of the user's own.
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
  - *Appliance details* (Phase 24), as in the Qt GUI's appliance editors:
    - Export has a second tab, *Appliance details*: for each ticked machine
      its name in the appliance, product, product URL, vendor, vendor URL,
      version, description and license. Blank fields are left out, as Main
      writes no empty sections; two machines may not get the same name.
    - Import shows the signature: none, signed (trusted or expired) or
      unverified, with *Certificate…* for its fields. An unverified one is
      asked about first, as in Qt ("Unverifiable Certificate"); declined,
      nothing opens and the appliance is let go.
    - For each machine: its primary group (the existing groups offered,
      checked as Main checks a group), the product information (read only),
      the sound card and network adapter types, the IDE and SCSI controller
      types, and each disk's file and port. A file name without a folder
      goes in the machine's folder. Checked: the file needs an extension,
      must not exist and must not be another disk's too; the port must be
      one the controller has and not be taken.
    - An appliance VirtualBox exported carries the machine's own settings,
      and Main takes the controller types from them, not from the choices.
      FX reads the appliance's OVF descriptor to know which machines these
      are, and shows their controller types as text. A disk can change port
      but not controller (see Open questions).
- **Several machines** (Phase 18): Ctrl+click and Shift+click select several
  machines; a group stands for all machines in it and its subgroups.
  - *Start*, *Pause* / *Resume*, *Reset…*, *Shut Down*, *Save State*, *Power
    Off* and *Discard Saved State…* apply to every selected machine that can
    take them and leave the others alone, as in the Qt manager. Each machine
    is an operation of its own, so one that fails does not stop the rest.
  - FX asks before it resets, shuts down, powers off or discards several,
    and before it starts more than one. The question names the machines and
    says how many selected ones stay as they are. What can be done is
    checked again once it is answered. A single machine is asked about only
    for Reset and Discard, as before.
  - *Remove…* and *Move to Group* work for several machines, but not for a
    group row; *Export Appliance…* ticks all selected ones. Settings, clone,
    move, snapshots, recording and logs need a single machine.
  - *Details* shows a card for each machine: its state, memory and CPUs, and
    a small live preview. A click on the name selects that machine.
  - *Ctrl+A* adds a machine to the list, as in the Qt manager; it does not
    select all.
- **User interface** (Phase 20, *Settings > User Interface*): how the
  machine's own window looks. This is the Qt runtime window's extra data, so
  the Qt manager shows and changes the same:
  - The visual state it opens in: normal, full-screen, seamless or scaled.
  - The menu bar, its menus and what each of them shows.
  - The status bar, which indicators it has and in what order (drag them, or
    *Move Left* and *Move Right* in their context menu).
  - The mini toolbar of the full-screen and seamless modes, at the top or the
    bottom.
  - Phase 27, a *Behaviour* tab with the extra data the Qt runtime window
    reads but sets only from its View menu, or not at all:
    - The scale factor (`GUI/ScaleFactor`), 100% up to the limit of the
      Qt editor, in steps of 25. As in Qt, the first screen's factor also
      stands for screens the list leaves out; a list whose screens differ is
      replaced by one factor, and the tab says so first. *Preferences* has
      the global one, which a machine's own wins over.
    - Resizing the guest screen with the window (`GUI/AutoresizeGuest`),
      turning guest screens on and off as host screens are given to them in
      full-screen and seamless mode (`GUI/AutomountGuestScreens`), and
      scaling for speed (`GUI/Scaling/Optimization`, `Performance`).
    - Mouse capture (`GUI/MouseCapturePolicy`): on a click or with the host
      key, with the host key only, or never.
    - What closing the window does without asking (`GUI/DefaultCloseAction`)
      and which actions the close dialog offers
      (`GUI/RestrictedCloseActions`). Qt reads that list name by name; it
      has no `All`. FX checks what Qt would get wrong silently: with
      neither *Save the machine state* nor *Power off the machine* offered
      the dialog is empty and closing the window does nothing, and a
      default action the dialog does not offer is ignored. Each tab
      scrolls on its own.
    - Phase 29: a program to run on closing instead of the dialog
      (`GUI/CloseActionHook`; Qt starts it with the machine's UUID), with a
      note when this host has no such program, and what the window does on
      a guru meditation (`GUI/GuruMeditationHandler`: ask whether to power
      off, power off, or nothing). Qt reads both but offers neither.
      Where a global close hook is set, one machine cannot have none: Qt
      treats an empty value as unset, so FX says so instead of saving it.

  Only what changed is written, after the machine's settings. Names that FX
  does not know are kept. Where the global extra data says otherwise, the
  default is written out for the machine, or the global value would show.
- **VM activity** (Phase 19):
  - The *VM Activity* tab charts the last two minutes of the selected
    machine: CPU (guest and VMM), memory, network, disk and USB, each with
    its current value, average and total. Point at a chart to read the values
    at that moment. The machine is asked once a second, only while the tab
    can be seen. The charts stand still while it is paused and start anew
    when it is started again.
  - Memory needs the Guest Additions running in the guest, as in Qt. VM
    exits have a chart only with Qt's `GUI/VMActivityMonitorShowVMExits`.
  - *Save to File…* writes what the charts show as tab-separated text.
  - *Tools > VM Activity Overview…* shows the host's CPU, memory and root
    file system, and a sortable table of what every running machine uses. A
    double click opens that machine's tab. The *Columns* to show and *Show
    machines that are not running* are stored where the Qt manager keeps them.
- **Groups** (Phase 5): drag a machine, all selected ones (Phase 18) or a
  whole group to another group or to another place in the tree. Drop machines
  on the middle of another machine's row to put them in a new group with it,
  "New Group N" (Phase 18). Hold Ctrl when the drag starts to add a machine
  to a group and keep it where it was. *Machine > Move to Group* (also in the context menu)
  does the same from a menu, with *New Group…*. The new order is saved at
  once in the Qt layout keys; each machine's new groups are saved in the
  Activity panel. Running machines stay where they are, as in the Qt manager
  (Main refuses them). When a machine's first group changes, Main moves its
  folder too (for example into `…/Lab/`), as it does for the Qt manager.
- **Storage editing** (Phase 8, *Settings > Storage*): the controller tree
  with a details pane beside it.
  - *Add*: a controller of any type the machine's platform has (the menu
    turns off a bus once it has as many controllers as the chipset
    allows; names as in Qt: "AHCI", "AHCI 2", "NVMe"…), a hard disk (*New
    Disk…*: a dynamically allocated VDI in the machine folder, sized from
    the OS type's recommendation, made when you save; or *Existing
    Disk…*), an empty optical or floppy drive. *Remove* takes a device, or
    a controller with its devices; disk files are kept.
  - A controller: name, type (within its bus), port count (within Main's
    limits; adding a device past it raises it) and host I/O cache.
  - A device: its slot, picked from every free slot on any controller that
    takes it, so a device moves between ports and controllers; the disc
    or floppy image (*Choose…*, *Eject*); and its flags: *Solid-state
    drive*, *Live CD/DVD*, *Hot-pluggable* (only where the controller can
    hot-plug).
  - Checked as in Qt, plus Main's bus limits: names given and different,
    devices within the ports and of a type the bus takes, a disk chosen for
    every hard disk slot, no disk attached twice, new disk files free and
    named for their format.
  - Saved in the order Main needs: removed controllers go first, devices
    that moved are detached, renames go through a temporary name (so two
    controllers can swap names), then controllers are configured and added,
    new disks created, devices attached and their flags set. If Main
    refuses anything, the session's changes are discarded and the disks
    this save created are deleted.
  - *Bus* (Phase 22): a controller can move to another bus, as in Qt. The
    list has only the buses that take all its devices and can have one more
    controller. Devices keep their slot where it exists on the new bus and
    take the first free one otherwise; the type becomes the bus's first, and
    the ports grow to fit. On save the controller is removed and made anew.
  - *New Disk…* (Phase 22) also asks for the format, VDI, VMDK or VHD, and
    whether to pre-allocate the full size. The file name's extension follows
    the format; a VHD can be at most 2040 GB.
  - *Existing Disk…*, *Other Disk…* and a drive's *Choose…* (Phase 22) open a
    list of what VirtualBox knows, as Qt's medium selector does: the host's
    drives, then images with their size and format, searchable. Disks that
    another machine or a snapshot uses are left out, and so are disks already
    in this dialog. *Add File…* still takes any file.
  - *Bandwidth* (Phase 22): a hard disk can be put in a bandwidth group, and
    so can a network adapter (*Network*, *Bandwidth group*). *Groups…* lists
    the machine's groups of that kind, with their limit in MB/s and what uses
    them. Groups are added and removed only while the machine is off (Main's
    rule). Removing one takes its disks or adapters out of it. Limits can be
    changed in any state, and a running machine follows them at once. A disk
    group needs at least 1 MB/s; a network group's 0 means no limit. The Qt
    GUI has no editor for these; VBoxManage `bandwidthctl` does the same.
- **Settings of a running or saved machine** (Phase 10): the dialog opens
  with a note saying what can change, and enables only what Main changes
  in that state (`Machine::i_checkStateDependency` and the setters' own
  checks):
  - running or paused: the description, shared clipboard and drag and
    drop, each adapter's attachment, network and cable, the disc or floppy
    in a drive, Live CD/DVD, hot-pluggable disks and drives, recording (see
    Phase 15), audio input and output, and shared folders,
    which can also be *temporary* (shared only until the machine powers
    off, `IConsole::createSharedFolder`, as the Qt GUI's unticked *Make
    permanent*);
  - saved: the name, the description, each adapter's attachment, network
    and cable, Live CD/DVD, audio input and output.
  - Pages and parts that cannot change (System but the execution cap, Display's Screen tab, the
    USB controller, Serial Ports; Shared Folders with a saved state) say so and are greyed out. `SettingsCheck.
    lockedChanges` is the check behind the disabled controls.
  - A running machine is saved through a shared lock on its session, as
    the Qt GUI does, so each change reaches the running machine. If Main
    refuses any change, temporary folders and discs are put back and the
    rest is discarded. If the machine was started or stopped while the dialog was
    open, nothing is written and the Activity panel says why.
  - Main saves a running machine's settings the moment its execution cap,
    clipboard or drag-and-drop mode changes ("@todo why is this
    required?"), which commits every change made before it. So those three
    are set last. Should one be refused after another was taken, the rest
    is kept, as Main saved it, and the error says so.
- **USB filters, serial ports, remote display, recording** (Phase 11), as
  the Qt GUI's pages:
  - USB: *Device filters* under the controller, with an *Active* box,
    *Add* (*New Filter N*), *Add from Device* (a host device's IDs,
    names, serial number and port), *Edit…* (every field, and *Remote*:
    any, yes, no), move up and down (filters are tried in order), and
    *Remove*. They change in any state: Main applies them to a running
    machine at once. ID, revision and port fields are checked against
    Main's own parser (`USBFilter.cpp`), not the Qt GUI's pattern: one
    hexadecimal number up to FFFF, or expressions joined by `|`, in which
    numbers are decimal, `0x` hexadecimal or `0` octal. Qt's pattern lets
    `0-ff` and `1,2,3` through; Main refuses both, and a debug VBoxSVC
    stops on an assertion for `0-ff`.
  - Serial Ports (powered off only, as in Qt): a tab per port; COM1–COM4
    or a user-defined IRQ and I/O port; the mode (disconnected, host pipe,
    host device, raw file, TCP); *Connect to an existing pipe or socket*
    for a pipe or TCP; the path or address; and (Phase 23) the UART type
    (16450, 16550A, 16750). Checked as in Qt: IRQs and
    I/O ports differ, paths differ, and every connected port has one. Main
    refuses a mode that needs a path while the path is empty, so a new path
    is set before the mode and an emptied one after it.
  - Display is now three tabs. *Remote Display*: on or off, ports (lists
    and ranges), authentication, timeout, multiple connections; in any
    state (Main restarts a running machine's server). It says what
    serves it: an extension pack, the server installed with VirtualBox
    (Main's `Built-in-VBoxVRDP`), or none. *Recording*: on or off,
    video and/or audio, file, frame size, frame rate, video bitrate,
    screens. Main adds `-screenN.webm` to the file name, one
    file per screen; the tab says so. Phase 27 adds *Scaling*, how a
    screen of another size fits the frame (`videoScalingMode`: none, which
    crops or centres it, nearest neighbour, bilinear or bicubic). Main
    offers the three scaling modes only in debug builds
    (`ISystemProperties::supportedRecordingVSModes`), so release builds
    show the row only for a machine that already has one set.
- **Recording, hot-plugging and locked discs while a machine runs**
  (Phase 15):
  - *Machine > Start Recording* / *Stop Recording* (also in the context
    menu) records now, with the options in Settings. Whether the machine
    records at its next start does not change. VirtualBox overwrites the
    file of an earlier recording, so FX asks first. The menu asks Main
    each time it opens: the manager gets no event for recording.
  - *Enable recording* in Settings starts or stops it on saving and keeps
    it for the next start, as in the Qt GUI. While it is on, Main takes no
    other recording option from a running machine, so they are greyed.
  - Storage: add and remove disks (new or existing) and optical drives on
    SATA and USB controllers with a free port, as Main's
    `getStorageControllerHotplugCapable` allows; only hot-pluggable
    devices can go. Controllers, slots and the SSD flag stay fixed.
  - Hot-plugging and the start or stop of a recording come after everything
    else is saved, each saved by itself (`VBoxClient.liveSteps`): detaching
    a disk attached in the same session leaves Main believing that the
    machine uses it, so it could not be undone. If one fails the others
    are still done, and the error names it and says the rest was saved.
  - A disc the guest has locked (`VERR_PDM_MEDIA_LOCKED`): nothing is
    saved, and FX asks whether to force it, as the Qt GUI does. *Force*
    saves everything again with that drive forced.
- **Network: promiscuous mode and port forwarding** (Phase 12), as the
  Qt GUI's *Advanced* part of an adapter:
  - *Promiscuous mode* (Deny, Allow VMs, Allow All) for every attachment
    but NAT, Generic and Not attached, as in Qt; in any state.
  - *Port Forwarding…* (NAT only) opens the adapter's rules: name,
    protocol, host IP and port, guest IP and port, with *Add* (*Rule N*),
    *Copy*, *Edit…* and *Remove*. Problems show in that dialog as the
    rules are edited, and again in Settings, where they block Save. The
    checks are Qt's (`UIPortForwardingTable::validate`: ports 1–65535,
    IPs empty or literal IPv4 or IPv6, different names, no two rules on
    one protocol, host port and host IP) plus Main's refusal of a comma in
    a name. In any state: Main passes each rule to a running machine's NAT
    at once.
  - Changed and removed rules are removed first, then new and changed ones
    added, so a rule can take a name or host port another gives up in the
    same save. On a running machine, if Main refuses the save, the rule
    changes already made are undone through the NAT engine before
    `discardSettings`, so the running NAT is put back as well.
  - Rules belong to the adapter's NAT engine whatever it is attached to,
    and are kept when it is attached to something else, as Main and Qt
    keep them. Main returns them sorted by name.
  - A problem the machine already had when the dialog opened (say, a
    device twice in the boot order) does not block saving when the page it
    is on is locked: it cannot be put right there.
- **System: motherboard, processor and acceleration** (Phase 13), as the
  Qt GUI's three System tabs:
  - *Motherboard*: memory, boot order, chipset (PIIX3, ICH9), TPM,
    pointing device, firmware, I/O APIC, UTC clock, secure boot.
  - *Processor*: processors, execution cap (1–100%), PAE/NX, nested
    VT-x/AMD-V.
  - *Acceleration*: execution engine (Default, VT-x/AMD-V, the host's
    native API, …, as `ISystemProperties` lists them for the CPU
    architecture), paravirtualization, nested paging.
  - Choices come from the platform and the host (`getSupportedChipsetTypes`,
    `getSupportedPointingHIDTypes`, `getSupportedParavirtProviders`,
    `IHost::getProcessorFeature`). PAE/NX and nested VT-x are greyed out
    when the host cannot do them (unless the machine already has them on);
    PAE/NX, nested VT-x and nested paging are x86 only.
  - What Qt fixes silently on save is shown instead: more than one
    processor or the ICH9 chipset ticks *I/O APIC* and greys it out, nested
    VT-x does the same to *nested paging*, each with a tooltip saying why.
    A USB pointing device without a USB controller is a problem, as in
    Qt's validation. The execution cap carries Qt's notes (below 40%; below
    100% with more than one processor).
  - *Device extras* (Phase 23). The Qt GUI has only the first; the others
    are what VBoxManage `modifyvm` sets.
    - *Reset Keys to Default* beside *Enable Secure Boot* (on the Firmware row), as Qt's button:
      after a question like Qt's, the default keys (Oracle's platform key and
      Microsoft's signatures) are enrolled again on save.
    - *Keyboard*: PS/2 or USB, as `getSupportedKeyboardHIDTypes` lists
      them; a USB keyboard needs a USB controller, as a USB mouse does.
    - *CPU hot-plug* (Processor): *Processors* becomes the most the machine
      can have, and a box for each says whether it is attached (processor 0
      always is). Turning it on attaches all, as Main does. While the
      machine runs, only the boxes can change: processors are attached and
      detached after the save, one by one, and a detach the guest refuses
      (it needs the Guest Additions) is reported. Saved in the order Main
      allows: detach, then the count, then attach, then hot-plug off.
    - *Debug options* (Acceleration) for the Hyper-V interface's debugger.
      Checked as Main reads them when the machine starts, where an unknown
      key stops it: `key=value` separated by commas, spaces included, keys
      `enabled`, `address`, `port`, `vendor`, `vsinterface` and
      `hypercallinterface`.
  - Secure boot needs EFI firmware, and is kept as it was on any other.
    Turning it on works as in Qt: a machine without a UEFI variable store
    gets one (`INvramStore::initUefiVariableStore`), with Oracle's platform
    key and Microsoft's default signatures enrolled, then secure boot on.
    That happens last in the save, after everything Main may refuse; the
    store stays in memory until `saveSettings` writes the `.nvram` file.
    Secure boot is read through a session, as Qt reads it: the machine's own
    NVRAM store loads the file once and keeps it, so it does not see what a
    settings session saved since.
  - Everything changes only while the machine is powered off, except the
    execution cap, which a running machine takes at once
    (`Machine::setCPUExecutionCap`); the *Processor* tab says so and keeps
    the rest greyed. If Main refuses the rest of the save, the old cap is
    put back on the running machine.
- **Settings leftovers** (Phase 25), as the Qt GUI has them, with Main's
  own checks made first so that a mistake changes nothing:
  - *General > Disk Encryption*: encrypt every hard disk of the machine
    (AES-XTS256 or AES-XTS128), change the cipher or the password, or
    decrypt, as Qt's tab. A new password is typed twice; any change of an
    encrypted machine needs the current password (one per password id when
    the disks have several), and it is checked before any disk is touched.
    The password id is the machine's name, as in Qt. After the other
    settings are saved, each disk is rewritten in turn as one Activity
    operation ("Encrypting the disks of X"); if one fails, the message
    names the disks done already. Only while powered off. Main refuses a
    disk shared with another machine or whose snapshots branch; one line
    of snapshots is fine (every image in it is rewritten). FX always
    passes a cipher: the Qt GUI passes none when only the password
    changes, which Main refuses (see Open questions).
  - *Storage*: a host DVD drive has *Passthrough* (the guest may send it
    any command, to burn discs), as in Qt; only while powered off. It stays
    with the drive when the disc in it changes, as in Main.
  - *Network*: *Generic Driver* is always offered, with the driver
    (UDPTunnel, which VirtualBox always has, and those Main lists; any name
    may be typed) and *Driver settings*, one `name=value` per line, for
    example `dest=192.0.2.10`, `dport=10001`, `sport=10002` for UDPTunnel.
    A line without `=`, a name twice or an empty value is a problem. A
    setting taken away is erased in Main. The page scrolls when the
    adapter is too tall.
  - *USB filter*: *Hidden interfaces*, the filter's masked interfaces, a
    hexadecimal bitmask (empty for none); anything else is a problem and
    OK is greyed.
  - *Display > Remote Display*: *Server address* (empty for every host
    address), *Security* (TLS, RDP, or Negotiate; Main uses TLS when it is
    not set), *Send video as a compressed stream* and its *Video quality*
    (10–100 %), stored as VRDE properties as Qt and VBoxManage store them.
  - *Display > Recording*: *Audio quality* (Low 8 kHz mono, Medium
    22 kHz stereo, High 48 kHz stereo, Qt's three profiles) and *Stop
    after* N seconds or M MB (0: no limit), for every screen.
- **Snapshot details, clone from a snapshot** (Phase 14), as the Qt GUI's
  snapshot pane:
  - Below the tree, the selected snapshot's name and description can be
    changed (*Apply*, *Reset*), in any machine state: a session is held
    meanwhile, a shared one while it runs, as in Qt. An empty name is
    refused, as in Qt, and a UUID, which Main refuses ("A machine cannot
    have a UUID as its name"). What is being typed stays when the tree is
    reread after an event.
  - When it was taken, and the screen saved with a snapshot taken while
    running (`readSavedScreenshotToArray` on the snapshot's machine).
  - Its settings beside the machine's current ones: by default only those
    that differ, marked, with the current value as a tooltip; *Show all
    settings* lists them all (general, system, display, each storage slot,
    audio, enabled adapters, USB, shared folders). Qt marks the
    differences the same way. A disk is named by its base image, so it
    reads the same in the snapshot and now though each uses a differencing
    image of its own.
  - *Clone…* clones the selected snapshot (or the current state, as
    *Machine > Clone…*): full or linked, and, when the snapshot has
    snapshots after it, *This snapshot and the snapshots after it*
    (`MachineAndChildStates`), the choices Qt's wizard offers from a
    snapshot. A linked clone is made from that snapshot, with no "Linked
    Base" snapshot taken.
  - *Restore*, with changes since the last snapshot, offers to take a
    snapshot of the current state first (unticked, as in Qt); ticked, the
    Take Snapshot dialog comes next, then the restore.
  - *Take…* suggests "Snapshot N", one past the highest such number, as Qt
    does (it counted snapshots before, which could repeat a name).
- **Search and group actions** (Phase 7): a search field above the tree
  (Ctrl+F; Esc clears it, Enter goes to the first match) shows only the
  machines whose name, OS type, state or group contains every word typed,
  with the groups that lead to them; "debian running" finds running Debian
  machines. The *Group* menu, and the context menu of a group row, have
  *Rename Group…* (F2), *Ungroup* (its machines and subgroups move up to
  where it was) and *Sort* (subgroups, then machines, by name; for a
  machine row, its group). As in the Qt manager, Rename and Ungroup need
  every machine in the group to be powered off, and Sort changes only the
  stored order. While searching, dragging and these actions are off, and
  the layout that is saved is the whole tree's, not the filtered one.
- **Preferences** (Phase 5, *File > Preferences…*, Ctrl+G): default machine
  folder, remote display authentication library, update checks (how often,
  which releases), proxy, and, for the Qt VM windows of running machines,
  language, maximum guest screen size, scale factor, raising the window under
  the mouse, the host screen saver and keyboard capture. Settings live where
  the Qt manager keeps them (system properties, the host update agent, global
  extradata), so both managers show the same; only what changed is written.
  - *Input* (Phase 21): the host key combination, up to three keys. They are
    picked from a menu, not pressed as in Qt, because JavaFX does not tell the
    left Ctrl, Alt or Shift from the right one.
  - *Shortcuts* (Phase 21): the keyboard shortcuts of machine windows and of
    the Qt manager, in a table that can be searched. Click the field and press
    the keys. Changed ones are bold; keys used twice in the same window are
    red and stop *Save*, as in Qt. Only what differs from Qt's defaults is
    stored.
  - This manager's menus and log windows use the same manager shortcuts and
    follow a change at once. Its own F5 (*Refresh*) and F2 (*Rename Group*)
    give way to a shortcut with those keys. Keys that can be typed, such as a
    plain letter, are refused: they would run while you search.
  - *Display* also has the font size of VirtualBox's own windows (40 to 200 %)
    and their colour theme (Phase 21). As in Qt, the theme can only be chosen
    on Windows; on Linux and macOS those windows follow the desktop.
- **Logs** (Phase 5, *Machine > Show Log…*, Ctrl+L): VBox.log, its older
  copies and VBoxHardening.log, read through Main, with line numbers; find
  (Enter / Shift+Enter, F3) with a match count, only matching lines, copy
  (Ctrl+C), reload, save a copy. Up to 64 MB of a log is shown.
  - *Filter* (Phase 21) shows only the lines with any, or all, of some terms.
    A term is a word or a regular expression, and capitals do not matter; one
    that is not a valid expression is looked for as plain text. Qt's
    suggestions (`NAT`, `PGM` and so on) are in a menu. Find then looks in the
    lines that are left.
  - *Bookmarks* (Phase 21): click a line's number, or Ctrl+B; F2 and Shift+F2
    go through them, the menu lists them. They last until the manager exits
    and go away when the file becomes another run's log.
  - *Help > VBoxSVC Log…* (Phase 21) shows VBoxSVC.log and its older copies
    from the VirtualBox home folder in the same kind of window.
  - Phase 28: *Show Log* with several machines selected opens one window with
    a list to switch between them, as the Qt manager's Logs tool does; each
    keeps its own bookmarks. *View* wraps lines, hides the line numbers and
    sets the font size (6 to 44 pt; also Ctrl+plus, Ctrl+minus and Ctrl+0)
    for every log window, kept where the Qt log viewer keeps them
    (`GUI/LogViewerOptions`), so either reads the other's choice. The font is
    the one Qt stored when it is installed, else the system's monospace.
    Phase 29: *View > Font* chooses the family among this host's fixed-width
    fonts (measured, as JavaFX does not say which are); a family Qt stored
    that this host lacks is shown and kept. Phase 33: *View > Font Style*
    offers the styles that family has, by its own names (*Oblique* in one,
    *Italic* in another), as Qt stores them.
  - *Help > Installation Logs…* (Phase 28) shows what VirtualBox's Linux
    installer and its kernel module setup wrote in /var/log
    (`vbox-setup.log` and its older copies, `vbox-install.log`).
- *Help > Check for Updates…* (Phase 29, Qt's *Update* shortcut) asks Main's
  update agent (`IHost::updateHost`, `checkFor`) and says whether a newer
  version is out, with a link to its download page. It runs in the Activity
  panel; a failure (no network) shows there.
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
  Every window has VirtualBox's own icon (Phase 31, from
  `src/VBox/Artwork/OSE`, as the Linux installer ships it).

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
mvn -q test              # unit tests (formats and checks)
mvn -q compile exec:exec # run the manager
mvn -q package           # target/VirtualBoxFX, a folder that runs on its own
```

The app runs as the named module `org.vboxfx` on the module path, with
`vboxjxpcom` as an automatic module.

### The package (Phase 30)

`mvn package` makes `target/VirtualBoxFX` (about 75 MB), which can be copied
anywhere and needs neither Maven nor a JDK:

```
bin/VirtualBoxFX   the launcher (src/main/dist/bin)
lib/               virtualboxfx.jar, the app
runtime/           a Java runtime made by jlink: the JDK modules the app uses,
                   JavaFX with its native libraries, AtlantaFX and Ikonli
```

The Java XPCOM bridge is not in it: `vboxjxpcom.jar` and `libvboxjxpcom.so`
have to come from the VirtualBox whose VBoxSVC the manager talks to, built with
`VBOX_WITH_JXPCOM := 1` (VirtualBox's own packages do not build it). The
launcher takes them from the first of `--vbox-home DIR`, `$VBOXFX_VBOX_HOME`,
the build output the package was made from (`vbox.bin`), `/usr/lib/virtualbox`
and `/opt/VirtualBox` that has them, and says so when none has.

```bash
target/VirtualBoxFX/bin/VirtualBoxFX --vbox-home ~/src/vbox/out/linux.amd64/debug/bin -Dvboxfx.theme=dark
```

Other arguments are files to open (Phase 33), one after another once
VirtualBox answers, as the Qt manager does: a machine's `.vbox` (or `.xml`) is
started, or shown when it runs, and added when it is not in the list; `.ova`
and `.ovf` open the Import dialog; `.vbox-extpack` opens *Extension Packs* and
asks to install; `.iso` opens New VM with the installer filled in. Unlike Qt,
which passes over them in silence, a missing file or another kind is reported,
and several appliances are all offered. Files dropped anywhere on the
manager's window are opened the same way (Phase 34), except that other kinds
are passed over, as in Qt.

```bash
target/VirtualBoxFX/bin/VirtualBoxFX --vbox-home ~/src/vbox/out/linux.amd64/debug/bin ~/Downloads/server.ova
```

Arguments starting with `-D` or `-X` go to Java, so the properties below work
as `-Dvboxfx.theme=dark` and so on; `$VBOXFX_JAVA_OPTIONS` adds more Java
options. The launcher can be linked to from elsewhere (`~/bin`). The runtime
has only English locale data (`jdk.localedata` is left out), which is what the
manager shows. Linux only, as the launcher is a shell script and the bridge
here is XPCOM.

`--install-desktop-entry` (Phase 31) puts VirtualBoxFX in the desktop's
application menu for this user: it writes
`$XDG_DATA_HOME/applications/virtualboxfx.desktop` (by default under
`~/.local/share`), which starts this launcher, with `--vbox-home` when one is
given, and shows VirtualBox's icon (`share/icons/virtualboxfx.svg` in the
package). `--remove-desktop-entry` takes it away. Neither replaces nor
removes a file of that name that VirtualBoxFX did not write. A package in a
folder with `%` in its path is refused: GLib looks for the program before it
reads `%%`, so GNOME could not start it.

With `--file-types` as well (Phase 33), the entry also opens machines,
appliances and extension packs from the file manager. That is a switch of its
own because a user's entry comes before the system's: with it, VirtualBoxFX
becomes the program a double click uses for these files, instead of an
installed VirtualBox (until another is chosen under *Open With*). Installing
the entry again without `--file-types` gives them back. The types of
`.vbox` and `.vbox-extpack` files come from an installed VirtualBox's MIME
package; without one, file managers do not know them.

```bash
target/VirtualBoxFX/bin/VirtualBoxFX --vbox-home ~/src/vbox/out/linux.amd64/debug/bin --install-desktop-entry
```

Options (Maven properties passed through to the app):

| Property | Default | Meaning |
|---|---|---|
| `vbox.bin` | `../../../../out/linux.amd64/debug/bin` | VirtualBox binaries + SDK jar |
| `vboxfx.theme` | *(empty: last choice)* | `light` or `dark` |
| `vboxfx.titleBarMenus` | *(empty: last choice, default `true`)* | menus in the title bar, or under a normal one |
| `vboxfx.trace` | `false` | print every Main event with a timestamp |
| `vboxfx.snapshot` | *(empty)* | development aid: write `<value>-*.png` captures of the main window, the dialogs (nothing is saved), Tools, Preferences and the selected machine's log, open the Machine menu, switch the menu mode and back, then exit |
| `vboxfx.snapshotDelayMs` | `1500` | delay before the first of those captures |
| `vboxfx.snapshotOva` | *(empty)* | also render the Import dialog for this appliance (nothing is imported) |
| `vboxfx.snapshotDrop` | *(empty)* | `NAME=GROUP`: also move machine NAME into GROUP as a drop would. **This changes the machine**: for test machines only |
| `vboxfx.snapshotIso` | *(empty)* | also render the New VM dialog with this installer ISO (nothing is created) |
| `vboxfx.snapshotStorage` | *(empty)* | `MACHINE\|op;op;…`: opens that machine's Settings on Storage, runs each op through the page's own code (`add:TYPE`, `rename:OLD=NEW`, `type:`, `ports:`, `cache:`, `remove:`, `newdisk:CTRL=GB[,FORMAT][,fixed]`, `dvd:CTRL`, `attach:CTRL=FILE`, `mount:DEV=FILE`, `move:DEV=DEV`, `flag:DEV=ssd\|live\|hotplug`, `bus:CTRL=BUS`, `bw:GROUP=Disk\|Network/MB`, `bwlimit:GROUP=MB`, `bwdel:GROUP`, `bwdisk:DEV=GROUP`, `bwnic:SLOT=GROUP`, `select:`; a device is `CTRL@PORT.DEVICE`), captures `-storage-N.png`, then saves and prints what Main reports. **Changes the machine and may create disks**: for test machines only |
| `vboxfx.snapshotGroups` | *(empty)* | `op;op;…`, each run through the manager's own code and captured as `-groups-N.png`: `search:TEXT`, `sort:/PATH`, `rename:/PATH=NAME`, `ungroup:/PATH`. **All but search change machines or the stored layout**: for test machines only |
| `vboxfx.snapshotPick` | *(empty)* | select the snapshot of this NAME in the Snapshots tab: capture its details as `-snapshot-details.png` and the Clone dialog from it as `-snapshot-clone.png` (nothing is cloned) |
| `vboxfx.snapshotActions` | *(empty)* | `MACHINE\|op;op;…`: only presses these machine actions, captures `-action-N.png` after each (questions are captured and answered with yes), then exits: `start`, `show`, `headless`, `detachable`, `pause`, `resume`, `reset`, `save`, `discard`, `poweroff`, `folder`, `move:FOLDER`, `add:FILE`, `menu` and `menubar` (the context and Machine menus), `edit:KIND` (a quick edit as from its link, e.g. `edit:MEMORY`, `edit:DRIVE/CONTROLLER/PORT/DEVICE`, `edit:NETWORK/SLOT`), `tab:N`, `wait:MS`, `activity` and `overview` (print what the VM Activity tab and the overview show). **Starts, stops and moves the machine**: for test machines only |
| `vboxfx.snapshotInstall` | *(empty)* | with `vboxfx.snapshotIso`: press *Create and Install* for a machine of this NAME, started headless. **This creates and starts a machine**: for testing only |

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
                   ExtPackFileInfo /
                   CloneSpec / ExportSpec / ApplianceInfo / MacPolicy /
                   RecordingState / MediumLockedException /
                   MachineDetails / ScreenImage / VmActivity / HostActivity /
                   WindowSettings / MediumChoice /
                   GlobalPreferences / LogFile / LogText / IsoInfo /
                   UnattendedSpec / UpdateCheck
                   are plain values for the UI.
                   VmStatistics: reads the counters of IMachineDebugger (unit-tested)
                   OvfDescriptor: which systems of an appliance VirtualBox exported (unit-tested)
                   AlgorithmNames: certificate algorithm names, by OID (unit-tested)
                   NvramFile: whether secure boot is on, from a machine's NVRAM file (unit-tested)
org.vboxfx.model   VmItem / VmListModel / Operation: observable view-models (FX thread only)
                   GroupDefinitions: the Qt group layout format (unit-tested)
                   SettingsCheck: settings validation, in words (unit-tested)
                   ToolsCheck: disk, NAT and host-only validation (unit-tested)
                   ApplianceCheck: clone, export, import validation (unit-tested)
                   PreferencesCheck: the Qt preference formats and checks (unit-tested)
                   GroupMoves: new group lists for a drop; Main's group name rules (unit-tested)
                   LogSearch: log lines and find (unit-tested)
                   LogFilter / LogBookmarks: the log window's filter and marks (unit-tested)
                   HostKey: the host key combination, on each host (unit-tested)
                   Shortcuts: the Qt GUI's actions (shortcuts.txt) and stored keys (unit-tested)
                   QtKeys: Qt key sequences to and from JavaFX (unit-tested)
                   UnattendedCheck: the Qt wizard's unattended checks, and Main's for
                   the further options (unit-tested; timezones.txt is IPRT's table)
                   InstallProgress: following an unattended installation (unit-tested)
                   LogViewerOptions: the Qt log viewer's GUI/LogViewerOptions (unit-tested)
                   MachineFilter: the tree's search (unit-tested)
                   FileKind: what to do with a file given to the manager (unit-tested)
                   MachineAction: what can be done in which state, and the questions (unit-tested)
                   StorageCheck: the Storage page's checks, slot and controller names (unit-tested)
                   FolderCommand: how to open the host's file manager (unit-tested)
                   DetailsLayout: the Qt format of the shown and folded sections (unit-tested)
                   DetailsSummary: the lines of the Details sections (unit-tested)
                   QuickEdit: one value to change from Details, when and to what (unit-tested)
                   ActivityMetric / ActivityHistory: what is charted, rates and scales (unit-tested)
                   ActivityColumn: the overview's columns and Qt's names for them (unit-tested)
                   SettingLabels: names of Main's values, for Settings and Details
                   DesktopShortcut: the desktop folder and the .desktop file (unit-tested)
                   VersionCompare: IPRT's RTStrVersionCompare (unit-tested)
                   ExtPackChoice: install, upgrade, downgrade or reinstall (unit-tested)
                   LicenseText: an HTML license as plain text (unit-tested)
org.vboxfx.ui      ManagerView, MachineTree, DetailsPane, SelectionPane, ScreenPreview, SnapshotsPane,
                   OperationsPane, NewVmDialog, SettingsDialog, ToolsWindow,
                   WindowPage, QuickEditor,
                   MediaPane, NetworksPane, ExtPacksPane, CloneDialog, ExportDialog,
                   ImportDialog, PreferencesDialog, HostKeyField, ShortcutsEditor, LogViewer,
                   LoopbackEditor, PaneKeys,
                   ActivityPane, ActivityChart, ActivityOverviewPane,
                   WindowActivator, DevCapture
```

Threading: every Main call, including event polling, runs on one
`vbox-api` thread. Events come from a passive listener drained every 50 ms
(the Qt GUI's `UIMainEventListener` uses the same passive model on its own
thread). `IProgress` is followed by polling every 100 ms, so the API thread is
never blocked for a whole operation. Results reach the FX thread through
`Platform.runLater`; COM objects never leave the api package.

## Test results

Fork `main` merged in (2026-12-22, up to PR #122), checked against a debug
build of `main` as of PR #120, in a sandbox of its own without vboxdrv; then
again with the Java bridge of PR #121 in it and `--finalization=disabled`,
with the same results:

| Check | Result |
|---|---|
| `mvn package` against that build's Java bridge | 189 tests pass |
| A NAT network's two loopback mappings removed one by one (PR #120) | Both gone, no complaint |
| A recording's 8000 Hz, 16 bits, 1 channel, read after VBoxSVC restarts (PR #118) | Kept; the build before the merge reads 0 bits. Settings shows *Low (8 kHz mono)* |
| The bindings' own `IMachine.setGroups(List)` (PR #22), and FX's workaround | Both set the groups |
| A USB filter with vendor `0-ff` (PR #61) | Refused; the debug VBoxSVC goes on |
| `vboxfx.snapshot` on the package | All 44 captures, no errors |

Not tested: the fixes that need a running machine (PR #79's recordings, PR
#82's saved states, the 3D graphics of PRs #116 and #122).

Phase 34 (2026-12-25), in a sandbox with its own VBoxSVC and a debug build of
this branch (as of PR #123); the running machine on the vboxdrv of the same
build:

| Check | Result |
|---|---|
| Details for an EFI machine with keys enrolled, one with an empty variable store, one that has none yet, one with a BIOS | *Secure Boot: Enabled* for the first only, as a session reads it |
| Secure boot saved off, on, off, on, read after each | Details follows each time; the machine's own `INvramStore` would keep the first value |
| Files dragged from another program onto the window: a `.txt`; an `.iso` with a `.txt`; the same while New VM is open | Not accepted; New VM with the ISO recognised, the `.txt` passed over; not accepted |
| A machine dragged onto another in the list | Grouped, as before |
| Running machine: release a disk on a hot-pluggable SATA port, an ISO, a disk on a port that is not | Detached; ejected; refused ("does not support hot-plugging"), running and paused. Powered off, that one is detached too |
| `mvn package` | 193 tests pass (4 new) |

Not tested: a file manager as the source of the drag (a small JavaFX program
stood in for it), Wayland, a guest OS that uses the released disk, a real NVRAM
file in the tar format (which a TPM needs; a handmade one is in the unit tests).

Phase 33 (2026-12-22), in the Phase 29 sandbox (its own VBoxSVC, debug build,
no vboxdrv), on the package:

| Check | Result |
|---|---|
| The launcher with a stub in Java's place: files between `-D`, `-X` and `--vbox-home`, names with spaces, `$`, `"`, `\` and backticks, an empty one | Java's options come before the module, the files after it, each as given |
| `--foo`; `--file-types` alone | Refused with the usage; refused (exit 2 for both) |
| `--install-desktop-entry` with and without `--file-types` | `desktop-file-validate` passes; only with it do the entry's `MimeType` and `%F` appear and `gio mime` name VirtualBoxFX as the default; `gio launch` passes two files on; removing the entry gives the default back to the installed VirtualBox |
| Started with a missing file, a `.txt`, a `.vbox` not in the list, an `.ova`, a `.vbox-extpack` and an `.iso` | Two errors, then the machine added and selected, the Import dialog, *Extension Packs* with the install question and license, New VM with the ISO recognised. The errors did not wait for each other at first; fixed, and checked with the first two files and the machine |
| The same `.vbox`, now in the list, by a path through a symbolic link | Recognised and started (it stops without the driver, as it must here; the Activity pane has Main's reason) |
| Log *View > Font Style*, DejaVu Sans Mono | Book, Oblique, Bold, Bold Oblique; each shown at once and stored by that name, Book as `noFontStyleName` |
| `Liberation Mono,Italic,9` stored before the start | Shown in italic; the menu has that family's Regular, Italic, Bold, Bold Italic |
| `mvn package` | 189 tests pass (2 new) |

Not tested: showing a running machine by its file (nothing runs without the
driver), a double click in a file manager (`gio launch` stood in for it), and
the Qt log window with a style stored here.

Phase 32 (2026-12-21), in the Phase 29 sandbox (its own VBoxSVC, debug build,
no vboxdrv), on the package, with handmade test packs: "VBoxFX Test" 7.3.0
r100 and 7.3.1 r200 (a plain text and an HTML license, a main module that is
not a real one), 7.3.2 with only an HTML license, and a file that is not a
pack. They were installed into the build's `bin/ExtensionPacks`, which held
only the DTrace pack before and after.

| Check | Result |
|---|---|
| Ctrl+Shift+I in the tab | The file chooser |
| The file that is not a pack | "cannot be installed" with Main's reason (`VERR_TAR_UNEXPECTED_EOS`); nothing changes |
| A pack with `_` in its name, one whose tar holds a file the manifest lacks | Refused with Main's reasons ("Invalid name", "Manifest mismatch") |
| 7.3.0 | *Install* question with version and description; the license, *I Agree* off until it is read to its end; installed into `ExtensionPacks/VBoxFX_Test`; the list shows it as not usable, with Main's reason in a tooltip, and the status line Main's error about the module |
| 7.3.1 over it | *Upgrade*, both versions; installed, the list shows 7.3.1 r200 |
| 7.3.0, then 7.3.1 again | *Downgrade* and *Reinstall* questions, both versions shown; Cancel leaves 7.3.1 |
| 7.3.2 (HTML license only) | The license as text (heading, paragraphs, bullets, `&amp;` decoded); it fits, so *I Agree* is on at once; *I Disagree* installs nothing |
| Ctrl+Shift+U, the pack selected | The Remove question; removed, the folder is gone |
| Escape in the NAT editor with its Name field focused and edited (Phase 31's open question) | Closes it without saving. The Phase 31 test desktop had not given the new dialog the keyboard focus, so it was not a bug |
| `mvn package` | 187 tests pass (3 new) |

Not tested: a real pack (Oracle's, or one whose module loads), the
administrator prompt of an installed VirtualBox (this build's helper belongs
to its user, so Main does not ask), a pack in use by a running machine.

Phase 31 (2026-12-21), in the Phase 29 sandbox (its own VBoxSVC, debug build,
no vboxdrv), on the package:

| Check | Result |
|---|---|
| Networks tab, a NAT network selected, Ctrl+Shift+P | Its editor opens |
| A NAT network added with VBoxManage, then F5 | It is listed |
| The host-only section focused (it has no networks), Ctrl+Shift+P | Nothing opens: the keys follow that section, whose Edit is off |
| The added NAT network selected, Ctrl+Shift+R | The Remove question for it; removed |
| Media tab: a disk added with VBoxManage, no key, then F5 | Not listed, then listed |
| The windows' icon (`_NET_WM_ICON`) | VirtualBox's icon, 128 px, on the manager, the Tools window and the NAT editor |
| `--install-desktop-entry` from a folder with spaces, `$`, `"`, `\` and backticks in its path, with `--vbox-home` | `desktop-file-validate` passes; `gio launch` of the entry gives the launcher that exact path and the arguments (a stub in the launcher's place printed them) |
| The same from a folder with `%` | Refused (exit 1) |
| A `virtualboxfx.desktop` that VirtualBoxFX did not write | Kept by both install and remove (exit 1) |
| `--remove-desktop-entry` twice | Removed, then "There is no …" (exit 0) |
| `mvn package` | 184 tests pass (1 new) |

Not tested: the entry in a desktop's application menu (the test desktop is
headless and refuses screenshots), the *Create* key on the host-only section
(it would make a host interface), desktops other than GNOME.

Phase 30 (2026-12-21), in the Phase 29 sandbox (its own VBoxSVC, debug build,
no vboxdrv):

| Check | Result |
|---|---|
| `mvn package` | `target/VirtualBoxFX`, about 75 MB (jlink with `zip-6`); the whole build with the tests takes seconds |
| The launcher with no bridge (`VBOXFX_VBOX_HOME=/nonexistent`), an unknown argument, `--help` | The message naming `VBOX_WITH_JXPCOM` (exit 1), the usage (exit 2), the usage (exit 0) |
| The package as built | Starts on its own runtime; JavaFX's libraries load from `runtime/lib`, not `~/.openjfx` |
| The package copied elsewhere, started through a symlink, with `--vbox-home` and `-D` values with spaces and quotes | The arguments reach Java as given; dark theme |
| The bridge with `Cleaner`: 3 rounds of 100 guest OS type lists (228 objects), a GC after each, finalization off | 684 native releases (`finalizeProxy`, counted in gdb); the old bridge: none |
| The same, finalization on | 228 releases for one round with either bridge; none twice |
| The app on the new bridge, finalization off, 40 s of selecting machines and tabs, two GCs | 66 releases; no exception; the app keeps running |
| `kmk` of `vboxjxpcom.jar` in a worktree of fork `main` | Builds; the 5 compiler warnings are the ones the old code has |
| `mvn test` | 183 tests pass |

Not tested: the package on another Linux, a VirtualBox installed in
`/usr/lib/virtualbox` with the bridge (none here has it), and the bridge built
with Java 8 or older (it then keeps `finalize()`).

Phase 29 (2026-12-21), in a new driverless sandbox (its own VBoxSVC, debug
build, no network) with the Phase 28 ISO that Main takes for a Debian 13
netinst. Driven through `VBoxClient` from a separate test program, which read
back the `.vbox` files and the menus Main wrote; then in the app with real
mouse and keyboard input, with a made-up desktop folder:

| Check | Result |
|---|---|
| NAT network with 127.0.0.1=2 and 127.0.1.1=4; then 127.0.1.1 at 5 and 127.0.0.53 at 6 added | Read back as saved |
| Removing 127.0.0.1 | "VirtualBox kept the loopback mapping 127.0.0.1: Main cannot remove a mapping yet."; still there (Main's bug, see Open questions) |
| A mapping at offset 300 on a /24 | "Main refused the loopback mapping …" (the dialog refuses it before, in words) |
| Unattended with kernel parameters `nomodeset console=ttyS0` | `isolinux-txt.cfg`: Main's own parameters, then `nomodeset console=ttyS0 --`; without them the same menu as before |
| Close hook `/bin/true`, guru *Power off* | `GUI/CloseActionHook` and `GUI/GuruMeditationHandler=PowerOff` in the `.vbox` |
| With a global close hook, the machine's cleared | Refused in words; with the global one gone, cleared |
| Guru *Default* over a global `Ignore` | Written out as `Default` |
| Check for updates (no network) | Fails in the Activity panel: `VERR_HTTP_HOST_NOT_FOUND` |
| Desktop shortcut for `Fx 29 "q" $x` | `desktop-file-validate` passes; the shell reads `Exec` back as the exact arguments |
| In the app: *Create Shortcut on Desktop* | `Fx29.desktop`, executable, in the made-up desktop folder |
| In the app: Ctrl+Shift+T on the snapshot tree; Ctrl+Shift+A in *Media* | *Take Snapshot*; *Add Hard Disks* (both cancelled) |
| In the app: NAT network *Loopback* tab, a mapping at offset 3 | "offset 3 is the network's DNS address; use 2 or 4 and up."; *Save* greyed (cancelled) |
| In the app: *Behaviour*, a hook that does not exist | "There is no program vm-close-hook on this host; …" (cancelled) |
| In the app: New VM, Debian ISO, *More options* | *Language* greyed (one language), *Kernel parameters* on; `quiet; reboot` refused, `nomodeset` accepted (cancelled) |
| In the app: log *View > Font*, DejaVu Sans Mono | Shown at once; stored as `DejaVu Sans Mono,noFontStyleName,9` |
| `mvn test` | 183 tests pass (8 new) |

Not tested: a NAT network's mappings from a running guest, a Windows ISO's
languages, the update check's answer from Oracle's server (it was not
contacted), the close hook and guru handler in the Qt runtime window (this
sandbox runs no machines), and the shortcut on a desktop.

Phase 28 (2026-12-21), in a new driverless sandbox (its own VBoxSVC, debug
build) with an ISO made there that Main takes for a Debian 13 netinst (a
`.disk/info` line, isolinux and grub menus; it installs nothing). Machines
were created and prepared but never started. Driven through `VBoxClient`
from a separate test program, which read the answer files Main wrote; then
in the app with real mouse and keyboard input on made-up `VBox.log` files,
and with `vboxfx.snapshot` (dark):

| Check | Result |
|---|---|
| Log options written: 14 pt, wrapped, no numbers | `Monospace,noFontStyleName,14,WrapLines,showLineNumbersDisabled`, as Qt writes it; read back |
| This host's installation logs | `vbox-setup.log` and `.1` to `.4` (no `vbox-install.log` here); readable |
| Every further option: Ada Lovelace, de_DE, DE, Europe/Berlin, a proxy, `touch /target/root/fx done`, minimal, no updates | Preseed: `time/zone string Europe/Berlin`, `locale string de_DE`, `user-fullname string Ada Lovelace`, `pkgsel/include string openssh-server`, `use_mirror boolean false`; post-install script: the proxy, and `log_command touch /target/root/fx done` |
| Nothing set | The host's zone (America/Mexico_City), the user name as full name, no proxy line, no command |
| Additions run level of a machine that is off | Empty |
| In the app: two machines, *Show Log* | One window, *2 Machines — Logs*; the list switches to the second machine's log |
| The stored options at 14 pt, wrapped | Long lines wrap at the window's edge; short lines one row high |
| *View*: numbers on, wrapping off, size down to 11 | Shown at once; stored as `Monospace,noFontStyleName,11`; still so after a restart |
| *Help > Installation Logs…* | This host's `/var/log/vbox-setup.log` |
| New VM with the ISO, *More options* | Host defaults as prompts; `de-DE` refused in words; valid answers enable *Create and Install* (not pressed) |
| The same with the OS family Windows and Asia/Kolkata | "Windows has no time zone for Asia/Kolkata; it would get GMT. Choose Asia/Calcutta (the same place)." |
| Dark | Wrapped lines, numbers and the toolbar readable; nothing cut off |
| `mvn test` | 175 tests pass (15 new) |

Not tested: following a real installation (no machine was started: this
sandbox has no vboxdrv, and the Additions only report from a running guest),
a Windows ISO's answer files, `vbox-install.log` (this host has none), and
the Qt log viewer reading what was stored here.

Phase 27 (2026-12-21), on a machine made by VBoxManage in a new driverless
sandbox (its own VBoxSVC, debug build), with the global extra data
`GUI/ScaleFactor=1.5` and `GUI/DefaultCloseAction=PowerOff`. Driven through
`VBoxClient` from a separate test program, then in the app with real mouse
and keyboard input and `vboxfx.snapshotSettings` (light and dark). The
results were read back with `VBoxManage getextradata` and from the `.vbox`
file:

| Check | Result |
|---|---|
| A machine with no extra data of its own | 150% and Power off, from the global extra data; the rest Qt's defaults |
| Scaling modes offered | None, nearest neighbour, bilinear, bicubic (a debug Main) |
| One save: 200%, no resizing, screens turned on and off, fast scaling, host key only, ask on closing, Detach and restoring the snapshot hidden; recording bilinear | `2`, `false`, `true`, `Performance`, `HostComboOnly`, `Ask` (the global would say Power off), `Detach,PowerOffRestoringSnapshot`; `videoScalingMode="2"` in the `.vbox` |
| Back to the defaults, Save State on closing; bicubic | The keys removed; `SaveState`; bicubic |
| VBoxSVC restarted | Still bicubic, Save State and 200% |
| Scaling back to none | No `videoScalingMode` in the `.vbox` |
| Neither Save State nor Power off offered, and the default hidden | Two problems; *Save* greyed |
| In the app: Save State hidden, then Power off | The problem lines one by one; *Save* greyed; both gone when ticked again |
| In the app: mouse capture *Never*, saved | `GUI/MouseCapturePolicy=Disabled` |
| Light and dark | Notes wrap; each tab scrolls to its end |
| `mvn test` | 160 tests pass (6 new) |

Not tested: the Qt runtime window with these values (this sandbox runs no
machines), recording with a scaling mode, a release build (where only
*None* is offered), Windows and macOS hosts.

Phase 26 (2026-12-21), in the same driverless sandbox as Phase 21, on disks
and images made there (a 3000 MB VDI, a 3 MB file added as an ISO, a 1.44 MB
floppy image). Driven through `VBoxClient` from a separate test program, then
in the app with real mouse and keyboard input and `vboxfx.snapshotSettings`
(light and dark). The results were read back from the files and with
`VBoxManage natnetwork list`:

| Check | Result |
|---|---|
| New 5 GB VMDK, split | `sp.vmdk` and three 2 GB parts |
| The VDI copied to a split VMDK | Two parts, the same size |
| Copies made bigger: VDI and VMDK (split) to 4 and 5 GB, VHD pre-allocated to 4 GB | The new sizes; the VHD fixed |
| ISO and floppy image copied | Registered as RAW with new UUIDs; the files equal byte for byte |
| A copy onto an existing file | Refused before Main is asked |
| NAT network with IPv6, a prefix, the default route, two IPv4 rules (one name with a `:`) and an IPv6 rule | Read back as saved |
| One rule changed, one dropped, one added; IPv6 and the route off | Read back; the prefix kept |
| A rule taking over the name and host port another gives up | Saved (removals go first) |
| A new network on 10.0.9.0/24 with IPv6 and no prefix | fd17:625c:f037:9::/64 |
| Prefix fe80::/64 | Main refuses ("not unicast"); the old prefix kept. The dialog says so first |
| Renamed with its rules; removed | Rules kept; gone |
| In the app: d.vdi to a split VMDK made 6 GB | "Copying d.vdi to gui.vmdk: done"; four parts |
| In the app: an ISO to `x.vdi`, then to `gui.iso` | "must end in .iso or .cdr" and Copy greyed; then copied, equal byte for byte |
| In the app: NAT network Lab on 10.0.7.0/24 with IPv6, a rule to 10.0.2.15, then fixed to 10.0.7.15, and an IPv6 rule | The problem line first; then created as typed (`VBoxManage`: prefix fd17:625c:f037:7::/64, both rules); the list shows the prefix and 2 rules |
| Edit: the IPv4 rule removed | Only the IPv6 rule left |
| A NAT adapter's rules dialog (now shared with NAT networks) | Unchanged; an IPv6 rule shows in full |
| Light and dark | Nothing cut off; the dialog as wide as its rules |
| `mvn test` | 154 tests pass (5 new) |

Not tested: changes to a NAT network that a running machine uses (Main
refuses the addresses and IPv6 then and takes the rules at once; this
sandbox runs no machines), traffic through the rules, a copy of a disk in
use by a running machine, a real DVD (only a file of random bytes), Windows
and macOS hosts.

Phase 25 (2026-12-21), on three machines made by VBoxManage (128 MB each, the
interpreter engine, in the same driverless sandbox as Phase 21): Enc with a
SATA disk, an IDE DVD drive, OHCI and two adapters; Snap with snapshots that
branch; Line with one line of two snapshots. Driven through `VBoxClient` from
a separate test program, then in the app with real mouse and keyboard input
and `vboxfx.snapshotSettings` (light and dark). The results were read back
with `VBoxManage showvminfo` and `showmediuminfo`:

| Check | Result |
|---|---|
| Defaults read | Not encrypted; TLS, no address, no video channel, quality 75; Medium audio, no limits |
| One save: adapter 2 Generic UDPTunnel with three settings, a filter with hidden interfaces 0x6, RDP security on 127.0.0.1 with video at 60 %, High audio, 120 s and 50 MB, passthrough on the DVD drive | All read back as saved; `nic2="Generic"`, `vrdeproperty[Security/Method]="RDP"` and the others |
| One generic setting changed, one taken away | Read back without it |
| NAT again; passthrough off | NAT, the generic settings kept as Main keeps them; passthrough off |
| A new disk in the same save as encryption on (AES-XTS128) | Both disks encrypted, id "Enc"; progress to 100 % |
| No current password; a wrong one | The dialog's check, and the API's: nothing changed |
| Snapshots that branch | Refused before any disk is touched |
| One line of snapshots | Encrypted (base and differencing images), then decrypted |
| The password alone, then the cipher alone (AES-XTS256) | Each read back; the old password no longer works |
| Decrypted | `Encryption: disabled`; still a VDI |
| In the app: encrypted Enc, box unticked, current password, Save | The Activity panel: "Saving the settings of Enc", then "Decrypting the disks of Enc", done; the disk decrypted |
| *Hidden interfaces* `zz` | The problem line and OK greyed; the dialog grows to show it |
| Generic adapter in the dialog | Driver, settings in the box; the page scrolls |
| Light and dark | Nothing cut off |
| `mvn test` | 149 tests pass (5 new) |

Not tested: a real host DVD drive (this host has none, so the *Passthrough*
box was not seen; the API sets it on a drive with no disc), traffic through
UDPTunnel or VDE, the remote display server running with the new properties
(no extension pack), a recording with the new limits, a machine started from
encrypted disks, Windows and macOS hosts.

Phase 24 (2026-12-21), on two machines made by VBoxManage (128 MB each, the
interpreter engine, in the same driverless sandbox as Phase 21): Web with a
SATA disk, a DVD drive and HDA audio; Db in the group /Servers with an IDE and
a SCSI disk and two adapters. Driven through `VBoxClient` from a separate test
program, then in the app with real mouse and keyboard input and
`vboxfx.snapshotOva` (light and dark). The results were read back with
`VBoxManage showvminfo`, the OVF descriptor and the `.vbox` files:

| Check | Result |
|---|---|
| Export of both, Web with a new name, product, URLs, vendor, version, an edited description and a two-line license | The OVF has Web's id "Web Server", a product section for Web only, the license with its line break and the new description; the machines themselves unchanged |
| Two machines given the same name | A problem; Export is off |
| The appliance read back | The product information, the license, unsigned, IDE 2 / SATA 30 / SCSI 16 ports, the groups |
| Import: group /Imported/Test, SB16, Am79C973, Web's disk to a .vmdk elsewhere at SATA port 3, Db's SCSI disk at port 5 | All as chosen in `showvminfo`; `<AudioAdapter controller="SB16">` in the settings file |
| SCSI port 16 | A problem ("this controller has ports 0 to 15 only."); Main also refuses ("Illegal channel"); nothing imported |
| *Convert disks to VDI* | The .vdi where the dialog said |
| Controller types ICH6 and BusLogic, appliance exported by VirtualBox | Main keeps PIIX4 and LsiLogic; the dialog shows them as text, with a note |
| The same appliance without VirtualBox's settings (edited by hand), ICH6 and BusLogic | Imported as ICH6 and BusLogic; the dialog offers the choices |
| Signed with a self-signed test certificate (`signova --no-pkcs7`) | "Unverified self-signed signature by VirtualBoxFX Tests"; the question first, with the certificate; declined, nothing opens; continued, the dialog, then imported in the app with the license accepted |
| *Certificate…* | Issuer, subject, validity (to the minute, UTC), serial, CA, algorithms by name, version |
| An unsigned appliance | "The appliance is not signed." |
| The Import dialog opened and read back unchanged | `import round trip unchanged` |
| Export dialog, first opening | The machine list at full height (it was squeezed to a sliver before) |
| Light and dark | Nothing cut off |
| `mvn test` | 144 tests pass (8 new) |

Not tested: certificates from a CA (trusted or expired), a PKCS#7 signature
(`signova` cannot make one in this build), appliances from other tools than
VirtualBox (only one edited by hand), Windows and macOS hosts.

Phase 23 (2026-12-20), on two machines made by VBoxManage (64 MB each, the
interpreter engine, in the same driverless sandbox as Phase 21): one powered
off, with EFI, secure boot and Hyper-V; one with CPU hot-plug (processors 0
and 1 of 4 attached), running. Driven through `VBoxClient` from a separate test
program, then in the app with real mouse and keyboard input and
`vboxfx.snapshotSettings` (light and dark). The results were read back with
`VBoxManage showvminfo`, `modifynvram listvars` and the `.vbox` files:

| Check | Result |
|---|---|
| Keyboard, UART type and debug options read | PS/2, 16550A, empty; the lists offer PS/2, USB, PS/2 and USB, and the three UARTs |
| A USB keyboard without a USB controller | A problem; with OHCI none. Saved: `hidkeyboard="usbkbd"`, UART 16750, `paravirtdebug="enabled=1,port=50000"`, read back equal |
| Hot-plug on with 0 and 2 of 4; then 2 processors (0, 1); 6 (0, 1, 5); off with 3; on with 0 and 3 of 4; off | Each read back as saved, in the order Main allows |
| Processor 0 detached | A problem; Main also refuses ("It is not possible to detach CPU 0"); nothing changed |
| The machine started with `enabled=1,port=50000` | Runs, with the Hyper-V debug device |
| The machine started with `enabled=1, port=50000` (by VBoxManage) | Main refuses to start it: "Unrecognized Hyper-V debug option ' port'"; the dialog reports the space and greys out Save |
| `db` deleted from the store, then *Reset Keys to Default*, confirmed, saved | A question like Qt's; the button reads *Keys Reset on Save*; after the save `db` is back and secure boot is on. Also by the test program |
| The reset on a saved machine | Refused by the dialog's check |
| Running: processor 2 ticked and saved | Attached at once; in the settings file |
| Running: processor 3 unticked (no guest to release it) | The Activity panel: "Processor 3 could not be detached: Hot-Remove was aborted because the CPU may still be used by the guest. The other changes were saved." |
| Running: a new processor count, or a USB keyboard | Refused by the dialog's check; Main refuses the keyboard ("not mutable"), and nothing changes |
| Hot-plug turned off and on in the dialog | The boxes go and come back as the machine has them |
| Settings opened and saved without a change | `settings round trip unchanged`; the settings file unchanged byte for byte |
| Light and dark | Nothing cut off |
| `mvn test` | 136 tests pass (3 new) |

Not tested: a guest that uses hot-plugged processors or releases one (this
needs a Linux guest with the Guest Additions), a Hyper-V debugger connecting,
a guest booting with the reset keys, Windows and macOS hosts.

Phase 22 (2026-12-20), on three machines made by VBoxManage (64 MB each): one
with an IDE and a SATA controller, one with a disk in a disk group and an
adapter in a network group, and one with a disk another machine cannot use,
plus two free disks and an ISO VirtualBox knows. Same sandbox as Phase 21, the
app driven with real mouse and keyboard input and by
`vboxfx.snapshotStorage`. The results were read back with `VBoxManage
showvminfo`, `showmediuminfo`, `bandwidthctl` and the `.vbox` files:

| Check | Result |
|---|---|
| IDE with a disk and a drive moved to SCSI | An LsiLogic controller with 16 ports, the disk on port 0 and the drive on port 1 |
| The bus list | Without SCSI once the machine has one SCSI controller; with IDE once none is left |
| SATA with two disks moved to PCIe, and by script to VirtioSCSI | NVMe or virtio-scsi with both disks; *Optical* is off on NVMe |
| *New Disk…*: VMDK, 1 GB, pre-allocated; by script a VHD | A fixed VMDK (`-flat.vmdk` of 1 GiB); a dynamic VHD; the file name follows the format |
| *Existing Disk…* | Lists the two free disks with their size, not the one another machine uses nor this machine's own; the chosen one is attached |
| A drive's *Choose…* | Lists the ISO; it is mounted on save |
| Disk and network groups: added, a duplicate name, assigned, saved | Stored with their limits (5 and 2 MiB/s); the disk and the adapter are in them; a duplicate is refused |
| A network group of 0 MB/s | Stored as no limit |
| A group in use removed | Gone from Main; its disk is in no group |
| Running: the group choice, *Groups…*, a limit raised from 20 to 40 MB/s | The choice and Add are off; Main has 40 MiB/s while it runs |
| Settings opened and saved without a change | `settings round trip unchanged` |
| Light | Nothing cut off |
| `mvn test` | 133 tests pass (8 new) |

Not tested: whether a running machine's disks really slow to the new limit (its
log shows only the limit it started with), a host's own drives in the list
(the sandbox has none), the dark theme, Windows and macOS hosts.

Phase 21 (2026-12-20), on two machines made by VBoxManage (64 MB each), one
run three times and one never started. Same sandbox as Phase 20, the app driven
with real mouse and keyboard input. The stored values were read back with
`VBoxManage getextradata global`, the filter's counts compared with `grep`:

| Check | Result |
|---|---|
| Host key: none, two and three keys, *Default* | Stored as `0`, `65507,65513`, `65507,65508,65513` and `65508`; a fourth key cannot be added |
| Shortcuts of both windows: new keys, *None*, *Restore Defaults* | Stored in Qt's format, only what differs (`Pause=None,Reset=Z`); nothing left after restoring |
| The same key twice; a plain letter in the manager | Both red, named below, Save is off; refused with the reason |
| Preferences saved without a change | Nothing written |
| Manager shortcuts changed here or with VBoxManage | The menus show and use them at once; *Refresh* gives up F5 when another action has it; a stored plain letter is ignored |
| Font size | Stored; the colour theme is off on this host, as in Qt |
| Log filter: any or all terms, a suggestion, an invalid expression, find within it | Same counts as `grep`; the expression is taken as text |
| Bookmarks: by click, Ctrl+B, F2, Shift+F2, the menu, all removed | Work; those the filter hides are marked in the menu |
| Reload; a reload after another run | Bookmarks stay; they go when the file is a new one |
| A 60 MB log with 783,870 lines | Read in 2.8 s, filtered in 0.7 s; its saved copy is identical |
| Help > VBoxSVC Log… | The log and its older copies |
| Escape in a log window | Closes a menu, clears the find field, then closes the window |
| Light, dark | Nothing cut off |
| `mvn test` | 125 tests pass (12 new) |

Not tested: whether the Qt windows follow the host key, shortcuts and font size
written here, the colour theme (it applies on Windows only), keyboard layouts
other than US, Windows and macOS hosts.

Phase 20 (2026-12-20), on two machines made by VBoxManage (64 MB each), one
kept off and one started, saved and resumed. Same sandbox as Phase 19, so
without `/dev/vboxdrv`, the app driven with real mouse and keyboard input. The
results were read back with `VBoxManage showvminfo` and `getextradata`:

| Check | Result |
|---|---|
| Off: each value of the quick edits but the OS type and audio controller | Changed in VirtualBox and in Details |
| OS type, audio controller | Their editors open; closed without a change |
| Boot order with a device twice; the name of another machine | Said in the dialog; Save is off |
| Memory of 2 MB, or no number | Red, Save is off; Enter only corrects it |
| Running | Disc and network are links and change in the running machine; name, OS type, memory, hard disk, audio and USB controller are not links |
| Saved | Name, audio driver and network are links, discs are not (Main refuses); another driver, then resumed: runs |
| Memory changed here while VBoxManage changed the CPUs | Both changes kept |
| Extra data changed with VBoxManage | Shown in Details at once |
| Status bar off in the global extra data, on for the machine | `true` is written for the machine |
| Settings page: a menu and an item hidden, an indicator hidden, another dragged to the front | Stored in Qt's format; an item hidden before stays hidden |
| Keyboard | The changed value keeps the focus; Enter and Space open its editor, Escape closes it |
| Light, dark, a window 800 pixels wide | Nothing cut off |
| `mvn test` | 113 tests pass (17 new) |

Not tested: whether the Qt runtime window follows the settings written here,
a host's own optical or floppy drive, choosing a disc by its file, *Move Left*
and *Move Right*, Windows and macOS hosts.

Phase 19 (2026-12-20), on three machines made by VBoxManage (64 MB each): one
that reads and writes its disk all the time, one that boots from the network
and then keeps changing the screen, and one with a small boot program that
reports to the host as the Guest Additions do, its memory going up and down.
Same sandbox and headless GNOME session as Phase 18, the app driven with real
mouse input and by `vboxfx.snapshotActions`:

| Check | Result |
|---|---|
| Disk, network and memory | Charted: the disk loop's rate, a spike for each network boot and the totals twice as high after the second, the reported memory |
| Reading, as seen by VirtualBox | No events from it |
| Time, debug build, on a busy host | 17 to 41 ms for a machine, 7 ms for the host |
| Pause, then resume | The charts stand still and are dimmed; they go on |
| Power off, then start | A hint; the charts start anew, memory included |
| No Guest Additions; several machines selected | A hint in place of the memory chart; a hint to select one |
| Pointing at a chart | The values at that moment |
| Save to File | 22 rows with 11 columns, as charted; the status line names the file |
| A narrow pane | The charts go below their values |
| Overview: sorting, hiding a column, showing all, a paused machine | Sorted; stored under Qt's names; listed, with dashes |
| Double click in the overview | That machine's VM Activity tab |
| `GUI/VMActivityMonitorShowVMExits` set with VBoxManage | The VM exits chart appears at once |
| `mvn test` | 96 tests pass (11 new) |

Not tested: a guest with the real Guest Additions, USB traffic, the guest's
own CPU share (these machines run with the interpreter, which counts as VMM),
many machines at once, Windows and macOS hosts, and whether the Qt manager
follows the columns stored here.

Phase 18 (2026-12-19), on seven machines made by VBoxManage (64 MB, a boot
floppy that keeps changing the screen; one with a broken settings file), in
the same sandbox and headless GNOME session as Phase 17, with real mouse and
keyboard input. States, groups and the stored layout were read back from Main:

| Check | Result |
|---|---|
| Group of three: Start Headless, cancelled, then confirmed | Nothing; then all three run |
| One machine that cannot start (its floppy locked by another) | Its error in the Activity panel; the others are not held up |
| One running and one off: Start | Starts the one that is off, without a question |
| One paused and one running: Pause, then Resume | Both paused; both running |
| Save State and Discard for a group with one machine off | That one is left alone, and the question to discard says so |
| Reset and Power Off with a saved machine selected, too | Only the running one |
| Shut Down | Asks, names both machines (cancelled: this guest has no ACPI) |
| Cards | State and picture of each, light and dark; 9 pictures of 3 machines in 3 s |
| F5, then a machine started with VBoxManage | Selection kept, the new state shown; before, the tree could keep showing old states after F5 |
| A machine dropped on another, three on one, two on one in a group | "New Group 1", "New Group 2", "/Lab/New Group 1", the target first, selected; stored in Qt's format |
| Drop between two rows, and just above itself | In that place; no change |
| Plain drag, and with Ctrl | Moves; copies. Before, every drag of a machine copied it on Linux |
| A selection with a running machine | Cannot be dragged; *Move to Group* is off |
| *Move to Group*, *New Group…* for two machines | Both move |
| Remove Only and Delete All Files for two | Settings files kept; folders gone, floppy images elsewhere kept |
| What was selected is gone | The row in its place is selected, a closed group stays closed |
| Remove for a group row; Ctrl+A; export of a group | Off; opens Add Machine; its machines are ticked |
| `mvn test` | 85 tests pass (5 new) |

Not tested: Shut Down with a guest that has ACPI, more than three running
machines at once, dragging on Windows and macOS, and whether the Qt manager
itself shows the layout stored here.

Phase 17 (2026-12-19), on three machines made by VBoxManage, with their own
VBoxSVC: one that boots a 512-byte program which keeps changing the screen,
one with many settings and a snapshot, and one with a broken settings file.
They ran with the interpreter engine in driverless mode, in a sandbox without
`/dev/vboxdrv`. The calls were tested through `VBoxClient`; the app was driven
with real mouse and keyboard input in a separate headless GNOME 48 session
(XWayland):

| Check | Result |
|---|---|
| Details of the machine with many settings | As set with VBoxManage; no lock and no event from reading |
| Preview: running, paused, saved, powered off | A changing picture; one that stays, dimmed; the saved one, dimmed; a hint |
| Time on this host, debug build | Details 30 to 60 ms, about 90 ms for the first read; a 256 × 160 picture 14 ms, 512 × 320 32 ms |
| Pictures asked for at 1 s and at 0.5 s | 4 and 8 in 4 s |
| Another tab, section folded, window minimised, preview off, machine off | None; they go on when the preview is back |
| Fold, hide and show a section; layout and interval changed with VBoxManage | Stored in Qt's format; followed at once; `userInterfaceClosed` kept |
| Description changed with VBoxManage | Shown |
| A missing disk under a snapshot | Marked *Inaccessible*; the first version looked only at the snapshot's own file |
| A machine with a broken settings file | Only its error, settings file and UUID |
| The gear of System | Opens Settings on that page |
| Double click on a powered-off machine, on a running one; Enter | Starts; its window comes to the front; same |
| Enter on a group | Starts nothing |
| Window 960 pixels wide | The preview goes under the header |
| `mvn test` | 80 tests pass (11 new) |

Not tested: a guest OS on the screen, guests with several screens (only the
first is shown), fractional or double display scaling, a machine locked by
the Qt manager's own settings dialog, and whether the Qt manager itself
follows the layout stored here.

Phase 16 (2026-12-19), driven through `VBoxClient` from separate test programs
on a machine `fxp16a` made by VBoxManage (64 MB, a 512-byte boot floppy, one
disk in its folder and one elsewhere), with the native API engine, its own
VBoxSVC and `VBOX_ASSERT=disabled` (see the save-state race under Open
questions). Windows were tested in a separate headless GNOME 48 Wayland session
with XWayland. Every new action but the file choosers was also pressed in the
app; the menus, questions and toolbar were rendered, light and dark:

| Check | Result |
|---|---|
| Pause, resume, reset, discard and show on a powered-off machine | Refused with Main's or FX's reason; nothing changes |
| Pause twice, reset while paused, resume twice | Refused; pause, resume and reset work, with one reset in VBox.log |
| Move and discard while it runs | Refused; nothing changes |
| Move a saved machine | Settings, logs, saved state and its own disk move, the other disk stays; the old folder is gone; it restores from the new place |
| Discard the saved state | Powered off, the state file deleted |
| Move to where it is, to a folder with a file in it, to an empty folder of its name | Refused, refused, done |
| Add: a listed machine, a copy of one, a broken file, a missing file, a removed machine | Refused four times; the removed machine is back with the same id and starts |
| Show: behind another window, minimised, a window that is gone | In front both times; no harm |
| Show a headless machine, then again | A window opens, then comes to the front |
| Start detachable | Runs with a window |
| Show in File Manager | Starts the file manager |

Not tested: closing a detachable window while the machine runs, the two file
choosers by hand, `WindowActivator` on a plain X11 desktop or with several
workspaces, and file managers on Windows and macOS.

Phase 15 (2026-12-19), driven through `VBoxClient` from separate test
programs on a machine `fxp15run` made by VBoxManage (64 MB, NAT, SATA with
four ports, an ISO in an IDE drive), running headless with the native API
engine on its own VBoxSVC. It boots a 512-byte floppy that keeps locking the
optical drive, as a guest OS does; the settings pages, the question and the
Machine menu were rendered light and dark:

| Check | Result |
|---|---|
| Recording started from the menu's call, a setting saved meanwhile, stopped | Records throughout; never saved as on; a VP8 WebM file. Starting twice: Main's "Recording already started" |
| Settings: recording on with another file, 640 × 480, 10 fps; then off | Starts and stops on saving; read back; saved as on, then off |
| Settings: recording to a folder that does not exist | "Recording could not be started: …", the other changes saved, recording saved as off |
| Enabled, stopped for now, then other options | The dialog reports it and Main refuses; off and on again takes them; the next start records by itself |
| Hot-plug: a new disk on port 1 and a drive on port 3 in one save; the disk off, then on port 2 | Read back, hot-pluggable; the machine's log shows both. With and without a snapshot |
| Remove the disk attached when off | The dialog reports it; Main refuses; nothing changes |
| Add a disk whose file is missing; a new disk on a port that does not exist | The error names it, the rest is saved; the new disk's file is deleted, and its name works again |
| Remove all, then delete the new disks | Deleted: no machine uses them |
| Change the disc while the guest has locked it | Refused, nothing saved; forced, the machine has the new disc; forced eject too |
| Refused last (cap 200), after a forced disc and a new port rule | All settings as before; the machine has its old disc, and `ss` shows the old rule's port listening and the new one's closed |
| Drag and drop refused after the cap was taken | The rest kept, in the settings and the machine, a new disk in the same save included; the error says so |
| Phase 12: rule and *Allow All* on the running machine; another rule with a saved state, then started | Listening within moments (`ss`); read back; after the start the new rule listens, the old one does not |
| Phase 13: cap 50 while running | Read back; still running |
| Phase 14: snapshot while running, renamed while running | Marked online; its screenshot is shown; read back |
| In the app: new disk, new drive and another disc, *Save*, *Force* | Question shown; saved; read back; an untouched dialog writes nothing |
| `mvn test` | 67 tests pass (2 new) |

The first run of the last-refused check failed: the settings kept the
refused changes while the machine had been put back. Main had saved them
when the cap was set, and setting the old cap again saved them once more.
The cap is now set after everything that can be undone.

Not tested: USB controllers (hot-plugging was tested on SATA), a guest OS
noticing the disk, recording sound, several screens, and by hand, the
*Replace the earlier recording?* question. `ffprobe` finds a single video
packet in these recordings of a few seconds, and the same in one made with
VBoxManage. Once, stopping such a recording stopped the whole machine: see
the `WebMWriter` assertion under Open questions.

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

Phase 5 (2026-12-17), same method, with three test machines (one started
headless twice to have two logs) and two app runs that moved one of them by
`vboxfx.snapshotDrop`:

| Check | Result |
|---|---|
| Save every preference, read them back | 64 ms; all as written, except that Main stores a proxy `host:port` as `http://host:port` |
| Relative default machine folder | Refused by Main ("… is not fully qualified"); the dialog says so first |
| Restore the first values | Identical; `VBoxManage list systemproperties` and `updatecheck list` unchanged |
| Untouched Preferences dialog | Gives back exactly what was read, so nothing is written |
| Set the groups of 1 machine / 2 at once | 47 ms; progress per machine |
| Invalid group name / a group named like a machine | Refused by Main, naming the machine: "Invalid machine group '/bad:name'", "… conflicts with a virtual machine name" |
| Groups of a running machine | Refused ("already locked for a session"); the tree does not let it be dragged |
| Drop a machine into a group, then back to the top level (in the app) | About 1 s each; placed where dropped; Main moved its folder into `…/fxp5-Lab/` and back |
| List logs / read VBox.log (326 KB) | 8 ms / 16 ms; the same text as the file |
| Read with a 1000-byte limit | Exactly 1000 bytes, marked truncated |
| Find "VMM" in 4,420 lines | 56 matches; "only matching lines" shows just those |
| `mvn test` | 27 tests pass (10 new) |

`IMachine.setGroups` in the Java XPCOM bindings crashes the JVM (SIGSEGV in
`SetupParams`, libvboxjxpcom.so). `genjifaces.xsl` gives the setter of an
array attribute no size parameter, so the native glue takes the `String[]`
for the count. `VBoxClient` calls the same native entry point with
(count, array), as the typelib describes. The same fault affects every
settable non-byte array attribute, for any Java client: `forcedOptions`,
`suppressedOptions`, `features`, `groups`, `environmentChanges`.

Phase 6 (2026-12-17), with copies of a Debian 13.7 netinst ISO and a
Fedora 45 Workstation Live ISO, a random file and a missing path:

| Check | Result |
|---|---|
| Detect Debian netinst / Fedora Live | 13 ms / 3 ms; Debian13_64 "13.7.0 Trixie", can be installed / Fedora_64 "45 WS Live", cannot |
| Detect a random file / a missing path | Not recognised / refused ("… VERR_FILE_NOT_FOUND") |
| Create with a host name without a domain | Refused by Main ("Incomplete hostname … must include both a name and a domain"); the dialog does not allow it |
| Create and prepare through `VBoxClient` | 176 ms; answer-file image in the IDE DVD drive, disk on SATA, boot disk then DVD |
| *Create and Install* in the app (`vboxfx.snapshotInstall`) | Created, prepared and started headless; preseed has the dialog's host name, domain and user |
| Same answers as `VBoxManage unattended install` | Identical answer files, apart from the host name and the password's salt |
| Delete All Files afterwards | Machine folder gone, answer files and image included |
| `mvn test` | 33 tests pass (6 new) |

The Debian installer did not get past its boot menu on this build, for
VirtualBoxFX and for `VBoxManage unattended install` alike: the guest
sits idle after "Automatic boot in 0 seconds" (this build has no vboxdrv
and runs guests without hardware virtualisation). So the installation
itself is not tested; everything up to booting the generated installer is.

Phase 7 (2026-12-17), with four test machines in `/fxp7-Lab`,
`/fxp7-Lab/Inner` and `/`, the Lab group stored unsorted (Zeta before
Alpha), driven by `vboxfx.snapshotGroups` in one app run:

| Check | Result |
|---|---|
| Search "fxp7 alpha" / "fxp7" | Only fxp7-Alpha, inside its group / the four test machines with their groups |
| Search "no such machine" / "running" (none running) | Empty tree with "No machine matches" |
| Sort /fxp7-Lab | Inner, then Alpha, Zeta; only `GUI/GroupDefinitions/fxp7-Lab` changed |
| Rename /fxp7-Lab to fxp7-Bench | All three machines (and Inner's) in `/fxp7-Bench…`; the layout moved with it, no old keys left; Main also moved the machine folders |
| Ungroup /fxp7-Bench/Inner | fxp7-Beta in `/fxp7-Bench`, where Inner was |
| Clear the search | The whole tree again, the user's machine included |
| `mvn test` | 39 tests pass (6 new) |

Not tested by hand: typing in the search field and using the menus (the
same methods were called), and Rename or Ungroup being disabled while a
machine in the group runs (Main's refusal was tested in Phase 5).

Phase 14 (2026-12-19), driven through `VBoxClient` from a separate test
program on a test machine `fxp14` made by VBoxManage (32 MB VDI on SATA,
an empty optical drive) with a snapshot "Base" at 1024 MB, then "Second"
at 2048 MB, powered off, on its own VBoxSVC; the Snapshots tab and the
Clone dialog from a snapshot were rendered light and dark:

| Check | Result |
|---|---|
| Base's details | Only the memory differs (1024 → 2048 MB); the disk reads `fxp14.vdi` on both sides though the current state uses a differencing image; no screenshot (taken powered off) |
| Second's details | Nothing differs |
| Rename Base "Before upgrade", with a two-line description | Read back; in the settings file |
| Rename it to a UUID | FX reports it; Main refuses ("A machine cannot have a UUID as its name"); name and description unchanged |
| Full clone of "Before upgrade", this state only | 1024 MB, no snapshots, its own disk |
| Linked clone of it | 1024 MB; no "Linked Base" snapshot taken on the source |
| Clone of it with the snapshots after it | The clone has "Before upgrade" and "Second" |
| Take "Snapshot 3", then restore "Before upgrade" | Three snapshots, current "Before upgrade", 1024 MB; Snapshot 3 kept 2048 MB |
| Settings rendered | Details below the tree with the one differing setting marked; *Show all settings* unticked; the Clone dialog names the snapshot and offers both scopes |
| `mvn test` | 65 tests pass (5 new) |

A snapshot taken while running and editing a running machine's snapshots
were tested in Phase 15. Not tested by hand: the details' *Apply* and *Reset* and the Restore
dialog's checkbox (the same client calls were made by the test).

Phase 13 (2026-12-18), driven through `VBoxClient` from a separate test
program on a test machine `fxp13` made by VBoxManage (BIOS, no disk),
powered off, on its own VBoxSVC (`VBOX_USER_HOME` and `VBOX_IPC_SOCKETID`
of its own); the dialog was rendered light and dark with EFI, two
processors, ICH9, a USB tablet, nested VT-x and a 70% cap:

| Check | Result |
|---|---|
| One save: EFI with secure boot, two processors, ICH9, USB tablet and OHCI, KVM paravirtualization, native API engine, PAE/NX, nested VT-x and nested paging, and an execution cap of 0 | FX reports the cap; Main refuses ("Invalid CPU execution cap value: 0"); everything reads back as before and no `.nvram` file is written |
| The same with a 70% cap | Read back equal; chipset, pointing device, paravirtualization, engine and cap in the settings file; the `.nvram` file written |
| Secure boot off, then on again (store and keys already there) | Read back off, then on |
| Back to the start (engine left on the native API) | Read back equal |
| Settings rendered | Three tabs; *I/O APIC* and *nested paging* ticked and greyed; the cap's note for two processors; Display's tabs still selected by name; an untouched dialog writes nothing |
| `mvn test` | 60 tests pass (2 new) |

The first run found that secure boot read back on after it was turned off:
`readSettings` read it from the machine, whose NVRAM store had cached the
file from an earlier read. It is read through a session now, as Qt does.

A running machine was tested in Phase 15, as no machine could start on this
host then; that found that a refused save after a cap change kept the
refused settings (fixed there). Not tested by hand: the dialog's controls
themselves, and an ARM machine (the x86-only settings greyed out).

Phase 12 (2026-12-18), driven through `VBoxClient` from a separate test
program on a test machine `fxp12-Vm` made by VBoxManage (NAT, no disk),
powered off; the dialog was rendered light and dark with three rules made
by VBoxManage and adapter 2 on an internal network with *Allow VMs*:

| Check | Result |
|---|---|
| One save: three rules (TCP on `127.0.0.1`, UDP to a guest IP, TCP on `::1`), adapter 2 *Allow VMs* | Read back equal (rules sorted by name); all in the settings file |
| One save: a rule renamed, a rule moved to the host port another gave up, one removed | Read back equal |
| A rule named `a,b` and a promiscuous change in one save | FX reports the name; Main refuses ("',' - invalid character in NAT rule name"); everything reads back as before |
| Back to the start | Read back equal |
| Settings rendered | *Promiscuous mode* greyed for NAT, "3 rules" by *Port Forwarding…*, the rules dialog lists the three; an untouched dialog writes nothing |
| `mvn test` | 58 tests pass (2 new) |

Rules on a running and a saved machine were tested in Phase 15, as no
machine could start on this host then. Not tested by hand: the dialog's
controls themselves.

Phase 11 (2026-12-18), driven through `VBoxClient` from a separate test
program on a test machine `fxp11-Vm` made by VBoxManage (no disk, NAT,
OHCI USB, audio with the null driver), powered off, then started headless,
then with its state saved. Every filter matched vendor `FFFE`, which no
real device uses, so no host device was captured. The dialog was rendered
running and saved, light and dark:

| Check | Result |
|---|---|
| Powered off: one save with two filters (one an expression, `0x0-0xff\|0x1A2B`), three serial ports (raw file, host pipe, TCP), remote display on `5999,6001-6003` with external authentication, recording video to `rec.webm` at 640×480 | Read back equal, in Main's own forms: a one-number field as 4-digit lower-case hex (`0xFFFE` → `fffe`), the file as `rec-screen0.webm`; all in the settings file |
| One port's path emptied (back to disconnected), another's set (pipe → raw file), in one save | Read back equal |
| Filters reordered, recording with audio | Read back in the new order |
| A save with vendor ID `10000` (and serial, remote display, recording changes) | Main refuses ("The Vendor ID value '10000' is too big (max 0xFFFF)"); everything reads back as before, filters included |
| Running: two filters, remote display port, authentication and timeout | Read back equal; still running |
| Remote display turned on while running | Taken; the machine's log shows "VRDP: TCP server listening on port 5998", and "TCP server closed" when turned off again |
| A serial port turned on while running (with the filters cleared) | Locked by the dialog; Main refuses ("not mutable (state is Running)"); the filters read back as before |
| Recording turned on while running | Locked by the dialog |
| Saved: a filter, remote display settings, recording on | Read back equal; still saved |
| Settings rendered for a running / saved machine | Serial Ports and the Screen tab locked; Recording locked while running and open when saved; filters and Remote Display open in both |
| `mvn test` | 56 tests pass (3 new) |

The first run found two bugs, fixed before the results above:
- **USB filter fields.** The check used the Qt GUI's pattern, which lets
  `0-ff` through. Main reads numbers in a range as decimal and finds no
  digits. On this debug build VBoxSVC then stopped on `AssertRC` in
  `USBDeviceFilter::i_usbFilterFieldFromString` (`VERR_NO_DIGITS`). Nothing
  was saved, and VBoxSVC started again on the next call. The check now
  follows Main's parser.
- **Remote display.** The note said no server was installed: this build
  has the built-in one, which Main names `Built-in-VBoxVRDP`, not an
  extension pack.

Not tested by hand: the dialog's controls themselves (the same
`VBoxClient` call was made with the settings they produce); *Add from
Device* (the 20 host devices are listed, but saving one on a running
machine would capture a real device); a recording actually made; pipes,
devices or sockets used by a guest; a machine with more than one screen.

Phase 10 (2026-12-18), driven through `VBoxClient` from a separate test
program on a test machine `fxp10-Vm` made by VBoxManage (SATA with a 64 MB
disk, an empty IDE optical drive, NAT, audio with the null driver, no USB,
no OS), started headless, then with its state saved; the dialog was then
rendered for both by `vboxfx.snapshotSettings`, light and dark:

| Check | Result |
|---|---|
| Running machine | Opens as RUNNING with its note; clipboard and drag-and-drop modes offered |
| One save while running: description, clipboard Bidirectional, drag and drop host to guest, adapter 1 to internal network `fxp10net` with the cable out, an ISO with Live CD/DVD, audio in and out on, a permanent and a temporary folder | 21–33 ms; read back equal; the machine's log shows each change reach it (clipboard mode, DVD, audio, IntNet, both folder mappings); the settings file has the permanent folder only; still running |
| Swap the two folders' kinds under the same names | Read back swapped; the settings file follows |
| A save that also changes the USB controller (and description, clipboard, adapter, folders) | Main refuses ("not mutable (state is Running)"); everything reads back as before, temporary folders and clipboard included |
| Save with the dialog opened as powered off, machine running since | Refused before Main is asked: "The machine was started while its settings were open. …" |
| Saved machine | Opens as SAVED; no temporary folders read |
| Rename, description, adapter to internal network with the cable out, audio input, in one save | Read back equal, still saved; Main moved the machine folder, and the disk in it, with the new name |
| Clipboard with a saved state | Locked by the dialog; Main refuses it too ("not mutable or running") |
| Settings rendered for a running / saved machine | The note at the top, locked pages say why, only the allowed controls enabled; Shared Folders shows *Kept* while running |
| `mvn test` | 53 tests pass (3 new) |

The first run found two bugs, fixed before the results above:
- **Clipboard and drag and drop.** A refused save kept the new description
  and clipboard mode: Main had saved them on its own (see the clipboard and
  drag-and-drop note under Features).
- **Boot order.** A test machine with the optical drive twice in its boot
  order could not be saved while running. The boot order error came from
  the locked System page, where it cannot be fixed.

The Shared Folders headers were cut off as well; they fit now.

This host had KVM loaded with virtualization enabled at load, so VT-x was
refused (`VERR_VMX_IN_VMX_ROOT_MODE`). The test machine ran on KVM through
`--vm-execution-engine native-api` instead.

Not tested by hand: the dialog's controls themselves (the same
`VBoxClient` call was made with the settings they produce), the *Make
permanent* box, a paused machine (same access as running), and drag and
drop refused after the clipboard was taken (Main gives no way to make that
happen on purpose).

Phase 9 (2026-12-17), driven through `VBoxClient` from a separate test
program on disks in a scratch folder, then a test machine with the moved
disk attached and a snapshot taken:

| Check | Result |
|---|---|
| Copy a 64 MB VDI to VMDK / to a pre-allocated VDI | 128 ms / 126 ms; new UUIDs; the fixed copy takes its full size |
| Copy or move onto an existing file | Refused before Main is asked (see below); the file untouched |
| Move (and rename) a VDI / an ISO | 104 ms; same UUID at the new path, old file gone / moved too |
| Compact the VDI / the VMDK | 4 ms / refused: "Compacting is not yet supported for medium …" |
| Immutable with a description, Shareable on the fixed copy, back to Normal | Applied and read back |
| Shareable on a dynamic disk; Immutable while attached; Writethrough with a snapshot | Main refuses each; the dialog's reason, given first, matches |
| Copy the snapshot's differencing image | A 64 MB base disk, not differencing |
| `mvn test` | 50 tests pass (3 new) |

Cloning onto a file that exists crashes VBoxSVC (this debug build; also
with `VBoxManage clonemedium` onto a registered disk: the clone thread
dies while printing an assertion). The Copy and Move dialogs refuse an
existing file, and `VBoxClient` refuses it again before calling Main.

Not tested by hand: the dialogs' buttons and file choosers, and Apply
(the same `VBoxClient` calls were made). Compacting a disk the guest
really zeroed was not measured.

Phase 8 (2026-12-17), with a test machine `fxp8-Store` made by VBoxManage
(IDE PIIX4 with an empty optical drive on the secondary channel, SATA with
one port and a 64 MB disk), driven by `vboxfx.snapshotStorage`:

| Check | Result |
|---|---|
| An untouched dialog | Gives back what it was opened with (no write) |
| Add NVMe, rename SATA to Disks, new 8 GB disk on NVMe, add an optical drive to Disks, move the IDE drive to Disks port 3, SSD, Live CD/DVD and hot-plug flags, 6 ports, host I/O cache, remove IDE | Saved in one go. What Main reports afterwards equals what the dialog saved; VBoxManage shows the same; the new disk is an 8192 MB dynamic VDI in the machine folder |
| A new disk, plus mounting a missing ISO, in one save | Main's error ("Could not find file for the medium…") in the Activity panel; the new disk's file and registration are gone and the machine's settings file is unchanged |
| Mount an ISO with Live CD/DVD | Saved as `tempeject="true"` |
| `mvn test` | 47 tests pass (8 new) |

Main writes Live CD/DVD (and solid-state) to the settings file only for a
drive that holds a medium, so on an empty drive the flag is lost when
VBoxSVC restarts. The dialog turns the Live CD/DVD box off until a disc is
in the drive.

Not tested by hand: the New Disk dialog and the file choosers (Existing
Disk…, Choose…), picking a slot from the list (the same move method was
called), and clicks in the Add menus.

Main's `detectIsoOS` returns E_NOTIMPL for every Linux and Windows ISO,
even when it recognised it (only OS/2 detection reports success; see the
todo in `UnattendedImpl.cpp`). The Qt wizard ignores the result code, and
so does this app: an ISO counts as recognised when it has an OS type. On
that error the generated Java glue prints a NullPointerException to stderr
while building the exception (there is no error info); it does no harm.

`VBoxManage unregistervm --delete` leaves an unattended machine's answer
files, its folder and the registered answer-file image behind; Delete All
Files here (the Qt GUI's cleanup mode) removes them.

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
the dialog's controls); dragging with the mouse (drops were made through the
same code the tree calls, since `javafx.scene.robot` is not used here);
whether the Qt VM windows follow the language and display preferences; a Qt manager and this one changing the layout at the same time
(last writer wins, as between two Qt managers); macOS and Windows.

## Open questions

- Is the bridge safe to call from several threads? All calls stay on one thread.
- The bridge released the XPCOM object behind each Java proxy from the
  proxy's `finalize()`. With finalization turned off
  (`--finalization=disabled`, and once the JDK removes it) none was released.
  Fixed in this branch (fork PR #121): `XPCOMJavaProxy` releases them through
  `java.lang.ref.Cleaner` on Java 9 and later; the manager needed no change.
- Windows needs the JMSCOM (Jacob) variant of the glue; untested.
- Settings not yet: per-screen recording options (Qt has none either),
  and encryption of the whole machine (its settings file; Qt has none).
- Disk encryption: a disk added later while the encryption stays as it is
  is not encrypted, as in Qt; tick the box off and on again (or change the
  cipher) to rewrite it.
- Qt: when only the encryption password changes, `UIMachineSettingsGeneral`
  passes an empty cipher to `IMedium::changeEncryption`, which Main takes as
  "decrypt" and refuses because a password is given ("The password and
  password identifier must be empty if the output should be unencrypted").
  FX passes the disk's own cipher.
- Main, fixed in this branch (fork PR #118): `MachineConfigFile` read a
  recording screen's `audioHz` (16-bit), `audioBits` and `audioChannels`
  (8-bit) through 32-bit stores, so a rate
  other than the default zeroed the bits and channels next to it when the
  machine loaded. A Low or High profile then read back as Medium in Qt
  after VBoxSVC restarted; with a VirtualBox without the fix, FX goes by the
  rate when the channels read 0.
- Main: `WebMWriter::writeSeekHeader` asserts that a recording is longer
  than 0 ms. One with a single video packet is not, unless its time stamp
  is 0, so in a debug build stopping it can end the machine's process.
  Release builds leave the assertion out. Fixed in this branch
  (fork PR #79).
- Main: saving the state of a machine can fail with `E_ACCESSDENIED`, also
  with VBoxManage alone (1 of 12 times with a tiny headless machine). The VM
  process ends while VBoxSVC's SaveState thread still writes the settings
  (`SessionMachine::i_saveStateHandler`), so the settings can miss the saved
  state. A debug VBoxSVC stops on an assertion then. Fixed in this
  branch (fork PR #82).
- Machine actions not yet: closing only the window of a detachable machine
  from the manager (Qt has the item but not the code; tried in Phase 34). It
  needs the Qt runtime's help: asking the window to close does what its close
  button is set to, which it reads once when it starts, so it can also power
  the machine off. Ending its process (`VirtualBoxVM --separate`) leaves its
  event listener behind in the machine's process: the next
  `IMachine::showConsoleWindow` waits 10 s for nothing, and a debug build
  stops on an assertion (`VBoxEventDesc::fire`). Also not yet: a desktop shortcut on
  Windows and macOS (Qt makes a `.lnk` and an alias there), and raising a VM
  window on Windows.
- Java bindings: `IPerformanceCollector.queryMetricsData` of the XPCOM glue
  always fails (`IUnknown` has no constructor for what `Helper.wrap2` passes).
  FX calls the generated interface below it instead.
- VM activity not yet: cloud machines, and the Qt runtime window's own
  activity page stays as it is.
- User interface not yet: macOS's Window menu.
- Main: a hard disk attached and detached again before the settings are
  saved keeps its reference to the machine until VBoxSVC restarts
  (`Machine::i_commitMedia` drops only disks attached before), so it can
  be neither attached again nor removed.
- Main: a machine's own `INvramStore` (outside a session) keeps the NVRAM
  file it loaded first, so `getUefiVariableStore` there shows stale
  secure-boot state after a session saves a change. FX and Qt read it
  through a session instead.
- Main: a USB filter field with no digits where a number is expected
  (`0-ff`, `zz`) made a debug VBoxSVC stop on an assertion; fixed in
  this branch (fork PR #61). The Qt GUI's field pattern still lets such
  values through.
- Tools not yet: host-only networks on macOS (`IHostOnlyNetwork`) and cloud
  profiles. A NAT network's `localhostReachable`,
  `forwardBroadcast`, MTU and MRU are `E_NOTIMPL` in Main, and the IPv6
  loopback offset is stored but not read by the NAT service, so FX offers
  none of them.
- Main: a NAT network's loopback mapping could not be removed:
  `NATNetwork::addLocalMapping` with offset 0 erased an empty range, and
  VBoxManage's `natnetwork modify --loopback-4 delete` went through the list
  of mappings to add. Fixed in this branch (fork PR #120); with a
  VirtualBox without the fix, FX says which mappings Main kept.
- Main: a NAT network's IPv6 prefix is derived from its IPv4 prefix only
  when the network is made (`NATNetwork::init`, from the default
  10.0.2.0/24), and not when the IPv4 prefix changes; so a network made
  with 10.0.9.0/24 gets fd17:625c:f037:2::/64. FX works the prefix out
  from the chosen IPv4 prefix (fd17:625c:f037:9::/64) when the field is
  left empty.
- Qt (from reading the code, not run): `UIDetailsWidgetNATNetwork::prepareTabForwarding`
  connects the IPv4 rules table's change signal to the IPv6 handler too,
  and the IPv6 table's to nothing, so a change to the IPv6 rules alone is
  not noticed (Apply stays greyed) until an IPv4 rule changes as well.
- Host-only interface changes (create, edit, remove) are untested here: this
  build cannot load the vboxnetadp driver.
- Clone, export, import not yet: cloud import/export; moving a disk to
  another controller on import (Main does not handle it yet for an appliance
  VirtualBox exported, so FX offers another port on the same controller);
  signing on export (Qt does not either; `VBoxManage signova` does).
- Main: `ICertificate`'s algorithm names are wrong: `Certificate::i_getAlgorithmName`
  tests `strcmp` the wrong way round, so an RSA key reads as
  "md2WithRSAEncryption". FX names the algorithms from their OIDs.
- IPRT: `VBoxManage signova` crashes in this build when it makes a PKCS#7
  signature (the default): `rtCrPkcs7SimpleSignSignedDataDoDefault` reads
  the additional attributes, which `signova` passes as NULL. `--no-pkcs7`
  works.
- Groups: Qt's Sort orders names exactly as typed (upper case first); this
  one ignores case. A group that is gone keeps its entry in the stored
  layout until the Qt manager saves it; both managers ignore it.
- Drag and drop: whether Ctrl is held counts when the drag starts. Qt also
  follows it during the drag, but JavaFX does not report keys then.
- Shortcuts: the list in `shortcuts.txt` was taken from the Qt sources
  (`globals/UIActionPool*.cpp`) and has to follow them by hand. The debugger's
  and the macOS Dock's actions are not in it; keys stored for them are kept.
  Qt's *Snapshot Pane* and *Media Manager* shortcuts work (Phase 29), the
  *Network Manager* ones (Phase 31) and the *Extension Pack Manager* ones
  (Phase 32); the *Cloud* ones can be set, but there are no cloud pages here.
- Logs: choosing another font family goes back to its regular style. A style
  that is neither bold nor italic (Light, say), stored by Qt, is kept but
  drawn as the regular one.
- The Java XPCOM bindings bug above has a fix in `genjifaces.xsl` and
  `glue-java.xsl` in this branch (fork PR #22); the workaround here stays, as
  it is correct with or without the fix.
- Unattended installation not yet: the Validation Kit. Main's country goes only
  into Ubuntu's answer file, and FreeBSD's takes the full name unquoted, so
  by reading the template a name with a space would break it; those are
  Main's templates.
- Not yet: translations; a package for Windows or macOS.
