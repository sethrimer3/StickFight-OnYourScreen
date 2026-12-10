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
 * The Windows desktop version: the same World as the phone, drawn in a
 * borderless, see-through, always-on-top window that covers the screen above
 * the taskbar.
 *
 * Clicks: the window passes every click through to the apps below
 * (WS_EX_TRANSPARENT) except while the mouse is over a stickman, so he can be
 * grabbed and thrown like on the phone. Nothing here needs admin rights.
 */
public final class Desktop {
    static final String KEY_COUNT = "count", KEY_SPAWN = "spawnMult", KEY_RESPAWN = "respawnIdx",
            KEY_TEAM = "team", KEY_PVP = "pvpPct", KEY_MELEE = "melee", KEY_RANGED = "ranged",
            KEY_CLASS = "class", KEY_LIGHT = "light", KEY_SEEN = "seenIntro";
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
    private int offX, offY;
    BufferedImage img;
    private int[] buf;
    private long lastNanos, acc;
    private int tickCount;
    private boolean shown = true, passThrough = false;
    private TrayIcon trayIcon;
    private MenuItem hideItem;
    private DesktopSettings settings;

    // mouse: one drag at a time
    private int dragIdx = -1;
    private long downTime;
    private float downX, downY;

    public static void main(String[] a) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
        if (!singleInstance()) {
            JOptionPane.showMessageDialog(null,
                    "Stick Ranger is already running.\nLook for its icon in the system tray (bottom-right, maybe under the ^ arrow).",
                    "Stick Ranger", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        SwingUtilities.invokeLater(new Runnable() { public void run() { new Desktop().start(); } });
    }

    private static FileLock lock;   // held for the life of the process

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

        frame = new JFrame(TITLE);
        frame.setUndecorated(true);
        frame.setType(Window.Type.UTILITY);
        frame.setAlwaysOnTop(true);
        frame.setFocusableWindowState(false);
        frame.setAutoRequestFocus(false);
        frame.setBackground(new Color(0, 0, 0, 0));
        canvas = new Canvas(this);
        frame.setContentPane(canvas);
        MouseHandler mh = new MouseHandler(this);
        canvas.addMouseListener(mh);
        canvas.addMouseMotionListener(mh);

        updateScreen(true);
        applyPrefs();
        frame.addNotify();                     // make the native window now, so its style can be set before it shows
        hwnd = Win32.find(TITLE);
        styleWindow();
        frame.setVisible(true);
        styleWindow();
        setPassThrough(true);

        setupTray();
        if (trayIcon == null) openSettings();  // no tray: the settings window is the only way in

        lastNanos = System.nanoTime();
        Timer t = new Timer(4, e -> step());
        t.setCoalesce(true);
        t.start();
    }

    /** Off the taskbar and Alt-Tab, and never takes focus from the app you're using. */
    private void styleWindow() {
        if (hwnd == null) hwnd = Win32.find(TITLE);
        Win32.exStyle(hwnd, Win32.WS_EX_TOOLWINDOW | Win32.WS_EX_NOACTIVATE | Win32.WS_EX_LAYERED
                | (passThrough ? Win32.WS_EX_TRANSPARENT : 0), Win32.WS_EX_APPWINDOW);
    }

    private void setPassThrough(boolean on) {
        if (on == passThrough) return;
        passThrough = on;
        if (hwnd != null) Win32.exStyle(hwnd, on ? Win32.WS_EX_TRANSPARENT : 0, on ? 0 : Win32.WS_EX_TRANSPARENT);
        canvas.setCursor(Cursor.getPredefinedCursor(on ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
    }

    void applyPrefs() {
        world.setManCount(prefs.get(KEY_COUNT, 1));
        world.spawnMult = Math.max(0, Math.min(20, prefs.get(KEY_SPAWN, 1)));
        int ri = Math.max(0, Math.min(RESPAWN_SECONDS.length - 1, prefs.get(KEY_RESPAWN, RESPAWN_DEFAULT)));
        world.respawnTicks = RESPAWN_SECONDS[ri] * 50;
        world.pvpMult = Math.max(5, Math.min(100, prefs.get(KEY_PVP, PVP_DEFAULT_PCT))) / 100f;
        for (int i = 0; i < 4; i++) {
            world.setTeam(i, prefs.get(KEY_TEAM + i, Stick.TEAM_YELLOW));
            world.setLoadout(i, prefs.get(KEY_MELEE + i, -1), prefs.get(KEY_RANGED + i, -1));
            world.setClass(i, prefs.get(KEY_CLASS + i, Stick.CLASS_NONE));
        }
        if (dragIdx >= world.men.size()) dragIdx = -1;
    }

    /** The primary screen minus the taskbar. Returns true if it changed. */
    private boolean updateScreen(boolean force) {
        Rectangle r = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        if (!force && r.equals(screen)) return false;
        screen = new Rectangle(r);
        int gw = Math.max(40, r.width / P), gh = Math.max(40, r.height / P);
        offX = (r.width - gw * P) / 2;
        offY = (r.height - gh * P) / 2;
        world.resize(gw, gh);
        img = new BufferedImage(gw, gh, BufferedImage.TYPE_INT_ARGB);
        buf = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        frame.setBounds(r);
        return true;
    }

    // ---------- loop (all on the Swing thread) ----------
    private void step() {
        long now = System.nanoTime();
        acc += Math.min(100_000_000L, now - lastNanos);
        lastNanos = now;
        if (!shown) { acc = 0; return; }
        int ticks = 0;
        while (acc >= TICK_NS && ticks < 5) {
            world.tick();
            acc -= TICK_NS;
            ticks++;
            tickCount++;
            if (tickCount % 50 == 0) updateScreen(false);   // resolution or taskbar changed
        }
        updateHover();
        boolean light = prefs.get(KEY_LIGHT, 0) != 0;
        if (ticks > 0 && (!light || tickCount % 2 == 0 || ticks > 1)) {
            world.render(buf);
            canvas.repaint();
        }
    }

    /** Takes clicks only while the mouse is over a stickman (or dragging one). */
    private void updateHover() {
        if (dragIdx >= 0) { setPassThrough(false); return; }
        PointerInfo pi = MouseInfo.getPointerInfo();
        if (pi == null) return;
        Point p = pi.getLocation();
        float gx = (p.x - screen.x - offX) / (float) P, gy = (p.y - screen.y - offY) / (float) P;
        setPassThrough(manAt(gx, gy) < 0);
    }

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
        if (!SwingUtilities.isLeftMouseButton(e)) return;
        float gx = (e.getX() - offX) / (float) P, gy = (e.getY() - offY) / (float) P;
        int idx = manAt(gx, gy);
        if (idx < 0) return;
        dragIdx = idx;
        downTime = e.getWhen();
        downX = gx;
        downY = gy;
        world.grab(world.men.get(idx), gx, gy);
        canvas.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
    }

    void drag(MouseEvent e) {
        if (dragIdx < 0 || dragIdx >= world.men.size()) return;
        world.moveGrab(world.men.get(dragIdx), (e.getX() - offX) / (float) P, (e.getY() - offY) / (float) P);
    }

    void release(MouseEvent e) {
        if (dragIdx < 0) return;
        int idx = dragIdx;
        dragIdx = -1;
        canvas.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if (idx >= world.men.size()) return;
        Stick s = world.men.get(idx);
        float gx = (e.getX() - offX) / (float) P, gy = (e.getY() - offY) / (float) P;
        world.release(s);
        if (e.getWhen() - downTime < 250 && Math.hypot(gx - downX, gy - downY) < 3) world.tap(s);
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
        hideItem = new MenuItem("Hide stickmen");
        hideItem.addActionListener(e -> SwingUtilities.invokeLater(() -> setShown(!shown)));
        MenuItem quit = new MenuItem("Quit");
        quit.addActionListener(e -> quit());
        menu.add(open);
        menu.addSeparator();
        menu.add(slime);
        menu.add(bat);
        menu.addSeparator();
        menu.add(hideItem);
        menu.add(quit);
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
            hwnd = Win32.find(TITLE);
            passThrough = !passThrough;            // force the style to be written again
            setPassThrough(!passThrough);
            styleWindow();
        } else {
            if (dragIdx >= 0 && dragIdx < world.men.size()) world.release(world.men.get(dragIdx));
            dragIdx = -1;
            frame.setVisible(false);
        }
        if (hideItem != null) hideItem.setLabel(on ? "Hide stickmen" : "Show stickmen");
        if (settings != null) settings.refreshShown();
    }

    void quit() {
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
            g.setComposite(AlphaComposite.Src);
            g.setColor(clear);
            g.fillRect(0, 0, getWidth(), getHeight());
            if (d.img != null) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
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

        int get(String k, int def) {
            try { return Integer.parseInt(p.getProperty(k, String.valueOf(def)).trim()); } catch (Exception e) { return def; }
        }

        void put(String k, int v) {
            p.setProperty(k, String.valueOf(v));
            try (OutputStream o = new FileOutputStream(file)) { p.store(o, "Stick Ranger"); } catch (Exception ignored) { }
        }
    }
}
