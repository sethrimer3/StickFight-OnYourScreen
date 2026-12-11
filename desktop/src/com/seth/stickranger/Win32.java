package com.seth.stickranger;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * The few user32 calls the overlay needs, made through Java's built-in foreign
 * function API (no JNA, nothing extracted to disk, no admin rights). Everything
 * here is optional: off Windows, or if a call fails, ok stays false and the
 * overlay still works, it just can't pass clicks through on its own.
 */
final class Win32 {
    static final int GWL_EXSTYLE = -20;
    static final long WS_EX_TRANSPARENT = 0x20L, WS_EX_TOOLWINDOW = 0x80L, WS_EX_APPWINDOW = 0x40000L,
            WS_EX_LAYERED = 0x80000L, WS_EX_NOACTIVATE = 0x08000000L;

    private static MethodHandle findWindow, getLong, setLong, keyState;
    static boolean ok;

    static {
        try {
            if (System.getProperty("os.name", "").toLowerCase().startsWith("windows")) {
                Linker l = Linker.nativeLinker();
                SymbolLookup u = SymbolLookup.libraryLookup("user32", Arena.global());
                findWindow = l.downcallHandle(u.find("FindWindowW").get(),
                        FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                getLong = l.downcallHandle(u.find("GetWindowLongPtrW").get(),
                        FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
                setLong = l.downcallHandle(u.find("SetWindowLongPtrW").get(),
                        FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG));
                keyState = l.downcallHandle(u.find("GetAsyncKeyState").get(),
                        FunctionDescriptor.of(ValueLayout.JAVA_SHORT, ValueLayout.JAVA_INT));
                ok = true;
            }
        } catch (Throwable t) {
            ok = false;
        }
    }

    /**
     * Is this key held down right now, whichever app has the keyboard? (The
     * overlay never takes focus, so it can't hear keys the normal way.)
     */
    static boolean keyDown(int vk) {
        if (!ok || keyState == null) return false;
        try {
            return (((short) keyState.invoke(vk)) & 0x8000) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** The top-level window with this exact title, or null. */
    static MemorySegment find(String title) {
        if (!ok) return null;
        try (Arena a = Arena.ofConfined()) {
            MemorySegment s = a.allocate((title.length() + 1) * 2L);
            for (int i = 0; i < title.length(); i++) s.setAtIndex(ValueLayout.JAVA_CHAR, i, title.charAt(i));
            s.setAtIndex(ValueLayout.JAVA_CHAR, title.length(), '\0');
            MemorySegment h = (MemorySegment) findWindow.invoke(MemorySegment.NULL, s);
            return h == null || h.address() == 0 ? null : h;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Sets the bits in 'on' and clears those in 'off' of the window's extended style. */
    static boolean exStyle(MemorySegment hwnd, long on, long off) {
        if (!ok || hwnd == null) return false;
        try {
            long st = (long) getLong.invoke(hwnd, GWL_EXSTYLE);
            long ns = (st | on) & ~off;
            if (ns != st) setLong.invoke(hwnd, GWL_EXSTYLE, ns);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
