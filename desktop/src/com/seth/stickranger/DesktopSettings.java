package com.seth.stickranger;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextArea;
import javax.swing.WindowConstants;

/** The settings window (opened from the tray icon). Every change applies live and is saved. */
final class DesktopSettings {
    static final String[] TEAM_NAMES = {"Yellow", "Red", "Blue", "Green"};
    static final String[] CLASS_NAMES = {"Weapons", "Waterbender", "Earthbender", "Firebender", "Tech"};
    static final String[] MELEE_NAMES = {"Random", "Sword", "Staff", "Fists", "Fists & kicks", "None (training dummy)"};
    static final int[] MELEE_IDS = {-1, Stick.MELEE_SWORD, Stick.MELEE_STAFF, Stick.MELEE_FISTS, Stick.MELEE_KICKS, Stick.MELEE_NONE};
    static final String[] RANGED_NAMES = {"Random", "Bow", "Shuriken", "Exploding shuriken", "Flames", "Machine gun", "None"};
    static final int[] RANGED_IDS = {-1, Stick.RANGED_BOW, Stick.RANGED_SHURIKEN, Stick.RANGED_BOMBSTAR, Stick.RANGED_FLAME, Stick.RANGED_GUN,
            Stick.RANGED_NONE};

    private final Desktop d;
    private final Desktop.Prefs prefs;
    private final JFrame frame = new JFrame("Stick Ranger");
    private final JButton showBtn = new JButton();
    private final JComboBox<String> screenBox = new JComboBox<>();
    private final ArrayList<String> screenIds = new ArrayList<>();
    private boolean fillingScreens;
    private final javax.swing.JRadioButton onDesktop = new javax.swing.JRadioButton(
            "On my desktop: along the screen edges, clicks pass through to my apps");
    private final javax.swing.JRadioButton inWindow = new javax.swing.JRadioButton(
            "In a window: a black arena you can move and resize");
    private JScrollPane scroll;
    private final ArrayList<JPanel> slotPanels = new ArrayList<>();
    private final ArrayList<JComboBox<String>[]> weaponBoxes = new ArrayList<>();
    private final ArrayList<JCheckBox> controlBoxes = new ArrayList<>();
    private DesktopStats stats;

    DesktopSettings(Desktop d) {
        this.d = d;
        this.prefs = d.prefs;
        frame.setIconImages(java.util.Arrays.asList(Icons.stickman(16), Icons.stickman(32), Icons.stickman(64)));
        frame.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);

        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        showBtn.addActionListener(e -> d.setShown(!d.isShown()));
        JButton round = new JButton("Reset round");
        round.setToolTipText("Everyone back on their feet: levels, stats and the screen wiped clean");
        round.addActionListener(e -> d.world.resetRound());
        top.add(round);
        top.add(Box.createHorizontalStrut(8));
        JButton quit = new JButton("Quit Stick Ranger");
        quit.addActionListener(e -> d.quit());
        top.add(showBtn);
        top.add(Box.createHorizontalStrut(8));
        top.add(quit);
        refreshShown();
        add(root, top);

        // ---- where ----
        JPanel where = section("Where they live");
        javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
        g.add(onDesktop);
        g.add(inWindow);
        onDesktop.addActionListener(e -> d.setWindowed(false));
        inWindow.addActionListener(e -> d.setWindowed(true));
        where.add(onDesktop, full(0));
        where.add(inWindow, full(1));
        JPanel scr = new JPanel(new GridBagLayout());
        screenBox.addActionListener(e -> {
            if (fillingScreens) return;
            int i = screenBox.getSelectedIndex();
            if (i >= 0 && i < screenIds.size()) d.setScreen(screenIds.get(i));
        });
        row(scr, 0, "Screen", screenBox);
        where.add(scr, full(2));
        refreshScreens();
        refreshMode();
        add(root, where);

        // ---- world ----
        JPanel world = section("World");
        slider(world, 1, "Enemy spawn rate", 0, 50, prefs.get(Desktop.KEY_SPAWN, 1),
                v -> v == 0 ? "None" : v + "×", v -> set(Desktop.KEY_SPAWN, v));
        slider(world, 2, "Respawn", 0, Desktop.RESPAWN_SECONDS.length - 1,
                prefs.get(Desktop.KEY_RESPAWN, Desktop.RESPAWN_DEFAULT),
                v -> Desktop.RESPAWN_SECONDS[v] == 0 ? "Off" : Desktop.RESPAWN_SECONDS[v] + " s",
                v -> set(Desktop.KEY_RESPAWN, v));
        slider(world, 3, "Stickman vs stickman damage", 1, 20, prefs.get(Desktop.KEY_PVP, Desktop.PVP_DEFAULT_PCT) / 5,
                v -> v * 5 + "%", v -> set(Desktop.KEY_PVP, v * 5));
        slider(world, 0, "Time speed", 0, 10, prefs.get(Desktop.KEY_SPEED, 10),
                v -> v * 10 + "%", v -> set(Desktop.KEY_SPEED, v));
        slider(world, 4, "Max enemies at once", 1, 100, prefs.get(Desktop.KEY_MAX_ENEMIES, 8),
                v -> String.valueOf(v), v -> set(Desktop.KEY_MAX_ENEMIES, v));
        JCheckBox levels = new JCheckBox("Level ups: kills make them stronger (level shown by the health bar)",
                prefs.get(Desktop.KEY_LEVELS, 0) != 0);
        levels.addActionListener(e -> set(Desktop.KEY_LEVELS, levels.isSelected() ? 1 : 0));
        world.add(levels, full(5));
        add(root, world);

        // ---- stickmen ----
        for (int slot = 0; slot < 4; slot++) add(root, slotPanel(slot));
        refreshSlots();

        // ---- spawn now ----
        JPanel spawn = section("Spawn now");
        JPanel sp = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JButton slime = new JButton("Slime");
        slime.addActionListener(e -> d.world.spawnSlime());
        JButton bat = new JButton("Bat");
        bat.addActionListener(e -> d.world.spawnBat());
        sp.add(slime);
        sp.add(Box.createHorizontalStrut(8));
        sp.add(bat);
        spawn.add(sp, full(0));
        add(root, spawn);

        // ---- this computer ----
        JPanel opts = section("This computer");
        JCheckBox light = new JCheckBox("Lighter on the CPU (draw 25 times a second instead of 50)",
                prefs.get(Desktop.KEY_LIGHT, 0) != 0);
        light.addActionListener(e -> set(Desktop.KEY_LIGHT, light.isSelected() ? 1 : 0));
        opts.add(light, full(0));
        JCheckBox darkBox = new JCheckBox("Dark mode", Desktop.dark);
        darkBox.addActionListener(e -> d.setDark(darkBox.isSelected()));
        opts.add(darkBox, full(2));
        final File startup = startupFile();
        String app = System.getProperty("jpackage.app-path");
        JCheckBox login = new JCheckBox("Start when I sign in to Windows", startup != null && startup.exists());
        if (startup == null || app == null) {
            login.setEnabled(false);
            login.setToolTipText("Only available in the packaged StickRanger.exe");
        }
        login.addActionListener(e -> setStartup(startup, app, login));
        opts.add(login, full(1));
        add(root, opts);

        // ---- how it works ----
        JPanel help = section("How it works");
        JTextArea t = new JTextArea(
                "• On the desktop, the stickmen walk along the edges of your screen and the top of the taskbar, and "
                + "clicks go straight through to your apps everywhere except on a stickman.\n"
                + "• In a window, they fight on its edges. Resize it and the arena follows, down to a tiny size. "
                + "Right-click inside it for a menu.\n"
                + "• Drag a stickman to move him; fling him and he falls. Set him down by an edge and he holds on. "
                + "Click one to make him hop and turn.\n"
                + "• Different teams fight each other. Slimes and bats hurt everyone.\n"
                + "• Level ups (if on): every stickman kill, or every second slime or bat, is a level. A random stat of his "
                + "weapon gets 10% better (damage, attack speed, projectile speed, sword length, healing); one time in ten "
                + "it's a rare upgrade, like an extra arrow, star, bullet or flame per shot.\n"
                + "• Benders replace both weapons: water whips and ice, boulders and sand waves, fireballs and "
                + "lightning, or plasma, missiles, lasers and a jetpack.\n"
                + "• Tick \"Control him\" on a stickman to play as him: WASD (or arrows) to walk, the key pointing away from his wall to jump "
                + "(again in the air for a double jump), J to attack, K for his special (benders: a move picked by the direction you hold).\n"
                + "• Melee: a sword, a healing staff, fists (with burning trails), fists and kicks (jab, cross, kick, roundhouse "
                + "combos), or none: with no ranged weapon either, he's a training dummy that never fights back.\n"
                + "• Level ups: every stickman kill, or every 5 slimes, bats or armadillos.\n"
                + "• Armadillos trundle along the edges, then curl up and roll fast round the screen, bowling stickmen over. "
                + "Curled up they can't be hurt: hit them while they're walking.\n"
                + "• Reset round puts everyone back on their feet and wipes levels, stats and the screen.\n"
                + "• The Stats tab shows levels, damage, kills and deaths, the level-up boons, and graphs you can open and close.\n"
                + "• Settings live in your own profile (%APPDATA%\\StickRanger), so no admin rights are needed.");
        t.setEditable(false);
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setOpaque(false);
        t.setFont(new JLabel().getFont());
        t.setBorder(null);
        ((javax.swing.text.DefaultCaret) t.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        help.add(t, full(0));
        add(root, help);

        scroll = new JScrollPane(root);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        stats = new DesktopStats(d);
        javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();
        tabs.addTab("Settings", scroll);
        tabs.addTab("Stats", stats.panel());
        tabs.addChangeListener(e -> stats.setShowing(tabs.getSelectedIndex() == 1));
        frame.getContentPane().add(tabs, BorderLayout.CENTER);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { stats.setShowing(false); }
            @Override public void windowActivated(java.awt.event.WindowEvent e) { stats.setShowing(tabs.getSelectedIndex() == 1); }
        });
        frame.setSize(660, 820);
        frame.setLocationRelativeTo(null);
    }

    /** Saves a setting and applies it to the running stickmen. */
    private void set(String key, int v) {
        prefs.put(key, v);
        d.applyPrefs();
    }

    void showWindow() {
        boolean first = !frame.isVisible();
        frame.setVisible(true);
        if (first) javax.swing.SwingUtilities.invokeLater(() -> scroll.getVerticalScrollBar().setValue(0));
        frame.setState(JFrame.NORMAL);
        frame.toFront();
        frame.requestFocus();
    }

    /** Dark mode switched: repaint everything in the new look. */
    void retheme() {
        javax.swing.SwingUtilities.updateComponentTreeUI(frame);
        stats.retheme();
        frame.repaint();
    }

    void refreshMode() {
        (d.isWindowed() ? inWindow : onDesktop).setSelected(true);
        screenBox.setEnabled(!d.isWindowed());
        screenBox.setToolTipText(d.isWindowed() ? "The window can go on any screen: just drag it there" : null);
    }

    /** The monitor list, numbered left to right, with the overlay's screen selected. */
    void refreshScreens() {
        fillingScreens = true;
        screenBox.removeAllItems();
        screenIds.clear();
        String cur = d.chosenScreen().id;
        int sel = 0;
        for (Desktop.ScreenInfo si : Desktop.screens()) {
            if (si.id.equals(cur)) sel = screenIds.size();
            screenIds.add(si.id);
            screenBox.addItem(si.label);
        }
        if (!screenIds.isEmpty()) screenBox.setSelectedIndex(sel);
        fillingScreens = false;
    }

    void refreshShown() {
        showBtn.setText(d.isShown() ? "Hide stickmen" : "Show stickmen");
    }

    // ---------- stickman panels ----------
    @SuppressWarnings("unchecked")
    private JPanel slotPanel(int slot) {
        JPanel p = section("Stickman " + (slot + 1));
        JCheckBox active = new JCheckBox("Active", d.isActive(slot));
        active.setFont(active.getFont().deriveFont(java.awt.Font.BOLD));
        active.addActionListener(e -> {
            set(Desktop.KEY_ACTIVE + slot, active.isSelected() ? 1 : 0);
            refreshSlots();
        });
        p.add(active, full(0));
        JComboBox<String> team = combo(TEAM_NAMES, prefs.get(Desktop.KEY_TEAM + slot, 0));
        team.setRenderer(new TeamRenderer());
        team.addActionListener(e -> set(Desktop.KEY_TEAM + slot, team.getSelectedIndex()));
        JComboBox<String> cls = combo(CLASS_NAMES, prefs.get(Desktop.KEY_CLASS + slot, Stick.CLASS_NONE));
        JComboBox<String> melee = combo(MELEE_NAMES, indexOf(MELEE_IDS, prefs.get(Desktop.KEY_MELEE + slot, -1)));
        melee.addActionListener(e -> set(Desktop.KEY_MELEE + slot, MELEE_IDS[melee.getSelectedIndex()]));
        JComboBox<String> ranged = combo(RANGED_NAMES, indexOf(RANGED_IDS, prefs.get(Desktop.KEY_RANGED + slot, -1)));
        ranged.addActionListener(e -> set(Desktop.KEY_RANGED + slot, RANGED_IDS[ranged.getSelectedIndex()]));
        cls.addActionListener(e -> {
            set(Desktop.KEY_CLASS + slot, cls.getSelectedIndex());
            refreshSlots();
        });
        row(p, 1, "Team", team);
        row(p, 2, "Class", cls);
        row(p, 3, "Melee", melee);
        row(p, 4, "Ranged", ranged);
        JCheckBox ctl = new JCheckBox("Control him: WASD move and jump, J attack, K special",
                prefs.get(Desktop.KEY_CONTROL, -1) == slot);
        ctl.setToolTipText("<html>W/A/S/D (or the arrow keys) walk; the key pointing away from his wall jumps, press it again in the air to double jump.<br>"
                + "J swings or punches the way you're holding. K fires his ranged weapon (hold it), or for benders a move picked by direction.<br>"
                + "On the desktop the keys work whatever window you're in, so switch this off to type normally.</html>");
        ctl.addActionListener(e -> {
            set(Desktop.KEY_CONTROL, ctl.isSelected() ? slot : -1);
            for (int i = 0; i < controlBoxes.size(); i++) if (i != slot) controlBoxes.get(i).setSelected(false);
        });
        controlBoxes.add(ctl);
        p.add(ctl, full(5));
        slotPanels.add(p);
        weaponBoxes.add(new JComboBox[]{cls, melee, ranged, team});
        return p;
    }

    /** Stickmen that aren't active are greyed out (their settings still save). */
    private void refreshSlots() {
        d.applyPrefs();
        for (int i = 0; i < slotPanels.size(); i++) {
            boolean on = d.isActive(i);
            JComboBox<String>[] b = weaponBoxes.get(i);
            boolean weapons = b[0].getSelectedIndex() == 0;
            b[0].setEnabled(on);
            b[3].setEnabled(on);
            b[1].setEnabled(on && weapons);
            b[2].setEnabled(on && weapons);
            for (Component c : slotPanels.get(i).getComponents()) if (c instanceof JLabel) c.setEnabled(on);
            if (i < controlBoxes.size()) controlBoxes.get(i).setEnabled(on);
        }
    }

    private static int indexOf(int[] ids, int id) {
        for (int i = 0; i < ids.length; i++) if (ids[i] == id) return i;
        return 0;
    }

    // ---------- start with Windows ----------
    /** A tiny launcher in the user's own Startup folder (no admin, no registry). */
    private static File startupFile() {
        String base = System.getenv("APPDATA");
        if (base == null) return null;
        return new File(base, "Microsoft\\Windows\\Start Menu\\Programs\\Startup\\StickRanger.cmd");
    }

    private static void setStartup(File f, String app, JCheckBox box) {
        try {
            if (box.isSelected()) {
                try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
                    w.write("@start \"\" \"" + app + "\"\r\n");
                }
            } else if (f.exists() && !f.delete()) {
                box.setSelected(true);
            }
        } catch (Exception e) {
            box.setSelected(f.exists());
        }
    }

    // ---------- layout helpers ----------
    private static void add(JPanel root, JPanel p) {
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height + 400));
        root.add(p);
        root.add(Box.createVerticalStrut(10));
    }

    private static JPanel section(String title) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(title),
                BorderFactory.createEmptyBorder(4, 8, 6, 8)));
        return p;
    }

    private static GridBagConstraints full(int y) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = y;
        c.gridwidth = 3;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(2, 0, 2, 0);
        return c;
    }

    private static GridBagConstraints cell(int x, int y, double wx) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = y;
        c.weightx = wx;
        c.fill = wx > 0 ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, 0, 3, 8);
        return c;
    }

    private static void row(JPanel p, int y, String label, Component c) {
        JLabel l = new JLabel(label);
        l.setPreferredSize(new Dimension(70, l.getPreferredSize().height));
        p.add(l, cell(0, y, 0));
        p.add(c, cell(1, y, 1));
    }

    private static void slider(JPanel p, int y, String label, int min, int max, int value,
                               IntFunction<String> fmt, IntConsumer onChange) {
        JLabel l = new JLabel(label);
        JSlider s = new JSlider(min, max, Math.max(min, Math.min(max, value)));
        JLabel v = new JLabel(fmt.apply(s.getValue()));
        v.setPreferredSize(new Dimension(44, v.getPreferredSize().height));
        s.addChangeListener(e -> {
            v.setText(fmt.apply(s.getValue()));
            onChange.accept(s.getValue());
        });
        p.add(l, cell(0, y, 0));
        p.add(s, cell(1, y, 1));
        p.add(v, cell(2, y, 0));
    }

    private static JComboBox<String> combo(String[] items, int sel) {
        JComboBox<String> c = new JComboBox<>(items);
        c.setSelectedIndex(Math.max(0, Math.min(items.length - 1, sel)));
        return c;
    }

    /** Team names with a dot in the team's head color. */
    static final class TeamRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
            JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, sel, focus);
            int i = Math.max(0, java.util.Arrays.asList(TEAM_NAMES).indexOf(String.valueOf(value)));
            l.setIcon(new Dot(new Color(Stick.TEAM_HEAD[i])));
            return l;
        }
    }

    static final class Dot implements Icon {
        private final Color c;
        Dot(Color c) { this.c = c; }
        public int getIconWidth() { return 12; }
        public int getIconHeight() { return 12; }
        public void paintIcon(Component comp, Graphics g, int x, int y) {
            g.setColor(c);
            g.fillOval(x + 1, y + 1, 10, 10);
            g.setColor(new Color(0x555555));
            g.drawOval(x + 1, y + 1, 10, 10);
        }
    }
}
