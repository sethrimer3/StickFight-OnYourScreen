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
import javax.swing.Timer;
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
    private DesktopStats stats;

    DesktopSettings(Desktop d) {
        this.d = d;
        this.prefs = d.prefs;
        frame.setIconImages(java.util.Arrays.asList(Icons.stickman(16), Icons.stickman(32), Icons.stickman(64)));
        frame.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);

        // ---- buttons above the tabs ----
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        showBtn.addActionListener(e -> d.setShown(!d.isShown()));
        JButton round = new JButton("Reset round");
        round.setToolTipText("Everyone back on their feet: levels, stats and the screen wiped clean");
        round.addActionListener(e -> d.world.resetRound());
        JButton quit = new JButton("Quit Stick Ranger");
        quit.addActionListener(e -> d.quit());
        top.add(showBtn);
        top.add(round);
        top.add(quit);
        refreshShown();

        // ================= Screen =================
        JPanel screenPage = page();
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
        add(screenPage, where);

        JPanel sides = section("Sides of the screen");
        sides.add(new JLabel("Stickmen walk, stand and fight on the sides that are ticked:"), full(0));
        JPanel sideRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        String[] sideNames = {"Bottom", "Right", "Top", "Left"};
        final JCheckBox[] sideBoxes = new JCheckBox[4];
        for (int e = 0; e < 4; e++) {
            final int edge = e;
            sideBoxes[e] = new JCheckBox(sideNames[e], prefs.get(Desktop.KEY_EDGE + e, 1) != 0);
            sideBoxes[e].addActionListener(ev -> {
                int on = 0;
                for (JCheckBox b : sideBoxes) if (b.isSelected()) on++;
                if (on == 0) { sideBoxes[edge].setSelected(true); return; }   // there's always somewhere to stand
                set(Desktop.KEY_EDGE + edge, sideBoxes[edge].isSelected() ? 1 : 0);
            });
            sideRow.add(sideBoxes[e]);
            sideRow.add(Box.createHorizontalStrut(12));
        }
        sides.add(sideRow, full(1));
        JCheckBox stay = new JCheckBox("Stay on the side I put them on (and fight their way back to it if knocked off)",
                prefs.get(Desktop.KEY_STAYPUT, 1) != 0);
        stay.addActionListener(e -> set(Desktop.KEY_STAYPUT, stay.isSelected() ? 1 : 0));
        sides.add(stay, full(2));
        add(screenPage, sides);

        JPanel terrain = section("Terrain");
        JComboBox<String> amount = combo(Level.names(), prefs.get(Desktop.KEY_TERRAIN, Terrain.SOME));
        amount.setRenderer(new LevelRenderer());
        Timer previews = new Timer(100, e -> {
            amount.repaint();
            if (amount.isPopupVisible()) {
                Object popup = amount.getUI().getAccessibleChild(amount,0);
                if (popup instanceof javax.swing.plaf.basic.ComboPopup)
                    ((javax.swing.plaf.basic.ComboPopup)popup).getList().repaint();
            }
        });
        amount.addHierarchyListener(e -> {
            if (amount.isShowing()) previews.start(); else previews.stop();
        });
        amount.addActionListener(e -> set(Desktop.KEY_TERRAIN, amount.getSelectedIndex()));
        row(terrain, 0, "Level", amount);
        JCheckBox tough = new JCheckBox("Indestructible: nothing burns, breaks, melts or gets trampled",
                prefs.get(Desktop.KEY_TOUGH, 0) != 0);
        tough.addActionListener(e -> set(Desktop.KEY_TOUGH, tough.isSelected() ? 1 : 0));
        terrain.add(tough, full(1));
        JButton fresh = new JButton("New landscape");
        fresh.setToolTipText("Hills, islands and plants laid out differently (and any damage repaired)");
        fresh.addActionListener(e -> d.world.newTerrain());
        JPanel freshRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        freshRow.add(fresh);
        fresh.setText("New landscape (F6)");
        javax.swing.JTextField seed = new javax.swing.JTextField(8);
        JButton replay = new JButton("Replay seed");
        replay.addActionListener(e -> {
            try {
                int n = Integer.parseInt(seed.getText().trim());
                if (n < 0 || n >= 100000000 || d.world.map == null) throw new NumberFormatException();
                d.world.replay(n);
            } catch (NumberFormatException bad) {
                javax.swing.JOptionPane.showMessageDialog(frame,"Choose a named level and enter up to eight digits.");
            }
        });
        freshRow.add(seed);
        freshRow.add(replay);
        terrain.add(freshRow, full(2));
        slider(terrain, 3, "Grab size", 0, Desktop.GRAB_MAX, prefs.get(Desktop.KEY_GRAB, Desktop.GRAB_DEFAULT),
                v -> v == 0 ? "Off" : v + " px", v -> set(Desktop.KEY_GRAB, v));
        terrain.add(textBlock("Hills grow from the sides that are on, islands drift in the middle, with grass, flowers, trees, "
                + "icicles and the odd steel ledge, and now and then a spring pours a waterfall (hit it to stop it). Fire burns "
                + "grass and wood, ice melts and water freezes, and blasts, blades and shots break dirt and rock into falling "
                + "debris. Steel never breaks. Grab size is the circle of dirt, sand and rock the mouse picks up: drag it about "
                + "and let go to throw it (Off: the mouse only picks up stickmen)."), full(4));
        add(screenPage, terrain);

        JPanel time = section("Time");
        slider(time, 0, "Time speed", 0, 10, prefs.get(Desktop.KEY_SPEED, 10),
                v -> v * 10 + "%", v -> set(Desktop.KEY_SPEED, v));
        add(screenPage, time);

        JPanel opts = section("This computer");
        JCheckBox light = new JCheckBox("Lighter on the CPU (draw 25 times a second instead of 60)",
                prefs.get(Desktop.KEY_LIGHT, 0) != 0);
        light.addActionListener(e -> set(Desktop.KEY_LIGHT, light.isSelected() ? 1 : 0));
        opts.add(light, full(0));
        final File startup = startupFile();
        String app = System.getProperty("jpackage.app-path");
        JCheckBox login = new JCheckBox("Start when I sign in to Windows", startup != null && startup.exists());
        if (startup == null || app == null) {
            login.setEnabled(false);
            login.setToolTipText("Only available in the packaged StickRanger.exe");
        }
        login.addActionListener(e -> setStartup(startup, app, login));
        opts.add(login, full(1));
        JCheckBox darkBox = new JCheckBox("Dark mode", Desktop.dark);
        darkBox.addActionListener(e -> d.setDark(darkBox.isSelected()));
        opts.add(darkBox, full(2));
        add(screenPage, opts);

        // ================= Stickmen =================
        JPanel stickPage = page();
        JPanel rounds = section("Rounds");
        JComboBox<String> ruleBox = combo(Round.RULE_NAMES, prefs.get(Desktop.KEY_RULE, Round.FREE));
        ruleBox.addActionListener(e -> set(Desktop.KEY_RULE, ruleBox.getSelectedIndex()));
        row(rounds, 0, "Ruleset", ruleBox);
        slider(rounds, 1, "KOs to win", 1, 20, prefs.get(Desktop.KEY_KOS, 3), v -> String.valueOf(v), v -> set(Desktop.KEY_KOS, v));
        slider(rounds, 2, "Round length", 1, 15, prefs.get(Desktop.KEY_ROUND_MIN, 3), v -> v + " min", v -> set(Desktop.KEY_ROUND_MIN, v));
        rounds.add(textBlock("Free play is the endless fight. The others keep score (a clock and everyone's score at the top) "
                + "and end the round: the first to the KOs to win, or when the clock runs out, whoever has the most KOs or has dealt "
                + "the most damage. With respawn off, the last one standing wins. Then: GAME!, a podium, the scores, graphs of the "
                + "round and a timeline of every KO, fall and level up, and the next round starts (click to skip). "
                + "Put two or more stickmen on the same team for a team battle: teammates share one score (their KOs or damage "
                + "add up) and win or lose together, and nobody gets credit for hitting a teammate. "
                + "When every stickman is on one team, slimes, bats and armadillos count as KOs."), full(3));
        add(stickPage, rounds);
        JPanel rules = section("Fighting");
        slider(rules, 0, "Respawn", 0, Desktop.RESPAWN_SECONDS.length - 1,
                prefs.get(Desktop.KEY_RESPAWN, Desktop.RESPAWN_DEFAULT),
                v -> Desktop.RESPAWN_SECONDS[v] == 0 ? "Off" : Desktop.RESPAWN_SECONDS[v] + " s",
                v -> set(Desktop.KEY_RESPAWN, v));
        slider(rules, 1, "Stickman vs stickman damage", 1, 20, prefs.get(Desktop.KEY_PVP, Desktop.PVP_DEFAULT_PCT) / 5,
                v -> v * 5 + "%", v -> set(Desktop.KEY_PVP, v * 5));
        JCheckBox levels = new JCheckBox("Level ups: kills make them stronger (level shown by the health bar)",
                prefs.get(Desktop.KEY_LEVELS, 0) != 0);
        levels.addActionListener(e -> set(Desktop.KEY_LEVELS, levels.isSelected() ? 1 : 0));
        rules.add(levels, full(2));
        add(stickPage, rules);
        for (int slot = 0; slot < 4; slot++) add(stickPage, slotPanel(slot));
        refreshSlots();

        // ================= Enemies =================
        JPanel enemyPage = page();
        JPanel spawning = section("Spawning");
        slider(spawning, 0, "Enemy spawn rate", 0, 50, prefs.get(Desktop.KEY_SPAWN, 1),
                v -> v == 0 ? "None" : v + "×", v -> set(Desktop.KEY_SPAWN, v));
        slider(spawning, 1, "Max enemies at once", 1, 100, prefs.get(Desktop.KEY_MAX_ENEMIES, 8),
                v -> String.valueOf(v), v -> set(Desktop.KEY_MAX_ENEMIES, v));
        add(enemyPage, spawning);
        JPanel spawn = section("Spawn now");
        JPanel sp = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JButton slime = new JButton("Slime");
        slime.addActionListener(e -> d.world.spawnSlime());
        JButton bat = new JButton("Bat");
        bat.addActionListener(e -> d.world.spawnBat());
        JButton arm = new JButton("Armadillo");
        arm.addActionListener(e -> d.world.spawnArmadillo());
        sp.add(slime);
        sp.add(Box.createHorizontalStrut(8));
        sp.add(bat);
        sp.add(Box.createHorizontalStrut(8));
        sp.add(arm);
        spawn.add(sp, full(0));
        add(enemyPage, spawn);
        JPanel bestiary = section("The enemies");
        bestiary.add(textBlock(
                "• Slimes hop along the edges and bump into stickmen.\n"
                + "• Bats fly anywhere and swoop at stickmen.\n"
                + "• Armadillos trundle along the edges, then curl into an armoured ball and roll fast round the screen, "
                + "bowling stickmen over. Curled up they can't be hurt: hit them while they're walking.\n"
                + "• Every enemy hurts every team. With level ups on, every 5 enemies killed is a level."), full(0));
        add(enemyPage, bestiary);

        // ================= Controls =================
        JPanel controlPage = page();
        JPanel players = section("Players");
        players.add(new JLabel("Each player picks a keyboard or controller, and the stickman he plays."), full(0));
        String[] devs = Desktop.deviceNames();
        String[] stickNames = {"Nobody", "Stickman 1", "Stickman 2", "Stickman 3", "Stickman 4"};
        for (int pl = 0; pl < Desktop.PLAYERS; pl++) {
            final int player = pl;
            JComboBox<String> dev = combo(devs, Desktop.deviceIndex(d.playerDevice(pl)));
            JComboBox<String> who = combo(stickNames, d.playerStick(pl) + 1);
            JComboBox<String> layout = combo(new String[]{"Xbox-style buttons", "PlayStation buttons"}, prefs.get(Desktop.KEY_PLAYOUT + pl, 0));
            dev.setPrototypeDisplayValue("Keyboard 2 (arrows, period, slash, right sh");
            who.setPrototypeDisplayValue("Stickman 4 ");
            JLabel status = new JLabel();
            statusLabels.add(status);
            dev.addActionListener(e -> {
                set(Desktop.KEY_PDEV + player, Desktop.deviceId(dev.getSelectedIndex()));
                layout.setVisible(Desktop.deviceId(dev.getSelectedIndex()) >= Desktop.DEV_PAD);
                refreshStatus();
            });
            who.addActionListener(e -> {
                int slot = who.getSelectedIndex() - 1;
                prefs.put(Desktop.KEY_PSTICK + player, slot);
                // one player per stickman: anyone else on him lets go
                for (int o = 0; o < Desktop.PLAYERS; o++) {
                    if (o != player && slot >= 0 && d.playerStick(o) == slot) {
                        prefs.put(Desktop.KEY_PSTICK + o, -1);
                        if (o < whoBoxes.size()) whoBoxes.get(o).setSelectedIndex(0);
                    }
                }
                d.applyPrefs();
            });
            whoBoxes.add(who);
            layout.addActionListener(e -> set(Desktop.KEY_PLAYOUT + player, layout.getSelectedIndex()));
            layout.setVisible(d.playerDevice(pl) >= Desktop.DEV_PAD);
            JPanel line = new JPanel(new GridBagLayout());
            JLabel name = new JLabel("Player " + (pl + 1));
            name.setFont(name.getFont().deriveFont(java.awt.Font.BOLD));
            line.add(name, cell(0, 0, 0));
            line.add(dev, cell(1, 0, 1));
            line.add(new JLabel("plays"), cell(2, 0, 0));
            line.add(who, cell(3, 0, 0));
            JButton custom = new JButton("Customize controls...");
            custom.addActionListener(e -> openBindings(player));
            JPanel under = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            under.add(custom);
            under.add(Box.createHorizontalStrut(8));
            under.add(layout);
            line.add(under, cell(1, 1, 1));
            line.add(status, cell(3, 1, 0));
            line.setBorder(BorderFactory.createEmptyBorder(6, 0, 4, 0));
            players.add(line, full(1 + pl));
        }
        add(controlPage, players);
        JPanel found = section("Controllers found");
        found.add(foundLabel, full(0));
        JButton rescan = new JButton("Look again");
        rescan.addActionListener(e -> refreshStatus());
        found.add(rescan, full(1));
        add(controlPage, found);
        JPanel guide = section("How to play");
        guide.add(textBlock(
                "• Move along his wall with WASD, the arrows, the stick or the d-pad. Pushing away from his wall jumps; "
                + "jump again in the air for a double jump. A jump button (space, right shift, A / cross) jumps from any wall.\n"
                + "• Attack: J, period, X or square (or left click in a window): a swing, punch or combo the way you're holding.\n"
                + "• Special: K, slash, B or circle (or right click in a window): hold it to keep firing his ranged weapon. "
                + "Benders pick a move by the direction held: neutral, sideways, up or down, Smash-style.\n"
                + "• A tech's rocket boots: hold up (or jump) to keep thrusting until the fuel gauge runs out.\n"
                + "• Aim: the second stick (or the mouse in window mode) aims every attack, with a faint aiming line: swings, punches, "
                + "shots and bending moves go that way. Customize controls lets you rebind every action.\n"
                + "• Keyboard & mouse: in window mode the mouse aims. Keyboards work whatever window you're in, so set a "
                + "keyboard player to Nobody when you want to type.\n"
                + "• Xbox controllers (USB or Bluetooth) show up as Xbox controller 1 to 4. Other game controllers "
                + "(PlayStation and generic USB or Bluetooth pads) show up as Game controller 1 to 8: pick PlayStation buttons "
                + "if square / cross / circle feel mixed up. Pair Bluetooth pads in Windows first."), full(0));
        add(controlPage, guide);

        // ================= Help =================
        JPanel helpPage = page();
        JPanel help = section("How it works");
        help.add(textBlock(
                "• On the desktop, the stickmen walk along the edges of your screen and the top of the taskbar, and "
                + "clicks go straight through to your apps everywhere except on a stickman.\n"
                + "• In a window, they fight on its edges. Resize it and the arena follows, down to a tiny size. "
                + "Right-click inside it for a menu (unless someone's playing with the mouse).\n"
                + "• Drag a stickman to move him; fling him and he falls. Set him down by an edge and he holds on "
                + "(and with \"Stay on the side I put them on\", that side is his home). Click one to make him hop and turn.\n"
                + "• Different teams fight each other. Slimes, bats and armadillos hurt everyone.\n"
                + "• Melee: a sword, a healing staff, fists (with burning trails), fists and kicks (jab, cross, kick, roundhouse "
                + "combos), or none: with no ranged weapon either, he's a training dummy that never fights back.\n"
                + "• Benders replace both weapons: water whips, ice and geysers; boulders, sand waves and spikes; fireballs, "
                + "fire bombs and lightning; or plasma, missiles, lasers, rocket boots and a jetpack. Some rare moves freeze or zap limbs.\n"
                + "• Level ups (if on): every stickman kill, or every 5 enemies, is a level. A random stat of his weapon gets 10% "
                + "better; one time in ten it's a rare upgrade, like an extra arrow, star, bullet or flame per shot.\n"
                + "• Reset round puts everyone back on their feet and wipes levels, stats and the screen.\n"
                + "• The Stats tab shows levels, damage, kills and deaths, the level-up boons, and graphs you can open and close.\n"
                + "• Settings live in your own profile (%APPDATA%\\StickRanger), so no admin rights are needed."), full(0));
        add(helpPage, help);

        // ================= tabs =================
        scroll = scrollOf(screenPage);
        stats = new DesktopStats(d);
        javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();
        tabs.addTab("Screen", scroll);
        tabs.addTab("Stickmen", scrollOf(stickPage));
        tabs.addTab("Enemies", scrollOf(enemyPage));
        tabs.addTab("Controls", scrollOf(controlPage));
        tabs.addTab("Stats", stats.panel());
        tabs.addTab("Help", scrollOf(helpPage));
        final int statsTab = 4, controlsTab = 3;
        Timer statusTimer = new Timer(1000, e -> refreshStatus());
        tabs.addChangeListener(e -> {
            stats.setShowing(tabs.getSelectedIndex() == statsTab);
            if (tabs.getSelectedIndex() == controlsTab) { refreshStatus(); statusTimer.start(); } else statusTimer.stop();
        });
        frame.getContentPane().add(top, BorderLayout.NORTH);
        frame.getContentPane().add(tabs, BorderLayout.CENTER);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { stats.setShowing(false); statusTimer.stop(); }
            @Override public void windowActivated(java.awt.event.WindowEvent e) { stats.setShowing(tabs.getSelectedIndex() == statsTab); }
        });
        refreshStatus();
        frame.setSize(680, 820);
        frame.setLocationRelativeTo(null);
    }

    // ---------- custom controls ----------
    /** A window listing every action for player p's device: what's bound, and Set / Add / Clear. */
    private void openBindings(int player) {
        int dev = d.playerDevice(player);
        if (dev == Desktop.DEV_NONE) {
            javax.swing.JOptionPane.showMessageDialog(frame, "Pick a keyboard or controller for Player " + (player + 1) + " first.");
            return;
        }
        final int kind = DesktopInput.kindOf(dev), layout = prefs.get(Desktop.KEY_PLAYOUT + player, 0);
        javax.swing.JDialog dlg = new javax.swing.JDialog(frame, "Player " + (player + 1) + " controls: "
                + Desktop.deviceNames()[Desktop.deviceIndex(dev)], false);
        JPanel body = new JPanel(new GridBagLayout());
        body.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));
        final JLabel[] shown = new JLabel[DesktopInput.ACTIONS.length];
        final Timer[] listening = new Timer[1];
        Runnable refresh = () -> {
            for (int a = 0; a < shown.length; a++)
                shown[a].setText(DesktopInput.describe(DesktopInput.binding(prefs, player, kind, layout, a), kind));
        };
        for (int a = 0; a < DesktopInput.ACTIONS.length; a++) {
            final int action = a;
            JLabel name = new JLabel(DesktopInput.ACTIONS[a]);
            name.setFont(name.getFont().deriveFont(java.awt.Font.BOLD));
            shown[a] = new JLabel();
            shown[a].setPreferredSize(new Dimension(260, 24));
            JButton set = new JButton("Set"), add = new JButton("Add"), clear = new JButton("Clear");
            set.setToolTipText("Press a key or button to use instead (Esc cancels)");
            add.setToolTipText("Press another key or button that does this too (Esc cancels)");
            set.addActionListener(e -> listen(dev, player, kind, layout, action, false, shown[action], listening, refresh));
            add.addActionListener(e -> listen(dev, player, kind, layout, action, true, shown[action], listening, refresh));
            clear.addActionListener(e -> { DesktopInput.setBinding(prefs, player, kind, action, new int[0]); refresh.run(); });
            body.add(name, cell(0, a, 0));
            body.add(shown[a], cell(1, a, 1));
            body.add(set, cell(2, a, 0));
            body.add(add, cell(3, a, 0));
            body.add(clear, cell(4, a, 0));
        }
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        JLabel note = new JLabel(DesktopInput.isKeyboard(kind)
                ? "<html>Keys work whatever window you're in. In window mode the mouse aims too.</html>"
                : "<html>Bind the aim actions to your second stick to aim every attack with it.</html>");
        note.setForeground(java.awt.Color.GRAY);
        JButton reset = new JButton("Reset to defaults");
        reset.addActionListener(e -> { DesktopInput.resetBindings(prefs, player, kind); refresh.run(); });
        JButton done = new JButton("Done");
        done.addActionListener(e -> { if (listening[0] != null) listening[0].stop(); dlg.dispose(); });
        bottom.add(note);
        bottom.add(reset);
        bottom.add(done);
        refresh.run();
        dlg.getContentPane().add(body, BorderLayout.CENTER);
        dlg.getContentPane().add(bottom, BorderLayout.SOUTH);
        dlg.pack();
        dlg.setLocationRelativeTo(frame);
        dlg.setVisible(true);
    }

    /** Wait (up to 6 s) for the next key or button on that device, then bind it (or add it). Esc cancels. */
    private void listen(int dev, int player, int kind, int layout, int action, boolean add, JLabel label, Timer[] current, Runnable refresh) {
        if (current[0] != null) current[0].stop();
        label.setText("Press a key or button...  (Esc cancels)");
        final DesktopInput.Listener l = new DesktopInput.Listener(dev, d.keySource);
        final long until = System.currentTimeMillis() + 6000;
        final Timer[] self = new Timer[1];
        self[0] = new Timer(25, e -> {
            boolean esc = d.keySource.down(0x1B);
            int code = esc ? 0 : l.poll(d.keySource);
            if (esc || code != 0 || System.currentTimeMillis() > until) {
                self[0].stop();
                if (code != 0) {
                    int[] old = DesktopInput.binding(prefs, player, kind, layout, action);
                    int[] now;
                    if (add) {
                        boolean have = false;
                        for (int c : old) have |= c == code;
                        now = have ? old : java.util.Arrays.copyOf(old, old.length + 1);
                        if (!have) now[old.length] = code;
                    } else now = new int[]{code};
                    DesktopInput.setBinding(prefs, player, kind, action, now);
                }
                refresh.run();
            }
        });
        current[0] = self[0];
        self[0].start();
    }

    private final ArrayList<JLabel> statusLabels = new ArrayList<>();
    private final ArrayList<JComboBox<String>> whoBoxes = new ArrayList<>();
    private final JLabel foundLabel = new JLabel();

    /** Each player's device: there or not; and every controller Windows can see right now. */
    private void refreshStatus() {
        for (int pl = 0; pl < statusLabels.size(); pl++) {
            int dev = d.playerDevice(pl);
            JLabel l = statusLabels.get(pl);
            if (dev == Desktop.DEV_NONE) l.setText("");
            else if (Desktop.deviceConnected(dev)) l.setText("<html><font color='#4CAF7A'>● connected</font></html>");
            else l.setText("<html><font color='#E0605A'>● not found</font></html>");
        }
        StringBuilder b = new StringBuilder("<html>");
        int n = 0;
        for (int i = 0; i < 4; i++) if (Win32.xinput(i) != null) { b.append("● Xbox controller ").append(i + 1).append("<br>"); n++; }
        for (int i = 0; i < 8; i++) if (Win32.joystick(i) != null) { b.append("● Game controller ").append(i + 1).append("<br>"); n++; }
        if (n == 0) b.append(Win32.ok ? "No controllers plugged in or paired yet." : "Controllers only work on Windows.");
        b.append("</html>");
        foundLabel.setText(b.toString());
    }

    /** A tab's page: as wide as the window (text wraps, nothing runs off the side), scrolling down. */
    static final class Page extends JPanel implements javax.swing.Scrollable {
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) { return 16; }
        @Override public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) { return r.height - 32; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private static JPanel page() {
        JPanel root = new Page();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        return root;
    }

    private static JScrollPane scrollOf(JPanel page) {
        page.add(Box.createVerticalGlue());
        JScrollPane sc = new JScrollPane(page);
        sc.setBorder(null);
        sc.getVerticalScrollBar().setUnitIncrement(16);
        sc.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return sc;
    }

    private static JTextArea textBlock(String text) {
        JTextArea t = new JTextArea(text);
        t.setEditable(false);
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setOpaque(false);
        t.setFont(new JLabel().getFont());
        t.setBorder(null);
        ((javax.swing.text.DefaultCaret) t.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        return t;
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
        root.add(p);
        root.add(Box.createVerticalStrut(10));
    }

    /** A titled block exactly as tall as what's in it (so pages stack neatly from the top). */
    static final class Section extends JPanel {
        Section() { super(new GridBagLayout()); }
        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
    }

    private static JPanel section(String title) {
        JPanel p = new Section();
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

    static final class LevelIcon implements Icon {
        final Level.Preview preview;
        final java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(
                112,64,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        LevelIcon(int index) { preview = new Level.Preview(index); }
        public int getIconWidth() { return 112; }
        public int getIconHeight() { return 64; }
        public void paintIcon(Component c, Graphics g, int x, int y) {
            image.setRGB(0,0,112,64,preview.frame((int)(System.nanoTime()/20000000L)),0,112);
            g.drawImage(image,x,y,null);
        }
    }

    static final class LevelRenderer extends DefaultListCellRenderer {
        final Icon[] icons = new Icon[Level.ALL.length];
        LevelRenderer() {
            for (int i=0;i<icons.length;i++) icons[i] = new LevelIcon(i);
        }
        @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus) {
            JLabel label = (JLabel)super.getListCellRendererComponent(list,value,index,selected,focus);
            int i = java.util.Arrays.asList(Level.names()).indexOf(value)-Level.FIRST;
            label.setIcon(i<0 ? null : icons[i]);
            return label;
        }
    }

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
