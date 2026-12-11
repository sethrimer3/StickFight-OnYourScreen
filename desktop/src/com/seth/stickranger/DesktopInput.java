package com.seth.stickranger;

import java.util.ArrayList;

/**
 * Control bindings: for each player, which keys, buttons, sticks or d-pad
 * directions do each action. A binding is a list of codes:
 *   1..255      a key (Windows virtual-key code)
 *   1000 + b    controller button b (0-based bit)
 *   2000 + 2a + d   controller axis a pushed negative (d 0) or positive (d 1)
 *   3000 + k    d-pad / hat: 0 up, 1 right, 2 down, 3 left
 * Saved per player and per kind of device, so switching device keeps both.
 */
final class DesktopInput {
    static final String[] ACTIONS = {"Move left", "Move right", "Move up", "Move down", "Jump", "Attack", "Special",
            "Aim left", "Aim right", "Aim up", "Aim down"};
    static final int LEFT = 0, RIGHT = 1, UP = 2, DOWN = 3, JUMP = 4, ATTACK = 5, SPECIAL = 6,
            AIM_LEFT = 7, AIM_RIGHT = 8, AIM_UP = 9, AIM_DOWN = 10;
    static final int KEY_MAX = 255, BUTTON = 1000, AXIS = 2000, HAT = 3000;
    static final int KIND_KB1 = 0, KIND_KB2 = 1, KIND_XBOX = 2, KIND_PAD = 3;

    static int kindOf(int device) {
        if (device == Desktop.DEV_KB1) return KIND_KB1;
        if (device == Desktop.DEV_KB2) return KIND_KB2;
        return device >= Desktop.DEV_PAD ? KIND_PAD : KIND_XBOX;
    }

    static boolean isKeyboard(int kind) { return kind == KIND_KB1 || kind == KIND_KB2; }

    static int ax(int a, boolean positive) { return AXIS + a * 2 + (positive ? 1 : 0); }

    /** Out-of-the-box bindings. (layout 1: PlayStation buttons on a generic pad.) */
    static int[][] defaults(int kind, int layout) {
        switch (kind) {
            case KIND_KB1: return new int[][]{{0x41}, {0x44}, {0x57}, {0x53}, {0x20}, {0x4A}, {0x4B}, {}, {}, {}, {}};
            case KIND_KB2: return new int[][]{{0x25}, {0x27}, {0x26}, {0x28}, {0xA1}, {0xBE}, {0xBF}, {}, {}, {}, {}};
            case KIND_XBOX: return new int[][]{
                    {ax(0, false), BUTTON + 2}, {ax(0, true), BUTTON + 3}, {ax(1, false), BUTTON}, {ax(1, true), BUTTON + 1},
                    {BUTTON + 12, BUTTON + 8}, {BUTTON + 14, BUTTON + 9}, {BUTTON + 13, BUTTON + 15},
                    {ax(2, false)}, {ax(2, true)}, {ax(3, false)}, {ax(3, true)}};
            default: {
                int[] jump = layout == 1 ? new int[]{BUTTON + 1, BUTTON + 4} : new int[]{BUTTON, BUTTON + 4};
                int[] attack = layout == 1 ? new int[]{BUTTON, BUTTON + 5} : new int[]{BUTTON + 2, BUTTON + 5};
                int[] special = layout == 1 ? new int[]{BUTTON + 2, BUTTON + 3} : new int[]{BUTTON + 1, BUTTON + 3};
                return new int[][]{{ax(0, false), HAT + 3}, {ax(0, true), HAT + 1}, {ax(1, false), HAT}, {ax(1, true), HAT + 2},
                        jump, attack, special, {ax(2, false)}, {ax(2, true)}, {ax(3, false)}, {ax(3, true)}};
            }
        }
    }

    static String prefKey(int player, int kind, int action) { return "bind." + player + "." + kind + "." + action; }

    /** Player p's binding for an action on this kind of device (the default until it's been changed). */
    static int[] binding(Desktop.Prefs prefs, int player, int kind, int layout, int action) {
        String v = prefs.getStr(prefKey(player, kind, action), null);
        if (v == null) return defaults(kind, layout)[action];
        if (v.isEmpty()) return new int[0];
        String[] parts = v.split(",");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try { out[i] = Integer.parseInt(parts[i].trim()); } catch (NumberFormatException e) { out[i] = 0; }
        }
        return out;
    }

    static void setBinding(Desktop.Prefs prefs, int player, int kind, int action, int[] codes) {
        StringBuilder b = new StringBuilder();
        for (int c : codes) { if (b.length() > 0) b.append(','); b.append(c); }
        prefs.putStr(prefKey(player, kind, action), b.toString());
    }

    static void resetBindings(Desktop.Prefs prefs, int player, int kind) {
        for (int a = 0; a < ACTIONS.length; a++) prefs.remove(prefKey(player, kind, a));
    }

    /** How strongly a code is held: keys and buttons 0 or 1, axes 0..1. */
    static float value(int code, Win32.Pad pad, KeySource keys) {
        if (code <= 0) return 0;
        if (code <= KEY_MAX) return keys.down(code) ? 1 : 0;
        if (pad == null) return 0;
        if (code < AXIS) return (pad.buttons & (1 << (code - BUTTON))) != 0 ? 1 : 0;
        if (code < HAT) {
            int a = (code - AXIS) / 2;
            boolean pos = (code - AXIS) % 2 == 1;
            float v = a < pad.axes.length ? pad.axes[a] : 0;
            return Math.max(0, pos ? v : -v);
        }
        switch (code - HAT) {
            case 0: return pad.dUp ? 1 : 0;
            case 1: return pad.dRight ? 1 : 0;
            case 2: return pad.dDown ? 1 : 0;
            default: return pad.dLeft ? 1 : 0;
        }
    }

    static float strength(int[] codes, Win32.Pad pad, KeySource keys) {
        float m = 0;
        for (int c : codes) m = Math.max(m, value(c, pad, keys));
        return m;
    }

    interface KeySource { boolean down(int vk); }

    // ---------- names ----------
    static final String[] XI_BUTTONS = {"D-pad up", "D-pad down", "D-pad left", "D-pad right", "Start", "Back",
            "Left stick click", "Right stick click", "LB", "RB", "Button 11", "Button 12", "A", "B", "X", "Y"};
    static final String[] XI_AXES = {"Left stick", "Left stick", "Right stick", "Right stick", "LT", "RT"};
    static final String[] PAD_AXES = {"Stick X", "Stick Y", "Z axis", "R axis", "U axis", "V axis"};

    static String describe(int code, int kind) {
        if (code <= 0) return "";
        if (code <= KEY_MAX) return keyName(code);
        if (code < AXIS) {
            int b = code - BUTTON;
            return kind == KIND_XBOX && b < XI_BUTTONS.length ? XI_BUTTONS[b] : "Button " + (b + 1);
        }
        if (code < HAT) {
            int a = (code - AXIS) / 2;
            boolean pos = (code - AXIS) % 2 == 1;
            if (kind == KIND_XBOX) {
                if (a >= 4) return XI_AXES[a];
                boolean x = a % 2 == 0;
                return XI_AXES[a] + " " + (x ? (pos ? "right" : "left") : (pos ? "down" : "up"));
            }
            String n = a < PAD_AXES.length ? PAD_AXES[a] : "Axis " + a;
            return n + (pos ? " +" : " −");
        }
        return new String[]{"D-pad up", "D-pad right", "D-pad down", "D-pad left"}[(code - HAT) & 3];
    }

    static String describe(int[] codes, int kind) {
        if (codes.length == 0) return "(none)";
        StringBuilder b = new StringBuilder();
        for (int c : codes) { if (b.length() > 0) b.append(" or "); b.append(describe(c, kind)); }
        return b.toString();
    }

    static String keyName(int vk) {
        if ((vk >= 0x30 && vk <= 0x39) || (vk >= 0x41 && vk <= 0x5A)) return String.valueOf((char) vk);
        if (vk >= 0x60 && vk <= 0x69) return "Numpad " + (vk - 0x60);
        if (vk >= 0x70 && vk <= 0x7B) return "F" + (vk - 0x6F);
        switch (vk) {
            case 0x08: return "Backspace";
            case 0x09: return "Tab";
            case 0x0D: return "Enter";
            case 0x10: return "Shift";
            case 0x11: return "Ctrl";
            case 0x12: return "Alt";
            case 0x14: return "Caps Lock";
            case 0x1B: return "Esc";
            case 0x20: return "Space";
            case 0x21: return "Page Up";
            case 0x22: return "Page Down";
            case 0x23: return "End";
            case 0x24: return "Home";
            case 0x25: return "Left arrow";
            case 0x26: return "Up arrow";
            case 0x27: return "Right arrow";
            case 0x28: return "Down arrow";
            case 0x2D: return "Insert";
            case 0x2E: return "Delete";
            case 0x6A: return "Numpad *";
            case 0x6B: return "Numpad +";
            case 0x6D: return "Numpad -";
            case 0x6E: return "Numpad .";
            case 0x6F: return "Numpad /";
            case 0xA0: return "Left Shift";
            case 0xA1: return "Right Shift";
            case 0xA2: return "Left Ctrl";
            case 0xA3: return "Right Ctrl";
            case 0xA4: return "Left Alt";
            case 0xA5: return "Right Alt";
            case 0xBA: return ";";
            case 0xBB: return "=";
            case 0xBC: return ",";
            case 0xBD: return "-";
            case 0xBE: return ".";
            case 0xBF: return "/";
            case 0xC0: return "`";
            case 0xDB: return "[";
            case 0xDC: return "\\";
            case 0xDD: return "]";
            case 0xDE: return "'";
            default: return String.format("Key 0x%02X", vk);
        }
    }

    // ---------- listening for a new binding ----------
    /**
     * Watches a device for the next key, button, stick push or d-pad press,
     * against what was already held when it started (so a resting stick that
     * isn't quite centred doesn't count).
     */
    static final class Listener {
        final int kind, device;
        final boolean[] keysAtStart = new boolean[KEY_MAX + 1];
        Win32.Pad base;

        Listener(int device, KeySource keys) {
            this.device = device;
            this.kind = kindOf(device);
            for (int vk = 1; vk <= KEY_MAX; vk++) keysAtStart[vk] = keys.down(vk);
            base = pad(device);
        }

        static Win32.Pad pad(int device) {
            if (device >= Desktop.DEV_PAD) return Win32.joystick(device - Desktop.DEV_PAD);
            if (device >= Desktop.DEV_XBOX) return Win32.xinput(device - Desktop.DEV_XBOX);
            return null;
        }

        /** The code pressed since it started, or 0. */
        int poll(KeySource keys) {
            if (isKeyboard(kind)) {
                for (int vk = 8; vk <= KEY_MAX; vk++) {
                    if (keys.down(vk) && !keysAtStart[vk]) return vk;
                    if (!keys.down(vk)) keysAtStart[vk] = false;
                }
                return 0;
            }
            Win32.Pad p = pad(device);
            if (p == null) return 0;
            if (base == null) { base = p; return 0; }
            for (int b = 0; b < 32; b++) {
                boolean now = (p.buttons & (1 << b)) != 0, was = (base.buttons & (1 << b)) != 0;
                if (now && !was) {
                    // XInput's d-pad comes as buttons 0-3: fine as buttons
                    return BUTTON + b;
                }
            }
            for (int a = 0; a < 6; a++) {
                float d = p.axes[a] - base.axes[a];
                if (Math.abs(d) > 0.6f) return ax(a, d > 0);
            }
            if (kind == KIND_PAD) {
                if (p.dUp && !base.dUp) return HAT;
                if (p.dRight && !base.dRight) return HAT + 1;
                if (p.dDown && !base.dDown) return HAT + 2;
                if (p.dLeft && !base.dLeft) return HAT + 3;
            }
            return 0;
        }
    }

    /** All the codes a player's device could use (for showing what's bound where). */
    static ArrayList<String> summary(Desktop.Prefs prefs, int player, int kind, int layout) {
        ArrayList<String> out = new ArrayList<>();
        for (int a = 0; a < ACTIONS.length; a++) out.add(ACTIONS[a] + ": " + describe(binding(prefs, player, kind, layout, a), kind));
        return out;
    }
}
