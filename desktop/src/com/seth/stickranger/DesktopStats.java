package com.seth.stickranger;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Arc2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.Timer;
import javax.swing.table.AbstractTableModel;

/**
 * The Stats tab: a live table of every stickman (level, kills, deaths,
 * damage...), then sections that open and close: damage and level graphs over
 * the last ten minutes, kills and deaths as bars, a donut of who's dealt the
 * damage, and each stickman's level-up boons. Everything is drawn here, so it
 * follows dark mode.
 */
final class DesktopStats {
    static final String[] CLASS_NAMES = {"Weapons", "Waterbender", "Earthbender", "Firebender", "Tech"};
    static final String[] TEAM_NAMES = {"Yellow", "Red", "Blue", "Green"};

    private final Desktop d;
    private final JPanel root = new JPanel(new BorderLayout());
    private final StatsModel model = new StatsModel();
    private final JTable table = new JTable(model);
    private final ArrayList<JComponent> charts = new ArrayList<>();
    private final JPanel boons = new JPanel();
    private final java.util.HashMap<Integer, Boolean> boonOpen = new java.util.HashMap<>();
    private String boonLayout = "";
    private final Timer timer;

    DesktopStats(Desktop d) {
        this.d = d;
        timer = new Timer(500, e -> refresh());
        build();
    }

    JComponent panel() { return root; }

    void setShowing(boolean on) {
        if (on) { refresh(); timer.start(); } else timer.stop();
    }

    void retheme() {
        styleTable();
        refresh();
    }

    private List<Stick> men() { return d.world.men; }

    // ---------- layout ----------
    private void build() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        JLabel title = new JLabel("Live stats");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
        top.add(title);
        JButton reset = new JButton("Reset stats");
        reset.addActionListener(e -> { d.world.resetStats(); refresh(); });
        top.add(reset);
        JButton round = new JButton("Reset round");
        round.setToolTipText("Everyone back on their feet: levels, stats and the screen wiped clean");
        round.addActionListener(e -> { d.world.resetRound(); refresh(); });
        top.add(round);
        root.add(top, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(4, 10, 10, 10));
        table.setFillsViewportHeight(true);
        table.setRowHeight(22);
        table.getTableHeader().setReorderingAllowed(false);
        JScrollPane ts = new JScrollPane(table);
        ts.setPreferredSize(new Dimension(500, 22 * 5 + 28));
        ts.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22 * 5 + 28));
        ts.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(ts);
        body.add(Box.createVerticalStrut(8));

        body.add(section("Damage dealt over time", new LineChart(0), true));
        body.add(section("Damage taken over time", new LineChart(1), false));
        body.add(section("Levels over time", new LineChart(2), false));
        body.add(section("Kills, deaths and enemies killed", new BarChart(), true));
        body.add(section("Who's dealt the damage", new Donut(), false));
        boons.setLayout(new BoxLayout(boons, BoxLayout.Y_AXIS));
        boons.setBorder(BorderFactory.createEmptyBorder(4, 6, 6, 6));
        body.add(section("Level-up boons", boons, true));
        body.add(Box.createVerticalGlue());

        JScrollPane scroll = new JScrollPane(body);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        root.add(scroll, BorderLayout.CENTER);
        styleTable();
    }

    /** A titled block that opens and closes when you click its header. */
    private JPanel section(String name, JComponent content, boolean open) {
        JPanel p = new JPanel(new BorderLayout());
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        JToggleButton head = new JToggleButton((open ? "▾  " : "▸  ") + name, open);
        head.setHorizontalAlignment(JToggleButton.LEFT);
        head.setFocusPainted(false);
        String key = "statsOpen." + name.hashCode();
        boolean was = d.prefs.get(key, open ? 1 : 0) != 0;
        head.setSelected(was);
        head.setText((was ? "▾  " : "▸  ") + name);
        content.setVisible(was);
        head.addActionListener(e -> {
            boolean on = head.isSelected();
            head.setText((on ? "▾  " : "▸  ") + name);
            content.setVisible(on);
            d.prefs.put(key, on ? 1 : 0);
            p.revalidate();
        });
        p.add(head, BorderLayout.NORTH);
        p.add(content, BorderLayout.CENTER);
        p.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        if (content != boons) charts.add(content);
        return p;
    }

    private void styleTable() {
        int[] widths = {118, 58, 150, 34, 40, 48, 38, 58, 48, 48};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        if (Desktop.dark) {
            table.setBackground(new Color(30, 32, 38));
            table.setForeground(new Color(228, 230, 235));
        } else {
            table.setBackground(Color.WHITE);
            table.setForeground(Color.BLACK);
        }
        boons.setBackground(panelBg());
    }

    private void refresh() {
        model.fireTableDataChanged();
        refreshBoons();
        for (JComponent c : charts) c.repaint();
    }

    /**
     * Each stickman's boons as a bullet list under his own header, which opens
     * and closes. Rebuilt only when what's shown changes.
     */
    private void refreshBoons() {
        StringBuilder key = new StringBuilder(Desktop.dark ? "d" : "l");
        for (Stick s : men()) {
            key.append('|').append(s.slot).append(':').append(s.level).append(boonOpen.getOrDefault(s.slot, true));
            for (Map.Entry<String, Integer> e : s.boons.entrySet()) key.append(e.getKey()).append(e.getValue());
        }
        if (key.toString().equals(boonLayout)) return;
        boonLayout = key.toString();
        boons.removeAll();
        String fgHex = String.format("#%06x", fg().getRGB() & 0xFFFFFF), mutedHex = String.format("#%06x", muted().getRGB() & 0xFFFFFF);
        for (Stick s : men()) {
            final int slot = s.slot;
            boolean open = boonOpen.getOrDefault(slot, true);
            int total = 0;
            for (int n : s.boons.values()) total += n;
            JToggleButton head = new JToggleButton((open ? "▾  " : "▸  ") + name(s) + "  ·  level " + s.level
                    + "  ·  " + total + (total == 1 ? " boon" : " boons"), open);
            head.setHorizontalAlignment(JToggleButton.LEFT);
            head.setFocusPainted(false);
            head.setForeground(colorOf(s, men()));
            head.setAlignmentX(Component.LEFT_ALIGNMENT);
            head.setMaximumSize(new Dimension(Integer.MAX_VALUE, head.getPreferredSize().height));
            head.addActionListener(e -> { boonOpen.put(slot, head.isSelected()); boonLayout = ""; refreshBoons(); });
            boons.add(head);
            if (open) {
                StringBuilder h = new StringBuilder("<html><div style='color:" + fgHex + ";padding:2px 0 6px 0'>");
                if (s.boons.isEmpty()) {
                    h.append("<span style='color:").append(mutedHex).append("'>")
                            .append(d.world.levelsOn ? "No level ups yet." : "Level ups are off (Settings > World).").append("</span>");
                } else {
                    h.append("<ul style='margin-left:18px;margin-top:2px;margin-bottom:0'>");
                    for (Map.Entry<String, Integer> e : s.boons.entrySet()) {
                        h.append("<li>").append(e.getKey());
                        if (e.getValue() > 1) h.append(" <b>×").append(e.getValue()).append("</b>");
                        h.append("</li>");
                    }
                    h.append("</ul>");
                }
                h.append("</div></html>");
                JLabel list = new JLabel(h.toString());
                list.setAlignmentX(Component.LEFT_ALIGNMENT);
                list.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
                boons.add(list);
            }
            boons.add(Box.createVerticalStrut(4));
        }
        boons.revalidate();
        boons.repaint();
    }

    // ---------- shared bits ----------
    static String name(Stick s) { return "Stickman " + (s.slot + 1); }

    static String fightsWith(Stick s) {
        if (s.cls != Stick.CLASS_NONE) return CLASS_NAMES[s.cls];
        String m = s.melee == Stick.MELEE_STAFF ? "Staff" : s.melee == Stick.MELEE_FISTS ? "Fists"
                : s.melee == Stick.MELEE_KICKS ? "Fists & kicks" : s.melee == Stick.MELEE_NONE ? "Dummy" : "Sword";
        String r;
        switch (s.ranged) {
            case Stick.RANGED_BOW: r = "bow"; break;
            case Stick.RANGED_SHURIKEN: r = "shuriken"; break;
            case Stick.RANGED_BOMBSTAR: r = "exploding shuriken"; break;
            case Stick.RANGED_FLAME: r = "flames"; break;
            case Stick.RANGED_GUN: r = "machine gun"; break;
            default: r = null;
        }
        if (r == null) return m;
        return s.melee == Stick.MELEE_NONE ? "No melee + " + r : m + " + " + r;
    }

    /** Each stickman's line colour: his team's colour, darkened a little for a second teammate. */
    static Color colorOf(Stick s, List<Stick> men) {
        int dup = 0;
        for (Stick o : men) { if (o == s) break; if (o.team == s.team) dup++; }
        Color c = new Color(Stick.TEAM_HEAD[s.team]);
        for (int i = 0; i < dup; i++) c = c.darker();
        return c;
    }

    static Color fg() { return Desktop.dark ? new Color(228, 230, 235) : new Color(30, 30, 34); }
    static Color muted() { return Desktop.dark ? new Color(138, 147, 163) : new Color(110, 115, 125); }
    static Color grid() { return Desktop.dark ? new Color(52, 56, 64) : new Color(222, 224, 230); }
    static Color panelBg() { return Desktop.dark ? new Color(30, 32, 38) : new Color(250, 250, 252); }

    static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g2;
    }

    static String compact(float v) {
        if (v >= 10000) return Math.round(v / 1000) + "k";
        if (v >= 1000) return String.format("%.1fk", v / 1000);
        return String.valueOf(Math.round(v));
    }

    // ---------- the table ----------
    final class StatsModel extends AbstractTableModel {
        final String[] cols = {"Stickman", "Team", "Fights with", "Lvl", "Kills", "Deaths", "K/D", "Enemies", "Dealt", "Taken"};

        @Override public int getRowCount() { return men().size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }

        @Override
        public Object getValueAt(int r, int c) {
            if (r >= men().size()) return "";
            Stick s = men().get(r);
            switch (c) {
                case 0: return name(s) + (s.controlled ? " (you)" : "") + (s.dead ? " ✝" : "");
                case 1: return TEAM_NAMES[s.team];
                case 2: return fightsWith(s);
                case 3: return s.level;
                case 4: return s.kills;
                case 5: return s.deaths;
                case 6: return s.deaths == 0 ? (s.kills == 0 ? "–" : s.kills + ".0") : String.format("%.1f", s.kills / (float) s.deaths);
                case 7: return s.monstersKilled;
                case 8: return compact(s.dmgDealt);
                default: return compact(s.dmgTaken);
            }
        }
    }

    // ---------- charts ----------
    /** Cumulative damage dealt or taken, or level, for each stickman, over the last ten minutes. */
    final class LineChart extends JComponent {
        final int kind;   // 0 dealt, 1 taken, 2 level

        LineChart(int kind) {
            this.kind = kind;
            setPreferredSize(new Dimension(500, 190));
        }

        float[] series(Stick s) { return kind == 0 ? s.histDealt : kind == 1 ? s.histTaken : s.histLevel; }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int W = getWidth(), H = getHeight();
            g.setColor(panelBg());
            g.fillRoundRect(0, 0, W - 1, H - 1, 12, 12);
            List<Stick> men = men();
            int n = 0;
            float max = kind == 2 ? 2 : 10;
            for (Stick s : men) {
                int k = Math.min(s.histN, Stick.HIST);
                n = Math.max(n, k);
                float[] a = series(s);
                for (int i = 0; i < k; i++) max = Math.max(max, a[i]);
            }
            int L = 44, R = 12, T = 14, B = 26;
            int pw = W - L - R, ph = H - T - B;
            g.setFont(g.getFont().deriveFont(11f));
            FontMetrics fm = g.getFontMetrics();
            // grid and axis labels
            for (int i = 0; i <= 4; i++) {
                int y = T + ph - ph * i / 4;
                g.setColor(grid());
                g.drawLine(L, y, L + pw, y);
                g.setColor(muted());
                String lab = kind == 2 ? String.valueOf(Math.round(max * i / 4)) : compact(max * i / 4);
                g.drawString(lab, L - 6 - fm.stringWidth(lab), y + 4);
            }
            g.setColor(muted());
            String span = n < 2 ? "waiting for data..." : n >= 60 ? (n / 60) + " min " + (n % 60) + " s" : n + " s";
            g.drawString(n < 2 ? span : "last " + span, L, H - 8);
            String now = "now";
            g.drawString(now, L + pw - fm.stringWidth(now), H - 8);
            if (n < 2) { g.dispose(); return; }
            Stroke thick = new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
            for (Stick s : men) {
                int k = Math.min(s.histN, Stick.HIST);
                if (k < 2) continue;
                float[] a = series(s);
                int start = s.histN - k;
                Color c = colorOf(s, men);
                // soft fill under the line
                int[] xs = new int[k + 2], ys = new int[k + 2];
                for (int i = 0; i < k; i++) {
                    float v = a[(start + i) % Stick.HIST];
                    xs[i] = L + pw - (k - 1 - i) * pw / Math.max(1, n - 1);
                    ys[i] = T + ph - Math.round(ph * v / max);
                }
                xs[k] = xs[k - 1]; ys[k] = T + ph;
                xs[k + 1] = xs[0]; ys[k + 1] = T + ph;
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 28));
                g.fillPolygon(xs, ys, k + 2);
                g.setColor(c);
                g.setStroke(thick);
                if (kind == 2) {          // levels step up
                    for (int i = 1; i < k; i++) {
                        g.drawLine(xs[i - 1], ys[i - 1], xs[i], ys[i - 1]);
                        g.drawLine(xs[i], ys[i - 1], xs[i], ys[i]);
                    }
                } else g.drawPolyline(xs, ys, k);
                g.fillOval(xs[k - 1] - 3, ys[k - 1] - 3, 6, 6);
            }
            legend(g, men, L + 6, T + 4);
            g.dispose();
        }
    }

    static void legend(Graphics2D g, List<Stick> men, int x, int y) {
        FontMetrics fm = g.getFontMetrics();
        for (Stick s : men) {
            g.setColor(colorOf(s, men));
            g.fillRoundRect(x, y + 2, 10, 10, 4, 4);
            g.setColor(fg());
            String t = name(s);
            g.drawString(t, x + 14, y + 11);
            x += 24 + fm.stringWidth(t);
        }
    }

    /** Kills, deaths and enemies killed, side by side for each stickman. */
    final class BarChart extends JComponent {
        final Color[] metric = {new Color(0x4CAF7A), new Color(0xE0605A), new Color(0x5B9BE6)};
        final String[] names = {"Kills", "Deaths", "Enemies killed"};

        BarChart() { setPreferredSize(new Dimension(500, 190)); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int W = getWidth(), H = getHeight();
            g.setColor(panelBg());
            g.fillRoundRect(0, 0, W - 1, H - 1, 12, 12);
            List<Stick> men = men();
            int max = 4;
            for (Stick s : men) max = Math.max(max, Math.max(s.kills, Math.max(s.deaths, s.monstersKilled)));
            int L = 34, R = 12, T = 26, B = 24;
            int pw = W - L - R, ph = H - T - B;
            g.setFont(g.getFont().deriveFont(11f));
            FontMetrics fm = g.getFontMetrics();
            for (int i = 0; i <= 4; i++) {
                int y = T + ph - ph * i / 4;
                g.setColor(grid());
                g.drawLine(L, y, L + pw, y);
                g.setColor(muted());
                String lab = String.valueOf(Math.round(max * i / 4f));
                g.drawString(lab, L - 6 - fm.stringWidth(lab), y + 4);
            }
            int groups = Math.max(1, men.size());
            int gw = pw / groups;
            int bw = Math.max(4, Math.min(26, (gw - 16) / 3));
            for (int gi = 0; gi < men.size(); gi++) {
                Stick s = men.get(gi);
                int[] v = {s.kills, s.deaths, s.monstersKilled};
                int gx = L + gi * gw + (gw - bw * 3 - 4) / 2;
                for (int m = 0; m < 3; m++) {
                    int h = Math.round(ph * v[m] / (float) max);
                    int x = gx + m * (bw + 2);
                    g.setColor(metric[m]);
                    g.fillRoundRect(x, T + ph - h, bw, Math.max(1, h), 5, 5);
                    if (v[m] > 0) {
                        g.setColor(fg());
                        String t = String.valueOf(v[m]);
                        g.drawString(t, x + (bw - fm.stringWidth(t)) / 2, T + ph - h - 3);
                    }
                }
                g.setColor(colorOf(s, men));
                String nm = name(s);
                g.drawString(nm, L + gi * gw + (gw - fm.stringWidth(nm)) / 2, H - 8);
            }
            int x = L + 4;
            for (int m = 0; m < 3; m++) {
                g.setColor(metric[m]);
                g.fillRoundRect(x, 8, 10, 10, 4, 4);
                g.setColor(fg());
                g.drawString(names[m], x + 14, 17);
                x += 26 + fm.stringWidth(names[m]);
            }
            g.dispose();
        }
    }

    /** Each stickman's share of all the damage dealt. */
    final class Donut extends JComponent {
        Donut() { setPreferredSize(new Dimension(500, 200)); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int W = getWidth(), H = getHeight();
            g.setColor(panelBg());
            g.fillRoundRect(0, 0, W - 1, H - 1, 12, 12);
            List<Stick> men = men();
            float total = 0;
            for (Stick s : men) total += s.dmgDealt;
            int size = Math.min(H - 24, 170), cx = 20 + size / 2, cy = H / 2;
            g.setFont(g.getFont().deriveFont(11f));
            if (total <= 0) {
                g.setColor(grid());
                g.setStroke(new BasicStroke(22));
                g.drawOval(cx - size / 2 + 11, cy - size / 2 + 11, size - 22, size - 22);
                g.setColor(muted());
                g.drawString("No damage dealt yet", cx + size / 2 + 20, cy);
                g.dispose();
                return;
            }
            double a = 90;
            for (Stick s : men) {
                double sweep = 360 * s.dmgDealt / total;
                g.setColor(colorOf(s, men));
                g.fill(new Arc2D.Double(cx - size / 2.0, cy - size / 2.0, size, size, a, -sweep, Arc2D.PIE));
                a -= sweep;
            }
            g.setColor(panelBg());
            int hole = size * 56 / 100;
            g.fillOval(cx - hole / 2, cy - hole / 2, hole, hole);
            g.setColor(fg());
            g.setFont(g.getFont().deriveFont(Font.BOLD, 15f));
            String t = compact(total);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(t, cx - fm.stringWidth(t) / 2, cy + 2);
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 10f));
            fm = g.getFontMetrics();
            g.setColor(muted());
            g.drawString("damage", cx - fm.stringWidth("damage") / 2, cy + 15);
            // legend with percentages
            g.setFont(g.getFont().deriveFont(12f));
            int y = cy - men.size() * 11 + 8;
            for (Stick s : men) {
                g.setColor(colorOf(s, men));
                g.fillRoundRect(cx + size / 2 + 24, y - 10, 12, 12, 4, 4);
                g.setColor(fg());
                g.drawString(String.format("%s  %d%%  (%s)", name(s), Math.round(100 * s.dmgDealt / total), compact(s.dmgDealt)),
                        cx + size / 2 + 42, y);
                y += 22;
            }
            g.dispose();
        }
    }
}
