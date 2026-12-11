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

    private static MethodHandle findWindow, getLong, setLong, keyState, xinputGet, joyGetPos;
    static boolean ok, xinputOk, joyOk;
    private static MemorySegment xs, js;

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
                // Xbox-style controllers (USB or Bluetooth), through XInput
                for (String dll : new String[]{"xinput1_4", "xinput1_3", "xinput9_1_0"}) {
                    try {
                        SymbolLookup xi = SymbolLookup.libraryLookup(dll, Arena.global());
                        xinputGet = l.downcallHandle(xi.find("XInputGetState").get(),
                                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                        xs = Arena.global().allocate(16);
                        xinputOk = true;
                        break;
                    } catch (Throwable ignored) { }
                }
                // any other game controller (PlayStation pads, generic USB/Bluetooth gamepads), through WinMM
                try {
                    SymbolLookup mm = SymbolLookup.libraryLookup("winmm", Arena.global());
                    joyGetPos = l.downcallHandle(mm.find("joyGetPosEx").get(),
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                    js = Arena.global().allocate(52);
                    joyOk = true;
                } catch (Throwable ignored) { }
            }
        } catch (Throwable t) {
            ok = false;
        }
    }

    /** A controller's state: stick or d-pad as x/y (-1..1, y down), and its buttons. */
    static final class Pad {
        float x, y;
        int buttons;
        boolean dUp, dDown, dLeft, dRight;
        /** Every axis, -1..1 (y axes down +). XInput: LX, LY, RX, RY, LT, RT. Other pads: X, Y, Z, R, U, V. */
        final float[] axes = new float[6];
    }

    // XInput button bits
    static final int XI_UP = 0x0001, XI_DOWN = 0x0002, XI_LEFT = 0x0004, XI_RIGHT = 0x0008,
            XI_LB = 0x0100, XI_RB = 0x0200, XI_A = 0x1000, XI_B = 0x2000, XI_X = 0x4000, XI_Y = 0x8000;

    /** Xbox-style controller 0..3, or null if it isn't plugged in or paired. */
    static Pad xinput(int i) {
        if (!xinputOk) return null;
        try {
            int r = (int) xinputGet.invoke(i, xs);
            if (r != 0) return null;
            Pad p = new Pad();
            p.buttons = xs.get(ValueLayout.JAVA_SHORT, 4) & 0xFFFF;
            p.x = xs.get(ValueLayout.JAVA_SHORT, 8) / 32768f;
            p.y = -xs.get(ValueLayout.JAVA_SHORT, 10) / 32768f;      // XInput's up is +; ours is down
            p.dUp = (p.buttons & XI_UP) != 0; p.dDown = (p.buttons & XI_DOWN) != 0;
            p.dLeft = (p.buttons & XI_LEFT) != 0; p.dRight = (p.buttons & XI_RIGHT) != 0;
            p.axes[0] = p.x;
            p.axes[1] = p.y;
            p.axes[2] = xs.get(ValueLayout.JAVA_SHORT, 12) / 32768f;
            p.axes[3] = -xs.get(ValueLayout.JAVA_SHORT, 14) / 32768f;
            p.axes[4] = (xs.get(ValueLayout.JAVA_BYTE, 6) & 0xFF) / 255f;
            p.axes[5] = (xs.get(ValueLayout.JAVA_BYTE, 7) & 0xFF) / 255f;
            return p;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Any other game controller 0..15 (WinMM joystick), or null if there isn't one there. */
    static Pad joystick(int i) {
        if (!joyOk) return null;
        try {
            js.set(ValueLayout.JAVA_INT, 0, 52);       // dwSize
            js.set(ValueLayout.JAVA_INT, 4, 0xFF);     // JOY_RETURNALL
            int r = (int) joyGetPos.invoke(i, js);
            if (r != 0) return null;
            Pad p = new Pad();
            p.x = (js.get(ValueLayout.JAVA_INT, 8) - 32767) / 32768f;
            p.y = (js.get(ValueLayout.JAVA_INT, 12) - 32767) / 32768f;
            p.buttons = js.get(ValueLayout.JAVA_INT, 32);
            for (int a = 0; a < 6; a++) p.axes[a] = (js.get(ValueLayout.JAVA_INT, 8 + a * 4) - 32767) / 32768f;
            int pov = js.get(ValueLayout.JAVA_INT, 40);
            if (pov >= 0 && pov < 36000) {             // the hat / d-pad, in hundredths of a degree
                p.dUp = pov >= 31500 || pov <= 4500;
                p.dRight = pov >= 4500 && pov <= 13500;
                p.dDown = pov >= 13500 && pov <= 22500;
                p.dLeft = pov >= 22500 && pov <= 31500;
            }
            return p;
        } catch (Throwable t) {
            return null;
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
