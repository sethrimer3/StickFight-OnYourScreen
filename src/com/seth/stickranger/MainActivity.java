package com.seth.stickranger;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Settings screen: dark, card-based, everything applies live while they're out. */
public class MainActivity extends Activity {
    // palette
    static final int BG = 0xFF111317, CARD = 0xFF1A1D23, CHIP = 0xFF262A32, LINE = 0xFF2C313A;
    static final int TEXT = 0xFFE7E9EE, MUTED = 0xFF8A93A3, ACCENT = 0xFFF6E7A8, ACCENT_TEXT = 0xFF1A1600;

    static final String[] TEAM_NAMES = {"Yellow", "Red", "Blue", "Green"};
    static final String[] CLASS_NAMES = {"Weapons", "Waterbender", "Earthbender", "Firebender", "Tech"};
    static final int[] CLASS_COLORS = {0xFFF6E7A8, 0xFF7CC4F2, 0xFFC9A574, 0xFFF08A34, 0xFF8FF8FF};
    static final String[] MELEE_NAMES = {"Random", "Sword", "Staff", "Fists", "Fists & kicks", "None (training dummy)"};
    static final int[] MELEE_IDS = {-1, Stick.MELEE_SWORD, Stick.MELEE_STAFF, Stick.MELEE_FISTS, Stick.MELEE_KICKS, Stick.MELEE_NONE};
    static final String[] RANGED_NAMES = {"Random", "Bow", "Shuriken", "Exploding shuriken", "Flames", "Machine gun", "None"};
    static final int[] RANGED_IDS = {-1, Stick.RANGED_BOW, Stick.RANGED_SHURIKEN, Stick.RANGED_BOMBSTAR, Stick.RANGED_FLAME, Stick.RANGED_GUN,
            Stick.RANGED_NONE};

    private boolean wantStart = false;
    private float dp;
    private SharedPreferences prefs;
    private final ArrayList<View> slotViews = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences(StickService.PREFS, MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        // ---- header above the tabs (like the desktop's buttons above its tabs) ----
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(px(16), px(20), px(16), px(4));
        TextView title = text("Stick Ranger", 24, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title);
        TextView sub = text("Pixel stickmen that live on the edges of your screen.", 13, MUTED);
        sub.setPadding(0, px(2), 0, px(12));
        header.addView(sub);
        LinearLayout actions = row();
        TextView start = button("Start", true);
        start.setOnClickListener(v -> startStickmen());
        TextView stop = button("Stop", false);
        stop.setOnClickListener(v -> stopService(new Intent(this, StickService.class)));
        TextView reset = button("Reset round", false);
        reset.setOnClickListener(v -> sendAction(StickService.ACTION_RESET));
        actions.addView(start, weighted(px(8)));
        actions.addView(stop, weighted(px(8)));
        actions.addView(reset, weighted(0));
        header.addView(actions);

        // ================= Screen =================
        LinearLayout screenPage = page();
        // ---- sides of the screen ----
        LinearLayout sides = card("Sides of the screen");
        sides.addView(text("Stickmen walk, stand and fight on the sides that are ticked.", 14, MUTED));
        LinearLayout sideRow = row();
        String[] sideNames = {"Bottom", "Right", "Top", "Left"};
        final android.widget.CheckBox[] sideBoxes = new android.widget.CheckBox[4];
        for (int e = 0; e < 4; e++) {
            final int edge = e;
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setText(sideNames[e]);
            cb.setTextColor(TEXT);
            cb.setChecked(prefs.getInt(StickService.KEY_EDGE + e, 1) != 0);
            cb.setOnCheckedChangeListener((box, on) -> {
                int count = 0;
                for (android.widget.CheckBox x : sideBoxes) if (x.isChecked()) count++;
                if (count == 0) { box.setChecked(true); return; }    // there's always somewhere to stand
                prefs.edit().putInt(StickService.KEY_EDGE + edge, on ? 1 : 0).apply();
            });
            sideBoxes[e] = cb;
            sideRow.addView(cb);
        }
        sides.addView(sideRow);
        chipRow(sides, "Stay on the side I put them on", new String[]{"Off", "On"}, null, prefs.getInt(StickService.KEY_STAYPUT, 1),
                i -> prefs.edit().putInt(StickService.KEY_STAYPUT, i).apply());
        screenPage.addView(sides);

        // ---- terrain ----
        LinearLayout terrain = card("Terrain");
        terrain.addView(text("Hills from the sides, drifting islands, grass, flowers, trees and icicles, and now and then "
                + "a waterfall (hit its spring to stop it). Fire burns, ice melts, blasts break it apart. Steel never breaks. "
                + "Touch dirt, sand or rock to pick up a clump, drag it about and let go to throw it.", 14, MUTED));
        android.widget.RadioGroup levels = new android.widget.RadioGroup(this);
        String[] names = Level.names();
        for (int i=0;i<names.length;i++) {
            android.widget.RadioButton option = new android.widget.RadioButton(this);
            option.setId(android.view.View.generateViewId());
            option.setText(names[i]);
            option.setTextColor(TEXT);
            if (i>=Level.FIRST) {
                LevelIcon icon = new LevelIcon(getResources(),i-Level.FIRST);
                icon.setBounds(0,0,px(98),px(56));
                option.setCompoundDrawables(icon,null,null,null);
                option.setCompoundDrawablePadding(px(8));
            }
            levels.addView(option);
            if (i==prefs.getInt(StickService.KEY_TERRAIN,Terrain.SOME)) option.setChecked(true);
        }
        levels.setOnCheckedChangeListener((group,id) -> prefs.edit().putInt(StickService.KEY_TERRAIN,
                group.indexOfChild(group.findViewById(id))).apply());
        terrain.addView(levels);
        android.widget.EditText seed = new android.widget.EditText(this);
        seed.setHint("Seed shown at bottom left");
        seed.setTextColor(TEXT);
        seed.setHintTextColor(MUTED);
        seed.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        seed.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
        terrain.addView(seed);
        TextView replay = button("Replay seed",false);
        replay.setOnClickListener(v -> {
            World game = PhoneStats.world();
            if (game == null || game.map == null || seed.length()==0) {
                seed.setError("Start a named level and enter its seed");
            } else game.replay(Integer.parseInt(seed.getText().toString()));
        });
        terrain.addView(replay);
        chipRow(terrain, "Indestructible", new String[]{"Off", "On"}, null, prefs.getInt(StickService.KEY_TOUGH, 0),
                i -> prefs.edit().putInt(StickService.KEY_TOUGH, i).apply());
        slider(terrain, "Grab size (Off: terrain ignores touches)", 0, StickService.GRAB_MAX,
                prefs.getInt(StickService.KEY_GRAB, StickService.GRAB_DEFAULT),
                v -> v == 0 ? "Off" : v + " px", v -> prefs.edit().putInt(StickService.KEY_GRAB, v).apply());
        terrain.addView(space(10));
        TextView newLand = button("New landscape", false);
        newLand.setOnClickListener(v -> sendAction(StickService.ACTION_TERRAIN));
        terrain.addView(newLand);
        screenPage.addView(terrain);

        LinearLayout time = card("Time");
        slider(time, "Time speed", 0, 10, prefs.getInt(StickService.KEY_SPEED, 10),
                v -> v * 10 + "%", v -> prefs.edit().putInt(StickService.KEY_SPEED, v).apply());
        screenPage.addView(time);

        // ================= Stickmen =================
        LinearLayout stickPage = page();
        // ---- rounds ----
        LinearLayout rounds = card("Rounds");
        rounds.addView(text("Free play is the endless fight. The others keep score and end the round: first to the KOs to win, "
                + "or when the clock runs out, most KOs or most damage. Then a podium, the scores, graphs and a timeline of the "
                + "round (tap to skip). With respawn off, the last one standing wins. Put two or more stickmen on one team for a "
                + "team battle: teammates share one score.", 14, MUTED));
        chipRow(rounds, "Ruleset", new String[]{"Free play", "First to N KOs", "Timed: KOs", "Timed: damage"}, null,
                prefs.getInt(StickService.KEY_RULE, Round.FREE), i -> prefs.edit().putInt(StickService.KEY_RULE, i).apply());
        slider(rounds, "KOs to win", 1, 20, prefs.getInt(StickService.KEY_KOS, 3),
                v -> String.valueOf(v), v -> prefs.edit().putInt(StickService.KEY_KOS, v).apply());
        slider(rounds, "Round length", 1, 15, prefs.getInt(StickService.KEY_ROUND_MIN, 3),
                v -> v + " min", v -> prefs.edit().putInt(StickService.KEY_ROUND_MIN, v).apply());
        stickPage.addView(rounds);

        LinearLayout fighting = card("Fighting");
        slider(fighting, "Respawn", 0, StickService.RESPAWN_SECONDS.length - 1,
                prefs.getInt(StickService.KEY_RESPAWN, StickService.RESPAWN_DEFAULT),
                v -> StickService.RESPAWN_SECONDS[v] == 0 ? "Off" : StickService.RESPAWN_SECONDS[v] + " s",
                v -> prefs.edit().putInt(StickService.KEY_RESPAWN, v).apply());
        slider(fighting, "Stickman vs stickman damage", 1, 20,
                prefs.getInt(StickService.KEY_PVP, StickService.PVP_DEFAULT_PCT) / 5,
                v -> v * 5 + "%", v -> prefs.edit().putInt(StickService.KEY_PVP, v * 5).apply());
        chipRow(fighting, "Level ups: kills make them stronger", new String[]{"Off", "On"}, null,
                prefs.getInt(StickService.KEY_LEVELS, 0), i -> prefs.edit().putInt(StickService.KEY_LEVELS, i).apply());
        stickPage.addView(fighting);

        for (int slot = 0; slot < 4; slot++) stickPage.addView(slotCard(slot));
        refreshSlots();

        // ================= Enemies =================
        LinearLayout enemyPage = page();
        LinearLayout spawning = card("Spawning");
        slider(spawning, "Enemy spawn rate", 0, 50, prefs.getInt(StickService.KEY_SPAWN, 1),
                v -> v == 0 ? "None" : v + "×", v -> prefs.edit().putInt(StickService.KEY_SPAWN, v).apply());
        slider(spawning, "Max enemies at once", 1, 100, prefs.getInt(StickService.KEY_MAX_ENEMIES, 8),
                v -> String.valueOf(v), v -> prefs.edit().putInt(StickService.KEY_MAX_ENEMIES, v).apply());
        enemyPage.addView(spawning);

        LinearLayout spawn = card("Spawn now");
        LinearLayout spawnRow = row();
        TextView slime = button("Slime", false);
        slime.setOnClickListener(v -> sendAction(StickService.ACTION_SLIME));
        TextView bat = button("Bat", false);
        bat.setOnClickListener(v -> sendAction(StickService.ACTION_BAT));
        TextView armadillo = button("Armadillo", false);
        armadillo.setOnClickListener(v -> sendAction(StickService.ACTION_ARMADILLO));
        spawnRow.addView(slime, weighted(px(8)));
        spawnRow.addView(bat, weighted(px(8)));
        spawnRow.addView(armadillo, weighted(0));
        spawn.addView(spawnRow);
        enemyPage.addView(spawn);

        LinearLayout bestiary = card("The enemies");
        bestiary.addView(text(
                "• Slimes hop along the edges and bump into stickmen.\n"
                + "• Bats fly anywhere and swoop at stickmen.\n"
                + "• Armadillos trundle along the edges, then curl into an armoured ball and roll fast round the screen, "
                + "bowling stickmen over. Curled up they can't be hurt: hit them while they're walking.\n"
                + "• Every enemy hurts every team. With level ups on, every 5 enemies killed is a level.", 14, MUTED));
        enemyPage.addView(bestiary);

        // ================= Help =================
        LinearLayout helpPage = page();
        // ---- how it works ----
        LinearLayout help = card("How it works");
        help.addView(text(
                "• Drag any part of a stickman to move him. Fling him and he falls with real gravity; set him down gently by an edge and he holds on.\n"
                + "• Put one on the top edge and he stays up there until you move him. Tap one to make him hop and turn.\n"
                + "• Different teams fight each other: ninja leaps, mid-air slashes, flips over incoming shots and combat rolls. Slimes and bats hurt everyone.\n"
                + "• The staff bonks enemies and heals the most-hurt teammate nearby, plus himself.\n"
                + "• Benders replace both weapons. Water: tai-chi water whips, ice shards, ice walls. Earth: thrown boulders, sand waves, stalagmites that launch enemies or block shots. Firebender: fireball combos, spinning fire kicks, flame jets, rocket leaps and rare lightning. Tech: arm plasma blaster, charged plasma cannon, homing micro-missiles, sweeping laser, jetpack hover, energy shield, blink teleport and an energy blade.\n"
                + "• Level ups (if on): every stickman kill, or every 5 slimes, bats or armadillos, levels him up. His level shows by his health bar, and a random stat of his weapon gets 10% better: damage, attack speed, projectile speed, sword length or healing. One time in ten it's a rare upgrade, like an extra arrow, star, bullet or flame per shot.\n"
                + "• Melee can be fists (burning trails), fists and kicks (combos), or none: with no ranged weapon either, he's a training dummy.\n"
                + "• Armadillos roll round the edges bowling stickmen over; curled up they can't be hurt.\n"
                + "• A fallen stickman breaks apart; when he respawns, light shines down and his pieces fly back together."
                + "\n• Reset round puts everyone back on their feet and wipes levels, stats and the screen.\n"
                + "• The Stats tab shows levels, damage, kills and deaths, the level-up boons, and graphs.",
                14, MUTED));
        helpPage.addView(help);

        // ================= tabs =================
        stats = new PhoneStats(this);
        String[] tabNames = {"Screen", "Stickmen", "Enemies", "Stats", "Help"};
        View[] content = {screenPage, stickPage, enemyPage, stats.root, helpPage};
        android.widget.FrameLayout pages = new android.widget.FrameLayout(this);
        LinearLayout tabBar = row();
        tabBar.setPadding(px(12), px(12), px(12), px(8));
        tabViews = new TextView[tabNames.length];
        pageViews = new View[tabNames.length];
        for (int i = 0; i < tabNames.length; i++) {
            ScrollView sv = new ScrollView(this);
            sv.setBackgroundColor(BG);
            sv.setFillViewport(true);
            sv.addView(content[i]);
            pages.addView(sv);
            pageViews[i] = sv;
            TextView t = text(tabNames[i], 13, TEXT);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(px(2), px(10), px(2), px(10));
            t.setClickable(true);
            final int idx = i;
            t.setOnClickListener(v -> showTab(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < tabNames.length - 1) lp.rightMargin = px(4);
            tabBar.addView(t, lp);
            tabViews[i] = t;
        }
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        outer.addView(header);
        outer.addView(tabBar);
        View rule = new View(this);
        rule.setBackgroundColor(LINE);
        outer.addView(rule, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
        outer.addView(pages, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(outer);
        showTab(Math.max(0, Math.min(tabNames.length - 1, prefs.getInt(KEY_TAB, 0))));

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }

    // ---------- stickman cards ----------
    private View slotCard(int slot) {
        LinearLayout c = card(null);
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        final View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(Stick.TEAM_HEAD[prefs.getInt(StickService.KEY_TEAM + slot, 0)]);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(px(12), px(12));
        dlp.rightMargin = px(10);
        head.addView(dot, dlp);
        TextView name = text("Stickman " + (slot + 1), 17, TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.CheckBox active = new android.widget.CheckBox(this);
        active.setText("Active");
        active.setTextColor(TEXT);
        active.setChecked(StickService.isActive(prefs, slot));
        active.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putInt(StickService.KEY_ACTIVE + slot, on ? 1 : 0).apply();
            refreshSlots();
        });
        head.addView(active);
        c.addView(head);

        int[] teamColors = Stick.TEAM_HEAD;
        chipRow(c, "Team", TEAM_NAMES, teamColors,
                prefs.getInt(StickService.KEY_TEAM + slot, 0), i -> {
                    prefs.edit().putInt(StickService.KEY_TEAM + slot, i).apply();
                    dotBg.setColor(Stick.TEAM_HEAD[i]);
                });
        final View[] weaponRows = new View[2];
        int cls = prefs.getInt(StickService.KEY_CLASS + slot, Stick.CLASS_NONE);
        chipRow(c, "Class", CLASS_NAMES, CLASS_COLORS, cls, i -> {
            prefs.edit().putInt(StickService.KEY_CLASS + slot, i).apply();
            for (View v : weaponRows) v.setAlpha(i == 0 ? 1f : 0.35f);
        });
        weaponRows[0] = chipRow(c, "Melee", MELEE_NAMES, null,
                indexOf(MELEE_IDS, prefs.getInt(StickService.KEY_MELEE + slot, -1)),
                i -> prefs.edit().putInt(StickService.KEY_MELEE + slot, MELEE_IDS[i]).apply());
        weaponRows[1] = chipRow(c, "Ranged", RANGED_NAMES, null,
                indexOf(RANGED_IDS, prefs.getInt(StickService.KEY_RANGED + slot, -1)),
                i -> prefs.edit().putInt(StickService.KEY_RANGED + slot, RANGED_IDS[i]).apply());
        for (View v : weaponRows) v.setAlpha(cls == 0 ? 1f : 0.35f);
        slotViews.add(c);
        return c;
    }

    /** Stickmen that aren't active are dimmed (their settings still save). */
    private void refreshSlots() {
        for (int i = 0; i < slotViews.size(); i++) slotViews.get(i).setAlpha(StickService.isActive(prefs, i) ? 1f : 0.45f);
    }

    private static int indexOf(int[] ids, int id) {
        for (int i = 0; i < ids.length; i++) if (ids[i] == id) return i;
        return 0;
    }

    // ---------- actions ----------
    private void startStickmen() {
        if (!Settings.canDrawOverlays(this)) {
            wantStart = true;
            Toast.makeText(this, "Allow \"Display over other apps\" for Stick Ranger, then come back",
                    Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } else {
            startForegroundService(new Intent(this, StickService.class));
            Toast.makeText(this, "They're out!", Toast.LENGTH_SHORT).show();
        }
    }

    void sendAction(String action) {
        if (Settings.canDrawOverlays(this)) {
            startForegroundService(new Intent(this, StickService.class).setAction(action));
        } else {
            Toast.makeText(this, "Tap Start first", Toast.LENGTH_SHORT).show();
        }
    }

    static final String KEY_TAB = "ui_tab";
    static final int STATS_TAB = 3;
    private PhoneStats stats;
    private TextView[] tabViews;
    private View[] pageViews;
    private int tab = -1;

    static final class LevelIcon extends android.graphics.drawable.BitmapDrawable {
        final Level.Preview preview;
        LevelIcon(android.content.res.Resources resources,int index) {
            super(resources,android.graphics.Bitmap.createBitmap(112,64,android.graphics.Bitmap.Config.ARGB_8888));
            preview = new Level.Preview(index);
            setFilterBitmap(false);
        }
        @Override public void draw(android.graphics.Canvas canvas) {
            int tick = (int)(android.os.SystemClock.uptimeMillis()/20);
            getBitmap().setPixels(preview.frame(tick),0,112,0,0,112,64);
            super.draw(canvas);
            if (getCallback() instanceof android.view.View)
                ((android.view.View)getCallback()).postInvalidateDelayed(100);
        }
    }

    /** Switch tabs: the picked one is an accent pill, the rest plain text. Remembered for next time. */
    private void showTab(int t) {
        tab = t;
        for (int i = 0; i < tabViews.length; i++) {
            boolean on = i == t;
            pageViews[i].setVisibility(on ? View.VISIBLE : View.GONE);
            GradientDrawable bg = rounded(on ? ACCENT : BG, 12);
            tabViews[i].setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null));
            tabViews[i].setTextColor(on ? ACCENT_TEXT : MUTED);
            tabViews[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        stats.setShowing(t == STATS_TAB);
        prefs.edit().putInt(KEY_TAB, t).apply();
    }

    /** A tab's page: cards stacked down a padded column. */
    LinearLayout page() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(px(16), px(12), px(16), px(28));
        return p;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (stats != null) stats.setShowing(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (stats != null && tab == STATS_TAB) stats.setShowing(true);
        if (wantStart && Settings.canDrawOverlays(this)) {
            wantStart = false;
            startStickmen();
        }
    }

    // ---------- little UI kit ----------
    interface IntCb { void on(int v); }
    interface Fmt { String of(int v); }

    int px(float d) { return Math.round(d * dp); }
    float dp() { return dp; }

    TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(px(2), 1f);
        return t;
    }

    View space(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, px(h)));
        return v;
    }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    LinearLayout.LayoutParams weighted(int rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = rightMargin;
        return lp;
    }

    GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(radiusDp));
        return g;
    }

    LinearLayout card(String header) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(CARD, 16));
        c.setPadding(px(16), px(14), px(16), px(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(12);
        c.setLayoutParams(lp);
        if (header != null) {
            TextView h = text(header.toUpperCase(), 12, MUTED);
            h.setLetterSpacing(0.1f);
            h.setTypeface(Typeface.DEFAULT_BOLD);
            h.setPadding(0, 0, 0, px(6));
            c.addView(h);
        }
        return c;
    }

    TextView button(String label, boolean primary) {
        TextView t = text(label, 16, primary ? ACCENT_TEXT : TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(12), px(14), px(12), px(14));
        GradientDrawable bg = rounded(primary ? ACCENT : CHIP, 14);
        if (!primary) bg.setStroke(px(1), LINE);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null));
        t.setClickable(true);
        return t;
    }

    private void slider(LinearLayout parent, String label, int min, int max, int value, Fmt fmt, IntCb cb) {
        LinearLayout head = row();
        head.setPadding(0, px(10), 0, 0);
        TextView l = text(label, 15, TEXT);
        head.addView(l, weighted(0));
        final TextView val = text(fmt.of(value), 15, ACCENT);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(val);
        parent.addView(head);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(0, Math.min(max - min, value - min)));
        bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(ACCENT));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(LINE));
        bar.setPadding(px(4), px(8), px(4), px(4));
        bar.setOnSeekBarChangeListener(new SeekListener(val, fmt, cb, min));
        parent.addView(bar);
    }

    static final class SeekListener implements SeekBar.OnSeekBarChangeListener {
        private final TextView val; private final Fmt fmt; private final IntCb cb; private final int min;
        SeekListener(TextView val, Fmt fmt, IntCb cb, int min) { this.val = val; this.fmt = fmt; this.cb = cb; this.min = min; }
        @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
            val.setText(fmt.of(p + min));
            if (user) cb.on(p + min);
        }
        @Override public void onStartTrackingTouch(SeekBar s) { }
        @Override public void onStopTrackingTouch(SeekBar s) { }
    }

    /** A labelled row of pill chips; one is selected. `colors` tints the selected chip (else the accent). */
    LinearLayout chipRow(LinearLayout parent, String label, String[] names, int[] colors, int selected, IntCb cb) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        parent.addView(wrap);
        TextView l = text(label, 13, MUTED);
        l.setPadding(0, px(12), 0, px(6));
        wrap.addView(l);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = row();
        final TextView[] views = new TextView[names.length];
        final int[] sel = {selected};
        Runnable paint = () -> {
            for (int i = 0; i < views.length; i++) {
                boolean on = i == sel[0];
                int onColor = colors != null ? colors[i] : ACCENT;
                GradientDrawable bg = rounded(on ? onColor : CHIP, 18);
                if (!on) bg.setStroke(px(1), colors != null ? (colors[i] & 0x00FFFFFF) | 0x66000000 : LINE);
                views[i].setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null));
                views[i].setTextColor(on ? 0xFF15171B : TEXT);
                views[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            }
        };
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView chip = text(names[i], 14, TEXT);
            chip.setPadding(px(14), px(7), px(14), px(7));
            chip.setOnClickListener(v -> {
                sel[0] = idx;
                paint.run();
                cb.on(idx);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = px(8);
            chips.addView(chip, lp);
            views[i] = chip;
        }
        paint.run();
        hs.addView(chips);
        wrap.addView(hs);
        return wrap;
    }
}
