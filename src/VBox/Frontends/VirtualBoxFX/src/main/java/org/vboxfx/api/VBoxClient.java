package org.vboxfx.api;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.virtualbox_7_3.AccessMode;
import org.virtualbox_7_3.AdditionsFacilityStatus;
import org.virtualbox_7_3.AdditionsFacilityType;
import org.virtualbox_7_3.AudioControllerType;
import org.virtualbox_7_3.AudioDriverType;
import org.virtualbox_7_3.AuthType;
import org.virtualbox_7_3.BitmapFormat;
import org.virtualbox_7_3.CPUArchitecture;
import org.virtualbox_7_3.CPUPropertyTypeX86;
import org.virtualbox_7_3.ChipsetType;
import org.virtualbox_7_3.CleanupMode;
import org.virtualbox_7_3.ClipboardMode;
import org.virtualbox_7_3.BandwidthGroupType;
import org.virtualbox_7_3.DeviceType;
import org.virtualbox_7_3.DnDMode;
import org.virtualbox_7_3.FirmwareType;
import org.virtualbox_7_3.GraphicsControllerType;
import org.virtualbox_7_3.GraphicsFeature;
import org.virtualbox_7_3.GuestMonitorStatus;
import org.virtualbox_7_3.Holder;
import org.virtualbox_7_3.CloneMode;
import org.virtualbox_7_3.CloneOptions;
import org.virtualbox_7_3.ExportOptions;
import org.virtualbox_7_3.HWVirtExPropertyType;
import org.virtualbox_7_3.IAppliance;
import org.virtualbox_7_3.ICertificate;
import org.virtualbox_7_3.IConsole;
import org.virtualbox_7_3.IDisplay;
import org.virtualbox_7_3.IDHCPServer;
import org.virtualbox_7_3.IEvent;
import org.virtualbox_7_3.IEventListener;
import org.virtualbox_7_3.IEventSource;
import org.virtualbox_7_3.IAudioAdapter;
import org.virtualbox_7_3.IBandwidthControl;
import org.virtualbox_7_3.IBandwidthGroup;
import org.virtualbox_7_3.IExtPack;
import org.virtualbox_7_3.IExtPackFile;
import org.virtualbox_7_3.IExtPackManager;
import org.virtualbox_7_3.IVirtualSystemDescription;
import org.virtualbox_7_3.ImportOptions;
import org.virtualbox_7_3.VirtualSystemDescriptionType;
import org.virtualbox_7_3.IExtraDataChangedEvent;
import org.virtualbox_7_3.IGraphicsAdapter;
import org.virtualbox_7_3.IGuestOSType;
import org.virtualbox_7_3.IHost;
import org.virtualbox_7_3.IHostUSBDevice;
import org.virtualbox_7_3.IHostNetworkInterface;
import org.virtualbox_7_3.HostNetworkInterfaceType;
import org.virtualbox_7_3.IHostOnlyNetwork;
import org.virtualbox_7_3.IMachine;
import org.virtualbox_7_3.IMachineDebugger;
import org.virtualbox_7_3.IMachineEvent;
import org.virtualbox_7_3.IMachineRegisteredEvent;
import org.virtualbox_7_3.IMachineStateChangedEvent;
import org.virtualbox_7_3.IMedium;
import org.virtualbox_7_3.IMediumAttachment;
import org.virtualbox_7_3.INATNetwork;
import org.virtualbox_7_3.INATEngine;
import org.virtualbox_7_3.INetworkAdapter;
import org.virtualbox_7_3.INvramStore;
import org.virtualbox_7_3.IPerformanceCollector;
import org.virtualbox_7_3.NetworkAdapterPromiscModePolicy;
import org.virtualbox_7_3.NATProtocol;
import org.virtualbox_7_3.IPlatformProperties;
import org.virtualbox_7_3.IPlatformX86;
import org.virtualbox_7_3.IProgress;
import org.virtualbox_7_3.IRecordingScreenSettings;
import org.virtualbox_7_3.IRecordingSettings;
import org.virtualbox_7_3.ISerialPort;
import org.virtualbox_7_3.ISession;
import org.virtualbox_7_3.ISessionStateChangedEvent;
import org.virtualbox_7_3.ISharedFolder;
import org.virtualbox_7_3.IUSBDeviceFilter;
import org.virtualbox_7_3.IUSBDeviceFilters;
import org.virtualbox_7_3.IVRDEServer;
import org.virtualbox_7_3.PortMode;
import org.virtualbox_7_3.RecordingFeature;
import org.virtualbox_7_3.RecordingVideoScalingMode;
import org.virtualbox_7_3.ISnapshot;
import org.virtualbox_7_3.IStorageController;
import org.virtualbox_7_3.ISystemProperties;
import org.virtualbox_7_3.IUSBController;
import org.virtualbox_7_3.IUefiVariableStore;
import org.virtualbox_7_3.IUnattended;
import org.virtualbox_7_3.IUpdateAgent;
import org.virtualbox_7_3.IVirtualBox;
import org.virtualbox_7_3.IVirtualBoxErrorInfo;
import org.virtualbox_7_3.KeyboardHIDType;
import org.virtualbox_7_3.LockType;
import org.virtualbox_7_3.MachineState;
import org.virtualbox_7_3.MediumState;
import org.virtualbox_7_3.MediumType;
import org.virtualbox_7_3.MediumVariant;
import org.virtualbox_7_3.NetworkAdapterType;
import org.virtualbox_7_3.NetworkAttachmentType;
import org.virtualbox_7_3.ParavirtProvider;
import org.virtualbox_7_3.PlatformArchitecture;
import org.virtualbox_7_3.PointingHIDType;
import org.virtualbox_7_3.ProcessorFeature;
import org.virtualbox_7_3.ProxyMode;
import org.virtualbox_7_3.SessionState;
import org.virtualbox_7_3.StorageBus;
import org.virtualbox_7_3.StorageControllerType;
import org.virtualbox_7_3.TpmType;
import org.virtualbox_7_3.UartType;
import org.virtualbox_7_3.UpdateChannel;
import org.virtualbox_7_3.USBControllerType;
import org.virtualbox_7_3.VBoxEventType;
import org.virtualbox_7_3.VBoxException;
import org.virtualbox_7_3.VMExecutionEngine;
import org.virtualbox_7_3.VirtualBoxManager;
import org.virtualbox_7_3.xpcom.IUnknown;

import org.mozilla.interfaces.nsISupports;
import org.mozilla.xpcom.XPCOMException;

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
    /** Main's name for the remote display server installed with VirtualBox itself, not by a pack. */
    public static final String BUILT_IN_VRDP = "Built-in-VBoxVRDP";

    private static final long EVENT_POLL_MS = 50;
    private static final long PROGRESS_POLL_MS = 100;
    /** NS_ERROR_NOT_IMPLEMENTED: a feature this host's build does not have. */
    private static final int E_NOTIMPL = 0x80004001;
    /** VBOX_E_OBJECT_NOT_FOUND from VirtualBox.xidl. */
    private static final int VBOX_E_OBJECT_NOT_FOUND = 0x80BB0001;
    /** VBOX_E_INVALID_VM_STATE from VirtualBox.xidl. */
    private static final int VBOX_E_INVALID_VM_STATE = 0x80BB0002;
    /** VBox/err.h; Main gives it as the result detail when the guest has locked a drive. */
    private static final int VERR_PDM_MEDIA_LOCKED = -2815;

    /** For IMachineDebugger::getCPULoad: the average over all of the machine's processors. */
    private static final long ALL_CPUS = 0x7fffffffL;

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
     * without a window, and "separate" runs it headless with a Qt window that
     * can be closed while the machine goes on.
     */
    public CompletableFuture<Void> start(String id, String frontend, DoubleConsumer percent)
    {
        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            IProgress progress = vbox.findMachine(id).launchVMProcess(session, frontend, displayEnvironment());
            return track(progress, percent, session::unlockMachine);
        }).thenCompose(f -> f);
    }

    /** The X display to open a VM window on: this app's, not the one VBoxSVC was started on. As the Qt manager. */
    private static List<String> displayEnvironment()
    {
        return Stream.of("DISPLAY", "XAUTHORITY").filter(v -> System.getenv(v) != null)
                     .map(v -> v + "=" + System.getenv(v)).toList();
    }

    /**
     * Shows a running machine's window. A machine without one, started
     * headless, gets a separate window that can be closed again.
     *
     * @return the native window still to be brought to the front, or 0 if
     *         there is nothing left to do (IMachine::showConsoleWindow)
     */
    public CompletableFuture<Long> show(String id, DoubleConsumer percent)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            if (m.getSessionState() == SessionState.Locked && m.canShowConsoleWindow())
                return CompletableFuture.completedFuture(m.showConsoleWindow());
            if (!"headless".equals(m.getSessionName()))
                throw new VBoxApiException("The virtual machine has no window to show.", VBOX_E_INVALID_VM_STATE, null);
            ISession session = mgr.getSessionObject();
            IProgress progress = m.launchVMProcess(session, "separate", displayEnvironment());
            return track(progress, percent, session::unlockMachine).thenApply(v -> 0L);
        }).thenCompose(f -> f);
    }

    public CompletableFuture<Void> pause(String id)
    {
        return withSession(id, LockType.Shared, p -> {}, s ->
        {
            runningConsole(s).pause();
            return null;
        });
    }

    public CompletableFuture<Void> resume(String id)
    {
        return withSession(id, LockType.Shared, p -> {}, s ->
        {
            runningConsole(s).resume();
            return null;
        });
    }

    /** Resets the machine like its reset button: the guest gets no chance to save anything. */
    public CompletableFuture<Void> reset(String id)
    {
        return withSession(id, LockType.Shared, p -> {}, s ->
        {
            runningConsole(s).reset();
            return null;
        });
    }

    /** Drops the saved state and its file; the machine is then powered off. */
    public CompletableFuture<Void> discardSavedState(String id)
    {
        return withSession(id, LockType.Write, p -> {}, s ->
        {
            s.getMachine().discardSavedState(true);
            return null;
        });
    }

    /**
     * Adds an existing machine, from its .vbox file, to the list.
     *
     * @return its id
     */
    public CompletableFuture<String> addMachine(String settingsFile)
    {
        return call(() ->
        {
            /* Main refuses a machine it knows, but names only the file. */
            for (IMachine other : vbox.getMachines())
                if (other.getSettingsFilePath().equals(settingsFile))
                    throw new VBoxApiException("This machine is already in the list"
                                               + (other.getAccessible() ? ", as \"" + other.getName() + "\"." : "."),
                                               0, null);
            IMachine m = vbox.openMachine(settingsFile, "");
            vbox.registerMachine(m);
            return m.getId();
        });
    }

    /**
     * Moves the machine's folder into folder: settings, logs, snapshots and
     * the disks in it that no other machine uses. Disks elsewhere stay where
     * they are. This is the Qt manager's "basic" move.
     */
    public CompletableFuture<Void> moveMachine(String id, String folder, DoubleConsumer percent)
    {
        return withSession(id, LockType.Write, percent, s ->
        {
            IMachine m = s.getMachine();
            Path target = Path.of(folder, m.getName());
            /* Main refuses this too, but with an error about its own clean-up. */
            if (target.equals(Path.of(m.getSettingsFilePath()).getParent()))
                throw new VBoxApiException("The virtual machine is already in " + folder + ".", 0, null);
            String[] there = target.toFile().list();
            if (there != null && there.length > 0)
                throw new VBoxApiException("The folder " + target + " already exists and is not empty.", 0, null);
            return m.moveTo(folder, "basic");
        });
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

    /**
     * Renames a snapshot and sets its description, as the Qt GUI's snapshot
     * details do: with a session on the machine held meanwhile (a shared one
     * while it runs). Main saves the settings file at each change.
     */
    public CompletableFuture<Void> editSnapshot(String id, String snapshotId, String name, String description)
    {
        return withSession(id, LockType.Shared, p -> {}, s ->
        {
            ISnapshot snapshot = s.getMachine().findSnapshot(snapshotId);
            if (!snapshot.getName().equals(name))
                snapshot.setName(name);
            if (!snapshot.getDescription().equals(description))
                snapshot.setDescription(description);
            return null;
        });
    }

    /** A snapshot's settings and the machine's current ones, for the Snapshots tab; see SnapshotDetails. */
    public CompletableFuture<SnapshotDetails> snapshotDetails(String id, String snapshotId)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            ISnapshot snapshot = m.findSnapshot(snapshotId);
            IMachine then = snapshot.getMachine();
            Map<String, String> bases = new HashMap<>();
            baseDisks(then, bases);
            baseDisks(m, bases);
            byte[] png = null;
            if (snapshot.getOnline())
            {
                try
                {
                    png = then.readSavedScreenshotToArray(0L, BitmapFormat.PNG, new Holder<>(), new Holder<>());
                }
                catch (VBoxException e)
                {
                    /* Saved without a screenshot. */
                }
            }
            return new SnapshotDetails(readSettings(then, Reading.SNAPSHOT), readSettings(m, Reading.FULL),
                                       Map.copyOf(bases), png == null || png.length == 0 ? null : png);
        });
    }

    /** What the Details tab shows of a machine. Does not lock it. */
    public CompletableFuture<MachineDetails> details(String id)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            Map<String, MachineDetails.Medium> media = new HashMap<>();
            for (IMediumAttachment a : m.getMediumAttachments())
            {
                IMedium medium = a.getMedium();
                if (medium != null)
                    media.put(medium.getLocation(), detailsMedium(medium));
            }
            return new MachineDetails(readSettings(m, Reading.OVERVIEW), osTypeName(m.getOSTypeId()),
                                      m.getEffectiveParavirtProvider().name(), Map.copyOf(media));
        });
    }

    /** A disk by its base image, as the Qt GUI shows it: after a snapshot the machine uses a differencing one. */
    private static MachineDetails.Medium detailsMedium(IMedium medium)
    {
        IMedium base = medium.getBase();
        boolean missing = isMissing(medium); /* First, as the size is not known until the medium has been checked. */
        return new MachineDetails.Medium(base.getName(), base.getType().name(), medium.getLogicalSize(),
                                         medium.getHostDrive(), missing);
    }

    /** Whether the medium, or one that it needs since a snapshot or a linked clone was made of it, cannot be read. */
    private static boolean isMissing(IMedium medium)
    {
        for (IMedium m = medium; m != null; m = m.getParent())
            /* Inaccessible: not checked since VBoxSVC started, or missing then; see mediumInfo. */
            if (m.getState() == org.virtualbox_7_3.MediumState.Inaccessible
                && m.refreshState() == org.virtualbox_7_3.MediumState.Inaccessible)
                return true;
        return false;
    }

    private String osTypeName(String osTypeId)
    {
        try
        {
            return vbox.getGuestOSType(osTypeId).getDescription();
        }
        catch (VBoxException e)
        {
            /* A type this version does not know. */
            return osTypeId;
        }
    }

    /**
     * The machine's first screen: as it is now while it runs, scaled to fit
     * into maxWidth x maxHeight; as it was when the state was saved, for a
     * saved one, in its own size. Null if there is nothing to show.
     */
    public CompletableFuture<ScreenImage> screen(String id, int maxWidth, int maxHeight)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            VmState state = VmState.fromMain(m.getState().name());
            if (state.hasSavedState())
                return savedScreen(m);
            if (!state.canShow())
                return null;
            ISession session = mgr.getSessionObject();
            m.lockMachine(session, LockType.Shared);
            try
            {
                IDisplay display = runningConsole(session).getDisplay();
                Holder<Long> w = new Holder<>(), h = new Holder<>();
                display.getScreenResolution(0L, w, h, new Holder<>(), new Holder<>(), new Holder<>(),
                                            new Holder<GuestMonitorStatus>());
                if (w.value == 0 || h.value == 0)
                    return null;
                ScreenImage.Size size = ScreenImage.fit(w.value, h.value, maxWidth, maxHeight);
                byte[] pixels = display.takeScreenShotToArray(0L, (long) size.width(), (long) size.height(),
                                                              BitmapFormat.BGRA);
                return pixels.length != size.width() * size.height() * 4 ? null
                       : new ScreenImage(size.width(), size.height(), pixels, null);
            }
            finally
            {
                safeRun(session::unlockMachine);
            }
        });
    }

    /**
     * What each of the machines uses, by id, with the same calls as the Qt
     * GUI's activity monitor. One that is not running, or cannot be read just
     * now, is left out. Takes a shared lock on each for the moment.
     */
    public CompletableFuture<Map<String, VmActivity>> activity(List<String> ids)
    {
        return call(() ->
        {
            Map<String, VmActivity> out = new HashMap<>();
            for (String id : ids)
                try
                {
                    IMachine m = vbox.findMachine(id);
                    if (m.getState() == MachineState.Running)
                        out.put(id, activity(m));
                }
                catch (VBoxException | VBoxApiException e)
                {
                    /* It was stopped or removed meanwhile, or is still starting. */
                }
            return out;
        });
    }

    private VmActivity activity(IMachine m)
    {
        ISession session = mgr.getSessionObject();
        m.lockMachine(session, LockType.Shared);
        try
        {
            IConsole console = runningConsole(session);
            IMachineDebugger debugger = console.getDebugger();
            Holder<Long> guest = new Holder<>(), vmm = new Holder<>();
            debugger.getCPULoad(ALL_CPUS, guest, new Holder<>(), vmm);
            VmStatistics s = VmStatistics.parse(debugger.getStats(VmStatistics.PATTERN, false));
            long nanos = System.nanoTime();
            /* The last values stay in the collector when the Guest Additions stop. */
            Map<String, Double> memory = console.getGuest().getFacilityStatus(AdditionsFacilityType.VBoxService,
                                                                              new Holder<>())
                                         != AdditionsFacilityStatus.Active ? Map.of()
                                         : metrics(m, "Guest/RAM/Usage", "Guest/RAM/Usage/Total,Guest/RAM/Usage/Free");
            return new VmActivity(nanos, guest.value, vmm.value,
                                  memory.getOrDefault("Guest/RAM/Usage/Total", 0.0).longValue(),
                                  memory.getOrDefault("Guest/RAM/Usage/Free", 0.0).longValue(),
                                  s.networkReceived(), s.networkSent(), s.diskRead(), s.diskWritten(),
                                  s.usbRead(), s.usbWritten(), s.exits());
        }
        finally
        {
            safeRun(session::unlockMachine);
        }
    }

    /** The host's load. The first call makes VBoxSVC measure it, so the processor's comes a second or two later. */
    public CompletableFuture<HostActivity> hostActivity()
    {
        return call(() ->
        {
            IHost host = vbox.getHost();
            Map<String, Double> cpu = metrics(host, "CPU/Load", "CPU/Load/User,CPU/Load/Kernel");
            /* Only the root file system is there, as "FS/{/}/Usage" or with a drive's name. */
            Map<String, Double> disk = metrics(host, "FS/*", "FS/*/Total,FS/*/Free");
            return new HostActivity(cpu.getOrDefault("CPU/Load/User", -1.0), cpu.getOrDefault("CPU/Load/Kernel", -1.0),
                                    host.getMemorySize(), host.getMemoryAvailable(),
                                    endingWith(disk, "/Total"), endingWith(disk, "/Free"));
        });
    }

    private static long endingWith(Map<String, Double> metrics, String end)
    {
        return metrics.entrySet().stream().filter(e -> e.getKey().endsWith(end)).findFirst()
                      .map(e -> e.getValue().longValue()).orElse(-1L);
    }

    /**
     * The latest values of an object's metrics, by name. Those that nobody has
     * turned on yet are turned on, every second, as the Qt GUI does; others
     * keep the interval they have, which "VBoxManage metrics" can set.
     *
     * @param base  which ones to turn on
     * @param names which values to return, separated by commas
     */
    private Map<String, Double> metrics(IUnknown object, String base, String names)
    {
        IPerformanceCollector collector = vbox.getPerformanceCollector();
        /*
         * Not IPerformanceCollector::queryMetricsData of the glue: it fails on
         * the returned objects, as its IUnknown has no nsISupports constructor.
         */
        String[][] found = new String[1][];
        long[][] scales = new long[1][], indices = new long[1][], lengths = new long[1][];
        int[] data;
        try
        {
            data = collector.getTypedWrapped().queryMetricsData(
                    1, new String[] { names }, 1, new nsISupports[] { (nsISupports) object.getWrapped() },
                    null, found, null, new nsISupports[1][], null, new String[1][], null, scales,
                    null, new long[1][], null, indices, null, lengths, null);
        }
        catch (XPCOMException e)
        {
            throw new VBoxException(e.getMessage(), e); /* As the glue does. */
        }
        Map<String, Double> values = new HashMap<>();
        for (int i = 0; i < found[0].length; i++)
            /* "CPU/Load/User:avg" and the like are over several values. */
            if (lengths[0][i] > 0 && found[0][i].indexOf(':') < 0)
                values.put(found[0][i], data[(int) (indices[0][i] + lengths[0][i] - 1)] / (double) scales[0][i]);
        List<IUnknown> objects = List.of(object);
        if (values.isEmpty()
            && collector.getMetrics(List.of(names), objects).stream().anyMatch(x -> x.getPeriod() == 0))
            collector.setupMetrics(List.of(base), objects, 1L, 1L);
        return values;
    }

    private static ScreenImage savedScreen(IMachine m)
    {
        Holder<Long> w = new Holder<>(), h = new Holder<>();
        byte[] png;
        try
        {
            png = m.readSavedScreenshotToArray(0L, BitmapFormat.PNG, w, h);
        }
        catch (VBoxException e)
        {
            /* Saved without a screenshot. */
            return null;
        }
        return png == null || png.length == 0 ? null
               : new ScreenImage(w.value.intValue(), h.value.intValue(), null, png);
    }

    /** Each hard disk's location and the name of its base image. */
    private static void baseDisks(IMachine m, Map<String, String> out)
    {
        for (IMediumAttachment a : m.getMediumAttachments())
        {
            IMedium medium = a.getMedium();
            if (medium != null && a.getType() == DeviceType.HardDisk)
                out.put(medium.getLocation(), medium.getBase().getName());
        }
    }

    /* ------------------------------------------------------------------ */
    /* Settings                                                           */
    /* ------------------------------------------------------------------ */

    /** The machine's editable settings, with its temporary shared folders while it runs. */
    public CompletableFuture<MachineSettings> machineSettings(String id)
    {
        return call(() -> readSettings(vbox.findMachine(id), Reading.FULL));
    }

    /**
     * What the settings dialog may change on this machine now; used to check
     * that nothing changed since the dialog opened.
     */
    private SettingsOptions.Access access(IMachine m)
    {
        return SettingsOptions.Access.of(VmState.fromMain(m.getState().name()),
                                         m.getSessionState() == SessionState.Unlocked);
    }

    /** What the settings dialog may offer for the machine, and whether it can be edited now. */
    public CompletableFuture<SettingsOptions> settingsOptions(String id)
    {
        return call(() -> readOptions(vbox.findMachine(id)));
    }

    /**
     * Writes the settings that differ between before and after, then saves
     * them. A machine that is off or saved is write-locked; a running one is
     * changed through a shared lock on its session, as the Qt GUI does, and
     * Main passes each change on to the running machine. If any change is
     * refused, none of them is kept: temporary shared folders and discs are
     * put back, the session's changes are discarded and the error is
     * reported. Two exceptions, where the rest is kept and the error says so:
     * a running machine takes the new execution cap or clipboard mode but
     * refuses what follows it (Main has saved the rest by then), and the
     * steps that run after the save (see liveSteps) fail.
     *
     * @param access what the dialog let the user change; if the machine's
     *               state allows something else now (it was started or
     *               stopped meanwhile), nothing is written
     * @param force  drives whose disc is changed even though the guest has
     *               locked them, as named by a MediumLockedException, which
     *               this fails with when a locked drive is not in it
     */
    public CompletableFuture<Void> applySettings(String id, MachineSettings before, MachineSettings after,
                                                 SettingsOptions.Access access, Set<String> force)
    {
        return call(() ->
        {
            IMachine machine = vbox.findMachine(id);
            SettingsOptions.Access now = access(machine);
            if (now != access)
                throw new VBoxApiException("The machine was " + (now == SettingsOptions.Access.RUNNING ? "started"
                                                                 : "stopped or changed state")
                                           + " while its settings were open. Nothing was saved; "
                                           + "open Settings again.", 0, null);
            boolean running = access == SettingsOptions.Access.RUNNING;
            ISession session = mgr.getSessionObject();
            machine.lockMachine(session, running ? LockType.Shared : LockType.Write);
            try
            {
                IMachine sm = session.getMachine();
                List<IMedium> created = new ArrayList<>();
                List<Runnable> undo = new ArrayList<>();
                MachineSettings.General g0 = before.general(), g1 = after.general();
                boolean savedByMain = false;
                String last = "";
                List<String> failed = new ArrayList<>();
                try
                {
                    /* Removals first and additions last, so that moving a folder between permanent and
                       temporary never has two of the same name (a temporary one hides the other). */
                    IConsole console = running ? session.getConsole() : null;
                    if (running)
                        removeTemporaryFolders(console, before.sharedFolders(), after.sharedFolders(), undo);
                    writeSettings(sm, before, after, created, running ? undo : null, force);
                    if (running)
                        addTemporaryFolders(console, before.sharedFolders(), after.sharedFolders(), undo);
                    writePortForwards(sm, before.network(), after.network(), running ? undo : null);
                    writeSecureBoot(sm, before.system(), after.system());
                    /* On a running machine Main saves the settings as soon as the execution cap, clipboard or
                       drag-and-drop mode changes, which commits every change made so far; so these come last,
                       and anything refused before them can still be rolled back. */
                    if (before.system().executionCap() != after.system().executionCap())
                    {
                        sm.setCPUExecutionCap(after.system().executionCap());
                        savedByMain = running;
                    }
                    if (!g0.clipboard().equals(g1.clipboard()))
                    {
                        last = "The shared clipboard";
                        sm.getClipboard().setMode(ClipboardMode.valueOf(g1.clipboard()));
                        savedByMain = running;
                    }
                    if (!g0.dragAndDrop().equals(g1.dragAndDrop()))
                    {
                        last = "Drag and drop";
                        sm.setDnDMode(DnDMode.valueOf(g1.dragAndDrop()));
                    }
                    last = "The last settings";
                    sm.saveSettings();
                }
                catch (RuntimeException e)
                {
                    /* Only these can fail after Main saved everything before them: keep the rest, as it is
                       saved and in effect, and say so. */
                    if (savedByMain)
                        failed.add(last + " could not be changed: " + translate(e).getMessage());
                    else
                    {
                        for (Runnable u : undo.reversed())
                            safeRun(u);
                        safeRun(sm::discardSettings);
                        /* Disks made for this save would otherwise be left registered and on disk. */
                        for (IMedium disk : created)
                        {
                            safeRun(() -> disk.deleteStorage().waitForCompletion(-1));
                            safeRun(disk::close);
                        }
                        throw e;
                    }
                }
                writeWindow(sm, before.window(), after.window(), failed);
                if (running)
                    liveSteps(sm, before, after, created, failed);
                if (!failed.isEmpty())
                    throw new VBoxApiException(String.join("\n", failed) + "\nThe other changes were saved.", 0, null);
            }
            finally
            {
                safeRun(session::unlockMachine);
            }
            return null;
        });
    }

    /**
     * The changes to a running machine that nothing can take back, made once
     * everything else is saved: hot-plugging, and starting or stopping the
     * recording. Detaching a disk that was attached in the same session
     * leaves Main believing that the machine still uses it (i_commitMedia
     * only drops disks attached before), so an undo is no option; instead
     * each step is saved by itself. Main undoes a step it refuses. The others
     * are still tried; those that fail are added to failed.
     */
    private void liveSteps(IMachine sm, MachineSettings before, MachineSettings after, List<IMedium> created,
                           List<String> failed)
    {
        Map<String, MachineSettings.Controller> old = new HashMap<>();
        for (MachineSettings.Controller c : before.storage())
            old.put(c.name(), c);
        for (MachineSettings.Controller c1 : after.storage())
            for (MachineSettings.Attachment a0 : old.get(c1.name()).attachments())
                if (staying(a0, c1) == null)
                    liveStep(sm, deviceName(a0) + " could not be removed", failed,
                             () -> sm.detachDevice(c1.name(), a0.port(), a0.device()));
        for (MachineSettings.Controller c1 : after.storage())
            for (MachineSettings.Attachment a1 : c1.attachments())
            {
                if (old.get(c1.name()).attachments().stream().anyMatch(a0 -> staying(a0, c1) == a1))
                    continue;
                DeviceType type = DeviceType.valueOf(a1.type());
                IMedium disk = created.stream().filter(d -> d.getLocation().equals(a1.mediumLocation()))
                                      .findFirst().orElse(null);
                /* Main marks a device attached now as hot-pluggable by itself. */
                boolean done = liveStep(sm, deviceName(a1) + " could not be added", failed, () ->
                {
                    sm.attachDevice(c1.name(), a1.port(), a1.device(), type,
                                    disk != null ? disk : openMedium(a1, type));
                    if (type == DeviceType.DVD && a1.tempEject())
                        sm.temporaryEjectDevice(c1.name(), a1.port(), a1.device(), true);
                });
                if (!done && disk != null)
                {
                    safeRun(() -> disk.deleteStorage().waitForCompletion(-1));
                    safeRun(disk::close);
                }
            }

        /* Detaching needs the guest to let the processor go, so it can fail where attaching does not. */
        List<Long> cpus0 = before.system().attachedCpus(), cpus1 = after.system().attachedCpus();
        for (long id : cpus0)
            if (!cpus1.contains(id))
                liveStep(sm, "Processor " + id + " could not be detached", failed, () -> sm.hotUnplugCPU(id));
        for (long id : cpus1)
            if (!cpus0.contains(id))
                liveStep(sm, "Processor " + id + " could not be attached", failed, () -> sm.hotPlugCPU(id));

        boolean record = after.recording().enabled();
        if (before.recording().enabled() != record)
            liveStep(sm, "Recording could not be " + (record ? "started" : "stopped"), failed, () ->
            {
                IRecordingSettings rs = sm.getRecordingSettings();
                /* Either may be so already: recording can be started and stopped without saving it. */
                if (record == recordsNow(rs))
                    return;
                if (!record)
                {
                    rs.stop();
                    return;
                }
                try
                {
                    rs.start();
                }
                catch (VBoxException e)
                {
                    /* Saved as on a moment ago; the next start would try, and fail, again. */
                    safeRun(() -> rs.setEnabled(false));
                    safeRun(sm::saveSettings);
                    throw e;
                }
            });
    }

    /**
     * The window's settings, once the others are saved: Main saves every
     * change of extra data at once, and with it whatever else the session has
     * changed, which could then not be taken back any more.
     */
    private void writeWindow(IMachine sm, WindowSettings before, WindowSettings after, List<String> failed)
    {
        try
        {
            for (Map.Entry<String, String> e : after.changesFrom(before).entrySet())
            {
                String key = e.getKey(), value = e.getValue();
                boolean global = value.isEmpty() && !nonNull(vbox.getExtraData(key)).isEmpty();
                if (global && WindowSettings.explicitDefault(key) == null)
                {
                    /* Only the close hook has no such value. */
                    failed.add("The global extra data runs a close hook for every machine; one machine cannot run "
                               + "none.");
                    continue;
                }
                sm.setExtraData(key, global ? WindowSettings.explicitDefault(key) : value);
            }
        }
        catch (RuntimeException e)
        {
            failed.add("The user interface settings could not be changed: " + translate(e).getMessage());
        }
    }

    /** Runs and saves one of liveSteps' steps; adds what went wrong to failed and returns false if Main refuses it. */
    private static boolean liveStep(IMachine sm, String failure, List<String> failed, Runnable step)
    {
        try
        {
            step.run();
            sm.saveSettings();
            return true;
        }
        catch (RuntimeException e)
        {
            failed.add(failure + ": " + translate(e).getMessage());
            safeRun(sm::discardSettings);
            return false;
        }
    }

    private static String deviceName(MachineSettings.Attachment a)
    {
        return !a.mediumName().isEmpty() ? a.mediumName() : a.type().equals("Floppy") ? "The floppy drive"
                                                            : "The optical drive";
    }

    /** Whether a running machine records now, and to which files. */
    public CompletableFuture<RecordingState> recordingState(String id)
    {
        return call(() ->
        {
            ISession session = mgr.getSessionObject();
            vbox.findMachine(id).lockMachine(session, LockType.Shared);
            try
            {
                runningConsole(session);
                IRecordingSettings rs = session.getMachine().getRecordingSettings();
                return new RecordingState(recordsNow(rs), rs.getScreens().stream()
                                                            .filter(IRecordingScreenSettings::getEnabled)
                                                            .map(s -> text(s.getFilename())).toList());
            }
            finally
            {
                safeRun(session::unlockMachine);
            }
        });
    }

    /**
     * Starts or stops recording a running machine for now, with the options
     * of its Recording settings; whether it records when it next starts does
     * not change. Starting replaces the files of an earlier recording.
     */
    public CompletableFuture<Void> record(String id, boolean on)
    {
        return withSession(id, LockType.Shared, p -> {}, s ->
        {
            runningConsole(s);
            IRecordingSettings rs = s.getMachine().getRecordingSettings();
            if (!on)
            {
                rs.stop();
                return null;
            }
            /* Main leaves its enabled flag set after this, without saving it; but the next save of any setting
               would keep it, and the machine would then overwrite the recording when it next starts. */
            boolean enabled = rs.getEnabled();
            try
            {
                rs.start();
            }
            finally
            {
                if (!enabled)
                    safeRun(() -> rs.setEnabled(false));
            }
            return null;
        });
    }

    /** Main keeps a recording's progress object after it ended, completed or canceled; there is none at first. */
    private static boolean recordsNow(IRecordingSettings rs)
    {
        try
        {
            IProgress p = rs.getProgress();
            return !p.getCompleted() && !p.getCanceled();
        }
        catch (VBoxException e)
        {
            return false;
        }
    }

    /* ------------------------------------------------------------------ */
    /* Clone, export, import                                              */
    /* ------------------------------------------------------------------ */

    /** Appliances read by readAppliance and not yet imported or discarded; API thread only. */
    private final Map<String, IAppliance> appliances = new HashMap<>();

    /**
     * Clones a machine's current state or one of its snapshots (and
     * snapshots, by scope); returns the clone's id once registered.
     */
    public CompletableFuture<String> cloneVm(CloneSpec spec, DoubleConsumer percent)
    {
        CompletableFuture<Void> base = CompletableFuture.completedFuture(null);
        if (spec.linked() && !spec.fromSnapshot())
            base = call(() -> vbox.findMachine(spec.sourceId()).getName())
                    .thenCompose(source -> takeSnapshot(spec.sourceId(), "Linked Base for " + source + " and "
                                                                         + spec.name(), "", p -> {}));
        return base.thenCompose(v -> call(() ->
        {
            IMachine src = vbox.findMachine(spec.sourceId());
            List<String> groups = src.getGroups();
            /* A linked clone is made from a snapshot (the one chosen, or the one just taken), so its disks
               become differencing images. */
            IMachine from = spec.fromSnapshot() ? src.findSnapshot(spec.snapshotId()).getMachine()
                          : spec.linked() ? src.getCurrentSnapshot().getMachine() : src;
            String group = groups.isEmpty() || groups.getFirst().equals("/") ? "" : groups.getFirst();
            String settings = vbox.composeMachineFilename(spec.name(), group, "", spec.baseFolder());
            IMachine clone = vbox.createMachine(settings, spec.name(), src.getPlatform().getArchitecture(), groups,
                                                "", "", "", "", "");
            List<CloneOptions> options = new ArrayList<>();
            switch (spec.macs())
            {
                case KEEP_ALL -> options.add(CloneOptions.KeepAllMACs);
                case KEEP_NAT -> options.add(CloneOptions.KeepNATMACs);
                case NEW -> { }
            }
            if (spec.keepDiskNames())
                options.add(CloneOptions.KeepDiskNames);
            if (spec.keepHardwareUuids())
                options.add(CloneOptions.KeepHwUUIDs);
            if (spec.linked())
                options.add(CloneOptions.Link);
            CloneMode mode = spec.linked() ? CloneMode.MachineState : CloneMode.valueOf(spec.scope());
            return track(from.cloneTo(clone, mode, options), percent, () -> {})
                    .thenCompose(x -> call(() ->
                    {
                        vbox.registerMachine(clone);
                        return clone.getId();
                    }));
        })).thenCompose(f -> f);
    }

    /** Writes the machines to an OVF or OVA file. */
    public CompletableFuture<Void> exportAppliance(ExportSpec spec, DoubleConsumer percent)
    {
        return call(() ->
        {
            IAppliance app = vbox.createAppliance();
            for (String id : spec.machineIds())
                vbox.findMachine(id).exportTo(app, spec.path());
            /* exportTo adds one description per machine, in the order called. */
            List<IVirtualSystemDescription> descriptions = app.getVirtualSystemDescriptions();
            for (int i = 0; i < descriptions.size() && i < spec.machineIds().size(); i++)
            {
                ExportSpec.Details details = spec.details().get(spec.machineIds().get(i));
                if (details != null)
                    describe(descriptions.get(i), details);
            }
            List<ExportOptions> options = new ArrayList<>();
            if (spec.manifest())
                options.add(ExportOptions.CreateManifest);
            if (spec.includeIsos())
                options.add(ExportOptions.ExportDVDImages);
            switch (spec.macs())
            {
                case NEW -> options.add(ExportOptions.StripAllMACs);
                case KEEP_NAT -> options.add(ExportOptions.StripAllNonNATMACs);
                case KEEP_ALL -> { }
            }
            return track(app.write(spec.format(), options, spec.path()), percent, () -> {});
        }).thenCompose(f -> f);
    }

    /** Reads and interprets an OVF or OVA file; the result is held until imported or discarded. */
    public CompletableFuture<ApplianceInfo> readAppliance(String path, DoubleConsumer percent)
    {
        IAppliance[] app = new IAppliance[1];
        return call(() ->
        {
            app[0] = vbox.createAppliance();
            return track(app[0].read(path), percent, () -> {});
        }).thenCompose(f -> f).thenCompose(v -> call(() ->
        {
            app[0].interpret();
            List<ApplianceInfo.VirtualSystem> systems = new ArrayList<>();
            List<IVirtualSystemDescription> descriptions = app[0].getVirtualSystemDescriptions();
            for (int i = 0; i < descriptions.size(); i++)
            {
                Holder<List<VirtualSystemDescriptionType>> types = new Holder<>();
                Holder<List<String>> refs = new Holder<>();
                Holder<List<String>> ovf = new Holder<>();
                Holder<List<String>> vb = new Holder<>();
                Holder<List<String>> extra = new Holder<>();
                descriptions.get(i).getDescription(types, refs, ovf, vb, extra);
                List<ApplianceInfo.Item> items = new ArrayList<>();
                for (int j = 0; j < types.value.size(); j++)
                    items.add(new ApplianceInfo.Item(types.value.get(j).name(), nonNull(ovf.value.get(j)),
                                                     nonNull(vb.value.get(j)), nonNull(extra.value.get(j)), true));
                systems.add(new ApplianceInfo.VirtualSystem(i, List.copyOf(items)));
            }
            String token = java.util.UUID.randomUUID().toString();
            appliances.put(token, app[0]);
            /* Main checks disk ports against the x86 limits, whatever the machine (ApplianceImplImport). */
            IPlatformProperties pp = vbox.getPlatformProperties(PlatformArchitecture.x86);
            List<ApplianceInfo.DeviceType> nics =
                    pp.getSupportedNetworkAdapterTypes().stream()
                      .map(t -> new ApplianceInfo.DeviceType(String.valueOf(t.value()), t.name())).toList();
            /* The sound cards Qt's appliance editor offers. */
            List<ApplianceInfo.DeviceType> sound =
                    Stream.of(AudioControllerType.AC97, AudioControllerType.SB16, AudioControllerType.HDA)
                          .map(t -> new ApplianceInfo.DeviceType(String.valueOf(t.value()), t.name())).toList();
            Map<String, Long> ports = new HashMap<>();
            ports.put("HardDiskControllerIDE", pp.getMaxPortCountForStorageBus(StorageBus.IDE));
            ports.put("HardDiskControllerSATA", pp.getMaxPortCountForStorageBus(StorageBus.SATA));
            ports.put("HardDiskControllerSCSI", pp.getMaxPortCountForStorageBus(StorageBus.SCSI));
            ports.put("HardDiskControllerSAS", pp.getMaxPortCountForStorageBus(StorageBus.SAS));
            ports.put("HardDiskControllerVirtioSCSI", pp.getMaxPortCountForStorageBus(StorageBus.VirtioSCSI));
            ports.put("HardDiskControllerNVMe", pp.getMaxPortCountForStorageBus(StorageBus.PCIe));
            return new ApplianceInfo(token, path, List.copyOf(app[0].getWarnings()), List.copyOf(systems),
                                     certificate(app[0].getCertificate()), nics, sound, ports,
                                     vbox.getMachineGroups(), OvfDescriptor.virtualBoxSystems(Path.of(path)));
        }));
    }

    /** The appliance's signature, or null when it is not signed. */
    private static ApplianceInfo.Certificate certificate(ICertificate c)
    {
        if (c == null)
            return null;
        String key = AlgorithmNames.describe(nonNull(c.getPublicKeyAlgorithmOID()));
        String signature = AlgorithmNames.describe(nonNull(c.getSignatureAlgorithmOID()));
        String version = c.getVersionNumber() == null ? "" : c.getVersionNumber().name();
        return new ApplianceInfo.Certificate(nonNull(c.getFriendlyName()), Boolean.TRUE.equals(c.getSelfSigned()),
                                             Boolean.TRUE.equals(c.getTrusted()), Boolean.TRUE.equals(c.getExpired()),
                                             c.getIssuerName(), c.getSubjectName(),
                                             nonNull(c.getValidityPeriodNotBefore()),
                                             nonNull(c.getValidityPeriodNotAfter()), nonNull(c.getSerialNumber()),
                                             Boolean.TRUE.equals(c.getCertificateAuthority()), key, signature,
                                             version);
    }

    /**
     * Gives an exported machine the name, description, product section and
     * license the user chose. Main writes only entries that are not blank.
     */
    private static void describe(IVirtualSystemDescription description, ExportSpec.Details details)
    {
        Holder<List<VirtualSystemDescriptionType>> types = new Holder<>();
        Holder<List<String>> refs = new Holder<>();
        Holder<List<String>> ovf = new Holder<>();
        Holder<List<String>> vb = new Holder<>();
        Holder<List<String>> extra = new Holder<>();
        description.getDescription(types, refs, ovf, vb, extra);
        List<Boolean> enabled = new ArrayList<>();
        List<String> values = new ArrayList<>();
        List<String> extras = new ArrayList<>();
        for (int i = 0; i < types.value.size(); i++)
        {
            VirtualSystemDescriptionType type = types.value.get(i);
            String value = nonNull(vb.value.get(i));
            if (type == VirtualSystemDescriptionType.Name && !details.name().isBlank())
                value = details.name().strip();
            else if (type == VirtualSystemDescriptionType.Description)
                value = details.description();
            enabled.add(true);
            values.add(value);
            extras.add(nonNull(extra.value.get(i)));
        }
        description.setFinalValues(enabled, values, extras);
        addIfSet(description, VirtualSystemDescriptionType.Product, details.product());
        addIfSet(description, VirtualSystemDescriptionType.ProductUrl, details.productUrl());
        addIfSet(description, VirtualSystemDescriptionType.Vendor, details.vendor());
        addIfSet(description, VirtualSystemDescriptionType.VendorUrl, details.vendorUrl());
        addIfSet(description, VirtualSystemDescriptionType.Version, details.version());
        addIfSet(description, VirtualSystemDescriptionType.License, details.license());
    }

    private static void addIfSet(IVirtualSystemDescription description, VirtualSystemDescriptionType type, String value)
    {
        if (!value.isBlank())
            description.addDescription(type, value.strip(), "");
    }

    /**
     * Imports an appliance read by readAppliance with the UI's changes:
     * systems must have the same entries in the same order. The settings file
     * of each machine follows its (possibly changed) name and base folder.
     * Returns the new machines' ids.
     */
    public CompletableFuture<List<String>> importAppliance(String token, List<ApplianceInfo.VirtualSystem> systems,
                                                          MacPolicy macs, boolean toVdi, DoubleConsumer percent)
    {
        return call(() ->
        {
            IAppliance app = appliances.remove(token);
            if (app == null)
                throw new VBoxApiException("The appliance is no longer open; read it again.", 0, null);
            List<IVirtualSystemDescription> descriptions = app.getVirtualSystemDescriptions();
            for (ApplianceInfo.VirtualSystem system : systems)
            {
                List<Boolean> enabled = new ArrayList<>();
                List<String> values = new ArrayList<>();
                List<String> extras = new ArrayList<>();
                String settingsFile = vbox.composeMachineFilename(system.value("Name"),
                                                                  primaryGroup(system.value("PrimaryGroup")), "",
                                                                  system.value("BaseFolder"));
                for (ApplianceInfo.Item item : system.items())
                {
                    enabled.add(item.enabled());
                    values.add(item.type().equals("SettingsFile") ? settingsFile : item.value());
                    extras.add(item.extra());
                }
                descriptions.get(system.index()).setFinalValues(enabled, values, extras);
            }
            List<ImportOptions> options = new ArrayList<>();
            switch (macs)
            {
                case KEEP_ALL -> options.add(ImportOptions.KeepAllMACs);
                case KEEP_NAT -> options.add(ImportOptions.KeepNATMACs);
                case NEW -> { }
            }
            if (toVdi)
                options.add(ImportOptions.ImportToVDI);
            return track(app.importMachines(options), percent, () -> {})
                    .thenCompose(v -> call(() -> List.copyOf(app.getMachines())));
        }).thenCompose(f -> f);
    }

    /** Drops an appliance read by readAppliance without importing it. */
    public CompletableFuture<Void> discardAppliance(String token)
    {
        return call(() ->
        {
            appliances.remove(token);
            return null;
        });
    }

    private static String primaryGroup(String group)
    {
        return group.isEmpty() || group.equals("/") ? "" : group;
    }

    private static String nonNull(String s)
    {
        return s == null ? "" : s;
    }

    /* ------------------------------------------------------------------ */
    /* Tools: media                                                       */
    /* ------------------------------------------------------------------ */

    /** All registered media with the machines that use them. */
    public CompletableFuture<MediaList> media()
    {
        return call(() ->
        {
            Map<String, String> names = new HashMap<>();
            return new MediaList(mediaInfo(vbox.getHardDisks(), names), mediaInfo(vbox.getDVDImages(), names),
                                 mediaInfo(vbox.getFloppyImages(), names));
        });
    }

    /** Registers an existing image file. */
    public CompletableFuture<Void> addMedium(String path, String deviceType)
    {
        return call(() ->
        {
            DeviceType type = DeviceType.valueOf(deviceType);
            vbox.openMedium(path, type, type == DeviceType.HardDisk ? AccessMode.ReadWrite : AccessMode.ReadOnly,
                            false);
            return null;
        });
    }

    /** Creates a new hard disk image; the format follows the file extension (VDI, VMDK or VHD). */
    public CompletableFuture<Void> createDisk(String path, long bytes, boolean fixed, DoubleConsumer percent)
    {
        return createDisk(path, bytes, fixed, false, percent);
    }

    /**
     * As above; with split (VMDK only) the disk is kept in files of up to
     * 2 GB, and path names the one that lists them.
     */
    public CompletableFuture<Void> createDisk(String path, long bytes, boolean fixed, boolean split,
                                              DoubleConsumer percent)
    {
        return call(() ->
        {
            IMedium disk = vbox.createMedium(diskFormat(path), path, AccessMode.ReadWrite, DeviceType.HardDisk);
            return track(disk.createBaseStorage(bytes, variant(fixed, split)), percent, () -> {});
        }).thenCompose(f -> f);
    }

    private static List<MediumVariant> variant(boolean fixed, boolean split)
    {
        List<MediumVariant> v = new ArrayList<>(List.of(fixed ? MediumVariant.Fixed : MediumVariant.Standard));
        if (split)
            v.add(MediumVariant.VmdkSplit2G);
        return v;
    }

    /** One disk's IMedium::changeEncryption, as changeEncryption works it out. */
    private record EncryptionStep(IMedium disk, String name, String currentPassword, String cipher,
                                  String newPassword, String newPasswordId) {}

    /**
     * Encrypts, decrypts or re-encrypts the machine's hard disks from before
     * to after, as the Qt GUI's Disk Encryption tab does: one disk after the
     * other, percent counting all of them. A new password gets the machine's
     * name as its id, as in Qt. The machine must be powered off. Everything
     * is checked first (the current passwords, and what Main refuses), so a
     * mistake leaves every disk as it was; if a disk still fails, the rest
     * are left alone and the error names those that were done.
     */
    public CompletableFuture<Void> changeEncryption(String id, MachineSettings.DiskEncryption before,
                                                    MachineSettings.DiskEncryption after, DoubleConsumer percent)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            if (access(m) != SettingsOptions.Access.FULL)
                throw new VBoxApiException("The disks can be encrypted or decrypted only while the machine is "
                                           + "powered off.", 0, null);
            List<EncryptionStep> steps = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (IMediumAttachment a : m.getMediumAttachments())
            {
                IMedium disk = a.getMedium();
                if (a.getType() != DeviceType.HardDisk || disk == null || !seen.add(disk.getId()))
                    continue;
                EncryptionStep step = encryptionStep(disk, m.getName(), after);
                if (step != null)
                    steps.add(step);
            }
            return encryptFrom(steps, 0, after.enabled(), percent);
        }).thenCompose(f -> f);
    }

    /** What to do with one disk to have it as after asks, or null if it is so already; checks it first. */
    private static EncryptionStep encryptionStep(IMedium disk, String machineName,
                                                 MachineSettings.DiskEncryption after)
    {
        /* With snapshots, the disk attached is a differencing image named after its id: name the base. */
        String name = disk.getBase().getName();
        String[] old = encryptionOf(disk);
        String current = "";
        if (old != null)
        {
            current = after.currentPasswords().getOrDefault(old[1], "");
            if (current.isEmpty())
                throw new VBoxApiException("\"" + name + "\" needs its current password (\"" + old[1] + "\").", 0,
                                           null);
            try
            {
                disk.checkEncryptionPassword(current);
            }
            catch (VBoxException e)
            {
                throw new VBoxApiException("The current password \"" + old[1] + "\" is not the one of \"" + name
                                           + "\".", 0, null);
            }
        }
        String cipher = "", password = "", passwordId = "";
        if (after.enabled())
        {
            cipher = !after.cipher().isEmpty() ? after.cipher()
                     : old != null ? old[0] : MachineSettings.DiskEncryption.CIPHERS.getFirst();
            boolean newPassword = !after.newPassword().isEmpty();
            if (old != null && old[0].equals(cipher) && !newPassword)
                return null;
            if (old == null && !newPassword)
                throw new VBoxApiException("\"" + name + "\" is not encrypted yet: enter a new password to encrypt it "
                                           + "too.", 0, null);
            /* Main needs the cipher and a password even when only one of them changes. */
            password = newPassword ? after.newPassword() : current;
            passwordId = newPassword ? machineName : old[1];
        }
        else if (old == null)
            return null;
        /* Main's own conditions, here so that none of the disks is changed when one of them cannot be. */
        for (IMedium x = disk; x != null; x = x.getParent())
        {
            if (x.getMachineIds().size() > 1)
                throw new VBoxApiException("\"" + name + "\" cannot be encrypted or decrypted: it is attached to "
                                           + "other machines too.", 0, null);
            /* One line of snapshots is fine: Main encrypts every image in it. */
            if (x.getChildren().size() > (x == disk ? 0 : 1))
                throw new VBoxApiException("\"" + name + "\" cannot be encrypted or decrypted: its snapshots form "
                                           + "more than one branch.", 0, null);
        }
        return new EncryptionStep(disk, name, current, cipher, password, passwordId);
    }

    /** Runs steps from index i on, each once the one before is done. */
    private CompletableFuture<Void> encryptFrom(List<EncryptionStep> steps, int i, boolean encrypt,
                                                DoubleConsumer percent)
    {
        if (i == steps.size())
        {
            percent.accept(1.0);
            return CompletableFuture.completedFuture(null);
        }
        EncryptionStep step = steps.get(i);
        int count = steps.size();
        return call(() -> track(step.disk().changeEncryption(step.currentPassword(), step.cipher(),
                                                             step.newPassword(), step.newPasswordId()),
                                p -> percent.accept((i + p) / count), () -> {}))
                .thenCompose(f -> f)
                .exceptionallyCompose(t ->
                {
                    if (i == 0)
                        return CompletableFuture.failedFuture(t);
                    Throwable cause = t instanceof CompletionException && t.getCause() != null ? t.getCause() : t;
                    String done = String.join(", ", steps.subList(0, i).stream()
                                                          .map(x -> "\"" + x.name() + "\"").toList());
                    return CompletableFuture.failedFuture(new VBoxApiException(
                            (encrypt ? "Encrypting \"" : "Decrypting \"") + step.name() + "\" failed: "
                            + cause.getMessage() + "\n" + done + (i == 1 ? " was" : " were") + " done already; "
                            + "the disks after it were not changed.", 0, null));
                })
                .thenCompose(v -> encryptFrom(steps, i + 1, encrypt, percent));
    }

    /** The format a new disk at path gets: the one its extension names, VDI otherwise. */
    private static String diskFormat(String path)
    {
        String lower = path.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".vmdk") ? "VMDK" : lower.endsWith(".vhd") ? "VHD" : "VDI";
    }

    /** Grows a hard disk to bytes. Main refuses to shrink, and some formats cannot be resized. */
    public CompletableFuture<Void> resizeMedium(String id, long bytes, DoubleConsumer percent)
    {
        return call(() ->
        {
            IMedium disk = findMedium(id, DeviceType.HardDisk);
            /* Main keeps reporting the old size until the state is read again, as VBoxManage does. */
            return track(disk.resize(bytes), percent, () -> disk.refreshState());
        }).thenCompose(f -> f);
    }

    /**
     * Copies a hard disk to a new image at path in format (VDI, VMDK or VHD),
     * pre-allocated if fixed. A differencing disk is copied with its parents
     * merged in, as the Qt GUI does. A copy that fails is unregistered. An
     * existing file is refused here: cloning onto one crashes VBoxSVC
     * (seen with VBoxManage clonemedium as well, on 7.2.97 debug).
     */
    public CompletableFuture<Void> copyMedium(String id, String path, String format, boolean fixed,
                                              DoubleConsumer percent)
    {
        return copyMedium(id, "HardDisk", path, format, fixed, false, 0, percent);
    }

    /**
     * Copies a medium of deviceType (a DeviceType name) as above. An optical
     * or floppy image is copied byte for byte into a RAW image. For a hard
     * disk, split keeps a VMDK copy in files of up to 2 GB, and a newSize
     * above the disk's own makes the copy that big (IMedium::resizeAndCloneTo,
     * as Qt copies); 0 keeps the size.
     */
    public CompletableFuture<Void> copyMedium(String id, String deviceType, String path, String format,
                                              boolean fixed, boolean split, long newSize, DoubleConsumer percent)
    {
        return call(() ->
        {
            refuseExisting(path);
            DeviceType type = DeviceType.valueOf(deviceType);
            IMedium source = findMedium(id, type);
            boolean disk = type == DeviceType.HardDisk;
            IMedium target = vbox.createMedium(disk ? format : "RAW", path, AccessMode.ReadWrite, type);
            IProgress progress;
            try
            {
                /* RAW can only make fixed images. */
                List<MediumVariant> v = disk ? variant(fixed, split) : List.of(MediumVariant.Fixed);
                progress = disk && newSize > source.getLogicalSize()
                           ? source.resizeAndCloneTo(target, newSize, v, null)
                           : source.cloneTo(target, v, null);
            }
            catch (RuntimeException e)
            {
                safeRun(target::close);
                throw e;
            }
            return track(progress, percent, () -> {}).whenComplete((v, t) ->
            {
                if (t != null)
                    api.execute(() -> safeRun(target::close));
            });
        }).thenCompose(f -> f);
    }

    /** Moves (or renames) the medium's file; Main refuses while a running machine uses it. */
    public CompletableFuture<Void> moveMedium(String id, String deviceType, String path, DoubleConsumer percent)
    {
        return call(() ->
        {
            refuseExisting(path);
            return track(findMedium(id, DeviceType.valueOf(deviceType)).moveTo(path), percent, () -> {});
        }).thenCompose(f -> f);
    }

    private static void refuseExisting(String path)
    {
        if (new File(path).exists())
            throw new VBoxApiException("A file called " + new File(path).getName() + " is already in "
                                       + new File(path).getParent() + ".", 0, null);
    }

    /** Gives the space of zeroed blocks back to the host; VDI and VHD only. */
    public CompletableFuture<Void> compactMedium(String id, DoubleConsumer percent)
    {
        return call(() ->
        {
            IMedium disk = findMedium(id, DeviceType.HardDisk);
            /* As after a resize: the sizes are stale until the state is read again. */
            return track(disk.compact(), percent, () -> disk.refreshState());
        }).thenCompose(f -> f);
    }

    /** Changes the medium's type (a MediumType name) and description where they differ. */
    public CompletableFuture<Void> setMediumProperties(String id, String deviceType, String type, String description)
    {
        return call(() ->
        {
            IMedium m = findMedium(id, DeviceType.valueOf(deviceType));
            if (!m.getType().name().equals(type))
                m.setType(MediumType.valueOf(type));
            if (!Objects.requireNonNullElse(m.getDescription(), "").equals(description))
                m.setDescription(description);
            return null;
        });
    }

    /**
     * Detaches the medium from the current state of every machine using it
     * (ejects it, for optical and floppy images). Snapshots keep theirs. A
     * running machine's session is shared, which Qt's media manager does not
     * try; Main then unplugs a disk if its port can be hot-plugged.
     */
    public CompletableFuture<Void> releaseMedium(String id, String deviceType)
    {
        return call(() ->
        {
            IMedium medium = findMedium(id, DeviceType.valueOf(deviceType));
            for (String machineId : medium.getMachineIds())
            {
                IMachine m = vbox.findMachine(machineId);
                /* getSnapshotIds lists the machine's own id when its current state uses the medium. */
                if (!medium.getSnapshotIds(machineId).contains(machineId))
                    continue; /* Only snapshots use it. */
                ISession session = mgr.getSessionObject();
                m.lockMachine(session, access(m) == SettingsOptions.Access.RUNNING ? LockType.Shared : LockType.Write);
                try
                {
                    IMachine sm = session.getMachine();
                    for (IMediumAttachment a : sm.getMediumAttachments())
                    {
                        IMedium am = a.getMedium();
                        if (am == null || !am.getId().equals(medium.getId()))
                            continue;
                        if (a.getType() == DeviceType.HardDisk)
                            sm.detachDevice(a.getController(), a.getPort(), a.getDevice());
                        else
                            sm.unmountMedium(a.getController(), a.getPort(), a.getDevice(), false);
                    }
                    sm.saveSettings();
                }
                catch (RuntimeException e)
                {
                    safeRun(session.getMachine()::discardSettings);
                    throw e;
                }
                finally
                {
                    safeRun(session::unlockMachine);
                }
            }
            return null;
        });
    }

    /**
     * Unregisters the medium. With deleteFile (hard disks only) its file is
     * deleted too. Main refuses while any machine or snapshot uses it.
     */
    public CompletableFuture<Void> removeMedium(String id, String deviceType, boolean deleteFile,
                                                DoubleConsumer percent)
    {
        return call(() ->
        {
            IMedium medium = findMedium(id, DeviceType.valueOf(deviceType));
            if (deleteFile && medium.getDeviceType() == DeviceType.HardDisk)
                return track(medium.deleteStorage(), percent, () -> {});
            medium.close();
            return CompletableFuture.<Void>completedFuture(null);
        }).thenCompose(f -> f);
    }

    /* ------------------------------------------------------------------ */
    /* Tools: networks and extension packs                                */
    /* ------------------------------------------------------------------ */

    public CompletableFuture<List<NatNetworkInfo>> natNetworks()
    {
        return call(() -> vbox.getNATNetworks().stream()
                              .map(n -> new NatNetworkInfo(n.getNetworkName(), n.getNetwork(), n.getGateway(),
                                                           n.getEnabled(), n.getNeedDhcpServer(),
                                                           n.getIPv6Enabled(),
                                                           Objects.requireNonNullElse(n.getIPv6Prefix(), ""),
                                                           n.getAdvertiseDefaultIPv6RouteEnabled(),
                                                           natRules(n.getPortForwardRules4()),
                                                           natRules(n.getPortForwardRules6()),
                                                           loopbacks(n)))
                              .sorted(Comparator.comparing(NatNetworkInfo::name, String.CASE_INSENSITIVE_ORDER))
                              .toList());
    }

    /**
     * A NAT network rule as Main gives it: "name:tcp:[host IP]:host port:[guest IP]:guest port".
     * The IPs cannot hold a ']', so the fields are found from the end; a name may hold a ':'.
     */
    private static final Pattern NAT_RULE =
            Pattern.compile("(.*):(tcp|udp):\\[([^\\]]*)\\]:(\\d+):\\[([^\\]]*)\\]:(\\d+)");

    static List<MachineSettings.PortForward> natRules(List<String> rules)
    {
        List<MachineSettings.PortForward> out = new ArrayList<>();
        for (String r : rules)
        {
            Matcher m = NAT_RULE.matcher(r);
            if (!m.matches())
                continue;
            out.add(new MachineSettings.PortForward(m.group(1), m.group(2).toUpperCase(Locale.ROOT), m.group(3),
                                                    Integer.parseInt(m.group(4)), m.group(5),
                                                    Integer.parseInt(m.group(6))));
        }
        return out;
    }

    /**
     * Creates or changes a NAT network; oldName is null to create one. Main
     * saves each change at once and refuses the addresses and IPv6 settings
     * while a running machine uses the network (its rules it takes then).
     * An empty IPv6 prefix with IPv6 on means the one derived from the IPv4
     * prefix (NatNetworkInfo.derivedIPv6Prefix). The rules are brought from
     * what the network has now to n's, removals first, so a rule can take
     * over a name or host port another gives up.
     */
    public CompletableFuture<Void> saveNatNetwork(String oldName, NatNetworkInfo n)
    {
        return call(() ->
        {
            /* Main only refuses a duplicate name while a running machine uses the network. */
            if (!n.name().equals(oldName)
                && vbox.getNATNetworks().stream().anyMatch(x -> x.getNetworkName().equals(n.name())))
                throw new VBoxApiException("A NAT network called " + n.name() + " already exists.", 0, null);
            INATNetwork net = oldName == null ? vbox.createNATNetwork(n.name()) : vbox.findNATNetworkByName(oldName);
            if (oldName != null && !oldName.equals(n.name()))
                net.setNetworkName(n.name());
            if (!n.cidr().equals(net.getNetwork()))
                net.setNetwork(n.cidr());
            if (n.dhcp() != net.getNeedDhcpServer())
                net.setNeedDhcpServer(n.dhcp());
            /* The prefix first: Main refuses to turn IPv6 on with an empty one, and takes it while IPv6 is off. */
            String prefix = n.ipv6Prefix().isBlank() && n.ipv6() ? NatNetworkInfo.derivedIPv6Prefix(n.cidr())
                                                                 : n.ipv6Prefix().strip();
            if (!prefix.isEmpty() && !prefix.equals(net.getIPv6Prefix()))
                net.setIPv6Prefix(prefix);
            if (n.ipv6() != net.getIPv6Enabled())
                net.setIPv6Enabled(n.ipv6());
            if (n.advertiseDefaultRoute() != net.getAdvertiseDefaultIPv6RouteEnabled())
                net.setAdvertiseDefaultIPv6RouteEnabled(n.advertiseDefaultRoute());
            writeNatRules(net, false, natRules(net.getPortForwardRules4()), n.rules4());
            writeNatRules(net, true, natRules(net.getPortForwardRules6()), n.rules6());
            if (n.enabled() != net.getEnabled())
                net.setEnabled(n.enabled());
            /* Last, as it may report what Main did not take once all else is written. */
            writeLoopbacks(net, n.loopbacks());
            return null;
        });
    }

    private static List<NatNetworkInfo.Loopback> loopbacks(INATNetwork n)
    {
        return n.getLocalMappings().stream().map(NatNetworkInfo.Loopback::parse).filter(Objects::nonNull).toList();
    }

    /**
     * Brings the network's loopback mappings to after, once its prefix is
     * set: Main checks each offset against it. Main takes offset 0 as
     * removing a mapping. One without the fix in NATNetwork::addLocalMapping
     * (it erased an empty range) leaves it where it is; then this says so once
     * the rest is written.
     */
    private static void writeLoopbacks(INATNetwork net, List<NatNetworkInfo.Loopback> after)
    {
        List<NatNetworkInfo.Loopback> before = loopbacks(net);
        Set<String> wanted = Set.copyOf(after.stream().map(NatNetworkInfo.Loopback::address).toList());
        List<String> failed = new ArrayList<>();
        for (NatNetworkInfo.Loopback l : before)
            if (!wanted.contains(l.address()))
                net.addLocalMapping(l.address(), 0);
        for (NatNetworkInfo.Loopback l : after)
            if (!before.contains(l))
            {
                try
                {
                    net.addLocalMapping(l.address(), l.offset());
                }
                catch (RuntimeException e)
                {
                    /* Main says no more than "invalid argument". */
                    failed.add("Main refused the loopback mapping " + l.address() + " at offset " + l.offset() + ".");
                }
            }
        List<String> kept = loopbacks(net).stream().map(NatNetworkInfo.Loopback::address)
                                          .filter(a -> !wanted.contains(a)).toList();
        if (!kept.isEmpty())
            failed.add("VirtualBox kept the loopback mapping" + (kept.size() == 1 ? " " : "s ")
                       + String.join(", ", kept) + ": this version cannot remove one.");
        if (!failed.isEmpty())
            throw new VBoxApiException(String.join(" ", failed), 0, null);
    }

    private static void writeNatRules(INATNetwork net, boolean ipv6, List<MachineSettings.PortForward> before,
                                      List<MachineSettings.PortForward> after)
    {
        for (MachineSettings.PortForward r : before)
            if (!after.contains(r))
                net.removePortForwardRule(ipv6, r.name());
        for (MachineSettings.PortForward r : after)
            if (!before.contains(r))
                net.addPortForwardRule(ipv6, r.name(), NATProtocol.valueOf(r.protocol()), r.hostIp(), r.hostPort(),
                                       r.guestIp(), r.guestPort());
    }

    public CompletableFuture<Void> removeNatNetwork(String name)
    {
        return call(() ->
        {
            vbox.removeNATNetwork(vbox.findNATNetworkByName(name));
            return null;
        });
    }

    public CompletableFuture<List<HostOnlyInfo>> hostOnlyInterfaces()
    {
        return call(() ->
        {
            List<HostOnlyInfo> list = new ArrayList<>();
            for (IHostNetworkInterface i : vbox.getHost().findHostNetworkInterfacesOfType(
                    HostNetworkInterfaceType.HostOnly))
            {
                IDHCPServer dhcp = dhcpServer(i.getNetworkName());
                list.add(new HostOnlyInfo(i.getId(), i.getName(), i.getIPAddress(), i.getNetworkMask(),
                                          i.getStatus().name(), dhcp != null && dhcp.getEnabled(),
                                          dhcp == null ? "" : dhcp.getIPAddress(),
                                          dhcp == null ? "" : dhcp.getLowerIP(),
                                          dhcp == null ? "" : dhcp.getUpperIP()));
            }
            list.sort(Comparator.comparing(HostOnlyInfo::name));
            return list;
        });
    }

    /** Creates a host-only interface (needs the vboxnetadp driver); returns its name. */
    public CompletableFuture<String> createHostOnly(DoubleConsumer percent)
    {
        Holder<IHostNetworkInterface> created = new Holder<>();
        return call(() -> track(vbox.getHost().createHostOnlyNetworkInterface(created), percent, () -> {}))
                .thenCompose(f -> f)
                .thenCompose(v -> call(() -> created.value.getName()));
    }

    public CompletableFuture<Void> removeHostOnly(String id, DoubleConsumer percent)
    {
        return call(() -> track(vbox.getHost().removeHostOnlyNetworkInterface(id), percent, () -> {}))
                .thenCompose(f -> f);
    }

    /** Sets the host-side IPv4 address and the DHCP server of a host-only interface. */
    public CompletableFuture<Void> saveHostOnly(HostOnlyInfo before, HostOnlyInfo after)
    {
        return call(() ->
        {
            IHostNetworkInterface i = vbox.getHost().findHostNetworkInterfaceById(after.id());
            if (!after.ipAddress().equals(before.ipAddress()) || !after.networkMask().equals(before.networkMask()))
                i.enableStaticIPConfig(after.ipAddress(), after.networkMask());
            IDHCPServer dhcp = dhcpServer(i.getNetworkName());
            if (after.dhcpEnabled())
            {
                if (dhcp == null)
                    dhcp = vbox.createDHCPServer(i.getNetworkName());
                dhcp.setConfiguration(after.dhcpServerIp(), after.networkMask(), after.dhcpLower(), after.dhcpUpper());
                dhcp.setEnabled(true);
            }
            else if (dhcp != null && dhcp.getEnabled())
                dhcp.setEnabled(false);
            return null;
        });
    }

    public CompletableFuture<List<ExtPackInfo>> extensionPacks()
    {
        return call(() ->
        {
            List<ExtPackInfo> list = new ArrayList<>();
            for (IExtPack e : vbox.getExtensionPackManager().getInstalledExtPacks())
                list.add(extPackInfo(e));
            return list;
        });
    }

    /** Extension pack files opened by openExtPackFile and not yet installed or forgotten; API thread only. */
    private final Map<Long, IExtPackFile> openExtPackFiles = new HashMap<>();
    private long lastExtPackFileId;

    private static ExtPackInfo extPackInfo(IExtPack e)
    {
        return new ExtPackInfo(e.getName(), e.getVersion(), e.getRevision(), e.getEdition(), e.getDescription(),
                               e.getUsable(), e.getWhyUnusable());
    }

    /**
     * Opens an extension pack file for installing, as the Qt manager does before it asks: what it is,
     * whether Main can install it, its license and the installed pack of that name. A usable file stays
     * open (the same object is installed, so the license read is the one installed) until
     * installExtPack or forgetExtPackFile.
     */
    public CompletableFuture<ExtPackFileInfo> openExtPackFile(String path)
    {
        return call(() ->
        {
            IExtPackManager manager = vbox.getExtensionPackManager();
            IExtPackFile file = manager.openExtPackFile(path);
            boolean usable = file.getUsable();
            if (!usable)
                return new ExtPackFileInfo(0, path, text(file.getName()), text(file.getVersion()), 0, "", "",
                                           false, text(file.getWhyUnusable()), false, "", false, null);
            String name = text(file.getName());
            ExtPackInfo installed = null;
            for (IExtPack e : manager.getInstalledExtPacks())
                if (e.getName().equalsIgnoreCase(name))
                    installed = extPackInfo(e);
            boolean showLicense = file.getShowLicense();
            String license = "";
            boolean html = false;
            if (showLicense)
            {
                /* The license attribute is the HTML one (what Qt shows); plain text suits a text area better. */
                try
                {
                    license = text(file.queryLicense("", "", "txt"));
                }
                catch (VBoxException e)
                {
                    license = text(file.getLicense());
                    html = true;
                }
            }
            long id = ++lastExtPackFileId;
            openExtPackFiles.put(id, file);
            return new ExtPackFileInfo(id, path, name, text(file.getVersion()), file.getRevision(),
                                       text(file.getEdition()), text(file.getDescription()), true, "",
                                       showLicense, license, html, installed);
        });
    }

    /** Installs a file openExtPackFile opened, replacing the installed pack of its name when replace. */
    public CompletableFuture<Void> installExtPack(long id, boolean replace, DoubleConsumer percent)
    {
        return call(() ->
        {
            IExtPackFile file = openExtPackFiles.remove(id);
            if (file == null)
                throw new IllegalStateException("The extension pack file is no longer open.");
            return track(file.install(replace, ""), percent, () -> {});
        }).thenCompose(f -> f);
    }

    /** Lets go of a file openExtPackFile opened, when it is not installed after all. */
    public void forgetExtPackFile(long id)
    {
        call(() -> openExtPackFiles.remove(id));
    }

    /** Removes an installed extension pack (not forced: Main refuses while it is in use). */
    public CompletableFuture<Void> uninstallExtPack(String name, DoubleConsumer percent)
    {
        return call(() -> track(vbox.getExtensionPackManager().uninstall(name, false, ""), percent, () -> {}))
                .thenCompose(f -> f);
    }

    /* ------------------------------------------------------------------ */
    /* Creating and removing machines                                     */
    /* ------------------------------------------------------------------ */

    /**
     * Reads an installer ISO the way the Qt New VM wizard does: which OS it
     * holds, whether VirtualBox can install it unattended, and the defaults.
     * An ISO that is not recognised is not an error: problem says why.
     */
    public CompletableFuture<IsoInfo> detectIso(String path)
    {
        return call(() ->
        {
            IUnattended u = vbox.createUnattendedInstaller();
            u.setIsoPath(path);
            String problem = detectIsoOS(u);
            List<String> names = u.getDetectedImageNames();
            List<Long> indices = u.getDetectedImageIndices();
            return new IsoInfo(path, nonNull(u.getDetectedOSTypeId()), nonNull(u.getDetectedOSVersion()),
                               nonNull(u.getDetectedOSFlavor()), nonNull(u.getDetectedOSLanguages()),
                               names == null ? List.of() : List.copyOf(names),
                               indices == null ? List.of() : List.copyOf(indices),
                               u.getIsUnattendedInstallSupported(), u.getProductKeyRequired(),
                               nonNull(u.getUser()), nonNull(u.getAdditionsIsoPath()),
                               nonNull(u.getDetectedOSTypeId()).isEmpty() ? problem : "");
        });
    }

    /**
     * IUnattended::detectIsoOS, keeping what it found. Main returns
     * E_NOTIMPL for a Linux or Windows ISO even when it recognised it (only
     * OS/2 detection reports success, see the todo in UnattendedImpl.cpp), so
     * the error alone means nothing; the Qt wizard ignores it too. Returns
     * the error text, for when nothing was recognised.
     */
    private static String detectIsoOS(IUnattended u)
    {
        try
        {
            u.detectIsoOS();
            return "";
        }
        catch (VBoxException e)
        {
            return translate(e).getMessage();
        }
    }

    /**
     * Creates and registers a machine with the OS type's defaults, then creates
     * and attaches a disk and inserts an ISO if asked. Returns the new UUID.
     * If a later step fails the machine stays registered, like the Qt wizard.
     * With an unattended installation the ISO is not inserted here: Main puts
     * it in, with its own answer-file image, in reconfigureVM. The machine is
     * not started: the caller starts it, as the Qt manager does.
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
        }).thenCompose(id -> attachNewMedia(id, spec, percent)
                .thenCompose(v -> spec.unattended() == null ? CompletableFuture.<Void>completedFuture(null)
                                                            : prepareUnattended(id, spec))
                .thenApply(v -> id));
    }

    /**
     * Prepares the unattended installation of a new machine: the order the
     * Qt GUI uses (UIWizardNewVM, then UIVirtualBoxManager), on a fresh
     * IUnattended. prepare() writes the answer files next to the machine,
     * constructMedia() builds the auxiliary ISO and reconfigureVM() inserts
     * both images and sets the boot order.
     */
    private CompletableFuture<Void> prepareUnattended(String id, NewVmSpec spec)
    {
        return call(() ->
        {
            UnattendedSpec un = spec.unattended();
            String parameters = "";
            if (!un.kernelParameters().isBlank())
            {
                /*
                 * Main's parameters replace its own, which it works out in
                 * prepare(), after which they cannot be set: a first
                 * installer reads them, and the real one gets them with the
                 * extra ones.
                 */
                IUnattended probe = vbox.createUnattendedInstaller();
                try
                {
                    configureUnattended(probe, id, spec);
                    probe.prepare();
                    parameters = UnattendedSpec.installParameters(
                            nonNull(probe.getExtraInstallKernelParameters()), un.kernelParameters());
                }
                finally
                {
                    safeRun(probe::done);
                }
            }
            IUnattended u = vbox.createUnattendedInstaller();
            try
            {
                configureUnattended(u, id, spec);
                if (!parameters.isEmpty())
                    u.setExtraInstallKernelParameters(parameters);
                u.prepare();
                u.constructMedia();
                u.reconfigureVM();
            }
            finally
            {
                safeRun(u::done);
            }
            return (Void) null;
        });
    }

    /** Everything of spec on u before prepare(). */
    private void configureUnattended(IUnattended u, String id, NewVmSpec spec)
    {
        UnattendedSpec un = spec.unattended();
        u.setIsoPath(spec.isoPath());
        detectIsoOS(u);
        u.setMachine(vbox.findMachine(id));
        u.setUser(un.user());
        u.setUserPassword(un.password());
        u.setHostname(un.hostname());
        if (!un.productKey().isBlank())
            u.setProductKey(un.productKey());
        u.setInstallGuestAdditions(un.installAdditions());
        if (un.installAdditions())
            u.setAdditionsIsoPath(un.additionsIso());
        if (un.imageIndex() > 0)
            u.setImageIndex(un.imageIndex());
        /* "" keeps Main's default: the host's locale, country and time zone. */
        if (!un.fullName().isEmpty())
            u.setFullUserName(un.fullName());
        if (!un.locale().isEmpty())
            u.setLocale(un.locale());
        if (!un.country().isEmpty())
            u.setCountry(un.country());
        if (!un.timeZone().isEmpty())
            u.setTimeZone(un.timeZone());
        if (!un.proxy().isEmpty())
            u.setProxy(un.proxy());
        if (!un.postInstallCommand().isEmpty())
            u.setPostInstallCommand(un.postInstallCommand());
        if (un.minimal())
            u.setPackageSelectionAdjustments("minimal");
        u.setAvoidUpdatesOverNetwork(un.avoidUpdates());
        if (!un.language().isEmpty())
            u.setLanguage(un.language());
    }

    /**
     * How far the Guest Additions in a running machine have come
     * (IGuest::additionsRunLevel: None, System, Userland or Desktop), read
     * through a shared lock; "" when the machine is not running. After an
     * unattended installation they start last, so this is the one sign that
     * it has finished.
     */
    public CompletableFuture<String> additionsRunLevel(String id)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            if (access(m) != SettingsOptions.Access.RUNNING)
                return "";
            ISession session = mgr.getSessionObject();
            try
            {
                m.lockMachine(session, LockType.Shared);
            }
            catch (RuntimeException e)
            {
                /* It stopped meanwhile. */
                return "";
            }
            try
            {
                return session.getConsole().getGuest().getAdditionsRunLevel().name();
            }
            finally
            {
                safeRun(session::unlockMachine);
            }
        });
    }

    /**
     * Unregisters the machine. With deleteFiles, also deletes its settings,
     * logs and hard disks, and ISO or floppy images that are in the machine's
     * own folder and used by no other machine (such as those an imported
     * appliance brought along). Images anywhere else, such as an installer
     * ISO in Downloads, are left alone. This is the Qt GUI's cleanup mode.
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
            List<IMedium> media = m.unregister(CleanupMode.DetachAllReturnHardDisksAndVMRemovable);
            return track(m.deleteConfig(media), percent, () -> {});
        }).thenCompose(f -> f);
    }

    /* ------------------------------------------------------------------ */
    /* Preferences, logs, groups                                          */
    /* ------------------------------------------------------------------ */

    /**
     * Help > Check for Updates: asks the host update agent now, as the Qt
     * GUI's UINotificationProgressNewVersionChecker does, over the proxy and
     * channel of the preferences. It fails in a build without the agent.
     */
    public CompletableFuture<UpdateCheck> checkForUpdates(DoubleConsumer percent)
    {
        return call(() ->
        {
            IUpdateAgent ua = vbox.getHost().getUpdateHost();
            return track(ua.checkFor(), percent, () -> {})
                    .thenCompose(v -> call(() -> new UpdateCheck(ua.getState().name(), nonNull(ua.getVersion()),
                                                                 nonNull(ua.getDownloadUrl()))));
        }).thenCompose(f -> f);
    }

    /** The global preferences: system properties, the host update agent, and the Qt GUI's extradata. */
    public CompletableFuture<GlobalPreferences> preferences()
    {
        return call(() ->
        {
            ISystemProperties sp = vbox.getSystemProperties();
            boolean updates = false, enabled = false;
            long frequency = 86400;
            String channel = "Stable", last = "";
            try
            {
                IUpdateAgent ua = vbox.getHost().getUpdateHost();
                enabled = ua.getEnabled();
                frequency = ua.getCheckFrequency();
                channel = ua.getChannel().name();
                last = nonNull(ua.getLastCheckDate());
                updates = true;
            }
            catch (VBoxException e)
            {
                /* A build without the update agent: the page says so. */
            }
            return new GlobalPreferences(sp.getDefaultMachineFolder(), nonNull(sp.getVRDEAuthLibrary()),
                                         updates, enabled, frequency, channel, last,
                                         sp.getProxyMode().name(), nonNull(sp.getProxyURL()),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_LANGUAGE)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_MAX_RESOLUTION)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_SCALE)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_HOVER)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_SCREEN_SAVER)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_AUTO_CAPTURE)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_HOST_KEY)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_MANAGER_SHORTCUTS)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_MACHINE_SHORTCUTS)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_COLOR_THEME)),
                                         nonNull(vbox.getExtraData(GlobalPreferences.KEY_FONT_SCALE)));
        });
    }

    /**
     * Writes what differs between before and after, as the Qt Preferences
     * dialog does: system properties, the update agent, then the extradata
     * (an empty value removes the key). VBoxSVC saves VirtualBox.xml itself.
     */
    public CompletableFuture<Void> savePreferences(GlobalPreferences before, GlobalPreferences after)
    {
        return call(() ->
        {
            ISystemProperties sp = vbox.getSystemProperties();
            if (!before.defaultMachineFolder().equals(after.defaultMachineFolder()))
                sp.setDefaultMachineFolder(after.defaultMachineFolder());
            if (!before.vrdeAuthLibrary().equals(after.vrdeAuthLibrary()))
                sp.setVRDEAuthLibrary(after.vrdeAuthLibrary());
            if (!before.proxyMode().equals(after.proxyMode()))
                sp.setProxyMode(ProxyMode.valueOf(after.proxyMode()));
            if (!before.proxyUrl().equals(after.proxyUrl()))
                sp.setProxyURL(after.proxyUrl());

            if (after.updateSupported()
                && (before.updateEnabled() != after.updateEnabled()
                    || before.updateFrequency() != after.updateFrequency()
                    || !before.updateChannel().equals(after.updateChannel())))
            {
                IUpdateAgent ua = vbox.getHost().getUpdateHost();
                ua.setEnabled(after.updateEnabled());
                ua.setCheckFrequency(after.updateFrequency());
                ua.setChannel(UpdateChannel.valueOf(after.updateChannel()));
            }

            Map<String, String[]> extra = new LinkedHashMap<>();
            extra.put(GlobalPreferences.KEY_LANGUAGE, new String[] { before.languageId(), after.languageId() });
            extra.put(GlobalPreferences.KEY_MAX_RESOLUTION,
                      new String[] { before.maxGuestResolution(), after.maxGuestResolution() });
            extra.put(GlobalPreferences.KEY_SCALE, new String[] { before.scaleFactors(), after.scaleFactors() });
            extra.put(GlobalPreferences.KEY_HOVER,
                      new String[] { before.activateHoveredWindow(), after.activateHoveredWindow() });
            extra.put(GlobalPreferences.KEY_SCREEN_SAVER,
                      new String[] { before.disableHostScreenSaver(), after.disableHostScreenSaver() });
            extra.put(GlobalPreferences.KEY_AUTO_CAPTURE, new String[] { before.autoCapture(), after.autoCapture() });
            extra.put(GlobalPreferences.KEY_HOST_KEY, new String[] { before.hostKey(), after.hostKey() });
            extra.put(GlobalPreferences.KEY_MANAGER_SHORTCUTS,
                      new String[] { before.managerShortcuts(), after.managerShortcuts() });
            extra.put(GlobalPreferences.KEY_MACHINE_SHORTCUTS,
                      new String[] { before.machineShortcuts(), after.machineShortcuts() });
            extra.put(GlobalPreferences.KEY_COLOR_THEME, new String[] { before.colorTheme(), after.colorTheme() });
            extra.put(GlobalPreferences.KEY_FONT_SCALE, new String[] { before.fontScale(), after.fontScale() });
            for (Map.Entry<String, String[]> e : extra.entrySet())
                if (!e.getValue()[0].equals(e.getValue()[1]))
                    vbox.setExtraData(e.getKey(), e.getValue()[1]);
            return null;
        });
    }

    /**
     * The machine's log files that exist, newest first: VBox.log, VBox.log.1,
     * ..., then VBoxHardening.log. The count is the log history plus two, as
     * the Qt log viewer works it out.
     */
    public CompletableFuture<List<LogFile>> logFiles(String id)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            long count = vbox.getSystemProperties().getLogHistoryCount() + 2;
            List<LogFile> out = new ArrayList<>();
            for (long i = 0; i < count; i++)
            {
                String path = m.queryLogFilename(i);
                if (path != null && !path.isEmpty() && new File(path).isFile())
                    out.add(new LogFile((int) i, new File(path).getName(), path));
            }
            return out;
        });
    }

    /** Reads a log file through Main in 1 MB chunks (Main returns at most 512 KB), up to limit bytes. */
    public CompletableFuture<LogText> readLog(String id, LogFile file, long limit)
    {
        return call(() ->
        {
            IMachine m = vbox.findMachine(id);
            long total = new File(file.path()).length();
            ByteArrayOutputStream buf = new ByteArrayOutputStream((int) Math.min(Math.max(total, 0), limit));
            long offset = 0;
            boolean truncated = false;
            while (true)
            {
                byte[] chunk = m.readLog((long) file.index(), offset, Math.min(1L << 20, limit - offset));
                if (chunk == null || chunk.length == 0)
                    break;
                buf.write(chunk, 0, chunk.length);
                offset += chunk.length;
                if (offset >= limit)
                {
                    truncated = true;
                    break;
                }
            }
            /* Decoded once, so a character split between chunks stays whole; bad bytes become U+FFFD. */
            return new LogText(file, buf.toString(StandardCharsets.UTF_8), offset, Math.max(total, offset), truncated);
        });
    }

    /**
     * The log files of VBoxSVC, the service behind every VirtualBox program,
     * newest first. Main has no call for them: they are VBoxSVC.log and its
     * older copies in the VirtualBox home folder.
     */
    public CompletableFuture<List<LogFile>> serviceLogFiles()
    {
        return call(vbox::getHomeFolder).thenApplyAsync(home ->
        {
            List<LogFile> out = new ArrayList<>();
            String[] names = new File(home).list((dir, n) -> n.matches("VBoxSVC\\.log(\\.\\d{1,4})?"));
            for (String n : names == null ? new String[0] : names)
            {
                String number = n.substring("VBoxSVC.log".length());
                out.add(new LogFile(number.isEmpty() ? 0 : Integer.parseInt(number.substring(1)), n,
                                    new File(home, n).getPath()));
            }
            out.sort(java.util.Comparator.comparingInt(LogFile::index));
            return out;
        });
    }

    /** The folder the Linux installer and vboxdrv.sh write their logs to. */
    public static final File INSTALL_LOG_FOLDER = new File("/var/log");

    /**
     * The logs VirtualBox's own installation wrote on a Linux host:
     * vbox-setup.log (vboxdrv.sh building and loading the kernel modules,
     * the latest first, then its older copies .1, .2, ...) and
     * vbox-install.log (the .run installer). Packages for other hosts keep
     * no such logs; the list is then empty. Needs no VBoxSVC.
     */
    public CompletableFuture<List<LogFile>> installLogFiles()
    {
        return CompletableFuture.supplyAsync(() -> installLogFiles(INSTALL_LOG_FOLDER));
    }

    /** installLogFiles for a folder; vbox-install.log comes after the setup logs, as index 1000. */
    public static List<LogFile> installLogFiles(File folder)
    {
        List<LogFile> out = new ArrayList<>();
        String[] names = folder.list((dir, n) -> n.matches("vbox-setup\\.log(\\.\\d{1,4})?|vbox-install\\.log"));
        for (String n : names == null ? new String[0] : names)
        {
            int index = n.equals("vbox-install.log") ? 1000
                      : n.equals("vbox-setup.log") ? 0 : Integer.parseInt(n.substring("vbox-setup.log.".length()));
            if (new File(folder, n).isFile())
                out.add(new LogFile(index, n, new File(folder, n).getPath()));
        }
        out.sort(java.util.Comparator.comparingInt(LogFile::index));
        return out;
    }

    /** Reads up to limit bytes of a file from serviceLogFiles or installLogFiles, straight from the disk. */
    public CompletableFuture<LogText> readServiceLog(LogFile file, long limit)
    {
        return CompletableFuture.supplyAsync(() ->
        {
            File f = new File(file.path());
            try (java.io.InputStream in = new java.io.FileInputStream(f))
            {
                byte[] bytes = in.readNBytes((int) Math.min(limit, Integer.MAX_VALUE - 8));
                long total = Math.max(f.length(), bytes.length);
                return new LogText(file, new String(bytes, StandardCharsets.UTF_8), bytes.length, total,
                                   total > bytes.length);
            }
            catch (java.io.IOException e)
            {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /**
     * Sets new group lists, one machine at a time, as the Qt manager's
     * UIThreadGroupSettingsSave does: lock, setGroups, saveSettings, unlock.
     * Main refuses machines that are running. Stops at the first failure,
     * naming the machine; those done before it keep their new groups.
     */
    public CompletableFuture<Void> setGroups(Map<String, List<String>> groups, DoubleConsumer percent)
    {
        return call(() ->
        {
            int done = 0;
            for (Map.Entry<String, List<String>> e : groups.entrySet())
            {
                IMachine m = vbox.findMachine(e.getKey());
                String name = m.getName();
                ISession session = mgr.getSessionObject();
                try
                {
                    m.lockMachine(session, LockType.Write);
                    IMachine sm = session.getMachine();
                    setGroupsXpcom(sm, e.getValue());
                    sm.saveSettings();
                }
                catch (VBoxException ex)
                {
                    VBoxApiException t = (VBoxApiException) translate(ex);
                    throw new VBoxApiException(name + ": " + t.getMessage(), t.resultCode(), ex);
                }
                finally
                {
                    safeRun(session::unlockMachine);
                }
                percent.accept(100.0 * ++done / groups.size());
            }
            return null;
        });
    }

    /**
     * IMachine::groups = groups, past a bug in the Java XPCOM bindings: the
     * generated setter for an array attribute (genjifaces.xsl) leaves out the
     * array's size, so IMachine.setGroups(List) hands the native glue a
     * String[] where the typelib has a PRUint32 count, and the JVM crashes.
     * This calls the same native entry point the generated proxy uses, with
     * the (count, array) pair the typelib describes; that stays right once
     * the bindings are fixed, since the typelib does not change.
     */
    private static void setGroupsXpcom(IMachine sm, List<String> groups)
    {
        String[] array = groups.toArray(String[]::new);
        Method call;
        try
        {
            call = Class.forName("org.mozilla.xpcom.internal.XPCOMJavaProxy")
                        .getDeclaredMethod("callXPCOMMethod", Object.class, String.class, Object[].class);
            call.setAccessible(true);
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            throw new IllegalStateException("Cannot change groups with these Java bindings: " + e, e);
        }
        try
        {
            call.invoke(null, sm.getTypedWrapped(), "setGroups", new Object[] { (long) array.length, array });
        }
        catch (InvocationTargetException e)
        {
            Throwable cause = e.getCause();
            if (cause instanceof XPCOMException xe)
                throw new VBoxException(xe.getMessage(), xe); /* As the generated wrapper does. */
            if (cause instanceof RuntimeException re)
                throw re;
            throw new IllegalStateException(cause);
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException(e);
        }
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
        boolean wantIso = spec.isoPath() != null && !spec.isoPath().isBlank() && spec.unattended() == null;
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

    /**
     * FULL asks the machine's session as well, where it knows more than
     * VBoxSVC: secure boot, recording now, temporary shared folders. A
     * SNAPSHOT's machine has no session. OVERVIEW is read whenever a machine
     * is selected, so it leaves the machine unlocked for others, and reads
     * secure boot from the NVRAM file: Main is only right through a session.
     */
    private enum Reading { FULL, SNAPSHOT, OVERVIEW }

    private MachineSettings readSettings(IMachine m, Reading how)
    {
        IPlatformProperties pp = vbox.getPlatformProperties(m.getPlatform().getArchitecture());

        MachineSettings.General general = new MachineSettings.General(m.getName(), m.getOSTypeId(),
                                                                      m.getDescription(),
                                                                      m.getClipboard().getMode().name(),
                                                                      m.getDnDMode().name());

        List<String> boot = new ArrayList<>();
        for (long pos = 1; pos <= pp.getMaxBootPosition(); pos++)
            boot.add(m.getBootOrder(pos).name());
        /* PAE, nested VT-x/AMD-V and nested paging are x86 settings. */
        IPlatformX86 x86 = m.getPlatform().getArchitecture() == PlatformArchitecture.x86 ? m.getPlatform().getX86()
                                                                                          : null;
        MachineSettings.SystemSettings system = new MachineSettings.SystemSettings(
                m.getMemorySize(), m.getCPUCount(), m.getFirmwareSettings().getFirmwareType().name(), boot,
                m.getTrustedPlatformModule().getType().name(), m.getPlatform().getRTCUseUTC(),
                m.getPlatform().getChipsetType().name(), m.getPointingHIDType().name(),
                m.getFirmwareSettings().getIOAPICEnabled(),
                switch (how)
                {
                    case FULL -> secureBoot(m);
                    case SNAPSHOT -> secureBootOf(m);
                    case OVERVIEW -> secureBootInFile(m);
                },
                m.getCPUExecutionCap(),
                x86 != null && x86.getCPUProperty(CPUPropertyTypeX86.PAE),
                x86 != null && x86.getCPUProperty(CPUPropertyTypeX86.HWVirt), m.getParavirtProvider().name(),
                x86 != null && x86.getHWVirtExProperty(HWVirtExPropertyType.NestedPaging),
                m.getVMExecutionEngine().name(), m.getKeyboardHIDType().name(), text(m.getParavirtDebug()),
                m.getCPUHotPlugEnabled(), attachedCpus(m), false);

        IGraphicsAdapter g = m.getGraphicsAdapter();
        MachineSettings.Display display = new MachineSettings.Display(
                g.getVRAMSize(), g.getMonitorCount(), g.getGraphicsControllerType().name(), has3d(g));

        List<MachineSettings.Controller> storage = new ArrayList<>();
        for (IStorageController c : m.getStorageControllers())
        {
            List<MachineSettings.Attachment> devices = new ArrayList<>();
            for (IMediumAttachment a : m.getMediumAttachmentsOfController(c.getName()))
            {
                IMedium medium = a.getMedium();
                devices.add(new MachineSettings.Attachment(a.getPort(), a.getDevice(), a.getType().name(),
                                                           medium == null ? "" : medium.getLocation(),
                                                           medium == null ? "" : medium.getName(),
                                                           a.getNonRotational(), a.getHotPluggable(),
                                                           a.getTemporaryEject(), 0, false,
                                                           groupName(a.getBandwidthGroup()),
                                                           medium != null && medium.getHostDrive(),
                                                           a.getPassthrough()));
            }
            devices.sort(Comparator.comparingInt(MachineSettings.Attachment::port)
                                   .thenComparingInt(MachineSettings.Attachment::device));
            storage.add(new MachineSettings.Controller(c.getName(), c.getBus().name(), c.getControllerType().name(),
                                                       c.getPortCount(), c.getUseHostIOCache(), c.getName(),
                                                       List.copyOf(devices)));
        }

        IAudioAdapter audio = m.getAudioSettings().getAdapter();
        MachineSettings.Audio sound = new MachineSettings.Audio(audio.getEnabled(), audio.getAudioDriver().name(),
                                                                audio.getAudioController().name(),
                                                                audio.getEnabledIn(), audio.getEnabledOut());

        List<MachineSettings.Adapter> network = new ArrayList<>();
        for (long slot = 0; slot < adapterCount(m, pp); slot++)
        {
            INetworkAdapter n = m.getNetworkAdapter(slot);
            NetworkAttachmentType att = n.getAttachmentType();
            network.add(new MachineSettings.Adapter(slot, n.getEnabled(), att.name(), networkName(n, att),
                                                    n.getAdapterType().name(), n.getMACAddress(),
                                                    n.getCableConnected(), n.getPromiscModePolicy().name(),
                                                    portForwards(n.getNATEngine()),
                                                    groupName(n.getBandwidthGroup()), genericProperties(n)));
        }

        List<MachineSettings.SharedFolder> shared = new ArrayList<>();
        for (ISharedFolder f : m.getSharedFolders())
            shared.add(new MachineSettings.SharedFolder(f.getName(), f.getHostPath(), f.getWritable(),
                                                        f.getAutoMount(), f.getAutoMountPoint()));
        if (how == Reading.FULL && access(m) == SettingsOptions.Access.RUNNING)
            shared.addAll(temporaryFolders(m));

        List<MachineSettings.SerialPort> serial = new ArrayList<>();
        for (long slot = 0; slot < pp.getSerialPortCount(); slot++)
        {
            ISerialPort p = m.getSerialPort(slot);
            serial.add(new MachineSettings.SerialPort(slot, p.getEnabled(), p.getIRQ(), p.getIOAddress(),
                                                      p.getHostMode().name(), p.getServer(), text(p.getPath()),
                                                      p.getUartType().name()));
        }

        IVRDEServer vrde = m.getVRDEServer();
        /* Main sets TLS itself when the server starts with no method set, as the Qt GUI shows it. */
        String security = text(vrde.getVRDEProperty("Security/Method")).toUpperCase(Locale.ROOT);
        String quality = text(vrde.getVRDEProperty("VideoChannel/Quality")).strip();
        MachineSettings.RemoteDisplay remote = new MachineSettings.RemoteDisplay(
                vrde.getEnabled(), text(vrde.getVRDEProperty("TCP/Ports")), vrde.getAuthType().name(),
                vrde.getAuthTimeout(), vrde.getAllowMultiConnection(), security.isEmpty() ? "TLS" : security,
                text(vrde.getVRDEProperty("TCP/Address")),
                isTrue(vrde.getVRDEProperty("VideoChannel/Enabled")),
                quality.matches("\\d{1,3}") ? Long.parseLong(quality) : 75);

        return new MachineSettings(general, system, display, List.copyOf(storage), sound, List.copyOf(network),
                                   usbType(m), List.copyOf(shared), usbFilters(m), List.copyOf(serial), remote,
                                   how == Reading.FULL ? liveRecording(m) : recording(m),
                                   how == Reading.SNAPSHOT ? WindowSettings.DEFAULT : windowSettings(m),
                                   bandwidthGroups(m), diskEncryption(m));
    }

    /**
     * The generic network drivers to offer: UDPTunnel, which VirtualBox
     * always has, and those Main lists, which are only the ones some machine
     * uses already (VDE, or one an extension pack adds).
     */
    private List<String> genericDrivers()
    {
        Set<String> out = new java.util.LinkedHashSet<>(List.of("UDPTunnel"));
        out.addAll(vbox.getGenericNetworkDrivers());
        return List.copyOf(out);
    }

    /** Main's spelling of a true property value, as VRDEServer reads them. */
    private static boolean isTrue(String value)
    {
        return switch (text(value).strip().toLowerCase(Locale.ROOT))
        {
            case "true", "yes", "on", "1" -> true;
            default -> false;
        };
    }

    /** A network adapter's generic driver settings, by name. */
    private static Map<String, String> genericProperties(INetworkAdapter n)
    {
        Holder<List<String>> names = new Holder<>();
        List<String> values = n.getProperties("", names);
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < values.size() && i < names.value.size(); i++)
            out.put(names.value.get(i), text(values.get(i)));
        return out;
    }

    /**
     * Whether the machine's hard disks are encrypted, as the Qt GUI reads it:
     * the cipher and password id of each one that is. Main fails to say for
     * a disk that is not encrypted.
     */
    private static MachineSettings.DiskEncryption diskEncryption(IMachine m)
    {
        Set<String> ciphers = new HashSet<>();
        Set<String> ids = new TreeSet<>();
        for (IMediumAttachment a : m.getMediumAttachments())
        {
            if (a.getType() != DeviceType.HardDisk || a.getMedium() == null)
                continue;
            String[] cipherAndId = encryptionOf(a.getMedium());
            if (cipherAndId == null)
                continue;
            ciphers.add(cipherAndId[0]);
            ids.add(cipherAndId[1]);
        }
        if (ciphers.isEmpty())
            return MachineSettings.DiskEncryption.NONE;
        return new MachineSettings.DiskEncryption(true, ciphers.size() == 1 ? ciphers.iterator().next() : "",
                                                  List.copyOf(ids), "", Map.of());
    }

    /**
     * A disk's cipher and password id, or null if it is not encrypted. Main
     * fails to say for a disk that is not encrypted with a bare status and no
     * error info, which the Java glue reports on stderr; so its key store is
     * looked for first, where Main looks.
     */
    private static String[] encryptionOf(IMedium disk)
    {
        Holder<List<String>> names = new Holder<>();
        disk.getBase().getProperties("", names);
        if (names.value == null || !names.value.contains("CRYPT/KeyStore"))
            return null;
        try
        {
            Holder<String> cipher = new Holder<>();
            String id = disk.getEncryptionSettings(cipher);
            return new String[] { text(cipher.value), text(id) };
        }
        catch (VBoxException e)
        {
            return null;
        }
    }

    private static String groupName(IBandwidthGroup g)
    {
        return g == null ? "" : g.getName();
    }

    /** The machine's bandwidth groups, by name. */
    private static List<MachineSettings.BandwidthGroup> bandwidthGroups(IMachine m)
    {
        List<MachineSettings.BandwidthGroup> out = new ArrayList<>();
        for (IBandwidthGroup g : m.getBandwidthControl().getAllBandwidthGroups())
            out.add(new MachineSettings.BandwidthGroup(g.getName(), g.getType().name(), g.getMaxBytesPerSec()));
        out.sort(Comparator.comparing(MachineSettings.BandwidthGroup::name));
        return List.copyOf(out);
    }

    /**
     * The window's settings in the extra data, the machine's before the
     * global ones, as the Qt GUI reads them. A machine has one set of extra
     * data for all its snapshots.
     */
    private WindowSettings windowSettings(IMachine m)
    {
        Map<String, String> values = new HashMap<>();
        for (String key : vbox.getExtraDataKeys())
            if (WindowSettings.KEYS.contains(key))
                values.put(key, vbox.getExtraData(key));
        for (String key : m.getExtraDataKeys())
            if (WindowSettings.KEYS.contains(key))
                values.put(key, m.getExtraData(key));
        return new WindowSettings(values);
    }

    private static String text(String s)
    {
        return s == null ? "" : s;
    }

    private static List<MachineSettings.UsbFilter> usbFilters(IMachine m)
    {
        List<MachineSettings.UsbFilter> out = new ArrayList<>();
        for (IUSBDeviceFilter f : m.getUSBDeviceFilters().getDeviceFilters())
        {
            /* Main takes any boolean spelling; the Qt GUI reads these three. */
            String remote = switch (text(f.getRemote()).toLowerCase())
            {
                case "true", "yes", "1" -> "yes";
                case "false", "no", "0" -> "no";
                default -> "";
            };
            out.add(new MachineSettings.UsbFilter(text(f.getName()), f.getActive(), text(f.getVendorId()),
                                                  text(f.getProductId()), text(f.getRevision()),
                                                  text(f.getManufacturer()), text(f.getProduct()),
                                                  text(f.getSerialNumber()), text(f.getPort()), remote,
                                                  f.getMaskedInterfaces()));
        }
        return List.copyOf(out);
    }

    /** Recording as the Qt GUI shows it: the first screen's options, and which screens are recorded. */
    private static MachineSettings.Recording recording(IMachine m)
    {
        IRecordingSettings r = m.getRecordingSettings();
        List<IRecordingScreenSettings> screens = r.getScreens();
        if (screens.isEmpty())
            return MachineSettings.Recording.OFF;
        IRecordingScreenSettings first = screens.getFirst();
        List<RecordingFeature> features = first.getFeatures();
        return new MachineSettings.Recording(r.getEnabled(), features.contains(RecordingFeature.Video),
                                             features.contains(RecordingFeature.Audio), text(first.getFilename()),
                                             first.getVideoWidth(), first.getVideoHeight(), first.getVideoFPS(),
                                             first.getVideoRate(),
                                             screens.stream().map(IRecordingScreenSettings::getEnabled).toList(),
                                             audioProfile(first.getAudioHz(), first.getAudioChannels()),
                                             first.getMaxTime(), first.getMaxFileSize(),
                                             first.getVideoScalingMode().name());
    }

    /** The Qt GUI's name for a recording's audio quality: low and high are its two exact settings. */
    private static String audioProfile(long hz, long channels)
    {
        /*
         * The rate alone decides when the channels read 0: a Main without the
         * fix in MachineConfigFile loads the rate from the settings file
         * through a 32-bit store into its 16-bit field, which zeroes the bits
         * and channels next to it, so a Low or High profile reads that way
         * after VBoxSVC restarts.
         */
        if (hz == 8000 && (channels == 1 || channels == 0))
            return "low";
        return hz == 48000 && (channels == 2 || channels == 0) ? "high" : "med";
    }

    /**
     * As recording(), but a running machine also counts as enabled if it
     * records now without that being saved (see record). Only the machine's
     * session knows. Either way Main takes no other recording options.
     */
    private MachineSettings.Recording liveRecording(IMachine m)
    {
        MachineSettings.Recording saved = recording(m);
        if (saved.enabled() || access(m) != SettingsOptions.Access.RUNNING)
            return saved;
        ISession session = mgr.getSessionObject();
        try
        {
            m.lockMachine(session, LockType.Shared);
        }
        catch (RuntimeException e)
        {
            /* It stopped meanwhile. */
            return saved;
        }
        try
        {
            return saved.withEnabled(recordsNow(session.getMachine().getRecordingSettings()));
        }
        finally
        {
            safeRun(session::unlockMachine);
        }
    }

    /** The host's USB devices, each as a filter that matches only it (as the Qt GUI's "add from device"). */
    private List<MachineSettings.UsbFilter> hostUsbDevices(IHost host)
    {
        List<IHostUSBDevice> devices;
        try
        {
            devices = host.getUSBDevices();
        }
        catch (RuntimeException e)
        {
            /* No USB support on this host (no proxy service): nothing to offer. */
            return List.of();
        }
        List<MachineSettings.UsbFilter> out = new ArrayList<>();
        for (IHostUSBDevice d : devices)
        {
            String vendor = hex4(d.getVendorId()), product = hex4(d.getProductId());
            String label = (text(d.getManufacturer()) + " " + text(d.getProduct())).strip();
            String name = (label.isEmpty() ? "Unknown device " + vendor + ":" + product : label)
                          + " [" + hex4(d.getRevision()) + "]";
            out.add(new MachineSettings.UsbFilter(name, true, vendor, product, hex4(d.getRevision()),
                                                  text(d.getManufacturer()), text(d.getProduct()),
                                                  text(d.getSerialNumber()), "0x" + hex4(d.getPort()),
                                                  d.getRemote() ? "yes" : "no"));
        }
        return List.copyOf(out);
    }

    private static String hex4(Integer value)
    {
        return String.format("%04X", value == null ? 0 : value & 0xffff);
    }

    /**
     * The running machine's temporary shared folders, read from its console
     * through a shared lock. Empty if the machine stopped meanwhile.
     */
    private List<MachineSettings.SharedFolder> temporaryFolders(IMachine m)
    {
        ISession session = mgr.getSessionObject();
        try
        {
            m.lockMachine(session, LockType.Shared);
        }
        catch (RuntimeException e)
        {
            return List.of();
        }
        try
        {
            IConsole console = session.getConsole();
            if (console == null)
                return List.of();
            List<MachineSettings.SharedFolder> out = new ArrayList<>();
            for (ISharedFolder f : console.getSharedFolders())
                out.add(new MachineSettings.SharedFolder(f.getName(), f.getHostPath(), f.getWritable(),
                                                         f.getAutoMount(), f.getAutoMountPoint(), true));
            return out;
        }
        finally
        {
            safeRun(session::unlockMachine);
        }
    }

    private SettingsOptions readOptions(IMachine m)
    {
        VmState state = VmState.fromMain(m.getState().name());
        SettingsOptions.Access access = access(m);
        String reason = switch (access)
        {
            case FULL -> "";
            case SAVED -> "The machine has a saved state, so only some settings can be changed. "
                          + "Power it off, or discard the saved state, to change the rest.";
            case RUNNING -> "The machine is " + state.label().toLowerCase() + ", so only what can change while it "
                            + "runs is enabled. Shut it down to change the rest.";
            case READ_ONLY -> state.isOnline() || state.canStart()
                              ? "The machine is in use. Shut it down to change its settings."
                              : "The machine is " + state.label().toLowerCase()
                                + "; its settings cannot be changed now.";
        };

        ISystemProperties sp = vbox.getSystemProperties();
        IHost host = vbox.getHost();
        PlatformArchitecture arch = m.getPlatform().getArchitecture();
        IPlatformProperties pp = vbox.getPlatformProperties(arch);

        Map<String, SettingsOptions.VramRange> vram = new HashMap<>();
        List<String> with3d = new ArrayList<>();
        List<String> gfx = new ArrayList<>();
        for (GraphicsControllerType t : pp.getSupportedGfxControllerTypes())
        {
            if (t == GraphicsControllerType.Null)
                continue;
            gfx.add(t.name());
            Holder<Long> min = new Holder<>();
            Holder<Long> max = new Holder<>();
            pp.getSupportedVRAMRange(t, false, min, max);
            long max3d = max.value;
            boolean can3d = pp.getSupportedGfxFeaturesForType(t).contains(GraphicsFeature.Acceleration3D);
            if (can3d)
            {
                with3d.add(t.name());
                Holder<Long> min3 = new Holder<>();
                Holder<Long> max3 = new Holder<>();
                pp.getSupportedVRAMRange(t, true, min3, max3);
                max3d = max3.value;
            }
            vram.put(t.name(), new SettingsOptions.VramRange(min.value, max.value, max3d));
        }

        Map<String, SettingsOptions.Bus> buses = new HashMap<>();
        ChipsetType chipset = m.getPlatform().getChipsetType();
        for (StorageBus b : pp.getSupportedStorageBuses())
        {
            List<StorageControllerType> types = pp.getStorageControllerTypesForBus(b);
            buses.put(b.name(), new SettingsOptions.Bus(pp.getMaxPortCountForStorageBus(b),
                                                        pp.getMaxDevicesPerPortForStorageBus(b),
                                                        names(pp.getDeviceTypesForStorageBus(b)),
                                                        pp.getMinPortCountForStorageBus(b),
                                                        pp.getMaxInstancesOfStorageBus(chipset, b), names(types),
                                                        names(types.stream()
                                                                   .filter(pp::getStorageControllerHotplugCapable)
                                                                   .toList())));
        }

        List<String> usb = new ArrayList<>();
        usb.add(MachineSettings.USB_NONE);
        for (USBControllerType t : pp.getSupportedUSBControllerTypes())
            if (t != USBControllerType.Null && t != USBControllerType.Last)
                usb.add(t.name());

        List<String> boot = new ArrayList<>();
        boot.add(MachineSettings.BOOT_NONE);
        boot.addAll(names(pp.getSupportedBootDevices()).stream().filter(n -> !n.equals("Null")).toList());

        long hostMb = host.getMemorySize();
        long hostCpus = host.getProcessorOnlineCount();
        return new SettingsOptions(
                access, reason, arch.name(),
                sp.getMinGuestRAM(), Math.min(sp.getMaxGuestRAM(), hostMb), hostMb,
                sp.getMinGuestCPUCount(), Math.min(sp.getMaxGuestCPUCount(), hostCpus), hostCpus,
                sp.getMaxGuestMonitors(), Map.copyOf(vram), List.copyOf(with3d),
                names(pp.getSupportedFirmwareTypes()), List.copyOf(boot), (int) (long) pp.getMaxBootPosition(),
                names(pp.getSupportedTpmTypes()), List.copyOf(gfx),
                names(pp.getSupportedAudioControllerTypes()),
                names(pp.getSupportedNetworkAdapterTypes()).stream().filter(n -> !n.equals("Null")).toList(),
                (int) adapterCount(m, pp), List.copyOf(usb), Map.copyOf(buses),
                interfaceNames(host, HostNetworkInterfaceType.Bridged),
                interfaceNames(host, HostNetworkInterfaceType.HostOnly),
                List.copyOf(vbox.getInternalNetworks()),
                vbox.getNATNetworks().stream().map(INATNetwork::getNetworkName).toList(),
                hostOnlyNetworkNames(), new File(m.getSettingsFilePath()).getParent(),
                names(sp.getSupportedClipboardModes()), names(sp.getSupportedDnDModes()),
                (int) (long) pp.getSerialPortCount(), names(sp.getSupportedPortModes()),
                List.of("Null", "External", "Guest"), remoteDisplayExtPack(m, sp),
                names(sp.getSupportedRecordingFeatures()).stream().filter(n -> !n.equals("None")).toList(),
                hostUsbDevices(host),
                names(pp.getSupportedChipsetTypes()).stream().filter(n -> !n.equals("Null")).toList(),
                names(sp.getSupportedPointingHIDTypes()).stream().filter(n -> !n.equals("None")).toList(),
                names(pp.getSupportedParavirtProviders()),
                names(sp.getExecutionEnginesForVmCpuArchitecture(arch == PlatformArchitecture.ARM
                                                                 ? CPUArchitecture.ARMv8_64 : CPUArchitecture.AMD64))
                        .stream().filter(n -> !n.equals("NotSet")).toList(),
                host.getProcessorFeature(ProcessorFeature.PAE),
                host.getProcessorFeature(ProcessorFeature.NestedHWVirt),
                host.getProcessorFeature(ProcessorFeature.NestedPaging), names(sp.getSupportedAudioDriverTypes()),
                names(sp.getSupportedKeyboardHIDTypes()).stream().filter(n -> !n.equals("None")).toList(),
                names(pp.getSupportedUartTypes()), genericDrivers(), names(sp.getSupportedRecordingVSModes()));
    }

    /**
     * What would serve the machine's remote display: an extension pack's
     * name, BUILT_IN_VRDP for the server some builds install themselves,
     * or "" if there is none.
     */
    private String remoteDisplayExtPack(IMachine m, ISystemProperties sp)
    {
        String pack = text(m.getVRDEServer().getVRDEExtPack());
        if (pack.isEmpty())
            pack = text(sp.getDefaultVRDEExtPack());
        if (pack.equals(BUILT_IN_VRDP))
            return pack;
        return !pack.isEmpty() && vbox.getExtensionPackManager().isExtPackUsable(pack) ? pack : "";
    }

    /**
     * Applies after - before to a write-locked machine. Order matters for
     * storage: devices are detached before new ones take their slots. With
     * undo, the machine runs: see writeRunningMedia.
     */
    private void writeSettings(IMachine sm, MachineSettings before, MachineSettings after, List<IMedium> created,
                               List<Runnable> undo, Set<String> force)
    {
        MachineSettings.General g0 = before.general(), g1 = after.general();
        if (!g0.name().equals(g1.name()))
            sm.setName(g1.name());
        if (!g0.osTypeId().equals(g1.osTypeId()))
            sm.setOSTypeId(g1.osTypeId());
        if (!g0.description().equals(g1.description()))
            sm.setDescription(g1.description());
        /* The clipboard and drag-and-drop modes are set last, by applySettings. */

        MachineSettings.SystemSettings s0 = before.system(), s1 = after.system();
        if (s0.memoryMb() != s1.memoryMb())
            sm.setMemorySize(s1.memoryMb());
        /* Processors attached to a running machine change in liveSteps. */
        if (undo == null)
            writeCpus(sm, s0, s1);
        if (!s0.firmware().equals(s1.firmware()))
            sm.getFirmwareSettings().setFirmwareType(FirmwareType.valueOf(s1.firmware()));
        if (!s0.bootOrder().equals(s1.bootOrder()))
            for (int i = 0; i < s1.bootOrder().size(); i++)
                sm.setBootOrder((long) i + 1, DeviceType.valueOf(s1.bootOrder().get(i)));
        if (!s0.tpm().equals(s1.tpm()))
            sm.getTrustedPlatformModule().setType(TpmType.valueOf(s1.tpm()));
        if (s0.rtcUseUtc() != s1.rtcUseUtc())
            sm.getPlatform().setRTCUseUTC(s1.rtcUseUtc());
        if (!s0.chipset().equals(s1.chipset()))
            sm.getPlatform().setChipsetType(ChipsetType.valueOf(s1.chipset()));
        if (s0.ioApic() != s1.ioApic())
            sm.getFirmwareSettings().setIOAPICEnabled(s1.ioApic());
        if (!s0.pointingDevice().equals(s1.pointingDevice()))
            sm.setPointingHIDType(PointingHIDType.valueOf(s1.pointingDevice()));
        if (s0.pae() != s1.pae())
            sm.getPlatform().getX86().setCPUProperty(CPUPropertyTypeX86.PAE, s1.pae());
        if (s0.nestedHwVirt() != s1.nestedHwVirt())
            sm.getPlatform().getX86().setCPUProperty(CPUPropertyTypeX86.HWVirt, s1.nestedHwVirt());
        if (s0.nestedPaging() != s1.nestedPaging())
            sm.getPlatform().getX86().setHWVirtExProperty(HWVirtExPropertyType.NestedPaging, s1.nestedPaging());
        if (!s0.paravirt().equals(s1.paravirt()))
            sm.setParavirtProvider(ParavirtProvider.valueOf(s1.paravirt()));
        if (!s0.paravirtDebug().equals(s1.paravirtDebug()))
            sm.setParavirtDebug(s1.paravirtDebug());
        if (!s0.keyboard().equals(s1.keyboard()))
            sm.setKeyboardHIDType(KeyboardHIDType.valueOf(s1.keyboard()));
        if (!s0.executionEngine().equals(s1.executionEngine()))
            sm.setVMExecutionEngine(VMExecutionEngine.valueOf(s1.executionEngine()));
        /* The execution cap and secure boot are set by applySettings. */

        MachineSettings.Display d0 = before.display(), d1 = after.display();
        IGraphicsAdapter gfx = sm.getGraphicsAdapter();
        /* Controller first: the VRAM limits depend on it. */
        if (!d0.controller().equals(d1.controller()))
            gfx.setGraphicsControllerType(GraphicsControllerType.valueOf(d1.controller()));
        if (d0.accelerate3d() != d1.accelerate3d())
            gfx.setFeature(GraphicsFeature.Acceleration3D, d1.accelerate3d());
        if (d0.vramMb() != d1.vramMb())
            gfx.setVRAMSize(d1.vramMb());
        if (d0.monitors() != d1.monitors())
            gfx.setMonitorCount(d1.monitors());

        writeBandwidthLimits(sm, before.bandwidthGroups(), after.bandwidthGroups(), undo);
        if (undo != null)
            writeRunningMedia(sm, before.storage(), after.storage(), created, undo, force);
        else
            writeStorage(sm, before.storage(), after.storage(), created);

        MachineSettings.Audio a0 = before.audio(), a1 = after.audio();
        IAudioAdapter audio = sm.getAudioSettings().getAdapter();
        if (a0.enabled() != a1.enabled())
            audio.setEnabled(a1.enabled());
        if (!a0.driver().equals(a1.driver()))
            audio.setAudioDriver(AudioDriverType.valueOf(a1.driver()));
        if (!a0.controller().equals(a1.controller()))
            audio.setAudioController(AudioControllerType.valueOf(a1.controller()));
        if (a0.input() != a1.input())
            audio.setEnabledIn(a1.input());
        if (a0.output() != a1.output())
            audio.setEnabledOut(a1.output());

        for (MachineSettings.Adapter n1 : after.network())
        {
            MachineSettings.Adapter n0 = before.network().stream().filter(n -> n.slot() == n1.slot())
                                               .findFirst().orElse(null);
            if (n1.equals(n0))
                continue;
            INetworkAdapter n = sm.getNetworkAdapter(n1.slot());
            NetworkAttachmentType att = NetworkAttachmentType.valueOf(n1.attachment());
            setNetworkName(n, att, n1.networkName());
            /* Main drops a property set to "", as VBoxManage's --nic-generic-drv-prop does. */
            Map<String, String> p0 = n0 == null ? Map.of() : n0.genericProperties();
            for (String key : p0.keySet())
                if (!n1.genericProperties().containsKey(key))
                    n.setProperty(key, "");
            n1.genericProperties().forEach((key, value) ->
            {
                if (!value.equals(p0.get(key)))
                    n.setProperty(key, value);
            });
            if (n0 == null || !n0.attachment().equals(n1.attachment()))
                n.setAttachmentType(att);
            if (n0 == null || !n0.adapterType().equals(n1.adapterType()))
                n.setAdapterType(NetworkAdapterType.valueOf(n1.adapterType()));
            if (n0 == null || !n0.mac().equalsIgnoreCase(n1.mac()))
                n.setMACAddress(n1.mac());
            if (n0 == null || n0.cableConnected() != n1.cableConnected())
                n.setCableConnected(n1.cableConnected());
            if (n0 == null || !n0.promiscuous().equals(n1.promiscuous()))
                n.setPromiscModePolicy(NetworkAdapterPromiscModePolicy.valueOf(n1.promiscuous()));
            if (n0 == null || !n0.bandwidthGroup().equals(n1.bandwidthGroup()))
                n.setBandwidthGroup(bandwidthGroup(sm, n1.bandwidthGroup()));
            if (n0 == null || n0.enabled() != n1.enabled())
                n.setEnabled(n1.enabled());
        }
        /* Only now that nothing uses them: Main refuses to delete a group in use. */
        Set<String> keep = new HashSet<>();
        after.bandwidthGroups().forEach(g -> keep.add(g.name()));
        for (MachineSettings.BandwidthGroup g : before.bandwidthGroups())
            if (!keep.contains(g.name()))
                sm.getBandwidthControl().deleteBandwidthGroup(g.name());

        if (!before.usbController().equals(after.usbController()))
        {
            for (IUSBController c : sm.getUSBControllers())
                sm.removeUSBController(c.getName());
            /* Like the Qt GUI: USB 2.0 is an OHCI and an EHCI controller together. */
            switch (after.usbController())
            {
                case "OHCI" -> sm.addUSBController("OHCI", USBControllerType.OHCI);
                case "EHCI" ->
                {
                    sm.addUSBController("OHCI", USBControllerType.OHCI);
                    sm.addUSBController("EHCI", USBControllerType.EHCI);
                }
                case "XHCI" -> sm.addUSBController("xHCI", USBControllerType.XHCI);
                default -> { /* None. */ }
            }
        }

        if (!before.usbFilters().equals(after.usbFilters()))
        {
            /* Like the Qt GUI: the list is replaced as a whole, which keeps its order. */
            IUSBDeviceFilters filters = sm.getUSBDeviceFilters();
            for (long i = filters.getDeviceFilters().size(); i > 0; i--)
                filters.removeDeviceFilter(i - 1);
            long position = 0;
            for (MachineSettings.UsbFilter u : after.usbFilters())
            {
                IUSBDeviceFilter f = filters.createDeviceFilter(u.name());
                f.setActive(u.active());
                f.setVendorId(u.vendorId());
                f.setProductId(u.productId());
                f.setRevision(u.revision());
                f.setManufacturer(u.manufacturer());
                f.setProduct(u.product());
                f.setSerialNumber(u.serialNumber());
                f.setPort(u.port());
                f.setMaskedInterfaces(u.maskedInterfaces());
                f.setRemote(switch (u.remote())
                {
                    case "yes" -> "1";
                    case "no" -> "0";
                    default -> "";
                });
                filters.insertDeviceFilter(position++, f);
            }
        }

        for (MachineSettings.SerialPort p1 : after.serialPorts())
        {
            MachineSettings.SerialPort p0 = before.serialPorts().stream().filter(p -> p.slot() == p1.slot())
                                                  .findFirst().orElse(null);
            if (p1.equals(p0))
                continue;
            ISerialPort p = sm.getSerialPort(p1.slot());
            /* Main refuses a mode that needs a path while the path is empty, and an empty path while the mode
               needs one: so a new path goes in before the mode, and an emptied one after it. */
            boolean pathChanged = p0 == null || !p0.path().equals(p1.path());
            boolean pathFirst = !p1.path().isEmpty();
            if (pathChanged && pathFirst)
                p.setPath(p1.path());
            if (p0 == null || p0.server() != p1.server())
                p.setServer(p1.server());
            if (p0 == null || p0.irq() != p1.irq())
                p.setIRQ(p1.irq());
            if (p0 == null || p0.ioAddress() != p1.ioAddress())
                p.setIOAddress(p1.ioAddress());
            if (p0 == null || !p0.hostMode().equals(p1.hostMode()))
                p.setHostMode(PortMode.valueOf(p1.hostMode()));
            if (pathChanged && !pathFirst)
                p.setPath(p1.path());
            if (p0 == null || !p0.uartType().equals(p1.uartType()))
                p.setUartType(UartType.valueOf(p1.uartType()));
            if (p0 == null || p0.enabled() != p1.enabled())
                p.setEnabled(p1.enabled());
        }

        MachineSettings.RemoteDisplay v0 = before.remoteDisplay(), v1 = after.remoteDisplay();
        if (!v0.equals(v1))
        {
            IVRDEServer vrde = sm.getVRDEServer();
            if (!v0.ports().equals(v1.ports()))
                vrde.setVRDEProperty("TCP/Ports", v1.ports());
            if (!v0.authType().equals(v1.authType()))
                vrde.setAuthType(AuthType.valueOf(v1.authType()));
            if (v0.authTimeoutMs() != v1.authTimeoutMs())
                vrde.setAuthTimeout(v1.authTimeoutMs());
            if (v0.multipleConnections() != v1.multipleConnections())
                vrde.setAllowMultiConnection(v1.multipleConnections());
            if (!v0.securityMethod().equals(v1.securityMethod()))
                vrde.setVRDEProperty("Security/Method", v1.securityMethod());
            if (!v0.address().equals(v1.address()))
                vrde.setVRDEProperty("TCP/Address", v1.address());
            if (v0.videoChannel() != v1.videoChannel())
                vrde.setVRDEProperty("VideoChannel/Enabled", v1.videoChannel() ? "true" : "false");
            if (v0.videoQuality() != v1.videoQuality())
                vrde.setVRDEProperty("VideoChannel/Quality", Long.toString(v1.videoQuality()));
            /* Last: on a running machine this starts the server with the settings above. */
            if (v0.enabled() != v1.enabled())
                vrde.setEnabled(v1.enabled());
        }

        writeRecording(sm, before.recording(), after.recording());

        /* Temporary folders belong to the console: writeTemporaryFolders. */
        for (MachineSettings.SharedFolder f0 : before.sharedFolders())
            if (!f0.temporary() && !after.sharedFolders().contains(f0))
                sm.removeSharedFolder(f0.name());
        for (MachineSettings.SharedFolder f1 : after.sharedFolders())
            if (!f1.temporary() && !before.sharedFolders().contains(f1))
                sm.createSharedFolder(f1.name(), f1.hostPath(), f1.writable(), f1.autoMount(), f1.mountPoint());
    }

    /**
     * Writes the recording settings to every screen, as the Qt GUI does.
     * Only what changed is set: an unset file name stands for Main's default,
     * one per screen. Recording itself is switched last, since Main refuses
     * option changes to a running machine while it is enabled. On a running
     * machine this only saves the setting; liveSteps starts or stops it.
     */
    private static void writeRecording(IMachine sm, MachineSettings.Recording r0, MachineSettings.Recording r1)
    {
        if (r0.equals(r1))
            return;
        IRecordingSettings rs = sm.getRecordingSettings();
        List<RecordingFeature> features = new ArrayList<>();
        if (r1.video())
            features.add(RecordingFeature.Video);
        if (r1.audio())
            features.add(RecordingFeature.Audio);
        for (IRecordingScreenSettings screen : rs.getScreens())
        {
            int id = (int) (long) screen.getId();
            if (!r0.file().equals(r1.file()))
                screen.setFilename(r1.file());
            if (r0.width() != r1.width())
                screen.setVideoWidth(r1.width());
            if (r0.height() != r1.height())
                screen.setVideoHeight(r1.height());
            if (r0.fps() != r1.fps())
                screen.setVideoFPS(r1.fps());
            if (r0.videoKbps() != r1.videoKbps())
                screen.setVideoRate(r1.videoKbps());
            if (r0.video() != r1.video() || r0.audio() != r1.audio())
                screen.setFeatures(features);
            if (!r0.audioProfile().equals(r1.audioProfile()))
            {
                /* The Qt GUI's three profiles, all 16 bits. */
                screen.setAudioHz(switch (r1.audioProfile())
                {
                    case "low" -> 8000L;
                    case "high" -> 48000L;
                    default -> 22050L;
                });
                screen.setAudioBits(16L);
                screen.setAudioChannels(r1.audioProfile().equals("low") ? 1L : 2L);
            }
            if (r0.maxSeconds() != r1.maxSeconds())
                screen.setMaxTime(r1.maxSeconds());
            if (r0.maxMb() != r1.maxMb())
                screen.setMaxFileSize(r1.maxMb());
            if (!r0.scaling().equals(r1.scaling()))
                screen.setVideoScalingMode(RecordingVideoScalingMode.valueOf(r1.scaling()));
            boolean on = id < r1.screens().size() && r1.screens().get(id);
            if (screen.getEnabled() != on)
                screen.setEnabled(on);
        }
        if (r0.enabled() != r1.enabled())
            rs.setEnabled(r1.enabled());
    }

    /**
     * Secure boot, as the Qt GUI sets it: turning it on needs a UEFI variable
     * store with the platform key enrolled, so a machine without one gets
     * one, with Oracle's platform key and Microsoft's default signatures.
     * The store lives in memory until saveSettings writes it, so this comes
     * after everything else Main may refuse. The firmware is EFI by now:
     * the dialog keeps secure boot as it was on any other firmware.
     */
    private static void writeSecureBoot(IMachine sm, MachineSettings.SystemSettings s0,
                                        MachineSettings.SystemSettings s1)
    {
        if (s0.secureBoot() == s1.secureBoot() && !(s1.secureBoot() && s1.resetSecureBootKeys()))
            return;
        INvramStore nvram = sm.getNonVolatileStore();
        if (!s1.secureBoot())
        {
            nvram.getUefiVariableStore().setSecureBootEnabled(false);
            return;
        }
        IUefiVariableStore store;
        try
        {
            store = nvram.getUefiVariableStore();
        }
        catch (VBoxException e)
        {
            /* "No NVRAM store file found": the machine never had one. */
            nvram.initUefiVariableStore(0L);
            store = nvram.getUefiVariableStore();
        }
        if (s1.resetSecureBootKeys())
        {
            /* As the Qt GUI's Reset Secure Boot Keys: the default keys again, whatever the guest enrolled. */
            store.enrollOraclePlatformKey();
            store.enrollDefaultMsSignatures();
            store.setSecureBootEnabled(true);
            return;
        }
        try
        {
            store.setSecureBootEnabled(true);
        }
        catch (VBoxException e)
        {
            /* Refused while the platform key is not enrolled. */
            store.enrollOraclePlatformKey();
            store.enrollDefaultMsSignatures();
            store.setSecureBootEnabled(true);
        }
    }

    /** The ids of the processors attached, with CPU hot-plug; empty without it. */
    private static List<Long> attachedCpus(IMachine m)
    {
        if (!m.getCPUHotPlugEnabled())
            return List.of();
        List<Long> ids = new ArrayList<>();
        for (long i = 0; i < m.getCPUCount(); i++)
            if (m.getCPUStatus(i))
                ids.add(i);
        return ids;
    }

    /**
     * The processor count, CPU hot-plug and the processors attached, of a
     * machine that is off, in the order Main allows: it refuses a count
     * below a processor still attached, and turning hot-plug off unless
     * exactly the processors below the count are attached. Turning it on
     * attaches all of them, so the unwanted ones are detached after.
     */
    private static void writeCpus(IMachine sm, MachineSettings.SystemSettings s0,
                                  MachineSettings.SystemSettings s1)
    {
        Set<Long> was = new HashSet<>(s0.attachedIds());
        Set<Long> want = new HashSet<>(s1.attachedIds());
        if (s0.cpuHotPlug())
        {
            for (long id : s0.attachedCpus())
                if (!want.contains(id))
                    sm.hotUnplugCPU(id);
            if (s0.cpus() != s1.cpus())
                sm.setCPUCount(s1.cpus());
            for (long id : s1.attachedIds())
                if (!was.contains(id))
                    sm.hotPlugCPU(id);
            if (!s1.cpuHotPlug())
                sm.setCPUHotPlugEnabled(false);
            return;
        }
        if (s0.cpus() != s1.cpus())
            sm.setCPUCount(s1.cpus());
        if (!s1.cpuHotPlug())
            return;
        sm.setCPUHotPlugEnabled(true);
        for (long id = 0; id < s1.cpus(); id++)
            if (!want.contains(id))
                sm.hotUnplugCPU(id);
    }

    /**
     * Whether the machine has a UEFI variable store with secure boot on;
     * false without a store. Read through a session, as the Qt GUI's
     * settings dialog does: the machine's own NVRAM store loads the file
     * once and keeps it, so it misses what a settings session saved since.
     */
    private boolean secureBoot(IMachine m)
    {
        ISession session = mgr.getSessionObject();
        IMachine from = m;
        boolean locked = false;
        try
        {
            m.lockMachine(session, LockType.Shared);
            locked = true;
            from = session.getMachine();
        }
        catch (RuntimeException e)
        {
            /* Busy: the machine's own copy is the best there is. */
        }
        try
        {
            return secureBootOf(from);
        }
        finally
        {
            if (locked)
                safeRun(session::unlockMachine);
        }
    }

    /** The same from the file: without locking the machine, and right after it was changed as well. */
    private static boolean secureBootInFile(IMachine m)
    {
        String file = m.getFirmwareSettings().getFirmwareType() == FirmwareType.BIOS
                      ? "" : text(m.getNonVolatileStore().getNonVolatileStorageFile());
        return !file.isEmpty() && NvramFile.secureBoot(Path.of(file));
    }

    private static boolean secureBootOf(IMachine m)
    {
        try
        {
            return m.getNonVolatileStore().getUefiVariableStore().getSecureBootEnabled();
        }
        catch (VBoxException e)
        {
            return false;
        }
    }

    /** The NAT engine's rules; Main gives each as "name,protocol,host IP,host port,guest IP,guest port". */
    private static List<MachineSettings.PortForward> portForwards(INATEngine nat)
    {
        List<MachineSettings.PortForward> out = new ArrayList<>();
        for (String r : nat.getRedirects())
        {
            /* A name cannot hold a comma (Main refuses one), so six fields, the IPs possibly empty. */
            String[] f = r.split(",", -1);
            if (f.length != 6)
                continue;
            String protocol = Integer.parseInt(f[1]) == NATProtocol.UDP.value() ? "UDP" : "TCP";
            out.add(new MachineSettings.PortForward(f[0], protocol, f[2], Integer.parseInt(f[3]), f[4],
                                                    Integer.parseInt(f[5])));
        }
        return out;
    }

    /**
     * Brings each adapter's NAT rules from before to after: a changed rule is
     * removed and added again. Removals go first, so a rule can take over a
     * name or host port another gives up. Main passes each change to a
     * running machine at once, which discardSettings cannot take back; so
     * with undo (a running machine) each change adds its opposite, for the
     * caller to run if the save fails.
     */
    private static void writePortForwards(IMachine sm, List<MachineSettings.Adapter> before,
                                          List<MachineSettings.Adapter> after, List<Runnable> undo)
    {
        for (MachineSettings.Adapter n1 : after)
        {
            List<MachineSettings.PortForward> r0 = before.stream().filter(n -> n.slot() == n1.slot())
                                                         .findFirst().map(MachineSettings.Adapter::portForwards)
                                                         .orElse(List.of());
            List<MachineSettings.PortForward> r1 = n1.portForwards();
            if (r0.equals(r1))
                continue;
            INATEngine nat = sm.getNetworkAdapter(n1.slot()).getNATEngine();
            for (MachineSettings.PortForward r : r0)
                if (!r1.contains(r))
                {
                    nat.removeRedirect(r.name());
                    if (undo != null)
                        undo.add(() -> addRedirect(nat, r));
                }
            for (MachineSettings.PortForward r : r1)
                if (!r0.contains(r))
                {
                    addRedirect(nat, r);
                    if (undo != null)
                        undo.add(() -> nat.removeRedirect(r.name()));
                }
        }
    }

    private static void addRedirect(INATEngine nat, MachineSettings.PortForward r)
    {
        nat.addRedirect(r.name(), NATProtocol.valueOf(r.protocol()), r.hostIp(), r.hostPort(), r.guestIp(),
                        r.guestPort());
    }

    /**
     * Removes the running machine's temporary shared folders that are gone
     * or changed. They are not part of the settings, so discardSettings cannot
     * take them back: each change adds its opposite to undo, for the caller
     * to run if the save fails.
     */
    private static void removeTemporaryFolders(IConsole console, List<MachineSettings.SharedFolder> before,
                                               List<MachineSettings.SharedFolder> after, List<Runnable> undo)
    {
        for (MachineSettings.SharedFolder f0 : before)
            if (f0.temporary() && !after.contains(f0))
            {
                console.removeSharedFolder(f0.name());
                undo.add(() -> console.createSharedFolder(f0.name(), f0.hostPath(), f0.writable(), f0.autoMount(),
                                                          f0.mountPoint()));
            }
    }

    /** Adds the temporary shared folders that are new or changed; see removeTemporaryFolders. */
    private static void addTemporaryFolders(IConsole console, List<MachineSettings.SharedFolder> before,
                                            List<MachineSettings.SharedFolder> after, List<Runnable> undo)
    {
        for (MachineSettings.SharedFolder f1 : after)
            if (f1.temporary() && !before.contains(f1))
            {
                console.createSharedFolder(f1.name(), f1.hostPath(), f1.writable(), f1.autoMount(), f1.mountPoint());
                undo.add(() -> console.removeSharedFolder(f1.name()));
            }
    }

    /**
     * Creates the bandwidth groups that are new and sets the limits that
     * changed; deleting the groups that went waits until nothing uses them.
     * Main applies a limit to a running machine at once and discardSettings
     * does not take it back there, so with undo each adds its opposite.
     */
    private static void writeBandwidthLimits(IMachine sm, List<MachineSettings.BandwidthGroup> before,
                                             List<MachineSettings.BandwidthGroup> after, List<Runnable> undo)
    {
        if (before.equals(after))
            return;
        IBandwidthControl control = sm.getBandwidthControl();
        Map<String, MachineSettings.BandwidthGroup> old = new HashMap<>();
        before.forEach(g -> old.put(g.name(), g));
        for (MachineSettings.BandwidthGroup g1 : after)
        {
            MachineSettings.BandwidthGroup g0 = old.get(g1.name());
            if (g0 == null)
                control.createBandwidthGroup(g1.name(), BandwidthGroupType.valueOf(g1.type()), g1.maxBytesPerSec());
            else if (g0.maxBytesPerSec() != g1.maxBytesPerSec())
            {
                IBandwidthGroup g = control.getBandwidthGroup(g1.name());
                g.setMaxBytesPerSec(g1.maxBytesPerSec());
                if (undo != null)
                    undo.add(() -> g.setMaxBytesPerSec(g0.maxBytesPerSec()));
            }
        }
    }

    /** The machine's bandwidth group of this name, or null for "". */
    private static IBandwidthGroup bandwidthGroup(IMachine sm, String name)
    {
        return name.isEmpty() ? null : sm.getBandwidthControl().getBandwidthGroup(name);
    }

    /**
     * Applies the Storage page in the order Main needs: controllers that are
     * gone are removed with their devices; devices that moved, went or now
     * hold another disk are detached; controllers are renamed (through a
     * temporary name, so two can swap names), reconfigured and added; new
     * disks are created; then devices are attached and their flags set.
     * Every disk created is added to created, for the caller to delete if
     * the save fails.
     */
    private void writeStorage(IMachine sm, List<MachineSettings.Controller> before,
                              List<MachineSettings.Controller> wanted, List<IMedium> created)
    {
        Map<String, MachineSettings.Controller> old = new HashMap<>();
        for (MachineSettings.Controller c : before)
            old.put(c.name(), c);
        /* Main cannot change a controller's bus: as in the Qt GUI, such a one is removed and added anew. */
        List<MachineSettings.Controller> after = wanted.stream()
                .map(c -> c.isNew() || old.get(c.originalName()).bus().equals(c.bus()) ? c
                          : new MachineSettings.Controller(c.name(), c.bus(), c.type(), c.portCount(),
                                                           c.hostIoCache(), "", c.attachments()))
                .toList();
        Set<String> kept = new HashSet<>();
        for (MachineSettings.Controller c : after)
            if (!c.isNew())
                kept.add(c.originalName());
        for (MachineSettings.Controller c0 : before)
            if (!kept.contains(c0.name()))
                sm.removeStorageController(c0.name());

        for (MachineSettings.Controller c1 : after)
        {
            if (c1.isNew())
                continue;
            MachineSettings.Controller c0 = old.get(c1.originalName());
            for (MachineSettings.Attachment a0 : c0.attachments())
                if (staying(a0, c1) == null)
                    sm.detachDevice(c0.name(), a0.port(), a0.device());
        }

        List<MachineSettings.Controller> renamed = after.stream()
                                                        .filter(c -> !c.isNew() && !c.name().equals(c.originalName()))
                                                        .toList();
        for (int i = 0; i < renamed.size(); i++)
            sm.getStorageControllerByName(renamed.get(i).originalName()).setName("vboxfx-rename-" + i);
        for (int i = 0; i < renamed.size(); i++)
            sm.getStorageControllerByName("vboxfx-rename-" + i).setName(renamed.get(i).name());

        for (MachineSettings.Controller c1 : after)
        {
            MachineSettings.Controller c0 = c1.isNew() ? null : old.get(c1.originalName());
            IStorageController ctrl = c0 == null ? sm.addStorageController(c1.name(), StorageBus.valueOf(c1.bus()))
                                                 : sm.getStorageControllerByName(c1.name());
            if (!ctrl.getControllerType().name().equals(c1.type()))
                ctrl.setControllerType(StorageControllerType.valueOf(c1.type()));
            if (ctrl.getPortCount() != c1.portCount())
                ctrl.setPortCount(c1.portCount());
            if (ctrl.getUseHostIOCache() != c1.hostIoCache())
                ctrl.setUseHostIOCache(c1.hostIoCache());
        }

        Map<String, IMedium> fresh = createDisks(after, created);

        for (MachineSettings.Controller c1 : after)
        {
            MachineSettings.Controller c0 = c1.isNew() ? null : old.get(c1.originalName());
            boolean usb = c1.type().equals(StorageControllerType.USB.name());
            for (MachineSettings.Attachment a1 : c1.attachments())
            {
                MachineSettings.Attachment a0 = c0 == null ? null
                        : c0.attachments().stream().filter(a -> a.sameSlot(a1) && staying(a, c1) == a1)
                            .findFirst().orElse(null);
                DeviceType type = DeviceType.valueOf(a1.type());
                if (a0 == null)
                    sm.attachDevice(c1.name(), a1.port(), a1.device(), type,
                                    a1.isNewDisk() ? fresh.get(a1.mediumLocation()) : openMedium(a1, type));
                else if (!a1.mediumLocation().equals(a0.mediumLocation()))
                    changeMedium(sm, c1.name(), a1, false);

                /* A device attached now starts with every flag off (USB devices are always hot-pluggable). */
                if (type == DeviceType.HardDisk && a1.nonRotational() != (a0 != null && a0.nonRotational()))
                    sm.nonRotationalDevice(c1.name(), a1.port(), a1.device(), a1.nonRotational());
                if (type == DeviceType.DVD && a1.tempEject() != (a0 != null && a0.tempEject()))
                    sm.temporaryEjectDevice(c1.name(), a1.port(), a1.device(), a1.tempEject());
                /* Main keeps the flag with the drive, whatever the medium, so it is put right either way. */
                if (type == DeviceType.DVD && a1.passthrough() != (a0 != null && a0.passthrough()))
                    sm.passthroughDevice(c1.name(), a1.port(), a1.device(), a1.passthrough());
                if (!usb && type != DeviceType.Floppy && a1.hotPluggable() != (a0 != null && a0.hotPluggable()))
                    sm.setHotPluggableForDevice(c1.name(), a1.port(), a1.device(), a1.hotPluggable());
                if (!a1.bandwidthGroup().equals(a0 == null ? "" : a0.bandwidthGroup()))
                    sm.setBandwidthGroupForDevice(c1.name(), a1.port(), a1.device(),
                                                  bandwidthGroup(sm, a1.bandwidthGroup()));
            }
        }
    }

    /** Creates the new disks in after, adding each to created; returns them by location. */
    private Map<String, IMedium> createDisks(List<MachineSettings.Controller> after, List<IMedium> created)
    {
        Map<String, IMedium> fresh = new HashMap<>();
        for (MachineSettings.Controller c1 : after)
            for (MachineSettings.Attachment a : c1.attachments())
                if (a.isNewDisk())
                {
                    IMedium disk = vbox.createMedium(diskFormat(a.mediumLocation()), a.mediumLocation(),
                                                     AccessMode.ReadWrite, DeviceType.HardDisk);
                    created.add(disk);
                    /* A dynamically allocated disk takes moments to create, so wait here. A pre-allocated one
                       takes as long as writing its size, the same as when the Qt GUI makes it. */
                    IProgress progress = disk.createBaseStorage(a.newDiskBytes(),
                            List.of(a.newDiskFixed() ? MediumVariant.Fixed : MediumVariant.Standard));
                    progress.waitForCompletion(-1);
                    if (progress.getResultCode() != 0)
                    {
                        IVirtualBoxErrorInfo info = progress.getErrorInfo();
                        throw new VBoxApiException(info != null ? info.getText()
                                                                : "Creating " + a.mediumLocation() + " failed",
                                                   progress.getResultCode(), null);
                    }
                    fresh.put(a.mediumLocation(), disk);
                }
        return fresh;
    }

    /**
     * The Storage page's changes to a running machine that can be taken back:
     * discs and floppies, which Main changes in the machine at once (so each
     * adds its opposite to undo), and Live CD/DVD. New disks are created here
     * too; liveSteps attaches them once everything else is saved.
     */
    private void writeRunningMedia(IMachine sm, List<MachineSettings.Controller> before,
                                   List<MachineSettings.Controller> after, List<IMedium> created,
                                   List<Runnable> undo, Set<String> force)
    {
        /* Not reached from the dialog (SettingsCheck.lockedChanges); Main would refuse these as well. */
        if (!before.stream().map(c -> c.withAttachments(List.of())).toList()
                   .equals(after.stream().map(c -> c.withAttachments(List.of())).toList()))
            throw new VBoxApiException("Storage controllers cannot be changed while the machine runs.",
                                       VBOX_E_INVALID_VM_STATE, null);
        for (MachineSettings.Controller c1 : after)
            for (MachineSettings.Controller c0 : before)
            {
                if (!c0.name().equals(c1.name()))
                    continue;
                for (MachineSettings.Attachment a0 : c0.attachments())
                {
                    MachineSettings.Attachment a1 = staying(a0, c1);
                    if (a1 == null)
                        continue;
                    if (!a1.mediumLocation().equals(a0.mediumLocation()))
                    {
                        String drive = driveKey(c1.name(), a1);
                        try
                        {
                            changeMedium(sm, c1.name(), a1, force.contains(drive));
                        }
                        catch (VBoxException e)
                        {
                            IVirtualBoxErrorInfo info = e.getVirtualBoxErrorInfo();
                            if (info == null || info.getResultDetail() != VERR_PDM_MEDIA_LOCKED)
                                throw e;
                            String disc = a0.mediumLocation().isEmpty() ? "the empty drive" : a0.mediumName();
                            throw new MediumLockedException(drive, "The guest has locked " + disc + " (" + c1.name()
                                                            + " port " + a1.port() + ", device " + a1.device()
                                                            + "), so the disc was not changed.", e.getResultCode(), e);
                        }
                        /* Forced: the guest may have locked the new disc already. */
                        undo.add(() -> changeMedium(sm, c1.name(), a0, true));
                    }
                    if (a1.type().equals("DVD") && a1.tempEject() != a0.tempEject())
                        sm.temporaryEjectDevice(c1.name(), a1.port(), a1.device(), a1.tempEject());
                }
            }
        createDisks(after, created);
    }

    /** Puts a's medium in its drive, or empties the drive. */
    private void changeMedium(IMachine sm, String controller, MachineSettings.Attachment a, boolean force)
    {
        if (a.mediumLocation().isEmpty())
            sm.unmountMedium(controller, a.port(), a.device(), force);
        else
            sm.mountMedium(controller, a.port(), a.device(), openMedium(a, DeviceType.valueOf(a.type())), force);
    }

    private static String driveKey(String controller, MachineSettings.Attachment a)
    {
        return controller + "@" + a.port() + "." + a.device();
    }

    /**
     * The device in c1 that a0 stays attached as: the one in the same slot
     * with the same type and, for a hard disk, the same disk. An optical or
     * floppy drive stays even if its medium changed (it is remounted).
     */
    private static MachineSettings.Attachment staying(MachineSettings.Attachment a0, MachineSettings.Controller c1)
    {
        for (MachineSettings.Attachment a1 : c1.attachments())
            if (a1.sameSlot(a0) && a1.type().equals(a0.type()) && !a1.isNewDisk()
                && (!a0.type().equals("HardDisk") || a1.mediumLocation().equals(a0.mediumLocation())))
                return a1;
        return null;
    }

    /** The medium for an attachment, or null for an empty drive. Registers it if needed. */
    private IMedium openMedium(MachineSettings.Attachment a, DeviceType type)
    {
        if (a.mediumLocation().isEmpty())
            return null;
        /* A drive of the host is there already; opened by its path it would be taken for an image. */
        for (IMedium drive : hostDrives(type))
            if (drive.getLocation().equals(a.mediumLocation()))
                return drive;
        AccessMode mode = type == DeviceType.HardDisk ? AccessMode.ReadWrite : AccessMode.ReadOnly;
        return vbox.openMedium(a.mediumLocation(), type, mode, false);
    }

    private List<IMedium> hostDrives(DeviceType type)
    {
        return type == DeviceType.DVD ? vbox.getHost().getDVDDrives()
               : type == DeviceType.Floppy ? vbox.getHost().getFloppyDrives() : List.of();
    }

    /**
     * What can be put into a drive of this type ("DVD", "Floppy"), or in place
     * of a disk ("HardDisk"): the host's drives and the images VirtualBox
     * knows whose file is there. Only an optical image can be in use by
     * several machines at once, so the others are left out while one has them.
     */
    public CompletableFuture<List<MediumChoice>> mediumChoices(String deviceType)
    {
        return mediumChoices(deviceType, "");
    }

    /**
     * As mediumChoices(deviceType), but an image that only machine ownId
     * uses is listed too: its Settings dialog may have taken it out of the
     * slot it is in. A disk that is part of one of its snapshots is not.
     */
    public CompletableFuture<List<MediumChoice>> mediumChoices(String deviceType, String ownId)
    {
        return call(() ->
        {
            DeviceType type = DeviceType.valueOf(deviceType);
            List<MediumChoice> out = new ArrayList<>();
            for (IMedium d : hostDrives(type))
                out.add(new MediumChoice(d.getLocation(), d.getName(), true));
            List<MediumChoice> images = new ArrayList<>();
            for (IMedium m : type == DeviceType.DVD ? vbox.getDVDImages()
                             : type == DeviceType.Floppy ? vbox.getFloppyImages() : vbox.getHardDisks())
                if ((type == DeviceType.DVD || m.getMachineIds().isEmpty() || onlyCurrentStateOf(m, ownId))
                    && m.getChildren().isEmpty() && new File(m.getLocation()).exists()
                    && known(m))
                    images.add(new MediumChoice(m.getLocation(), m.getName(), false,
                                                type == DeviceType.HardDisk ? m.getLogicalSize() : m.getSize(),
                                                m.getFormat()));
            images.sort(Comparator.comparing(MediumChoice::name, String.CASE_INSENSITIVE_ORDER));
            out.addAll(images);
            return List.copyOf(out);
        });
    }

    /**
     * Whether m can be read. Main reads a medium's size only once it has
     * been opened, so an image nothing has used since VBoxSVC started is
     * refreshed first, as the Qt GUI's medium enumerator does.
     */
    private static boolean known(IMedium m)
    {
        if (m.getState() != MediumState.NotCreated && m.getState() != MediumState.Inaccessible
            && (m.getLogicalSize() > 0 || m.getSize() > 0))
            return true;
        try
        {
            return m.refreshState() != MediumState.Inaccessible;
        }
        catch (RuntimeException e)
        {
            return false;
        }
    }

    /** Whether machine id uses m, and only in its current state. */
    private static boolean onlyCurrentStateOf(IMedium m, String id)
    {
        return !id.isEmpty() && m.getMachineIds().equals(List.of(id)) && m.getSnapshotIds(id).equals(List.of(id));
    }

    private static boolean has3d(IGraphicsAdapter g)
    {
        try
        {
            return g.isFeatureEnabled(GraphicsFeature.Acceleration3D);
        }
        catch (RuntimeException e)
        {
            return false; /* Not supported by this controller. */
        }
    }

    /** Adapters shown in the dialog: as many as the chipset has, at most four, like the Qt GUI. */
    private static long adapterCount(IMachine m, IPlatformProperties pp)
    {
        return Math.min(4, pp.getMaxNetworkAdapters(m.getPlatform().getChipsetType()));
    }

    private static String networkName(INetworkAdapter n, NetworkAttachmentType att)
    {
        String name = switch (att)
        {
            case Bridged -> n.getBridgedInterface();
            case HostOnly -> n.getHostOnlyInterface();
            case Internal -> n.getInternalNetwork();
            case NATNetwork -> n.getNATNetwork();
            case HostOnlyNetwork -> n.getHostOnlyNetwork();
            case Generic -> n.getGenericDriver();
            default -> "";
        };
        return Objects.requireNonNullElse(name, "");
    }

    private static void setNetworkName(INetworkAdapter n, NetworkAttachmentType att, String name)
    {
        switch (att)
        {
            case Bridged -> n.setBridgedInterface(name);
            case HostOnly -> n.setHostOnlyInterface(name);
            case Internal -> n.setInternalNetwork(name);
            case NATNetwork -> n.setNATNetwork(name);
            case HostOnlyNetwork -> n.setHostOnlyNetwork(name);
            case Generic -> n.setGenericDriver(name);
            default -> { /* NAT, not attached, ...: no name. */ }
        }
    }

    private List<MediumInfo> mediaInfo(List<IMedium> media, Map<String, String> machineNames)
    {
        List<MediumInfo> list = new ArrayList<>();
        for (IMedium m : media)
            list.add(mediumInfo(m, machineNames));
        list.sort(Comparator.comparing(MediumInfo::name, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(list);
    }

    private MediumInfo mediumInfo(IMedium m, Map<String, String> machineNames)
    {
        List<String> users = new ArrayList<>();
        boolean now = false;
        for (String machineId : m.getMachineIds())
        {
            String name = machineNames.computeIfAbsent(machineId, id ->
            {
                try
                {
                    return vbox.findMachine(id).getName();
                }
                catch (VBoxException e)
                {
                    return id;
                }
            });
            /* getSnapshotIds lists the machine's own id when its current state uses the medium. */
            boolean current = m.getSnapshotIds(machineId).contains(machineId);
            users.add(current ? name : name + " (snapshot)");
            now |= current;
        }
        List<MediumInfo> children = m.getDeviceType() == DeviceType.HardDisk
                                    ? m.getChildren().stream().map(c -> mediumInfo(c, machineNames)).toList()
                                    : List.of();
        /*
         * Main does not check media after VBoxSVC starts: they read as
         * Inaccessible ("Accessibility check was not yet performed") with no
         * size until refreshState(), which opens the file. The Qt GUI's
         * medium enumerator does the same for every medium it lists.
         */
        org.virtualbox_7_3.MediumState state = m.getState();
        if (state == org.virtualbox_7_3.MediumState.Inaccessible)
            state = m.refreshState();
        String error = state == org.virtualbox_7_3.MediumState.Inaccessible ? m.getLastAccessError() : "";
        return new MediumInfo(m.getId(), m.getName(), m.getLocation(), m.getDeviceType().name(), state.name(),
                              m.getFormat(), m.getLogicalSize(), m.getSize(), m.getType().name(), m.getReadOnly(),
                              Objects.requireNonNullElse(error, ""), List.copyOf(users), now, children,
                              m.getMachineIds().size(), m.getVariant().contains(MediumVariant.Fixed),
                              m.getParent() != null, Objects.requireNonNullElse(m.getDescription(), ""));
    }

    /** A registered medium by UUID; openMedium returns the registered object for a known id. */
    private IMedium findMedium(String id, DeviceType type)
    {
        return vbox.openMedium(id, type, type == DeviceType.HardDisk ? AccessMode.ReadWrite : AccessMode.ReadOnly,
                               false);
    }

    /** The DHCP server for a network, or null if there is none. */
    private IDHCPServer dhcpServer(String networkName)
    {
        try
        {
            return vbox.findDHCPServerByNetworkName(networkName);
        }
        catch (VBoxException e)
        {
            if (e.getResultCode() == VBOX_E_OBJECT_NOT_FOUND)
                return null;
            throw e;
        }
    }

    /** Host-only networks exist only on macOS hosts; elsewhere Main reports E_NOTIMPL. */
    private List<String> hostOnlyNetworkNames()
    {
        /* Asking anyway works but makes the generated glue print a stack trace while it builds the exception. */
        if (!System.getProperty("os.name", "").startsWith("Mac"))
            return List.of();
        try
        {
            return vbox.getHostOnlyNetworks().stream().map(IHostOnlyNetwork::getNetworkName).toList();
        }
        catch (VBoxException e)
        {
            if (e.getResultCode() == E_NOTIMPL)
                return List.of();
            throw e;
        }
    }

    private static String usbType(IMachine m)
    {
        List<USBControllerType> types = m.getUSBControllers().stream().map(IUSBController::getType).toList();
        if (types.contains(USBControllerType.XHCI))
            return "XHCI";
        if (types.contains(USBControllerType.EHCI))
            return "EHCI";
        if (types.contains(USBControllerType.OHCI))
            return "OHCI";
        return MachineSettings.USB_NONE;
    }

    private static List<String> interfaceNames(IHost host, HostNetworkInterfaceType type)
    {
        return host.findHostNetworkInterfacesOfType(type).stream().map(IHostNetworkInterface::getName).sorted()
                   .toList();
    }

    private static List<String> names(List<? extends Enum<?>> values)
    {
        return values.stream().map(Enum::name).toList();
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
                /* For global extra data Main gives the zero UUID. */
                boolean global = machineId == null || machineId.replaceAll("[0-]", "").isEmpty();
                return new VmEvent.ExtraDataChanged(global ? "" : machineId, e.getKey(), e.getValue());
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
