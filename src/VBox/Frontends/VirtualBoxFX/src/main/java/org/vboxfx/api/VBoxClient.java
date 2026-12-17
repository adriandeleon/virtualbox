package org.vboxfx.api;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import org.virtualbox_7_3.IConsole;
import org.virtualbox_7_3.IEvent;
import org.virtualbox_7_3.IEventListener;
import org.virtualbox_7_3.IEventSource;
import org.virtualbox_7_3.IMachine;
import org.virtualbox_7_3.IMachineEvent;
import org.virtualbox_7_3.IMachineRegisteredEvent;
import org.virtualbox_7_3.IMachineStateChangedEvent;
import org.virtualbox_7_3.IProgress;
import org.virtualbox_7_3.ISession;
import org.virtualbox_7_3.ISessionStateChangedEvent;
import org.virtualbox_7_3.IVirtualBox;
import org.virtualbox_7_3.IVirtualBoxErrorInfo;
import org.virtualbox_7_3.LockType;
import org.virtualbox_7_3.VBoxEventType;
import org.virtualbox_7_3.VBoxException;
import org.virtualbox_7_3.VirtualBoxManager;

/**
 * The only class that touches the generated Main API bindings.
 *
 * Threading model: every Main API call, including event polling, runs on one
 * dedicated "vbox-api" thread. Results come back as CompletableFutures holding
 * plain values (VmInfo, VmEvent), which callers hand to the JavaFX thread.
 * This keeps the XPCOM bridge single-threaded, which is the configuration the
 * glue is known to handle; whether it is safe to call from several threads is
 * still an open question for later phases.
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
            VBoxEventType.OnSnapshotChanged);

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
            return track(progress, percent, () -> session.unlockMachine());
        }).thenCompose(f -> f);
    }

    /** Presses the virtual ACPI power button; the guest decides whether to shut down. */
    public CompletableFuture<Void> acpiShutdown(String id)
    {
        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            vbox.findMachine(id).lockMachine(session, LockType.Shared);
            try
            {
                runningConsole(session).powerButton();
            }
            finally
            {
                session.unlockMachine();
            }
            return null;
        });
    }

    public CompletableFuture<Void> powerOff(String id, DoubleConsumer percent)
    {
        return withConsole(id, percent, console -> console.powerDown());
    }

    public CompletableFuture<Void> saveState(String id, DoubleConsumer percent)
    {
        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            vbox.findMachine(id).lockMachine(session, LockType.Shared);
            IProgress progress;
            try
            {
                progress = session.getMachine().saveState();
            }
            catch (RuntimeException e)
            {
                session.unlockMachine();
                throw e;
            }
            return track(progress, percent, () -> session.unlockMachine());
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

    private interface ConsoleOp { IProgress apply(IConsole console); }

    private CompletableFuture<Void> withConsole(String id, DoubleConsumer percent, ConsoleOp op)
    {
        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            vbox.findMachine(id).lockMachine(session, LockType.Shared);
            IProgress progress;
            try
            {
                progress = op.apply(runningConsole(session));
            }
            catch (RuntimeException e)
            {
                session.unlockMachine();
                throw e;
            }
            return track(progress, percent, () -> session.unlockMachine());
        }).thenCompose(f -> f);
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
                              List.of(), "", m.getSettingsFilePath(), err != null ? err.getText() : "");
        }
        return new VmInfo(id, true, m.getName(), VmState.fromMain(m.getState().name()),
                          m.getSessionState().name(), m.getOSTypeId(), m.getMemorySize(), m.getCPUCount(),
                          List.copyOf(m.getGroups()), m.getDescription(), m.getSettingsFilePath(), "");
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
