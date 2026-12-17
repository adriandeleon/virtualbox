package org.vboxfx.api;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import org.virtualbox_7_3.AccessMode;
import org.virtualbox_7_3.CleanupMode;
import org.virtualbox_7_3.DeviceType;
import org.virtualbox_7_3.Holder;
import org.virtualbox_7_3.IConsole;
import org.virtualbox_7_3.IEvent;
import org.virtualbox_7_3.IEventListener;
import org.virtualbox_7_3.IEventSource;
import org.virtualbox_7_3.IExtraDataChangedEvent;
import org.virtualbox_7_3.IGuestOSType;
import org.virtualbox_7_3.IMachine;
import org.virtualbox_7_3.IMachineEvent;
import org.virtualbox_7_3.IMachineRegisteredEvent;
import org.virtualbox_7_3.IMachineStateChangedEvent;
import org.virtualbox_7_3.IMedium;
import org.virtualbox_7_3.IMediumAttachment;
import org.virtualbox_7_3.IProgress;
import org.virtualbox_7_3.ISession;
import org.virtualbox_7_3.ISessionStateChangedEvent;
import org.virtualbox_7_3.ISnapshot;
import org.virtualbox_7_3.IStorageController;
import org.virtualbox_7_3.IVirtualBox;
import org.virtualbox_7_3.IVirtualBoxErrorInfo;
import org.virtualbox_7_3.LockType;
import org.virtualbox_7_3.MediumVariant;
import org.virtualbox_7_3.PlatformArchitecture;
import org.virtualbox_7_3.StorageBus;
import org.virtualbox_7_3.VBoxEventType;
import org.virtualbox_7_3.VBoxException;
import org.virtualbox_7_3.VirtualBoxManager;

/**
 * The only class that touches the generated Main API bindings.
 *
 * Threading model: every Main API call, including event polling, runs on one
 * dedicated "vbox-api" thread. Results come back as CompletableFutures holding
 * plain values (VmInfo, VmEvent, ...), which callers hand to the JavaFX thread.
 * This keeps the XPCOM bridge single-threaded, which is the configuration the
 * glue is known to handle.
 *
 * Events use a passive listener drained every EVENT_POLL_MS, the same model as
 * the Qt GUI's UIMainEventListener, but without a second thread.
 */
public final class VBoxClient implements AutoCloseable
{
    private static final long EVENT_POLL_MS = 50;
    private static final long PROGRESS_POLL_MS = 100;
    /** VBOX_E_INVALID_VM_STATE from VirtualBox.xidl. */
    private static final int VBOX_E_INVALID_VM_STATE = 0x80BB0002;

    private static final List<VBoxEventType> EVENT_TYPES = List.of(
            VBoxEventType.OnMachineStateChanged,
            VBoxEventType.OnMachineRegistered,
            VBoxEventType.OnMachineDataChanged,
            VBoxEventType.OnMachineGroupsChanged,
            VBoxEventType.OnSessionStateChanged,
            VBoxEventType.OnSnapshotTaken,
            VBoxEventType.OnSnapshotDeleted,
            VBoxEventType.OnSnapshotRestored,
            VBoxEventType.OnSnapshotChanged,
            VBoxEventType.OnExtraDataChanged);

    /** Server identity, shown in the status bar. */
    public record ServerInfo(String version, long revision, String apiVersion, String homeFolder) {}

    private final ScheduledExecutorService api = Executors.newSingleThreadScheduledExecutor(r ->
    {
        Thread t = new Thread(r, "vbox-api");
        t.setDaemon(true);
        return t;
    });

    private VirtualBoxManager mgr;
    private IVirtualBox vbox;
    private IEventSource eventSource;
    private IEventListener listener;
    private ScheduledFuture<?> eventPoller;
    private final AtomicBoolean closed = new AtomicBoolean();

    private VBoxClient() {}

    /**
     * Connects to VBoxSVC (starting it if needed) and begins delivering events.
     *
     * @param home   VirtualBox installation directory (the kmk bin directory in dev builds).
     * @param events receives translated events on the API thread; must not block.
     */
    public static CompletableFuture<VBoxClient> connect(String home, Consumer<VmEvent> events)
    {
        VBoxClient client = new VBoxClient();
        return client.call(() ->
        {
            client.mgr = VirtualBoxManager.createInstance(home);
            if (client.mgr == null)
                throw new IllegalStateException("XPCOM initialisation failed (vbox.home=" + home + ")");
            client.vbox = client.mgr.getVBox();
            client.eventSource = client.vbox.getEventSource();
            client.listener = client.eventSource.createListener();
            client.eventSource.registerListener(client.listener, EVENT_TYPES, false /* passive */);
            client.eventPoller = client.api.scheduleWithFixedDelay(() -> client.drainEvents(events),
                                                                   0, EVENT_POLL_MS, TimeUnit.MILLISECONDS);
            return client;
        });
    }

    /* ------------------------------------------------------------------ */
    /* Reading                                                            */
    /* ------------------------------------------------------------------ */

    public CompletableFuture<ServerInfo> serverInfo()
    {
        return call(() -> new ServerInfo(vbox.getVersion(), vbox.getRevision(), vbox.getAPIVersion(),
                                         vbox.getHomeFolder()));
    }

    public CompletableFuture<List<VmInfo>> listMachines()
    {
        return call(() ->
        {
            List<VmInfo> list = new ArrayList<>();
            for (IMachine m : vbox.getMachines())
                list.add(toInfo(m));
            return list;
        });
    }

    public CompletableFuture<VmInfo> machine(String id)
    {
        return call(() -> toInfo(vbox.findMachine(id)));
    }

    /** The snapshot tree's root, or null if the machine has no snapshots. */
    public CompletableFuture<SnapshotInfo> snapshots(String id)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            if (m.getSnapshotCount() == 0)
                return null;
            ISnapshot current = m.getCurrentSnapshot();
            return toSnapshot(m.findSnapshot(""), current != null ? current.getId() : "");
        });
    }

    public CompletableFuture<List<OsTypeInfo>> guestOsTypes()
    {
        return call(() ->
        {
            List<OsTypeInfo> list = new ArrayList<>();
            for (IGuestOSType t : vbox.getGuestOSTypes())
                list.add(new OsTypeInfo(t.getId(), t.getDescription(), t.getFamilyId(), t.getFamilyDescription(),
                                        t.getPlatformArchitecture().name(), t.getRecommendedRAM(),
                                        t.getRecommendedCPUCount(), t.getRecommendedHDD()));
            return list;
        });
    }

    public CompletableFuture<String> defaultMachineFolder()
    {
        return call(() -> vbox.getSystemProperties().getDefaultMachineFolder());
    }

    /** Global (VirtualBox.xml) extradata whose key starts with prefix. */
    public CompletableFuture<Map<String, String>> globalExtraData(String prefix)
    {
        return call(() ->
        {
            Map<String, String> map = new LinkedHashMap<>();
            for (String key : vbox.getExtraDataKeys())
                if (key.startsWith(prefix))
                    map.put(key, vbox.getExtraData(key));
            return map;
        });
    }

    /** Sets global extradata; an empty value removes the key. */
    public CompletableFuture<Void> setGlobalExtraData(Map<String, String> values)
    {
        return call(() ->
        {
            for (Map.Entry<String, String> e : values.entrySet())
                vbox.setExtraData(e.getKey(), e.getValue());
            return null;
        });
    }

    /* ------------------------------------------------------------------ */
    /* Machine control                                                    */
    /* ------------------------------------------------------------------ */

    /**
     * Starts the machine. With frontend "gui" VBoxSVC launches the existing Qt VM
     * window (VirtualBoxVM), exactly as the Qt manager does; "headless" runs it
     * without a window.
     */
    public CompletableFuture<Void> start(String id, String frontend, DoubleConsumer percent)
    {
        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            IProgress progress = vbox.findMachine(id).launchVMProcess(session, frontend, List.of());
            return track(progress, percent, session::unlockMachine);
        }).thenCompose(f -> f);
    }

    /** Presses the virtual ACPI power button; the guest decides whether to shut down. */
    public CompletableFuture<Void> acpiShutdown(String id)
    {
        return withSession(id, LockType.Shared, p -> {}, s ->
        {
            runningConsole(s).powerButton();
            return null;
        });
    }

    public CompletableFuture<Void> powerOff(String id, DoubleConsumer percent)
    {
        return withSession(id, LockType.Shared, percent, s -> runningConsole(s).powerDown());
    }

    public CompletableFuture<Void> saveState(String id, DoubleConsumer percent)
    {
        return withSession(id, LockType.Shared, percent, s -> s.getMachine().saveState());
    }

    /* ------------------------------------------------------------------ */
    /* Snapshots                                                          */
    /* ------------------------------------------------------------------ */

    public CompletableFuture<Void> takeSnapshot(String id, String name, String description, DoubleConsumer percent)
    {
        return withSession(id, LockType.Shared, percent,
                           s -> s.getMachine().takeSnapshot(name, description, true, new Holder<>()));
    }

    public CompletableFuture<Void> restoreSnapshot(String id, String snapshotId, DoubleConsumer percent)
    {
        return withSession(id, LockType.Shared, percent, s ->
        {
            IMachine sm = s.getMachine();
            return sm.restoreSnapshot(sm.findSnapshot(snapshotId));
        });
    }

    public CompletableFuture<Void> deleteSnapshot(String id, String snapshotId, DoubleConsumer percent)
    {
        return withSession(id, LockType.Shared, percent, s -> s.getMachine().deleteSnapshot(snapshotId));
    }

    /* ------------------------------------------------------------------ */
    /* Creating and removing machines                                     */
    /* ------------------------------------------------------------------ */

    /**
     * Creates and registers a machine with the OS type's defaults, then creates
     * and attaches a disk and inserts an ISO if asked. Returns the new UUID.
     * If a later step fails the machine stays registered, like the Qt wizard.
     */
    public CompletableFuture<String> createVm(NewVmSpec spec, DoubleConsumer percent)
    {
        return call(() ->
        {
            OsTypeInfo os = spec.osType();
            String settings = vbox.composeMachineFilename(spec.name(), "", "", spec.baseFolder());
            IMachine m = vbox.createMachine(settings, spec.name(), PlatformArchitecture.valueOf(os.architecture()),
                                            List.of("/"), os.id(), "", "", "", "");
            m.applyDefaults("");
            m.setMemorySize(spec.memoryMb());
            m.setCPUCount(spec.cpus());
            m.saveSettings();
            vbox.registerMachine(m);
            return m.getId();
        }).thenCompose(id -> attachNewMedia(id, spec, percent).thenApply(v -> id));
    }

    /**
     * Unregisters the machine. With deleteFiles, also deletes its settings,
     * logs and hard disks; removable media such as ISOs are left alone.
     */
    public CompletableFuture<Void> removeVm(String id, boolean deleteFiles, DoubleConsumer percent)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            if (!deleteFiles)
            {
                m.unregister(CleanupMode.DetachAllReturnNone);
                return CompletableFuture.<Void>completedFuture(null);
            }
            List<IMedium> disks = m.unregister(CleanupMode.DetachAllReturnHardDisksOnly);
            return track(m.deleteConfig(disks), percent, () -> {});
        }).thenCompose(f -> f);
    }

    @Override
    public void close()
    {
        if (!closed.compareAndSet(false, true))
            return;
        try
        {
            api.submit(() ->
            {
                if (eventPoller != null)
                    eventPoller.cancel(false);
                try
                {
                    if (eventSource != null && listener != null)
                        eventSource.unregisterListener(listener);
                }
                catch (RuntimeException ignored)
                {
                    /* VBoxSVC may already be gone. */
                }
                if (mgr != null)
                    mgr.cleanup(); /* Deliberately skips native XPCOM shutdown, see the glue. */
            }).get(5, TimeUnit.SECONDS);
        }
        catch (Exception ignored)
        {
            /* Best effort on exit. */
        }
        api.shutdownNow();
    }

    /* ------------------------------------------------------------------ */
    /* Internals                                                          */
    /* ------------------------------------------------------------------ */

    /** Work done while holding a session lock; may return a progress to wait for, or null. */
    private interface SessionOp { IProgress apply(ISession session); }

    /** Locks the machine, runs op, and unlocks once op (and its progress, if any) is done. */
    private CompletableFuture<Void> withSession(String id, LockType lock, DoubleConsumer percent, SessionOp op)
    {
        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            vbox.findMachine(id).lockMachine(session, lock);
            IProgress progress;
            try
            {
                progress = op.apply(session);
            }
            catch (RuntimeException e)
            {
                safeRun(session::unlockMachine);
                throw e;
            }
            if (progress == null)
            {
                session.unlockMachine();
                return CompletableFuture.<Void>completedFuture(null);
            }
            return track(progress, percent, session::unlockMachine);
        }).thenCompose(f -> f);
    }

    private CompletableFuture<Void> attachNewMedia(String id, NewVmSpec spec, DoubleConsumer percent)
    {
        boolean wantIso = spec.isoPath() != null && !spec.isoPath().isBlank();
        if (spec.diskBytes() <= 0 && !wantIso)
            return CompletableFuture.completedFuture(null);

        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            vbox.findMachine(id).lockMachine(session, LockType.Write);
            try
            {
                IMachine sm = session.getMachine();
                IGuestOSType os = vbox.getGuestOSType(spec.osType().id());
                if (wantIso)
                {
                    IMedium iso = vbox.openMedium(spec.isoPath(), DeviceType.DVD, AccessMode.ReadOnly, false);
                    IMediumAttachment dvd = sm.getMediumAttachments().stream()
                                              .filter(a -> a.getType() == DeviceType.DVD).findFirst().orElse(null);
                    if (dvd != null)
                        sm.mountMedium(dvd.getController(), dvd.getPort(), dvd.getDevice(), iso, false);
                    else
                        attachToFreeSlot(sm, os.getRecommendedDVDStorageBus(), DeviceType.DVD, iso);
                }
                if (spec.diskBytes() <= 0)
                {
                    sm.saveSettings();
                    session.unlockMachine();
                    return CompletableFuture.<Void>completedFuture(null);
                }

                String folder = new File(sm.getSettingsFilePath()).getParent();
                IMedium disk = vbox.createMedium("VDI", new File(folder, spec.name() + ".vdi").getPath(),
                                                 AccessMode.ReadWrite, DeviceType.HardDisk);
                IProgress progress = disk.createBaseStorage(spec.diskBytes(), List.of(MediumVariant.Standard));
                StorageBus hdBus = os.getRecommendedHDStorageBus();
                return track(progress, percent, () -> {})
                        .thenCompose(v -> call(() ->
                        {
                            attachToFreeSlot(sm, hdBus, DeviceType.HardDisk, disk);
                            sm.saveSettings();
                            return (Void) null;
                        }))
                        .whenComplete((v, t) -> api.execute(() -> safeRun(session::unlockMachine)));
            }
            catch (RuntimeException e)
            {
                safeRun(session::unlockMachine);
                throw e;
            }
        }).thenCompose(f -> f);
    }

    /** Attaches medium to the first free port of the controller on bus, adding a port if needed. */
    private static void attachToFreeSlot(IMachine sm, StorageBus bus, DeviceType type, IMedium medium)
    {
        List<IStorageController> ctrls = sm.getStorageControllers();
        IStorageController ctrl = ctrls.stream().filter(c -> c.getBus() == bus).findFirst()
                                       .orElse(ctrls.isEmpty() ? null : ctrls.get(0));
        if (ctrl == null)
            throw new VBoxApiException("The machine has no storage controller to attach the "
                                       + (type == DeviceType.DVD ? "ISO" : "disk") + " to.", 0, null);
        int devicesPerPort = ctrl.getBus() == StorageBus.IDE ? 2 : 1;
        List<IMediumAttachment> used = sm.getMediumAttachments();
        for (int port = 0; port < ctrl.getMaxPortCount(); port++)
            for (int dev = 0; dev < devicesPerPort; dev++)
            {
                final int p = port, d = dev;
                boolean taken = used.stream().anyMatch(a -> a.getController().equals(ctrl.getName())
                                                            && a.getPort() == p && a.getDevice() == d);
                if (taken)
                    continue;
                if (port >= ctrl.getPortCount())
                    ctrl.setPortCount((long) port + 1);
                sm.attachDevice(ctrl.getName(), port, dev, type, medium);
                return;
            }
        throw new VBoxApiException("No free port on controller " + ctrl.getName() + ".", 0, null);
    }

    /**
     * A shared lock on a machine that is not running still succeeds but yields
     * no console; report that as an API error instead of a NullPointerException.
     */
    private static IConsole runningConsole(ISession session)
    {
        IConsole console = session.getConsole();
        if (console == null)
            throw new VBoxApiException("The virtual machine is not running.", VBOX_E_INVALID_VM_STATE, null);
        return console;
    }

    /**
     * Follows an IProgress by polling on the API thread, so the thread is never
     * blocked for the length of the operation. Runs cleanup exactly once.
     */
    private CompletableFuture<Void> track(IProgress progress, DoubleConsumer percent, Runnable cleanup)
    {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Runnable poll = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if (!progress.getCompleted())
                    {
                        percent.accept(progress.getPercent() / 100.0);
                        api.schedule(this, PROGRESS_POLL_MS, TimeUnit.MILLISECONDS);
                        return;
                    }
                    percent.accept(1.0);
                    int rc = progress.getResultCode();
                    if (rc != 0)
                    {
                        IVirtualBoxErrorInfo info = progress.getErrorInfo();
                        String text = info != null ? info.getText() : progress.getDescription() + " failed";
                        throw new VBoxApiException(text, rc, null);
                    }
                    safeRun(cleanup);
                    done.complete(null);
                }
                catch (Throwable t)
                {
                    safeRun(cleanup);
                    done.completeExceptionally(translate(t));
                }
            }
        };
        api.execute(poll);
        return done;
    }

    private void drainEvents(Consumer<VmEvent> sink)
    {
        try
        {
            IEvent ev;
            while ((ev = eventSource.getEvent(listener, 0)) != null)
            {
                VmEvent translated = translate(ev);
                eventSource.eventProcessed(listener, ev);
                if (translated != null)
                    sink.accept(translated);
            }
        }
        catch (RuntimeException e)
        {
            /* Keep polling; a transient failure must not kill the scheduled task. */
            System.err.println("vbox-api: event poll failed: " + e);
        }
    }

    private static VmEvent translate(IEvent ev)
    {
        VBoxEventType type = ev.getType();
        switch (type)
        {
            case OnMachineStateChanged:
            {
                IMachineStateChangedEvent e = IMachineStateChangedEvent.queryInterface(ev);
                return new VmEvent.StateChanged(e.getMachineId(), VmState.fromMain(e.getState().name()));
            }
            case OnMachineRegistered:
            {
                IMachineRegisteredEvent e = IMachineRegisteredEvent.queryInterface(ev);
                return new VmEvent.Registered(e.getMachineId(), e.getRegistered());
            }
            case OnSessionStateChanged:
            {
                ISessionStateChangedEvent e = ISessionStateChangedEvent.queryInterface(ev);
                return new VmEvent.SessionChanged(e.getMachineId(), e.getState().name());
            }
            case OnExtraDataChanged:
            {
                IExtraDataChangedEvent e = IExtraDataChangedEvent.queryInterface(ev);
                String machineId = e.getMachineId();
                return new VmEvent.ExtraDataChanged(machineId == null ? "" : machineId, e.getKey(), e.getValue());
            }
            case OnMachineDataChanged:
            case OnMachineGroupsChanged:
            case OnSnapshotTaken:
            case OnSnapshotDeleted:
            case OnSnapshotRestored:
            case OnSnapshotChanged:
                return new VmEvent.DataChanged(IMachineEvent.queryInterface(ev).getMachineId(), type.name());
            default:
                return null;
        }
    }

    private static VmInfo toInfo(IMachine m)
    {
        String id = m.getId();
        if (!m.getAccessible())
        {
            IVirtualBoxErrorInfo err = m.getAccessError();
            return new VmInfo(id, false, m.getSettingsFilePath(), VmState.INACCESSIBLE, "Unlocked", "", 0, 0,
                              List.of("/"), "", m.getSettingsFilePath(), err != null ? err.getText() : "",
                              0, "", false);
        }
        ISnapshot current = m.getCurrentSnapshot();
        return new VmInfo(id, true, m.getName(), VmState.fromMain(m.getState().name()),
                          m.getSessionState().name(), m.getOSTypeId(), m.getMemorySize(), m.getCPUCount(),
                          List.copyOf(m.getGroups()), m.getDescription(), m.getSettingsFilePath(), "",
                          m.getSnapshotCount(), current != null ? current.getName() : "",
                          m.getCurrentStateModified());
    }

    private static SnapshotInfo toSnapshot(ISnapshot s, String currentId)
    {
        List<SnapshotInfo> children = new ArrayList<>();
        for (ISnapshot c : s.getChildren())
            children.add(toSnapshot(c, currentId));
        String id = s.getId();
        return new SnapshotInfo(id, s.getName(), s.getDescription(), s.getTimeStamp(), s.getOnline(),
                                id.equals(currentId), List.copyOf(children));
    }

    private <T> CompletableFuture<T> call(Callable<T> body)
    {
        CompletableFuture<T> f = new CompletableFuture<>();
        if (closed.get())
        {
            f.completeExceptionally(new IllegalStateException("client closed"));
            return f;
        }
        api.execute(() ->
        {
            try
            {
                f.complete(body.call());
            }
            catch (Throwable t)
            {
                f.completeExceptionally(translate(t));
            }
        });
        return f;
    }

    private static Throwable translate(Throwable t)
    {
        if (t instanceof VBoxException e)
        {
            IVirtualBoxErrorInfo info = null;
            try
            {
                info = e.getVirtualBoxErrorInfo();
            }
            catch (RuntimeException ignored)
            {
                /* Fall back to the exception text. */
            }
            String text = info != null && info.getText() != null && !info.getText().isBlank() ? info.getText()
                                                                                             : e.getMessage();
            return new VBoxApiException(text, e.getResultCode(), e);
        }
        return t;
    }

    private static void safeRun(Runnable r)
    {
        try
        {
            r.run();
        }
        catch (RuntimeException ignored)
        {
            /* Cleanup (unlockMachine) failing must not mask the real result. */
        }
    }
}
