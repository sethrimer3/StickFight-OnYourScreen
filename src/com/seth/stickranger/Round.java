package com.seth.stickranger;

import java.util.ArrayList;

/**
 * Rounds and rulesets. Free play is the old endless fight. The others keep
 * score and end the round: first to N knockouts, or a timer (most KOs or most
 * damage when it runs out). A small scoreboard sits at the top of the screen
 * while it's on.
 *
 * When a round ends: "GAME!" in slow motion, then a results screen drawn in
 * the game's own pixels: a podium with the winner jumping for joy (the rest
 * clapping), confetti, the scores, graphs of KOs and damage over the round, and
 * a timeline of every knockout, fall and level-up. Then the next round starts.
 *
 * Team battles: when two or more stickmen share a team (and there's another
 * team to fight), teammates share one score. Their KOs and damage add up to the
 * team's total, which is what wins the round, fills the scoreboard, stands on
 * the podium and draws the graphs. A team can't hurt itself, so nobody gets
 * credit for hitting or knocking out a teammate.
 *
 * Pure Java (no Android), drawn into World's pixel buffer.
 */
final class Round {
    static final int FREE = 0, KILLS = 1, TIMED_KILLS = 2, TIMED_DAMAGE = 3;
    static final String[] RULE_NAMES = {"Free play (no rounds)", "First to N KOs", "Timed: most KOs", "Timed: most damage"};
    static final int PLAY = 0, OVER = 1, RESULTS = 2;
    static final int OVER_TICKS = 100, RESULTS_TICKS = 50 * 22;
    static final int EV_KO = 0, EV_FALL = 1, EV_LEVEL = 2;
    static final String[] TEAM_NAMES = {"YELLOW", "RED", "BLUE", "GREEN"};

    final World w;
    int rule = FREE, killTarget = 3, minutes = 3;
    int state = PLAY, t, overT, rt;
    /** Events: {tick, type, slot (killer / leveller), slot (victim)}. */
    final ArrayList<int[]> events = new ArrayList<>();
    /** Once a second, per slot: KOs and damage so far. */
    float[][] kos = new float[4][64], dmg = new float[4][64];
    int samples;
    /** The final standings (best first), frozen when the round ends. */
    final ArrayList<Row> rows = new ArrayList<>();
    /** In a team battle: one row per team (totals of its members), best first; rows above are then grouped by team. */
    final ArrayList<Row> teamRows = new ArrayList<>();
    boolean draw, teamsEnded;
    final ArrayList<float[]> confetti = new ArrayList<>();
    String skipHint;                  // how the host skips the results ("CLICK", "TAP"), or null

    static final class Row {
        int slot, team, kos, falls, level, monsters, color, members = 1;
        float dmg, score;
    }

    static final java.util.Comparator<Row> BEST_FIRST = (p, q) -> {
        // the rule's score, then damage, KOs and fewest falls to break ties
        if (p.score != q.score) return Float.compare(q.score, p.score);
        if (p.dmg != q.dmg) return Float.compare(q.dmg, p.dmg);
        if (p.kos != q.kos) return Integer.compare(q.kos, p.kos);
        return Integer.compare(p.falls, q.falls);
    };

    Round(World w) { this.w = w; }

    boolean on() { return rule != FREE; }

    boolean timed() { return rule == TIMED_KILLS || rule == TIMED_DAMAGE; }

    int limitTicks() { return minutes * 60 * 50; }

    /** Change the rules: a fresh round starts under them. */
    void setRules(int rule, int killTarget, int minutes) {
        rule = Math.max(0, Math.min(3, rule));
        killTarget = Math.max(1, Math.min(50, killTarget));
        minutes = Math.max(1, Math.min(30, minutes));
        boolean changed = rule != this.rule || (rule == KILLS && killTarget != this.killTarget) || (timed() && minutes != this.minutes);
        this.rule = rule; this.killTarget = killTarget; this.minutes = minutes;
        if (!changed) return;
        if (!w.men.isEmpty() && w.gw >= 20) w.resetRound();     // (which calls start())
        else start();
    }

    /** A new round: the clock, the record and the standings start over. */
    void start() {
        state = PLAY;
        t = overT = rt = 0;
        events.clear();
        rows.clear();
        teamRows.clear();
        teamsEnded = false;
        confetti.clear();
        samples = 0;
        draw = false;
        sample();
    }

    /** Called before each world tick: false means the world should stand still this tick. */
    boolean preTick() {
        if (state == OVER) {
            overT++;
            if (overT >= OVER_TICKS) { state = RESULTS; rt = 0; return false; }
            return overT % 3 == 0;                        // the last moments, in slow motion
        }
        if (state == RESULTS) {
            rt++;
            tickConfetti();
            if (rt >= RESULTS_TICKS) w.resetRound();
            return false;
        }
        return true;
    }

    /** Called after each world tick that ran. */
    void postTick() {
        if (state != PLAY) return;
        t++;
        if (t % 50 == 0) sample();
        if (!on()) return;
        boolean end = false;
        if (rule == KILLS) {
            if (teamBattle()) { for (int tm = 0; tm < 4; tm++) end |= teamScore(tm) >= killTarget; }
            else for (Stick s : w.men) end |= koScore(s) >= killTarget;
        }
        if (timed() && t >= limitTicks()) end = true;
        if (w.respawnTicks == 0 && rivals() && !events.isEmpty()) {
            // no respawning: the last side standing has won
            int team = -1;
            boolean two = false;
            for (Stick s : w.men) {
                if (s.dead) continue;
                if (team < 0) team = s.team; else if (s.team != team) two = true;
            }
            if (!two) end = true;
        }
        if (end) finish();
    }

    /** Skip the results screen (start the next round now). */
    void skip() { if (state == RESULTS && rt > 25) w.resetRound(); }

    /** Are there two sides among the stickmen? If not, monsters count as KOs. */
    boolean rivals() {
        int team = -1;
        for (Stick s : w.men) {
            if (team < 0) team = s.team;
            else if (s.team != team) return true;
        }
        return false;
    }

    /** A team battle: some team has two or more stickmen, and there's another team to fight. */
    boolean teamBattle() {
        if (!rivals()) return false;
        boolean[] seen = new boolean[4];
        for (Stick s : w.men) {
            if (seen[s.team]) return true;
            seen[s.team] = true;
        }
        return false;
    }

    /** A team's shared score: its members' scores added up. */
    float teamScore(int team) {
        float v = 0;
        for (Stick s : w.men) if (s.team == team) v += score(s);
        return v;
    }

    int koScore(Stick s) { return rivals() ? s.kills : s.kills + s.monstersKilled; }

    float score(Stick s) { return rule == TIMED_DAMAGE ? s.dmgDealt : koScore(s); }

    // ---- the record ----
    void event(int type, Stick a, Stick b) {
        if (state != PLAY || !on()) return;                // (free play keeps no record)
        events.add(new int[]{t, type, a == null ? -1 : a.slot, b == null ? -1 : b.slot});
    }

    private void sample() {
        if (!on()) return;
        if (samples == kos[0].length) {
            for (int i = 0; i < 4; i++) {
                kos[i] = java.util.Arrays.copyOf(kos[i], samples * 2);
                dmg[i] = java.util.Arrays.copyOf(dmg[i], samples * 2);
            }
        }
        for (Stick s : w.men) {
            if (s.slot < 0 || s.slot > 3) continue;
            kos[s.slot][samples] = koScore(s);
            dmg[s.slot][samples] = s.dmgDealt;
        }
        samples++;
    }

    /** The round's over: freeze the standings. */
    void finish() {
        if (state != PLAY) return;
        sample();
        rows.clear();
        for (Stick s : w.men) {
            Row r = new Row();
            r.slot = s.slot; r.team = s.team; r.kos = koScore(s); r.falls = s.deaths; r.level = s.level;
            r.monsters = s.monstersKilled; r.dmg = s.dmgDealt; r.score = score(s);
            rows.add(r);
        }
        rows.sort(BEST_FIRST);
        teamRows.clear();
        teamsEnded = teamBattle();
        if (teamsEnded) {
            // one row per team: its members' totals
            for (Row r : rows) {
                Row tr = null;
                for (Row o : teamRows) if (o.team == r.team) tr = o;
                if (tr == null) {
                    tr = new Row();
                    tr.team = r.team; tr.slot = r.slot; tr.members = 0; tr.color = Stick.TEAM_HEAD[r.team];
                    teamRows.add(tr);
                }
                tr.members++;
                tr.slot = Math.min(tr.slot, r.slot);
                tr.kos += r.kos; tr.falls += r.falls; tr.monsters += r.monsters;
                tr.dmg += r.dmg; tr.score += r.score;
                tr.level = Math.max(tr.level, r.level);
            }
            teamRows.sort(BEST_FIRST);
            // the stickmen grouped by their team's place, best first within it
            rows.sort((p, q) -> {
                int a = teamRank(p.team), b = teamRank(q.team);
                return a != b ? Integer.compare(a, b) : BEST_FIRST.compare(p, q);
            });
        }
        ArrayList<Row> ranked = teamsEnded ? teamRows : rows;
        draw = ranked.size() > 1 && ranked.get(0).score == ranked.get(1).score && ranked.get(0).dmg == ranked.get(1).dmg;
        // colours: each stickman's head colour, a shade darker for a teammate's twin
        for (int i = 0; i < rows.size(); i++) {
            int c = Stick.TEAM_HEAD[rows.get(i).team], same = 0;
            for (Row o : rows) if (o.team == rows.get(i).team && o.slot < rows.get(i).slot) same++;
            rows.get(i).color = same == 0 ? c : Sand.mix(c, same == 1 ? 0xFF606060 : 0xFFFFFFFF, 0.35f);
        }
        state = OVER;
        overT = 0;
    }

    int teamRank(int team) {
        for (int i = 0; i < teamRows.size(); i++) if (teamRows.get(i).team == team) return i;
        return teamRows.size();
    }

    int colorOf(int slot) {
        for (Row r : rows) if (r.slot == slot) return r.color;
        for (Stick s : w.men) if (s.slot == slot) return Stick.TEAM_HEAD[s.team];
        return 0xFFFFFFFF;
    }

    // ================================================================ drawing
    void render() {
        if (state == RESULTS) { renderResults(); return; }
        if (!on()) return;
        renderHud();
        if (state == OVER) {
            int a = Math.min(255, overT * 12);
            int sc = w.gw >= 200 ? 4 : w.gw >= 110 ? 3 : 2;
            String s = "GAME!";
            int x = (w.gw - textW(s, sc)) / 2, y = w.gh / 2 - 5 * sc / 2;
            text(s, x + sc, y + sc, sc, (a << 24) | 0x202020);
            text(s, x, y, sc, (a << 24) | ((overT / 4) % 2 == 0 ? 0xFFFFFF : 0xFFE066));
        }
    }

    /** Top centre: the clock and everyone's score. */
    private void renderHud() {
        String clock = timed() ? time(Math.max(0, limitTicks() - t)) : time(t);
        boolean hurry = timed() && limitTicks() - t < 50 * 10 && state == PLAY;
        int[] scores, cols;
        if (teamBattle()) {
            // one score per team, in team order
            boolean[] has = new boolean[4];
            int n = 0;
            for (Stick s : w.men) if (!has[s.team]) { has[s.team] = true; n++; }
            scores = new int[n]; cols = new int[n];
            int k = 0;
            for (int tm = 0; tm < 4; tm++) if (has[tm]) { scores[k] = Math.round(teamScore(tm)); cols[k] = Stick.TEAM_HEAD[tm]; k++; }
        } else {
            int n = w.men.size();
            scores = new int[n]; cols = new int[n];
            int k = 0;
            for (Stick s : w.men) { scores[k] = Math.round(score(s)); cols[k] = Stick.TEAM_HEAD[s.team]; k++; }
        }
        int n = scores.length;
        // layout: [clock]  ■3  ■1  ■0   (twice the size on a big screen)
        int z = w.gw >= 400 && w.gh >= 200 ? 2 : 1;
        int wClock = textW(clock, z), wTot = wClock + 4 * z;
        for (int i = 0; i < n; i++) wTot += 6 * z + textW(String.valueOf(scores[i]), z);
        if (rule == KILLS) wTot += 4 * z + textW("/" + killTarget, z);
        int x = (w.gw - wTot) / 2, y = 3;
        box(x - 2 * z, y - 2 * z, wTot + 3 * z, 9 * z, 0x90000000);
        int cc = hurry && (t / 12) % 2 == 0 ? 0xFFFF6060 : 0xFFE8E8F0;
        text(clock, x, y, z, cc);
        x += wClock + 4 * z;
        for (int i = 0; i < n; i++) {
            box(x, y + z, 3 * z, 3 * z, cols[i]);
            x += 5 * z;
            String v = String.valueOf(scores[i]);
            text(v, x, y, z, 0xFFFFFFFF);
            x += textW(v, z) + z;
        }
        if (rule == KILLS) text("/" + killTarget, x + 3 * z, y, z, 0xFF9090A0);
    }

    // ---------------------------------------------------------------- results
    private void renderResults() {
        int W = w.gw, H = w.gh;
        // darken the world behind
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) w.blend(x, y, 0xD8000008);
        if (rows.isEmpty()) return;
        boolean wide = W > H * 1.15f && W >= 200;
        int big = W >= 400 && H >= 250 ? 3 : W >= 120 ? 2 : 1;
        // ---- title ----
        Row win = teamsEnded ? teamRows.get(0) : rows.get(0);
        String title = draw ? "DRAW!" : (teamsEnded ? TEAM_NAMES[win.team] : "P" + (win.slot + 1)) + " WINS!";
        if (textW(title, big) > W - 4 && big > 1) big--;
        int ty = 4;
        int tx = (W - textW(title, big)) / 2;
        text(title, tx + 1, ty + 1, big, 0xFF202020);
        text(title, tx, ty, big, draw ? 0xFFFFFFFF : win.color);
        String sub = ruleLine();
        text(sub, (W - textW(sub, 1)) / 2, ty + 5 * big + 3, 1, 0xFF9AA0B0);
        int top = ty + 5 * big + 12;
        String foot = "NEXT ROUND IN " + Math.max(0, (RESULTS_TICKS - rt + 49) / 50) + (skipHint != null ? " - " + skipHint + " TO SKIP" : "");
        if (textW(foot, 1) > W - 4) foot = "NEXT ROUND IN " + Math.max(0, (RESULTS_TICKS - rt + 49) / 50);
        int footY = H - 8;

        if (wide) {
            int left = Math.max(110, Math.min(W / 2, 330));
            int tz = W >= 400 && H >= 250 ? 2 : 1;
            int podH = Math.max(60, Math.min(H - top - 12 - tableLines() * 8 * tz - 8, 150));
            podium(4, top, left - 8, podH);
            table(6, top + podH + 6, left - 12, tz);
            int gx = left + 6, gw = W - gx - 8;
            int tlH = 26;
            int gh = (footY - 6 - tlH - top - 8) / 2;
            chart("KOS", kos, gx, top, gw, gh);
            chart("DAMAGE", dmg, gx, top + gh + 6, gw, gh);
            timeline(gx, footY - tlH - 4, gw);
        } else {
            int podH = Math.max(40, Math.min(80, (H - top) / 3));
            podium(2, top, W - 4, podH);
            int y = top + podH + 4;
            y = table(4, y, W - 8, 1) + 4;
            int tlH = 26;
            int gh = Math.max(18, (footY - 6 - tlH - y - 6) / 2);
            if (y + 2 * gh + 6 + tlH < footY) {
                chart("KOS", kos, 6, y, W - 12, gh);
                chart("DAMAGE", dmg, 6, y + gh + 6, W - 12, gh);
                timeline(6, y + 2 * gh + 12, W - 12);
            }
        }
        text(foot, (W - textW(foot, 1)) / 2, footY, 1, 0xFF8890A0);
        drawConfetti();
    }

    private String ruleLine() {
        String len = time(t), pre = teamsEnded ? "TEAMS - " : "";
        return pre + rulePart(len);
    }

    private String rulePart(String len) {
        switch (rule) {
            case KILLS: return "FIRST TO " + killTarget + " KO" + (killTarget == 1 ? "" : "S") + " - " + len;
            case TIMED_KILLS: return "MOST KOS IN " + minutes + " MIN";
            case TIMED_DAMAGE: return "MOST DAMAGE IN " + minutes + " MIN";
            default: return len;
        }
    }

    /** The podium: 2nd, 1st, 3rd on blocks, 4th beside them, each with name and score underneath. In a team battle, each team stands together on its block. */
    private void podium(int x0, int y0, int width, int height) {
        ArrayList<Row> ranked = teamsEnded ? teamRows : rows;
        int n = ranked.size();
        int k = width >= 200 && height >= 110 ? 2 : 1;       // big screens: bigger stickmen
        int bw = Math.max(14, Math.min(30 * k, width / 5));
        int h1 = Math.max(12, Math.min(height - 22 - 22 * k, bw + 6)), h2 = h1 * 2 / 3, h3 = h1 * 2 / 5;
        int floor = y0 + height - 12;                         // the blocks stand on this; names go under it
        int cx = x0 + width / 2;
        int[] place = {1, 0, 2, 3};                          // left to right: 2nd, 1st, 3rd, 4th
        int[] bx = {cx - bw * 3 / 2 - 1, cx - bw / 2, cx + bw / 2 + 1, cx + bw * 3 / 2 + 4};
        int[] bh = {h2, h1, h3, 0};
        int[] blockC = {0xFFC8CCD8, 0xFFFFD24A, 0xFFD08A4A, 0};
        for (int q = 0; q < 4; q++) {
            int r = place[q];
            if (r >= n) continue;
            Row row = ranked.get(r);
            int x = bx[q], h = bh[q];
            if (h > 0) {
                int c = blockC[q];
                box(x, floor - h, bw, h, Sand.mix(c, 0xFF000000, 0.25f));
                box(x, floor - h, bw, 2, c);
                box(x + 1, floor - h + 2, bw - 2, h - 2, Sand.mix(c, 0xFF000000, 0.12f));
                String num = String.valueOf(r + 1);
                if (h >= 9) text(num, x + (bw - textW(num, 1)) / 2, floor - h + 4, 1, Sand.mix(c, 0xFF000000, 0.55f));
            } else box(x, floor, bw, 1, 0xFF404050);
            int fx = x + bw / 2, fy = floor - h - 1;
            if (teamsEnded) {
                // the whole team on its block, side by side
                int m = 0;
                for (Row o : rows) if (o.team == row.team) m++;
                int j = 0;
                for (Row o : rows) {
                    if (o.team != row.team) continue;
                    figure(x + Math.round(bw * (j + 1) / (float) (m + 1)), fy, o, r, k);
                    j++;
                }
            } else figure(fx, fy, row, r, k);
            String name = teamsEnded ? TEAM_NAMES[row.team] : "P" + (row.slot + 1);
            if (teamsEnded && textW(name, 1) > bw + 2) name = name.substring(0, 1);
            text(name, fx - textW(name, 1) / 2, floor + 2, 1, row.color);
            String sc = rule == TIMED_DAMAGE ? String.valueOf(Math.round(row.dmg)) : String.valueOf(row.kos);
            text(sc, fx - textW(sc, 1) / 2, floor + 8, 1, 0xFFB0B4C0);
        }
    }

    /** A stickman on the podium: the winner jumps with his arms up (and a crown); the others clap or wave. */
    private void figure(int fx, int fy, Row row, int rank, int k) {
        int body = 0xFFF4F4F4, head = Stick.TEAM_HEAD[row.team];
        float ph = rt * 0.18f + row.slot;
        boolean champ = rank == 0 && !draw;
        float lift = champ ? Math.abs((float) Math.sin(rt * 0.12f)) * 5 : 0;
        float y = -lift;
        // the pose, in figure units (1 = one game pixel at scale 1), feet at (0, 0), up is negative
        float hip = y - 6, neck = y - 12, headY = y - 15;
        if (champ) {
            float tuck = lift > 2 ? 1 : 0;
            seg(fx, fy, k, 0, hip, -2 + tuck, y, body);
            seg(fx, fy, k, 0, hip, 2 - tuck, y, body);
            seg(fx, fy, k, 0, hip, 0, neck, body);
            seg(fx, fy, k, 0, neck, -4, neck - 5, body);
            seg(fx, fy, k, 0, neck, 4, neck - 5, body);
            head(fx, fy + Math.round(headY * k), k, head);
            int cy = fy + Math.round((headY - 4) * k);            // a little gold crown
            for (int i = -2; i <= 2; i++) box(fx + i * k, cy, k, k, 0xFFFFD24A);
            for (int i = -2; i <= 2; i += 2) box(fx + i * k, cy - k, k, k, 0xFFFFD24A);
            return;
        }
        seg(fx, fy, k, 0, hip, -2, y, body);
        seg(fx, fy, k, 0, hip, 2, y, body);
        seg(fx, fy, k, 0, hip, 0, neck, body);
        if (rank == 1 && !draw) {                                 // waving
            float a = (float) Math.sin(ph * 1.3f);
            seg(fx, fy, k, 0, neck, -3, neck + 4, body);
            seg(fx, fy, k, 0, neck, 3 + a, neck - 5, body);
        } else {                                                  // clapping: hands meet in front and part again
            float gap = (float) (Math.sin(ph * (rank >= 3 ? 1.1f : 1.6f)) + 1) * 1.5f;
            seg(fx, fy, k, 0, neck, -1 - gap, neck + 3, body);
            seg(fx, fy, k, 0, neck, 1 + gap, neck + 3, body);
        }
        head(fx, fy + Math.round(headY * k), k, head);
    }

    /** A limb, scaled k times (k pixels thick). */
    private void seg(int fx, int fy, int k, float x0, float y0, float x1, float y1, int c) {
        if (k == 1) { w.line(fx + x0, fy + y0, fx + x1, fy + y1, c); return; }
        int n = Math.max(1, Math.round(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) * k));
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n;
            box(Math.round(fx + (x0 + (x1 - x0) * q) * k - k / 2f), Math.round(fy + (y0 + (y1 - y0) * q) * k - k / 2f), k, k, c);
        }
    }

    /** The stickman's square head outline, scaled k times. */
    private void head(int cx, int cy, int k, int c) {
        if (k == 1) { w.drawHead(cx, cy, c); return; }
        int h = 2 * k + k / 2, x0 = cx - h, y0 = cy - h, sz = 2 * h + 1;
        box(x0, y0, sz, k, c); box(x0, y0 + sz - k, sz, k, c);
        box(x0, y0, k, sz, c); box(x0 + sz - k, y0, k, sz, c);
    }

    private int tableLines() { return rows.size() + (teamsEnded ? teamRows.size() : 0); }

    /** The scores: one line each, best first (in a team battle, each team's total with its members under it). Returns the y below it. */
    private int table(int x, int y, int width, int z) {
        boolean roomy = width >= 120 * z;
        int line = 0;
        if (teamsEnded) {
            for (int i = 0; i < teamRows.size(); i++) {
                Row tr = teamRows.get(i);
                int yy = y + line++ * 8 * z;
                text((i + 1) + ".", x, yy, z, 0xFF8890A0);
                String name = TEAM_NAMES[tr.team];
                if (!roomy) name = name.substring(0, 1);
                text(name, x + 9 * z, yy, z, tr.color);
                int sx = x + 9 * z + textW(name, z) + 4 * z;
                text(stats(tr, roomy, false, x + width - sx, z), sx, yy, z, 0xFFFFFFFF);
                for (Row r : rows) {
                    if (r.team != tr.team) continue;
                    yy = y + line++ * 8 * z;
                    text("P" + (r.slot + 1), x + 13 * z, yy, z, r.color);
                    text(stats(r, roomy, true, width - 24 * z, z), x + 24 * z, yy, z, 0xFFA8ACB8);
                }
            }
            return y + line * 8 * z;
        }
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int yy = y + i * 8 * z;
            text((i + 1) + ".", x, yy, z, 0xFF8890A0);
            text("P" + (r.slot + 1), x + 9 * z, yy, z, r.color);
            text(stats(r, roomy, true, width - 20 * z, z), x + 20 * z, yy, z, 0xFFD8DCE6);
        }
        return y + rows.size() * 8 * z;
    }

    private static String stats(Row r, boolean roomy, boolean level, int room, int z) {
        String s = roomy ? r.kos + " KO  " + r.falls + " FALL  " + Math.round(r.dmg) + " DMG" + (level ? "  LV" + r.level : "")
                         : r.kos + "KO " + r.falls + "F " + Math.round(r.dmg) + "D";
        if (textW(s, z) > room) s = r.kos + "/" + r.falls + "/" + Math.round(r.dmg);
        return s;
    }

    /** A little line chart over the round, one line per stickman (per team, adding up its members, in a team battle). */
    private void chart(String title, float[][] data, int x, int y, int width, int height) {
        if (width < 20 || height < 14) return;
        ArrayList<Row> lines = teamsEnded ? teamRows : rows;
        float[][] series = new float[lines.size()][];
        for (int k = 0; k < lines.size(); k++) {
            Row l = lines.get(k);
            if (!teamsEnded) { series[k] = data[l.slot]; continue; }
            series[k] = new float[samples];
            for (Row r : rows) if (r.team == l.team) for (int i = 0; i < samples; i++) series[k][i] += data[r.slot][i];
        }
        float max = 1;
        for (float[] sr : series) for (int i = 0; i < samples; i++) max = Math.max(max, sr[i]);
        text(title, x, y, 1, 0xFFB8BCC8);
        String m = String.valueOf(Math.round(max));
        text(m, x + width - textW(m, 1), y, 1, 0xFF707888);
        int gx = x, gy = y + 7, gw = width, gh = height - 8;
        box(gx, gy, gw, gh, 0x22FFFFFF);
        box(gx, gy + gh - 1, gw, 1, 0xFF505868);
        box(gx, gy, 1, gh, 0xFF505868);
        int span = Math.max(1, timed() ? Math.max(samples - 1, minutes * 60) : samples - 1);
        // draw the leader last so it's on top
        for (int k = lines.size() - 1; k >= 0; k--) {
            Row r = lines.get(k);
            int px = -1, py = 0;
            for (int i = 0; i < samples; i++) {
                int sx = gx + 1 + Math.round((gw - 2) * i / (float) span);
                int sy = gy + gh - 2 - Math.round((gh - 3) * series[k][i] / max);
                if (px >= 0) w.line(px, py, sx, sy, r.color);
                px = sx; py = sy;
            }
        }
    }

    /** Every KO, fall and level-up along the round, with the time underneath. */
    private void timeline(int x, int y, int width) {
        if (width < 30) return;
        text("TIMELINE", x, y, 1, 0xFFB8BCC8);
        int ly = y + 13, len = Math.max(1, t);
        box(x, ly, width, 1, 0xFF606878);
        for (int[] e : events) {
            int ex = x + Math.round((width - 1) * Math.min(1f, e[0] / (float) len));
            if (e[1] == EV_KO) {
                int kc = colorOf(e[2]), vc = colorOf(e[3]);
                // the killer's mark above the line, the fallen one's below
                for (int k = 1; k <= 4; k++) w.put(ex, ly - k, kc);
                w.put(ex - 1, ly - 4, kc); w.put(ex + 1, ly - 4, kc);
                w.put(ex - 1, ly + 2, vc); w.put(ex + 1, ly + 2, vc); w.put(ex, ly + 3, vc);
                w.put(ex - 1, ly + 4, vc); w.put(ex + 1, ly + 4, vc);
            } else if (e[1] == EV_FALL) {
                int vc = colorOf(e[3]);
                w.put(ex - 1, ly + 2, vc); w.put(ex + 1, ly + 2, vc); w.put(ex, ly + 3, vc);
                w.put(ex - 1, ly + 4, vc); w.put(ex + 1, ly + 4, vc);
            } else {
                int c = colorOf(e[2]);
                w.put(ex, ly - 2, c); w.put(ex - 1, ly - 1, c); w.put(ex + 1, ly - 1, c);
            }
        }
        String a = "0:00", b = time(t);
        text(a, x, ly + 6, 1, 0xFF707888);
        text(b, x + width - textW(b, 1), ly + 6, 1, 0xFF707888);
        if (width > 80) { String m = time(t / 2); text(m, x + (width - textW(m, 1)) / 2, ly + 6, 1, 0xFF707888); }
    }

    // ---------------------------------------------------------------- confetti
    private void tickConfetti() {
        if (rt < 50 * 8 && confetti.size() < 160 && w.rnd.nextInt(2) == 0) {
            for (int k = 0; k < 2; k++)
                confetti.add(new float[]{w.rnd.nextFloat() * w.gw, -2, (w.rnd.nextFloat() - 0.5f) * 0.6f, 0.4f + w.rnd.nextFloat() * 0.6f,
                        w.rnd.nextInt(CONFETTI.length), w.rnd.nextFloat() * 6.28f});
        }
        for (int i = confetti.size() - 1; i >= 0; i--) {
            float[] c = confetti.get(i);
            c[5] += 0.15f;
            c[0] += c[2] + (float) Math.sin(c[5]) * 0.3f;
            c[1] += c[3];
            if (c[1] > w.gh + 2) confetti.remove(i);
        }
    }

    static final int[] CONFETTI = {0xFFFFD24A, 0xFFFF6FA8, 0xFF8FB8FF, 0xFF7CE08A, 0xFFFFFFFF, 0xFFFF8A4A};

    private void drawConfetti() {
        for (float[] c : confetti) {
            int x = Math.round(c[0]), y = Math.round(c[1]), col = CONFETTI[(int) c[4]];
            w.put(x, y, col);
            if (Math.sin(c[5] * 2) > 0) w.put(x + 1, y, col);   // flutters edge-on and flat
        }
    }

    // ---------------------------------------------------------------- helpers
    static String time(int ticks) {
        int s = ticks / 50;
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    private void box(int x, int y, int bw, int bh, int c) {
        for (int yy = y; yy < y + bh; yy++)
            for (int xx = x; xx < x + bw; xx++) {
                if ((c >>> 24) == 255) w.put(xx, yy, c);
                else w.blend(xx, yy, c);
            }
    }

    static int textW(String s, int scale) { return s.isEmpty() ? 0 : (s.length() * 4 - 1) * scale; }

    /** Text in the 3x5 pixel font, top-left at (x, y). */
    void text(String s, int x, int y, int scale, int color) {
        boolean opaque = (color >>> 24) == 255;
        for (int c = 0; c < s.length(); c++) {
            int[] g = glyph(s.charAt(c));
            for (int r = 0; r < 5; r++)
                for (int b = 0; b < 3; b++) {
                    if ((g[r] & (4 >> b)) == 0) continue;
                    for (int sy = 0; sy < scale; sy++)
                        for (int sx = 0; sx < scale; sx++) {
                            int px = x + (c * 4 + b) * scale + sx, py = y + r * scale + sy;
                            if (opaque) w.put(px, py, color); else w.blend(px, py, color);
                        }
                }
        }
    }

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int[][] FONT = {
            {2, 5, 7, 5, 5}, {6, 5, 6, 5, 6}, {3, 4, 4, 4, 3}, {6, 5, 5, 5, 6}, {7, 4, 6, 4, 7}, {7, 4, 6, 4, 4},
            {3, 4, 5, 5, 3}, {5, 5, 7, 5, 5}, {7, 2, 2, 2, 7}, {1, 1, 1, 5, 2}, {5, 5, 6, 5, 5}, {4, 4, 4, 4, 7},
            {5, 7, 7, 5, 5}, {6, 5, 5, 5, 5}, {2, 5, 5, 5, 2}, {6, 5, 6, 4, 4}, {2, 5, 5, 6, 3}, {6, 5, 6, 5, 5},
            {3, 4, 2, 1, 6}, {7, 2, 2, 2, 2}, {5, 5, 5, 5, 7}, {5, 5, 5, 5, 2}, {5, 5, 7, 7, 5}, {5, 5, 2, 5, 5},
            {5, 5, 2, 2, 2}, {7, 1, 2, 4, 7}};
    private static final int[] BLANK = {0, 0, 0, 0, 0};

    static int[] glyph(char ch) {
        if (ch >= '0' && ch <= '9') return World.DIGITS[ch - '0'];
        int i = LETTERS.indexOf(Character.toUpperCase(ch));
        if (i >= 0) return FONT[i];
        switch (ch) {
            case ':': return new int[]{0, 2, 0, 2, 0};
            case '!': return new int[]{2, 2, 2, 0, 2};
            case '-': return new int[]{0, 0, 7, 0, 0};
            case '.': return new int[]{0, 0, 0, 0, 2};
            case '/': return new int[]{1, 1, 2, 4, 4};
            case '%': return new int[]{5, 1, 2, 4, 5};
            case '+': return new int[]{0, 2, 7, 2, 0};
            case '\'': return new int[]{2, 2, 0, 0, 0};
            default: return BLANK;
        }
    }
}
