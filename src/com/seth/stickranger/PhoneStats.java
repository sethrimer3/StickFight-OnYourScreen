package com.seth.stickranger;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The phone's Stats tab: a card per stickman (level, kills, deaths, K/D,
 * enemies, damage), then sections that open and close: damage dealt, damage
 * taken and level over the last ten minutes, kills/deaths/enemies bars, a
 * donut of who's dealt the damage, and each stickman's level-up boons as a
 * list under his own dropdown. Live while the stickmen are out.
 */
final class PhoneStats {
    static final String[] TEAM_NAMES = {"Yellow", "Red", "Blue", "Green"};
    static final String[] CLASS_NAMES = {"Weapons", "Waterbender", "Earthbender", "Firebender", "Tech"};

    private final MainActivity a;
    final LinearLayout root;
    private final TextView status;
    private final LinearLayout cards, boons;
    private final ArrayList<View> charts = new ArrayList<>();
    private final HashMap<Integer, Boolean> boonOpen = new HashMap<>();
    private String layoutKey = "", boonKey = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tickRefresh;
    private boolean showing;

    PhoneStats(MainActivity a) {
        this.a = a;
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(a.px(16), a.px(8), a.px(16), a.px(28));

        LinearLayout head = a.card(null);
        TextView title = a.text("Live stats", 22, MainActivity.TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title);
        status = a.text("", 14, MainActivity.MUTED);
        status.setPadding(0, a.px(2), 0, a.px(10));
        head.addView(status);
        LinearLayout btns = a.row();
        TextView resetStats = a.button("Reset stats", false);
        resetStats.setOnClickListener(v -> { World w = world(); if (w != null) w.resetStats(); refresh(); });
        TextView resetRound = a.button("Reset round", false);
        resetRound.setOnClickListener(v -> { World w = world(); if (w != null) w.resetRound(); refresh(); });
        btns.addView(resetStats, a.weighted(a.px(8)));
        btns.addView(resetRound, a.weighted(0));
        head.addView(btns);
        root.addView(head);

        cards = new LinearLayout(a);
        cards.setOrientation(LinearLayout.VERTICAL);
        root.addView(cards);

        section("Damage dealt over time", new LineChart(a, this, 0), true);
        section("Damage taken over time", new LineChart(a, this, 1), false);
        section("Levels over time", new LineChart(a, this, 2), false);
        section("Kills, deaths and enemies killed", new Bars(a, this), true);
        section("Who's dealt the damage", new Donut(a, this), false);
        boons = new LinearLayout(a);
        boons.setOrientation(LinearLayout.VERTICAL);
        section("Level-up boons", boons, true);
    }

    /** The running game, if the stickmen are out (it lives in the overlay service, on this same thread). */
    static World world() {
        StickService s = StickService.running;
        return s == null ? null : s.world();
    }

    static List<Stick> men() {
        World w = world();
        return w == null ? new ArrayList<Stick>() : w.men;
    }

    void setShowing(boolean on) {
        showing = on;
        handler.removeCallbacks(tick);
        if (on) tickRefresh();
    }

    private void tickRefresh() {
        refresh();
        if (showing) handler.postDelayed(tick, 500);
    }

    /** A titled block that opens and closes when you tap its header. */
    private void section(String name, View content, boolean open) {
        LinearLayout c = a.card(null);
        final TextView head = a.text((open ? "▾  " : "▸  ") + name, 16, MainActivity.TEXT);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setPadding(0, a.px(2), 0, a.px(6));
        c.addView(head);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                content instanceof LinearLayout ? LinearLayout.LayoutParams.WRAP_CONTENT : a.px(190));
        c.addView(content, lp);
        content.setVisibility(open ? View.VISIBLE : View.GONE);
        head.setOnClickListener(v -> {
            boolean now = content.getVisibility() != View.VISIBLE;
            content.setVisibility(now ? View.VISIBLE : View.GONE);
            head.setText((now ? "▾  " : "▸  ") + name);
        });
        if (!(content instanceof LinearLayout)) charts.add(content);
        root.addView(c);
    }

    void refresh() {
        World w = world();
        List<Stick> men = men();
        status.setText(w == null ? "Start the stickmen (Settings tab) to see live stats."
                : men.size() + (men.size() == 1 ? " stickman out" : " stickmen out")
                + (w.levelsOn ? " · level ups on" : " · level ups off"));
        // the cards: rebuilt only when who's out changes, text updated every time
        StringBuilder key = new StringBuilder();
        for (Stick s : men) key.append(s.slot).append(',');
        if (!key.toString().equals(layoutKey)) {
            layoutKey = key.toString();
            cards.removeAllViews();
            for (Stick s : men) {
                LinearLayout c = a.card(null);
                TextView name = a.text("", 17, MainActivity.TEXT);
                name.setTypeface(Typeface.DEFAULT_BOLD);
                TextView line = a.text("", 14, MainActivity.MUTED);
                line.setPadding(0, a.px(4), 0, 0);
                c.addView(name);
                c.addView(line);
                c.setTag(new TextView[]{name, line});
                cards.addView(c);
            }
        }
        for (int i = 0; i < men.size() && i < cards.getChildCount(); i++) {
            Stick s = men.get(i);
            TextView[] tv = (TextView[]) cards.getChildAt(i).getTag();
            tv[0].setText("Stickman " + (s.slot + 1) + (s.dead ? " ✝" : ""));
            tv[0].setTextColor(Stick.TEAM_HEAD[s.team]);
            String kd = s.deaths == 0 ? (s.kills == 0 ? "–" : s.kills + ".0") : String.format("%.1f", s.kills / (float) s.deaths);
            tv[1].setText(TEAM_NAMES[s.team] + " · " + fightsWith(s) + "\n"
                    + "Level " + s.level + " · Kills " + s.kills + " · Deaths " + s.deaths + " · K/D " + kd + "\n"
                    + "Enemies " + s.monstersKilled + " · Dealt " + compact(s.dmgDealt) + " · Taken " + compact(s.dmgTaken));
        }
        refreshBoons(men, w);
        for (View v : charts) v.invalidate();
    }

    /** Each stickman's boons as a bullet list under his own dropdown. */
    private void refreshBoons(List<Stick> men, World w) {
        StringBuilder key = new StringBuilder();
        for (Stick s : men) {
            Boolean o = boonOpen.get(s.slot);
            key.append(s.slot).append(':').append(s.level).append(o == null || o).append('|');
            for (Map.Entry<String, Integer> e : s.boons.entrySet()) key.append(e.getKey()).append(e.getValue());
        }
        if (key.toString().equals(boonKey)) return;
        boonKey = key.toString();
        boons.removeAllViews();
        if (men.isEmpty()) {
            boons.addView(a.text("No stickmen out.", 14, MainActivity.MUTED));
            return;
        }
        for (Stick s : men) {
            final int slot = s.slot;
            Boolean o = boonOpen.get(slot);
            boolean open = o == null || o;
            int total = 0;
            for (int n : s.boons.values()) total += n;
            TextView head = a.text((open ? "▾  " : "▸  ") + "Stickman " + (slot + 1) + "  ·  level " + s.level
                    + "  ·  " + total + (total == 1 ? " boon" : " boons"), 15, Stick.TEAM_HEAD[s.team]);
            head.setTypeface(Typeface.DEFAULT_BOLD);
            head.setPadding(0, a.px(8), 0, a.px(4));
            head.setOnClickListener(v -> { boonOpen.put(slot, !open); boonKey = ""; refresh(); });
            boons.addView(head);
            if (!open) continue;
            StringBuilder b = new StringBuilder();
            if (s.boons.isEmpty()) b.append(w != null && w.levelsOn ? "No level ups yet." : "Level ups are off (Settings).");
            else for (Map.Entry<String, Integer> e : s.boons.entrySet()) {
                if (b.length() > 0) b.append('\n');
                b.append("•  ").append(e.getKey());
                if (e.getValue() > 1) b.append("  ×").append(e.getValue());
            }
            TextView list = a.text(b.toString(), 14, s.boons.isEmpty() ? MainActivity.MUTED : MainActivity.TEXT);
            list.setPadding(a.px(16), 0, 0, a.px(4));
            boons.addView(list);
        }
    }

    // ---------- shared bits ----------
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

    /** Line colour: the team's colour, darker for a second teammate. */
    static int colorOf(Stick s, List<Stick> men) {
        int dup = 0;
        for (Stick o : men) { if (o == s) break; if (o.team == s.team) dup++; }
        int c = Stick.TEAM_HEAD[s.team];
        for (int i = 0; i < dup; i++) {
            int r = ((c >> 16) & 255) * 7 / 10, g = ((c >> 8) & 255) * 7 / 10, b = (c & 255) * 7 / 10;
            c = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return c;
    }

    static String compact(float v) {
        if (v >= 10000) return Math.round(v / 1000) + "k";
        if (v >= 1000) return String.format("%.1fk", v / 1000);
        return String.valueOf(Math.round(v));
    }

    static final int GRID = 0xFF2C313A, PANEL = 0xFF14171C;

    // ---------- charts (static nested Views: build-tools 34's d8 can't take inner ones) ----------
    static final class LineChart extends View {
        private final PhoneStats owner;
        private final int kind;   // 0 dealt, 1 taken, 2 level
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();

        LineChart(Context c, PhoneStats owner, int kind) {
            super(c);
            this.owner = owner;
            this.kind = kind;
        }

        float[] series(Stick s) { return kind == 0 ? s.histDealt : kind == 1 ? s.histTaken : s.histLevel; }

        @Override
        protected void onDraw(Canvas cv) {
            float W = getWidth(), H = getHeight(), dp = owner.a.dp();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PANEL);
            rect.set(0, 0, W, H);
            cv.drawRoundRect(rect, 10 * dp, 10 * dp, paint);
            List<Stick> men = men();
            int n = 0;
            float max = kind == 2 ? 2 : 10;
            for (Stick s : men) {
                int k = Math.min(s.histN, Stick.HIST);
                n = Math.max(n, k);
                float[] a = series(s);
                for (int i = 0; i < k; i++) max = Math.max(max, a[i]);
            }
            float L = 36 * dp, R = 10 * dp, T = 26 * dp, B = 22 * dp, pw = W - L - R, ph = H - T - B;
            paint.setTextSize(11 * dp);
            for (int i = 0; i <= 4; i++) {
                float y = T + ph - ph * i / 4;
                paint.setColor(GRID);
                paint.setStrokeWidth(1);
                cv.drawLine(L, y, L + pw, y, paint);
                paint.setColor(MainActivity.MUTED);
                String lab = kind == 2 ? String.valueOf(Math.round(max * i / 4)) : compact(max * i / 4);
                cv.drawText(lab, L - 6 * dp - paint.measureText(lab), y + 4 * dp, paint);
            }
            String span = n < 2 ? "waiting for data..." : "last " + (n >= 60 ? (n / 60) + " min " + (n % 60) + " s" : n + " s");
            cv.drawText(span, L, H - 6 * dp, paint);
            cv.drawText("now", L + pw - paint.measureText("now"), H - 6 * dp, paint);
            // legend
            float lx = L;
            for (Stick s : men) {
                paint.setColor(colorOf(s, men));
                cv.drawCircle(lx + 4 * dp, 12 * dp, 4 * dp, paint);
                String t = "S" + (s.slot + 1);
                paint.setColor(MainActivity.TEXT);
                cv.drawText(t, lx + 11 * dp, 16 * dp, paint);
                lx += 16 * dp + paint.measureText(t);
            }
            if (n < 2) return;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f * dp);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (Stick s : men) {
                int k = Math.min(s.histN, Stick.HIST);
                if (k < 2) continue;
                float[] a = series(s);
                int start = s.histN - k;
                path.reset();
                for (int i = 0; i < k; i++) {
                    float v = a[(start + i) % Stick.HIST];
                    float x = L + pw - (k - 1 - i) * pw / Math.max(1, n - 1), y = T + ph - ph * v / max;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                paint.setColor(colorOf(s, men));
                cv.drawPath(path, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }
    }

    static final class Bars extends View {
        private final PhoneStats owner;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        static final int[] METRIC = {0xFF4CAF7A, 0xFFE0605A, 0xFF5B9BE6};
        static final String[] NAMES = {"Kills", "Deaths", "Enemies"};

        Bars(Context c, PhoneStats owner) {
            super(c);
            this.owner = owner;
        }

        @Override
        protected void onDraw(Canvas cv) {
            float W = getWidth(), H = getHeight(), dp = owner.a.dp();
            paint.setColor(PANEL);
            rect.set(0, 0, W, H);
            cv.drawRoundRect(rect, 10 * dp, 10 * dp, paint);
            List<Stick> men = men();
            int max = 4;
            for (Stick s : men) max = Math.max(max, Math.max(s.kills, Math.max(s.deaths, s.monstersKilled)));
            float L = 28 * dp, R = 10 * dp, T = 28 * dp, B = 22 * dp, pw = W - L - R, ph = H - T - B;
            paint.setTextSize(11 * dp);
            for (int i = 0; i <= 4; i++) {
                float y = T + ph - ph * i / 4;
                paint.setColor(GRID);
                cv.drawLine(L, y, L + pw, y, paint);
                paint.setColor(MainActivity.MUTED);
                String lab = String.valueOf(Math.round(max * i / 4f));
                cv.drawText(lab, L - 6 * dp - paint.measureText(lab), y + 4 * dp, paint);
            }
            float lx = L;
            for (int m = 0; m < 3; m++) {
                paint.setColor(METRIC[m]);
                rect.set(lx, 6 * dp, lx + 10 * dp, 16 * dp);
                cv.drawRoundRect(rect, 3 * dp, 3 * dp, paint);
                paint.setColor(MainActivity.TEXT);
                cv.drawText(NAMES[m], lx + 14 * dp, 15 * dp, paint);
                lx += 24 * dp + paint.measureText(NAMES[m]);
            }
            int groups = Math.max(1, men.size());
            float gw = pw / groups, bw = Math.max(4 * dp, Math.min(24 * dp, (gw - 14 * dp) / 3));
            for (int gi = 0; gi < men.size(); gi++) {
                Stick s = men.get(gi);
                int[] v = {s.kills, s.deaths, s.monstersKilled};
                float gx = L + gi * gw + (gw - bw * 3 - 4 * dp) / 2;
                for (int m = 0; m < 3; m++) {
                    float h = ph * v[m] / (float) max, x = gx + m * (bw + 2 * dp);
                    paint.setColor(METRIC[m]);
                    rect.set(x, T + ph - Math.max(1, h), x + bw, T + ph);
                    cv.drawRoundRect(rect, 3 * dp, 3 * dp, paint);
                    if (v[m] > 0) {
                        paint.setColor(MainActivity.TEXT);
                        String t = String.valueOf(v[m]);
                        cv.drawText(t, x + (bw - paint.measureText(t)) / 2, T + ph - h - 3 * dp, paint);
                    }
                }
                paint.setColor(colorOf(s, men));
                String nm = "Stickman " + (s.slot + 1);
                cv.drawText(nm, L + gi * gw + (gw - paint.measureText(nm)) / 2, H - 6 * dp, paint);
            }
        }
    }

    static final class Donut extends View {
        private final PhoneStats owner;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        Donut(Context c, PhoneStats owner) {
            super(c);
            this.owner = owner;
        }

        @Override
        protected void onDraw(Canvas cv) {
            float W = getWidth(), H = getHeight(), dp = owner.a.dp();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PANEL);
            rect.set(0, 0, W, H);
            cv.drawRoundRect(rect, 10 * dp, 10 * dp, paint);
            List<Stick> men = men();
            float total = 0;
            for (Stick s : men) total += s.dmgDealt;
            float size = Math.min(H - 24 * dp, 160 * dp), cx = 14 * dp + size / 2, cy = H / 2;
            paint.setTextSize(12 * dp);
            if (total <= 0) {
                paint.setColor(GRID);
                cv.drawCircle(cx, cy, size / 2, paint);
                paint.setColor(PANEL);
                cv.drawCircle(cx, cy, size * 0.28f, paint);
                paint.setColor(MainActivity.MUTED);
                cv.drawText("No damage dealt yet", cx + size / 2 + 16 * dp, cy, paint);
                return;
            }
            float start = -90;
            rect.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);
            for (Stick s : men) {
                float sweep = 360 * s.dmgDealt / total;
                paint.setColor(colorOf(s, men));
                cv.drawArc(rect, start, sweep, true, paint);
                start += sweep;
            }
            paint.setColor(PANEL);
            cv.drawCircle(cx, cy, size * 0.28f, paint);
            paint.setColor(MainActivity.TEXT);
            paint.setTextSize(15 * dp);
            paint.setFakeBoldText(true);
            String t = compact(total);
            cv.drawText(t, cx - paint.measureText(t) / 2, cy + 5 * dp, paint);
            paint.setFakeBoldText(false);
            paint.setTextSize(12 * dp);
            float y = cy - men.size() * 11 * dp + 8 * dp;
            for (Stick s : men) {
                paint.setColor(colorOf(s, men));
                cv.drawCircle(cx + size / 2 + 22 * dp, y - 4 * dp, 5 * dp, paint);
                paint.setColor(MainActivity.TEXT);
                cv.drawText("S" + (s.slot + 1) + "  " + Math.round(100 * s.dmgDealt / total) + "%  (" + compact(s.dmgDealt) + ")",
                        cx + size / 2 + 32 * dp, y, paint);
                y += 22 * dp;
            }
        }
    }
}
