# VirtualBoxFX — Phase 0 spike

A JavaFX + AtlantaFX VM manager that talks to VBoxSVC through the in-tree
Java/XPCOM bridge. It replaces only the **manager**; starting a VM still
launches the existing Qt `VirtualBoxVM` window via
`IMachine::launchVMProcess(session, "gui", …)`, exactly like the Qt manager.

Scope of the spike: live VM list, details pane, Start / ACPI Shut Down /
Save State / Power Off, light and dark themes. No settings, wizards or
media management yet.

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

## Build and run

```bash
mvn -q compile exec:exec
```

Options (Maven properties passed through to the app):

| Property | Default | Meaning |
|---|---|---|
| `vbox.bin` | `../../../../out/linux.amd64/debug/bin` | VirtualBox binaries + SDK jar |
| `vboxfx.theme` | `light` | `light` or `dark` |
| `vboxfx.trace` | `false` | print every Main event with a timestamp |
| `vboxfx.snapshot` | *(empty)* | write a PNG of the window, then exit |
| `vboxfx.snapshotDelayMs` | `1500` | delay before that snapshot |

`vboxjxpcom.jar` is a `system`-scoped dependency pointing into `out/`, so a
`kmk` rebuild is picked up without a reinstall; Maven warns about the scope.

## Layout

```
org.vboxfx.api     VBoxClient: the only code that touches org.virtualbox_7_3.*
                   (versioned package: it changes with every API bump).
                   VmInfo / VmEvent / VmState are plain values for the UI.
org.vboxfx.model   VmItem / VmListModel: observable view-models (FX thread only)
org.vboxfx.ui      ManagerView, VmListCell, DetailsPane
```

Threading: every Main call, including event polling, runs on one
`vbox-api` thread. Events come from a passive listener drained every 50 ms
(the Qt GUI's `UIMainEventListener` uses the same passive model on its own
thread). `IProgress` is followed by polling every 100 ms, so the API thread is
never blocked for a whole operation. Results reach the FX thread through
`Platform.runLater`; COM objects never leave the api package.

## Phase 0 findings (2026-12-17, Debian 13, dev build 7.2.97 r175268)

| Check | Result |
|---|---|
| Bridge builds with JDK 21 | Yes; only deprecation warnings (`finalize()`, `new Integer`) |
| Bridge runs on JDK 25 | Yes, with `--enable-native-access=ALL-UNNAMED` |
| Connect to VBoxSVC | ~50 ms (VBoxSVC already running) |
| List 2 VMs | ~1–2 ms |
| Event latency (call → event in client) | 25–55 ms; bounded by the 50 ms poll |
| Start headless / save / restore / power off | 0.4 s / 0.4 s / 0.8 s / 0.1 s, all events received |
| Start `gui` → Qt `VirtualBoxVM` window | Works; process exits cleanly on power off |
| UI updates from events (separate process drove the VM) | Yes: state, session and buttons update live |

Open questions for Phase 1:

- Is the bridge safe to call from several threads? The spike avoids the question.
- `finalize()`-based cleanup in the bridge will break once the JDK removes
  finalization; it needs `Cleaner` or explicit release before that.
- Windows needs the JMSCOM (Jacob) variant of the glue; untested.
- JavaFX on the class path logs "Unsupported JavaFX configuration"; move to
  the module path (or a jlink image) when packaging.
- Extradata compatibility with the Qt GUI (`GUI/*` keys) is not yet touched.
