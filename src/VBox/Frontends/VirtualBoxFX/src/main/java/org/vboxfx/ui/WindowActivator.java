package org.vboxfx.ui;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Brings another program's window to the front on X11, XWayland included.
 * JavaFX can raise only its own windows, and the VM window leaves this to
 * whoever asked for it (IMachine::showConsoleWindow), which the Qt manager
 * does in NativeWindowSubsystem::X11ActivateWindow.
 */
final class WindowActivator
{
    /** XClientMessageEvent in the 64-bit XEvent union (24 longs). */
    private static final long EVENT_SIZE = 24 * 8;
    private static final int CLIENT_MESSAGE = 33;
    /** SubstructureNotifyMask | SubstructureRedirectMask: what window managers listen for on the root window. */
    private static final long ROOT_MASK = 1L << 19 | 1L << 20;
    /** EWMH source indication for pagers and the like: the user asked for this directly. */
    private static final long SOURCE_PAGER = 2;

    private WindowActivator() {}

    /**
     * Asks the window manager to activate window, switching to its desktop.
     *
     * @return false if there is no X server to ask
     */
    static boolean activate(long window)
    {
        String os = System.getProperty("os.name", "");
        if (System.getenv("DISPLAY") == null || os.startsWith("Windows") || os.startsWith("Mac"))
            return false;
        try (Arena arena = Arena.ofConfined())
        {
            SymbolLookup x11 = SymbolLookup.libraryLookup("libX11.so.6", arena);
            MemorySegment display = (MemorySegment) function(x11, "XOpenDisplay",
                                                             FunctionDescriptor.of(ADDRESS, ADDRESS))
                    .invokeExact(MemorySegment.NULL);
            if (display.equals(MemorySegment.NULL))
                return false;
            try
            {
                long root = (long) function(x11, "XDefaultRootWindow", FunctionDescriptor.of(JAVA_LONG, ADDRESS))
                        .invokeExact(display);
                long type = (long) function(x11, "XInternAtom",
                                            FunctionDescriptor.of(JAVA_LONG, ADDRESS, ADDRESS, JAVA_INT))
                        .invokeExact(display, arena.allocateFrom("_NET_ACTIVE_WINDOW"), 0);
                MemorySegment event = arena.allocate(EVENT_SIZE, 8);
                event.set(JAVA_INT, 0, CLIENT_MESSAGE);
                event.set(JAVA_LONG, 32, window);
                event.set(JAVA_LONG, 40, type);
                event.set(JAVA_INT, 48, 32); /* format: 32-bit data */
                event.set(JAVA_LONG, 56, SOURCE_PAGER);
                /* Only the message names the window: an X error about one closed meanwhile would end this app. */
                int sent = (int) function(x11, "XSendEvent",
                                          FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG, JAVA_INT, JAVA_LONG,
                                                                ADDRESS))
                        .invokeExact(display, root, 0, ROOT_MASK, event);
                return sent != 0;
            }
            finally
            {
                /* Also sends what is still queued. */
                int ignored = (int) function(x11, "XCloseDisplay", FunctionDescriptor.of(JAVA_INT, ADDRESS))
                        .invokeExact(display);
            }
        }
        catch (Throwable t) /* No libX11, or native access denied. */
        {
            return false;
        }
    }

    private static MethodHandle function(SymbolLookup library, String name, FunctionDescriptor type)
    {
        return Linker.nativeLinker().downcallHandle(library.findOrThrow(name), type);
    }
}
