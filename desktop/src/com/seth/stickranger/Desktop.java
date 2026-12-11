package com.seth.stickranger;

import java.awt.AWTException;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.MenuItem;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.PopupMenu;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.foreign.MemorySegment;
import java.nio.channels.FileLock;
import java.util.Properties;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

/**
 * The Windows desktop version: the same World as the phone, shown one of two ways.
 *
 * Desktop overlay: a borderless, see-through, always-on-top window covering the
 * screen above the taskbar. It passes every click through to the apps below
 * (WS_EX_TRANSPARENT) except while the mouse is over a stickman, so he can be
 * grabbed and thrown like on the phone.
 *
 * Window: an ordinary resizable window with a black background. The stickmen
 * live on its edges, and the world takes the window's size, down to MIN_W x MIN_H.
 *
 * Nothing here needs admin rights.
 */
public final class Desktop {
    static final String KEY_COUNT = "count", KEY_SPAWN = "spawnMult", KEY_RESPAWN = "respawnIdx",
            KEY_TEAM = "team", KEY_PVP = "pvpPct", KEY_MELEE = "melee", KEY_RANGED = "ranged",
            KEY_CLASS = "class", KEY_LIGHT = "light", KEY_SEEN = "seenIntro", KEY_MODE = "mode",
            KEY_SCREEN = "screen", KEY_LEVELS = "levels", KEY_DARK = "dark", KEY_CONTROL = "control",
            KEY_PDEV = "playerDevice", KEY_PSTICK = "playerStick", KEY_PLAYOUT = "playerLayout",
            KEY_EDGE = "edgeOn", KEY_STAYPUT = "stayPut", KEY_TERRAIN = "terrain", KEY_TOUGH = "terrainTough", KEY_GRAB = "grabSize", KEY_RULE = "rule", KEY_KOS = "kosToWin", KEY_ROUND_MIN = "roundMinutes",
            KEY_MAX_ENEMIES = "maxEnemies", KEY_ACTIVE = "active", KEY_SPEED = "speed",
            KEY_WX = "winX", KEY_WY = "winY", KEY_WW = "winW", KEY_WH = "winH";
    static final int MODE_OVERLAY = 0, MODE_WINDOW = 1;
    static final int MIN_W = 32, MIN_H = 24;          // smallest window world, in game pixels (a stickman is ~17 tall)
    static final int PVP_DEFAULT_PCT = 10;
    static final int[] RESPAWN_SECONDS = {0, 3, 5, 10, 20, 30, 60};
    static final int RESPAWN_DEFAULT = 2;
    static final long TICK_NS = 20_000_000L;          // 50 Hz, as on the phone
    static final int TOUCH_CELLS = 24;                // grab box around a stickman, in game pixels
    static final int P = 3;                           // screen pixels (Windows-scaled) per game pixel
    static final String TITLE = "StickRanger overlay " + ProcessHandle.current().pid();

    final World world = new World();
    final Prefs prefs = new Prefs();
    private JFrame frame;
    private Canvas canvas;
    private MemorySegment hwnd;
    private Rectangle screen = new Rectangle();
    private int areaW = -1, areaH = -1, offX, offY;
    private boolean windowed;
    BufferedImage img;
    private int[] buf;
    private long lastNanos, acc;
    private int tickCount;
    private boolean shown = true, passThrough = false;
    private TrayIcon trayIcon;
    private MenuItem hideItem, modeItem;
    private java.awt.Menu screenMenu;
    private String screenSig = "";
    private DesktopSettings settings;

    // mouse: one drag at a time
    private int dragIdx = -1;
    private boolean terrainDrag;                     // holding a clump of terrain
    static final int GRAB_DEFAULT = 6, GRAB_MAX = 16;
    private long downTime;
    private float downX, downY;

    private static int forcedMode = -1;

    /** Optional argument: --window or --overlay (otherwise the saved choice). */
    public static void main(String[] a) {
        for (String x : a) {
            if (x.equals("--window")) forcedMode = MODE_WINDOW;
            if (x.equals("--overlay")) forcedMode = MODE_OVERLAY;
        }
        applyTheme(new Prefs().get(KEY_DARK, 1) != 0);
        if (!singleInstance()) {
            JOptionPane.showMessageDialog(null,
                    "Stick Ranger is already running.\nLook for its icon in the system tray (bottom-right, maybe under the ^ arrow).",
                    "Stick Ranger", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        SwingUtilities.invokeLater(new Runnable() { public void run() { new Desktop().start(); } });
    }

    private static FileLock lock;   // held for the life of the process

    static boolean dark;
    private static final String[] DARK_KEYS = {"control", "info", "nimbusBase", "nimbusAlertYellow", "nimbusDisabledText",
            "nimbusFocus", "nimbusGreen", "nimbusInfoBlue", "nimbusLightBackground", "nimbusOrange", "nimbusRed",
            "nimbusSelectedText", "nimbusSelectionBackground", "text"};

    /** Dark: Nimbus repainted in dark greys. Light: the normal Windows look. */
    static void applyTheme(boolean on) {
        dark = on;
        try {
            if (on) {
                Object[] v = {new Color(38, 41, 47), new Color(48, 52, 60), new Color(22, 30, 44), new Color(248, 187, 0),
                        new Color(128, 132, 140), new Color(115, 164, 209), new Color(176, 179, 50), new Color(66, 139, 221),
                        new Color(28, 30, 36), new Color(191, 98, 4), new Color(169, 46, 34), Color.WHITE,
                        new Color(74, 110, 160), new Color(228, 230, 235)};
                for (int i = 0; i < DARK_KEYS.length; i++) UIManager.put(DARK_KEYS[i], v[i]);
                for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                    if ("Nimbus".equals(info.getName())) { UIManager.setLookAndFeel(info.getClassName()); return; }
                }
            } else {
                for (String k : DARK_KEYS) UIManager.put(k, null);
            }
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) { }
    }

    void setDark(boolean on) {
        prefs.put(KEY_DARK, on ? 1 : 0);
        applyTheme(on);
        if (settings != null) settings.retheme();
    }

    private static boolean singleInstance() {
        try {
            RandomAccessFile f = new RandomAccessFile(new File(Prefs.dir(), "running.lock"), "rw");
            lock = f.getChannel().tryLock();
            return lock != null;
        } catch (Exception e) {
            return true;
        }
    }

    void start() {
        GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
        if (!gd.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
            JOptionPane.showMessageDialog(null, "This computer's display doesn't support see-through windows.",
                    "Stick Ranger", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
        try (InputStream in = Desktop.class.getResourceAsStream("/green_slime.png")) {
            if (in != null) {
                BufferedImage spr = ImageIO.read(in);
                if (spr != null && spr.getWidth() == 16 && spr.getHeight() == 16) {
                    int[] px = new int[256];
                    spr.getRGB(0, 0, 16, 16, px, 0, 16);
                    world.setSlimeSprite16(px);
                }
            }
        } catch (Exception ignored) { }

        if (forcedMode >= 0) prefs.put(KEY_MODE, forcedMode);
        applyPrefs();
        buildFrame(prefs.get(KEY_MODE, MODE_OVERLAY) == MODE_WINDOW);

        setupTray();
        if (trayIcon == null) openSettings();  // no tray: the settings window is the only way in

        java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(new KeyTracker());
        lastNanos = System.nanoTime();
        Timer t = new Timer(4, e -> step());
        t.setCoalesce(true);
        t.start();
    }

    /** Makes the window for the current mode (replacing any old one). The world carries on. */
    private void buildFrame(boolean window) {
        if (frame != null) {
            saveWindowBounds();
            if (dragIdx >= 0 && dragIdx < world.men.size()) world.release(world.men.get(dragIdx));
            dragIdx = -1;
            frame.dispose();
        }
        windowed = window;
        hwnd = null;
        passThrough = false;
        areaW = areaH = -1;
        canvas = new Canvas(this);
        MouseHandler mh = new MouseHandler(this);
        canvas.addMouseListener(mh);
        canvas.addMouseMotionListener(mh);
        if (window) {
            frame = new JFrame("Stick Ranger");
            frame.setIconImages(java.util.Arrays.asList(Icons.stickman(16), Icons.stickman(32), Icons.stickman(64)));
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            frame.addWindowListener(new CloseToQuit(this));
            frame.setBackground(Color.BLACK);
            canvas.setOpaque(true);
            canvas.setPreferredSize(new java.awt.Dimension(prefs.get(KEY_WW, 720), prefs.get(KEY_WH, 420)));
            frame.setContentPane(canvas);
            frame.pack();
            java.awt.Insets in = frame.getInsets();
            frame.setMinimumSize(new java.awt.Dimension(MIN_W * P + in.left + in.right, MIN_H * P + in.top + in.bottom));
            int x = prefs.get(KEY_WX, Integer.MIN_VALUE), y = prefs.get(KEY_WY, Integer.MIN_VALUE);
            if (x == Integer.MIN_VALUE || !onSomeScreen(x, y)) frame.setLocationRelativeTo(null);
            else frame.setLocation(x, y);
            updateSize(true);
            frame.setVisible(shown);
        } else {
            frame = new JFrame(TITLE);
            frame.setUndecorated(true);
            frame.setType(Window.Type.UTILITY);
            frame.setAlwaysOnTop(true);
            frame.setFocusableWindowState(false);
            frame.setAutoRequestFocus(false);
            frame.setBackground(new Color(0, 0, 0, 0));
            canvas.setOpaque(false);
            frame.setContentPane(canvas);
            screen = new Rectangle();
            updateSize(true);
            frame.addNotify();                     // make the native window now, so its style can be set before it shows
            hwnd = Win32.find(TITLE);
            styleWindow();
            frame.setVisible(shown);
            styleWindow();
            setPassThrough(true);
        }
        if (modeItem != null) modeItem.setLabel(window ? "Show on the desktop instead" : "Show in a window instead");
        if (settings != null) settings.refreshMode();
    }

    boolean isWindowed() { return windowed; }

    void setWindowed(boolean on) {
        if (on == windowed) return;
        prefs.put(KEY_MODE, on ? MODE_WINDOW : MODE_OVERLAY);
        buildFrame(on);
    }

    private void saveWindowBounds() {
        if (!windowed || frame == null || !frame.isShowing()) return;
        if ((frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0) return;
        Point p = frame.getLocation();
        prefs.put(KEY_WX, p.x);
        prefs.put(KEY_WY, p.y);
        prefs.put(KEY_WW, canvas.getWidth());
        prefs.put(KEY_WH, canvas.getHeight());
    }

    private static boolean onSomeScreen(int x, int y) {
        for (GraphicsDevice g : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            Rectangle b = g.getDefaultConfiguration().getBounds();
            if (b.contains(x + 40, y + 10)) return true;
        }
        return false;
    }

    // ---------- which screen the overlay uses ----------
    /** One monitor: its usable area (minus the taskbar) and a name for menus. */
    static final class ScreenInfo {
        final String id, label;
        final Rectangle usable;
        final boolean main;

        ScreenInfo(String id, String label, Rectangle usable, boolean main) {
            this.id = id;
            this.label = label;
            this.usable = usable;
            this.main = main;
        }
    }

    /** All monitors, numbered left to right (then top to bottom). */
    static java.util.List<ScreenInfo> screens() {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        GraphicsDevice def = ge.getDefaultScreenDevice();
        java.util.List<GraphicsDevice> devs = new java.util.ArrayList<>(java.util.Arrays.asList(ge.getScreenDevices()));
        devs.sort((a, b) -> {
            Rectangle ra = a.getDefaultConfiguration().getBounds(), rb = b.getDefaultConfiguration().getBounds();
            return ra.x != rb.x ? Integer.compare(ra.x, rb.x) : Integer.compare(ra.y, rb.y);
        });
        java.util.List<ScreenInfo> out = new java.util.ArrayList<>();
        for (int i = 0; i < devs.size(); i++) {
            GraphicsDevice g = devs.get(i);
            java.awt.GraphicsConfiguration c = g.getDefaultConfiguration();
            Rectangle b = c.getBounds();
            java.awt.Insets in = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(c);
            Rectangle u = new Rectangle(b.x + in.left, b.y + in.top,
                    b.width - in.left - in.right, b.height - in.top - in.bottom);
            double sc = c.getDefaultTransform().getScaleX();   // Windows display scaling: show real pixels
            boolean main = g == def;
            String label = "Screen " + (i + 1) + ": " + Math.round(b.width * sc) + " × " + Math.round(b.height * sc)
                    + (main ? " (main)" : "");
            out.add(new ScreenInfo(g.getIDstring(), label, u, main));
        }
        return out;
    }

    /** The screen picked in settings, or the main one if it's gone or none was picked. */
    ScreenInfo chosenScreen() {
        java.util.List<ScreenInfo> all = screens();
        String want = prefs.getStr(KEY_SCREEN, "");
        ScreenInfo main = all.isEmpty() ? null : all.get(0);
        for (ScreenInfo si : all) {
            if (si.id.equals(want)) return si;
            if (si.main) main = si;
        }
        if (main == null) {
            Rectangle r = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            return new ScreenInfo("", "Screen 1", r, true);
        }
        return main;
    }

    void setScreen(String id) {
        if (id.equals(chosenScreen().id) && id.equals(prefs.getStr(KEY_SCREEN, ""))) return;
        prefs.putStr(KEY_SCREEN, id);
        if (!windowed) {
            if (dragIdx >= 0 && dragIdx < world.men.size()) world.release(world.men.get(dragIdx));
            dragIdx = -1;
            updateSize(false);
        }
        refreshScreenMenus();
    }

    /** Rebuilds the screen lists when monitors change. */
    private void checkScreens() {
        StringBuilder b = new StringBuilder();
        for (ScreenInfo si : screens()) b.append(si.id).append(si.usable).append(si.label).append(';');
        String sig = b.toString();
        if (sig.equals(screenSig)) return;
        screenSig = sig;
        refreshScreenMenus();
    }

    private void refreshScreenMenus() {
        if (screenMenu != null) {
            screenMenu.removeAll();
            String cur = chosenScreen().id;
            for (ScreenInfo si : screens()) {
                java.awt.CheckboxMenuItem it = new java.awt.CheckboxMenuItem(si.label, si.id.equals(cur));
                final String id = si.id;
                it.addItemListener(e -> SwingUtilities.invokeLater(() -> setScreen(id)));
                screenMenu.add(it);
            }
        }
        if (settings != null) settings.refreshScreens();
    }

    /** Off the taskbar and Alt-Tab, and never takes focus from the app you're using. */
    private void styleWindow() {
        if (hwnd == null) hwnd = Win32.find(TITLE);
        Win32.exStyle(hwnd, Win32.WS_EX_TOOLWINDOW | Win32.WS_EX_NOACTIVATE | Win32.WS_EX_LAYERED
                | (passThrough ? Win32.WS_EX_TRANSPARENT : 0), Win32.WS_EX_APPWINDOW);
    }

    private void setPassThrough(boolean on) {
        if (windowed) on = false;
        if (on == passThrough) return;
        passThrough = on;
        if (hwnd != null) Win32.exStyle(hwnd, on ? Win32.WS_EX_TRANSPARENT : 0, on ? 0 : Win32.WS_EX_TRANSPARENT);
        if (!windowed) canvas.setCursor(Cursor.getPredefinedCursor(on ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
    }

    /** Is this stickman out? (Older settings kept a count: the first n were out.) */
    boolean isActive(int slot) {
        return prefs.get(KEY_ACTIVE + slot, slot < prefs.get(KEY_COUNT, 1) ? 1 : 0) != 0;
    }

    void applyPrefs() {
        for (int i = 0; i < 4; i++) if (world.slotActive[i] != isActive(i)) world.setActive(i, isActive(i));
        world.spawnMult = Math.max(0, Math.min(50, prefs.get(KEY_SPAWN, 1)));
        world.maxEnemies = Math.max(1, Math.min(100, prefs.get(KEY_MAX_ENEMIES, 8)));
        world.timeScale = Math.max(0, Math.min(10, prefs.get(KEY_SPEED, 10))) / 10f;
        boolean[] mask = new boolean[4];
        for (int p = 0; p < PLAYERS; p++) {
            int slot = playerStick(p);
            if (playerDevice(p) != DEV_NONE && slot >= 0) mask[slot] = true;
        }
        world.setControlled(mask);
        for (int e = 0; e < 4; e++) world.setEdge(e, prefs.get(KEY_EDGE + e, 1) != 0);
        world.stayPut = prefs.get(KEY_STAYPUT, 1) != 0;
        world.setTerrain(Math.max(0, Math.min(Level.FIRST+Level.ALL.length-1, prefs.get(KEY_TERRAIN, Terrain.SOME))), prefs.get(KEY_TOUGH, 0) != 0);
        world.grabSize = Math.max(0, Math.min(GRAB_MAX, prefs.get(KEY_GRAB, GRAB_DEFAULT)));
        world.round.skipHint = "CLICK";
        world.round.setRules(prefs.get(KEY_RULE, Round.FREE), prefs.get(KEY_KOS, 3), prefs.get(KEY_ROUND_MIN, 3));
        int ri = Math.max(0, Math.min(RESPAWN_SECONDS.length - 1, prefs.get(KEY_RESPAWN, RESPAWN_DEFAULT)));
        world.respawnTicks = RESPAWN_SECONDS[ri] * 50;
        world.pvpMult = Math.max(5, Math.min(100, prefs.get(KEY_PVP, PVP_DEFAULT_PCT))) / 100f;
        world.setLevels(prefs.get(KEY_LEVELS, 0) == 1);
        for (int i = 0; i < 4; i++) {
            world.setTeam(i, prefs.get(KEY_TEAM + i, Stick.TEAM_YELLOW));
            world.setLoadout(i, prefs.get(KEY_MELEE + i, -1), prefs.get(KEY_RANGED + i, -1));
            world.setClass(i, prefs.get(KEY_CLASS + i, Stick.CLASS_NONE));
        }
        if (dragIdx >= world.men.size()) dragIdx = -1;
    }

    /**
     * Fits the world to its area: the window's inside, or the primary screen
     * minus the taskbar. Returns true if the size changed.
     */
    private boolean updateSize(boolean force) {
        int w, h;
        if (windowed) {
            w = canvas.getWidth();
            h = canvas.getHeight();
            if (w <= 0 || h <= 0) {
                java.awt.Dimension d = canvas.getPreferredSize();
                w = d.width;
                h = d.height;
            }
        } else {
            Rectangle r = chosenScreen().usable;
            if (!r.equals(screen)) {
                screen = new Rectangle(r);
                frame.setBounds(r);
            }
            w = r.width;
            h = r.height;
        }
        if (!force && w == areaW && h == areaH) return false;
        areaW = w;
        areaH = h;
        int gw = Math.max(windowed ? MIN_W : 40, w / P), gh = Math.max(windowed ? MIN_H : 40, h / P);
        offX = (w - gw * P) / 2;
        offY = (h - gh * P) / 2;
        if (gw != world.gw || gh != world.gh || img == null) {
            world.resize(gw, gh);
            img = new BufferedImage(gw, gh, BufferedImage.TYPE_INT_ARGB);
            buf = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
            world.render(buf);
        }
        canvas.repaint();
        return true;
    }

    // ---------- loop (all on the Swing thread) ----------
    private void step() {
        long now = System.nanoTime();
        acc += (long) (Math.min(100_000_000L, now - lastNanos) * world.timeScale);   // slow time: game time runs slower
        lastNanos = now;
        if (!shown) { acc = 0; return; }
        if (windowed) updateSize(false);   // follows the window live while it's being resized
        readKeys();
        int ticks = 0;
        while (acc >= TICK_NS && ticks < 5) {
            world.tick();
            acc -= TICK_NS;
            ticks++;
            tickCount++;
            if (tickCount % 50 == 0) {
                checkScreens();                                             // a monitor plugged in or out
                if (!windowed) updateSize(false);                           // resolution or taskbar changed
            }
        }
        updateHover();
        // draw at a steady frame rate, each frame between the last tick and the next, so slow time stays smooth
        boolean light = prefs.get(KEY_LIGHT, 0) != 0;
        if (now - lastFrame >= (light ? 40_000_000L : 16_000_000L)) {
            lastFrame = now;
            world.render(buf, Math.min(1f, acc / (float) TICK_NS));
            canvas.repaint();
        }
    }

    private long lastFrame;

    // ---------- the player's stickman ----------
    static final int VK_W = 0x57, VK_A = 0x41, VK_S = 0x53, VK_D = 0x44, VK_J = 0x4A, VK_K = 0x4B,
            VK_LEFT = 0x25, VK_UP = 0x26, VK_RIGHT = 0x27, VK_DOWN = 0x28;
    /** Keys held, as Swing heard them (used when Windows' own key state isn't available). */
    static final java.util.Set<Integer> held = java.util.Collections.synchronizedSet(new java.util.HashSet<Integer>());

    private boolean key(int vk, int awt) {
        return Win32.ok ? Win32.keyDown(vk) : held.contains(awt);
    }

    // ---------- players: who plays which stickman, with what ----------
    static final int PLAYERS = 4;
    static final int DEV_NONE = 0, DEV_KB1 = 1, DEV_KB2 = 2, DEV_XBOX = 10, DEV_PAD = 20;   // +0..3 Xbox, +0..7 other pads
    static final int VK_SPACE = 0x20, VK_PERIOD = 0xBE, VK_SLASH = 0xBF, VK_RSHIFT = 0xA1, VK_LBUTTON = 0x01, VK_RBUTTON = 0x02;

    /** Device for player p. (Older settings had one keyboard player: that's player 1.) */
    int playerDevice(int p) {
        int old = prefs.get(KEY_CONTROL, -1);
        return prefs.get(KEY_PDEV + p, p == 0 && old >= 0 ? DEV_KB1 : DEV_NONE);
    }

    int playerStick(int p) {
        int old = prefs.get(KEY_CONTROL, -1);
        return prefs.get(KEY_PSTICK + p, p == 0 ? old : -1);
    }

    /** Every player's device, read through his bindings into the stickman he plays. */
    private boolean regenerateHeld;
    private void readKeys() {
        boolean regenerate = key(java.awt.event.KeyEvent.VK_F6, java.awt.event.KeyEvent.VK_F6);
        if (regenerate && !regenerateHeld) world.newTerrain();
        regenerateHeld = regenerate;
        for (int p = 0; p < PLAYERS; p++) {
            int dev = playerDevice(p), slot = playerStick(p);
            if (dev == DEV_NONE || slot < 0) continue;
            Stick st = world.manInSlot(slot);
            if (st == null) continue;
            int kind = DesktopInput.kindOf(dev), layout = prefs.get(KEY_PLAYOUT + p, 0);
            Win32.Pad pad = DesktopInput.isKeyboard(kind) ? null : DesktopInput.Listener.pad(dev);
            float[] v = new float[DesktopInput.ACTIONS.length];
            for (int a = 0; a < v.length; a++)
                v[a] = DesktopInput.strength(DesktopInput.binding(prefs, p, kind, layout, a), pad, keySource);
            float dz = 0.45f;
            st.inLeft = v[DesktopInput.LEFT] > dz;
            st.inRight = v[DesktopInput.RIGHT] > dz;
            st.inUp = v[DesktopInput.UP] > dz;
            st.inDown = v[DesktopInput.DOWN] > dz;
            st.inJump = v[DesktopInput.JUMP] > dz;
            st.inAttack = v[DesktopInput.ATTACK] > dz;
            st.inSpecial = v[DesktopInput.SPECIAL] > dz;
            // the second stick (or aim keys): every attack goes the way it points, with a faint aiming line
            float axv = v[DesktopInput.AIM_RIGHT] - v[DesktopInput.AIM_LEFT], ayv = v[DesktopInput.AIM_DOWN] - v[DesktopInput.AIM_UP];
            st.aimSet = false;
            st.aimLine = false;
            if (Math.hypot(axv, ayv) > 0.35f) {
                st.aimSet = true;
                st.aimLine = true;
                st.aimX = st.neckX() + axv * 60;
                st.aimY = st.neckY() + ayv * 60;
            } else if (kind == DesktopInput.KIND_KB1 && windowed && canvas.isShowing()) {
                // keyboard & mouse in window mode: the mouse aims; left click attacks, right click is the special
                PointerInfo pi = MouseInfo.getPointerInfo();
                if (pi != null) {
                    Point c = canvas.getLocationOnScreen(), m = pi.getLocation();
                    if (m.x >= c.x && m.y >= c.y && m.x < c.x + canvas.getWidth() && m.y < c.y + canvas.getHeight()) {
                        st.aimSet = true;
                        st.aimLine = true;
                        st.aimX = (m.x - c.x - offX) / (float) P;
                        st.aimY = (m.y - c.y - offY) / (float) P;
                        if (dragIdx < 0) {
                            st.inAttack |= key(VK_LBUTTON, -1) || mouseHeld[0];
                            st.inSpecial |= key(VK_RBUTTON, -1) || mouseHeld[1];
                        }
                    }
                }
            }
        }
    }

    /** Keys as Windows sees them (or as Swing heard them, off Windows). */
    final DesktopInput.KeySource keySource = vk -> Win32.ok ? Win32.keyDown(vk) : held.contains(vk);

    /** Mouse buttons as Swing heard them, for when Windows' key state isn't available. */
    final boolean[] mouseHeld = new boolean[2];

    /** What's plugged in: names for the Controls tab. */
    static String[] deviceNames() {
        java.util.ArrayList<String> n = new java.util.ArrayList<>();
        n.add("None");
        n.add("Keyboard & mouse (WASD, J, K, space)");
        n.add("Keyboard 2 (arrows, period, slash, right shift)");
        for (int i = 0; i < 4; i++) n.add("Xbox controller " + (i + 1));
        for (int i = 0; i < 8; i++) n.add("Game controller " + (i + 1));
        return n.toArray(new String[0]);
    }

    static int deviceId(int index) {
        if (index <= 2) return index;
        if (index <= 6) return DEV_XBOX + index - 3;
        return DEV_PAD + index - 7;
    }

    static int deviceIndex(int id) {
        if (id <= 2) return id;
        if (id < DEV_PAD) return 3 + id - DEV_XBOX;
        return 7 + id - DEV_PAD;
    }

    /** Is this device there right now? (Keyboards always are.) */
    static boolean deviceConnected(int id) {
        if (id == DEV_NONE) return false;
        if (id <= DEV_KB2) return true;
        return id >= DEV_PAD ? Win32.joystick(id - DEV_PAD) != null : Win32.xinput(id - DEV_XBOX) != null;
    }

    static final class KeyTracker implements java.awt.KeyEventDispatcher {
        @Override
        public boolean dispatchKeyEvent(java.awt.event.KeyEvent e) {
            if (e.getID() == java.awt.event.KeyEvent.KEY_PRESSED) held.add(e.getKeyCode());
            else if (e.getID() == java.awt.event.KeyEvent.KEY_RELEASED) held.remove(e.getKeyCode());
            return false;
        }
    }

    /** Takes clicks only while the mouse is over a stickman or terrain it can pick up (or while dragging). */
    private void updateHover() {
        PointerInfo pi = MouseInfo.getPointerInfo();
        if (pi == null) { world.hoverOn = false; return; }
        Point p = pi.getLocation();
        float gx, gy;
        if (windowed) {
            if (!canvas.isShowing()) { world.hoverOn = false; return; }
            Point c = canvas.getLocationOnScreen();
            gx = (p.x - c.x - offX) / (float) P; gy = (p.y - c.y - offY) / (float) P;
        } else {
            gx = (p.x - screen.x - offX) / (float) P; gy = (p.y - screen.y - offY) / (float) P;
        }
        world.hoverX = gx; world.hoverY = gy;
        world.hoverOn = gx >= 0 && gy >= 0 && gx < world.gw && gy < world.gh;
        if (dragIdx >= 0 || terrainDrag || world.round.state == Round.RESULTS) { if (!windowed) setPassThrough(false); return; }
        boolean over = manAt(gx, gy) >= 0 || world.terrainGrabbableAt(gx, gy);
        if (windowed) {
            if (over != hoverHand) {
                hoverHand = over;
                canvas.setCursor(Cursor.getPredefinedCursor(over ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
            return;
        }
        setPassThrough(!over);
    }

    private boolean hoverHand;

    /** The nearest stickman whose grab box holds this game-pixel point, or -1. */
    int manAt(float gx, float gy) {
        int best = -1;
        float bd = Float.MAX_VALUE, half = TOUCH_CELLS / 2f;
        for (int i = 0; i < world.men.size(); i++) {
            Stick s = world.men.get(i);
            if (s.hidden()) continue;
            float dx = gx - world.manCenterX(s), dy = gy - world.manCenterY(s);
            if (Math.abs(dx) > half || Math.abs(dy) > half) continue;
            float d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    // ---------- mouse ----------
    void press(MouseEvent e) {
        if (SwingUtilities.isLeftMouseButton(e)) mouseHeld[0] = true;
        if (SwingUtilities.isRightMouseButton(e)) mouseHeld[1] = true;
        if (e.isPopupTrigger() && !keyboardPlayer()) { popup(e); return; }
        if (!SwingUtilities.isLeftMouseButton(e)) return;
        if (world.round.state == Round.RESULTS) { world.round.skip(); return; }   // on to the next round
        float gx = (e.getX() - offX) / (float) P, gy = (e.getY() - offY) / (float) P;
        int idx = manAt(gx, gy);
        if (idx < 0) {
            // no stickman there: pick up the terrain under the mouse, if any
            if (world.grabTerrain(gx, gy)) {
                terrainDrag = true;
                canvas.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            }
            return;
        }
        dragIdx = idx;
        downTime = e.getWhen();
        downX = gx;
        downY = gy;
        world.grab(world.men.get(idx), gx, gy);
        canvas.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
    }

    void drag(MouseEvent e) {
        if (terrainDrag) { world.moveTerrainGrab((e.getX() - offX) / (float) P, (e.getY() - offY) / (float) P); return; }
        if (dragIdx < 0 || dragIdx >= world.men.size()) return;
        world.moveGrab(world.men.get(dragIdx), (e.getX() - offX) / (float) P, (e.getY() - offY) / (float) P);
    }

    void release(MouseEvent e) {
        if (SwingUtilities.isLeftMouseButton(e)) mouseHeld[0] = false;
        if (SwingUtilities.isRightMouseButton(e)) mouseHeld[1] = false;
        if (e.isPopupTrigger() && !keyboardPlayer()) { popup(e); return; }
        if (terrainDrag) {
            terrainDrag = false;
            world.moveTerrainGrab((e.getX() - offX) / (float) P, (e.getY() - offY) / (float) P);
            world.releaseTerrain();                          // thrown with the mouse's speed
            canvas.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            hoverHand = true;
            return;
        }
        if (dragIdx < 0) return;
        int idx = dragIdx;
        dragIdx = -1;
        canvas.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        hoverHand = true;
        if (idx >= world.men.size()) return;
        Stick s = world.men.get(idx);
        float gx = (e.getX() - offX) / (float) P, gy = (e.getY() - offY) / (float) P;
        world.release(s);
        if (e.getWhen() - downTime < 250 && Math.hypot(gx - downX, gy - downY) < 3) world.tap(s);
    }

    /** Someone's playing with the keyboard and mouse (then right-click is his special, not the menu). */
    boolean keyboardPlayer() {
        for (int p = 0; p < PLAYERS; p++) if (playerDevice(p) == DEV_KB1 && playerStick(p) >= 0) return true;
        return false;
    }

    /** Right-click in the window: the same things as the tray menu. */
    private void popup(MouseEvent e) {
        if (!windowed || dragIdx >= 0) return;
        javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem open = new javax.swing.JMenuItem("Settings...");
        open.addActionListener(x -> openSettings());
        javax.swing.JMenuItem slime = new javax.swing.JMenuItem("Spawn a slime");
        slime.addActionListener(x -> world.spawnSlime());
        javax.swing.JMenuItem bat = new javax.swing.JMenuItem("Spawn a bat");
        bat.addActionListener(x -> world.spawnBat());
        javax.swing.JMenuItem mode = new javax.swing.JMenuItem("Show on the desktop instead");
        mode.addActionListener(x -> setWindowed(false));
        javax.swing.JMenuItem quit = new javax.swing.JMenuItem("Quit");
        quit.addActionListener(x -> quit());
        m.add(open);
        m.addSeparator();
        m.add(slime);
        m.add(bat);
        m.addSeparator();
        m.add(mode);
        m.add(quit);
        m.show(canvas, e.getX(), e.getY());
    }

    // ---------- tray and settings ----------
    private void setupTray() {
        if (!SystemTray.isSupported()) return;
        PopupMenu menu = new PopupMenu();
        MenuItem open = new MenuItem("Settings...");
        open.addActionListener(e -> openSettings());
        MenuItem slime = new MenuItem("Spawn a slime");
        slime.addActionListener(e -> SwingUtilities.invokeLater(world::spawnSlime));
        MenuItem bat = new MenuItem("Spawn a bat");
        bat.addActionListener(e -> SwingUtilities.invokeLater(world::spawnBat));
        modeItem = new MenuItem(windowed ? "Show on the desktop instead" : "Show in a window instead");
        modeItem.addActionListener(e -> SwingUtilities.invokeLater(() -> setWindowed(!windowed)));
        screenMenu = new java.awt.Menu("Desktop screen");
        hideItem = new MenuItem("Hide stickmen");
        hideItem.addActionListener(e -> SwingUtilities.invokeLater(() -> setShown(!shown)));
        MenuItem quit = new MenuItem("Quit");
        quit.addActionListener(e -> quit());
        menu.add(open);
        menu.addSeparator();
        menu.add(slime);
        menu.add(bat);
        menu.addSeparator();
        menu.add(modeItem);
        menu.add(screenMenu);
        menu.add(hideItem);
        menu.add(quit);
        refreshScreenMenus();
        trayIcon = new TrayIcon(Icons.stickman(64), "Stick Ranger", menu);
        trayIcon.setImageAutoSize(true);
        trayIcon.addActionListener(e -> openSettings());
        trayIcon.addMouseListener(new TrayClick(this));
        try {
            SystemTray.getSystemTray().add(trayIcon);
        } catch (AWTException e) {
            trayIcon = null;
            return;
        }
        if (prefs.get(KEY_SEEN, 0) == 0) {
            prefs.put(KEY_SEEN, 1);
            trayIcon.displayMessage("Stick Ranger is running",
                    "Grab and throw the stickmen with the mouse. Click this tray icon for settings.",
                    TrayIcon.MessageType.INFO);
        }
    }

    void openSettings() {
        SwingUtilities.invokeLater(() -> {
            if (settings == null) settings = new DesktopSettings(this);
            settings.showWindow();
        });
    }

    boolean isShown() { return shown; }

    void setShown(boolean on) {
        if (on == shown) return;
        shown = on;
        if (on) {
            lastNanos = System.nanoTime();
            frame.setVisible(true);
            if (!windowed) {
                hwnd = Win32.find(TITLE);
                passThrough = !passThrough;            // force the style to be written again
                setPassThrough(!passThrough);
                styleWindow();
            } else {
                frame.toFront();
            }
        } else {
            if (dragIdx >= 0 && dragIdx < world.men.size()) world.release(world.men.get(dragIdx));
            dragIdx = -1;
            frame.setVisible(false);
        }
        if (hideItem != null) hideItem.setLabel(on ? "Hide stickmen" : "Show stickmen");
        if (settings != null) settings.refreshShown();
    }

    void quit() {
        saveWindowBounds();
        if (trayIcon != null) SystemTray.getSystemTray().remove(trayIcon);
        System.exit(0);
    }

    // ---------- pieces ----------
    static final class Canvas extends JComponent {
        private final Desktop d;
        private final Color clear = new Color(0, 0, 0, 0);
        private final Color hit = new Color(0, 0, 0, 2);   // invisible, but makes the grab box clickable

        Canvas(Desktop d) {
            this.d = d;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            if (d.windowed) {
                g.setColor(Color.BLACK);
                g.fillRect(0, 0, getWidth(), getHeight());
                if (d.img != null) g.drawImage(d.img, d.offX, d.offY, d.img.getWidth() * P, d.img.getHeight() * P, null);
                g.dispose();
                return;
            }
            g.setComposite(AlphaComposite.Src);
            g.setColor(clear);
            g.fillRect(0, 0, getWidth(), getHeight());
            if (d.img != null) {
                g.drawImage(d.img, d.offX, d.offY, d.img.getWidth() * P, d.img.getHeight() * P, null);
                // A layered window lets clicks through where it's fully clear, so put a
                // near-invisible box behind each stickman for the mouse to catch.
                g.setComposite(AlphaComposite.DstOver);
                g.setColor(hit);
                int box = TOUCH_CELLS * P;
                for (Stick s : d.world.men) {
                    if (s.hidden()) continue;
                    int cx = Math.round(d.offX + d.world.manCenterX(s) * P), cy = Math.round(d.offY + d.world.manCenterY(s) * P);
                    g.fillRect(cx - box / 2, cy - box / 2, box, box);
                }
            }
            g.dispose();
        }
    }

    static final class MouseHandler extends MouseAdapter {
        private final Desktop d;
        MouseHandler(Desktop d) { this.d = d; }
        @Override public void mousePressed(MouseEvent e) { d.press(e); }
        @Override public void mouseDragged(MouseEvent e) { d.drag(e); }
        @Override public void mouseReleased(MouseEvent e) { d.release(e); }
    }

    static final class CloseToQuit extends java.awt.event.WindowAdapter {
        private final Desktop d;
        CloseToQuit(Desktop d) { this.d = d; }
        @Override public void windowClosing(java.awt.event.WindowEvent e) { d.quit(); }
    }

    static final class TrayClick extends MouseAdapter {
        private final Desktop d;
        TrayClick(Desktop d) { this.d = d; }
        @Override public void mouseClicked(MouseEvent e) {
            if (e.getButton() == MouseEvent.BUTTON1 && e.getClickCount() == 1) d.openSettings();
        }
    }

    /** Settings in %APPDATA%\StickRanger\settings.properties (the user's own folder: no admin). */
    static final class Prefs {
        private final Properties p = new Properties();
        private final File file = new File(dir(), "settings.properties");

        Prefs() {
            if (file.exists()) {
                try (InputStream in = new FileInputStream(file)) { p.load(in); } catch (Exception ignored) { }
            }
        }

        static File dir() {
            String base = System.getenv("APPDATA");
            File d = base != null ? new File(base, "StickRanger") : new File(System.getProperty("user.home"), ".stickranger");
            d.mkdirs();
            return d;
        }

        String getStr(String k, String def) { return p.getProperty(k, def); }

        void remove(String k) {
            p.remove(k);
            save();
        }

        void putStr(String k, String v) {
            p.setProperty(k, v);
            save();
        }

        int get(String k, int def) {
            try { return Integer.parseInt(p.getProperty(k, String.valueOf(def)).trim()); } catch (Exception e) { return def; }
        }

        void put(String k, int v) {
            p.setProperty(k, String.valueOf(v));
            save();
        }

        private void save() {
            try (OutputStream o = new FileOutputStream(file)) { p.store(o, "Stick Ranger"); } catch (Exception ignored) { }
        }
    }
}
