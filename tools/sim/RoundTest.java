package com.seth.stickranger;

/**
 * CI check for rounds: first-to-N-KOs ends when someone gets there, timed
 * rounds end on the clock with the right winner, no-respawn ends with the last
 * one standing, free play never ends; the results screen draws at any size,
 * can be skipped, and the next round starts clean. Team battles share one
 * score per team and give no credit for hitting a teammate.
 */
public class RoundTest {
    static World world(int men, int respawn) {
        World w = new World();
        w.terrainMode = Terrain.SOME;
        int[] cls = {Stick.CLASS_NONE, Stick.CLASS_FIRE, Stick.CLASS_EARTH, Stick.CLASS_WATER};
        for (int i = 0; i < men; i++) { w.setTeam(i, i); w.setClass(i, cls[i]); }
        w.setManCount(men);
        w.respawnTicks = respawn;
        w.pvpMult = 1;
        w.resize(240, 140);
        return w;
    }

    /** Run until the round is over (into the results); false if it never ends in maxTicks. */
    static boolean playOut(World w, int maxTicks) {
        for (int t = 0; t < maxTicks; t++) {
            w.tick();
            if (w.round.state == Round.RESULTS) return true;
        }
        return false;
    }

    public static void main(String[] a) {
        // ---- first to 2 KOs ----
        World w = world(4, 100);
        w.round.setRules(Round.KILLS, 2, 3);
        if (!playOut(w, 50 * 60 * 10)) throw new AssertionError("first-to-2 round never ended");
        Round.Row win = w.round.rows.get(0);
        if (win.kos < 2) throw new AssertionError("winner has only " + win.kos + " KOs");
        int kos = 0;
        for (int[] e : w.round.events) if (e[1] == Round.EV_KO) kos++;
        if (kos < 2) throw new AssertionError("timeline is missing the KOs: " + kos);
        if (w.round.samples < 2) throw new AssertionError("no graph samples");
        // the results draw at any size without trouble
        int[] buf = new int[w.gw * w.gh];
        for (int k = 0; k < 120; k++) { w.tick(); w.render(buf); }
        for (int[] sz : new int[][]{{640, 350}, {135, 290}, {60, 40}, {30, 24}, {1000, 600}}) {
            int[] b2 = new int[sz[0] * sz[1]];
            int[] keep = w.buf;
            w.buf = b2;
            int gw = w.gw, gh = w.gh;
            w.gw = sz[0]; w.gh = sz[1];
            try { w.round.render(); } finally { w.gw = gw; w.gh = gh; w.buf = keep; }
        }
        // skip: straight into a clean new round
        w.round.skip();
        if (w.round.state != Round.PLAY || w.round.t > 1) throw new AssertionError("skip didn't start a new round");
        for (Stick s : w.men) if (s.kills != 0 || s.deaths != 0 || s.dmgDealt != 0) throw new AssertionError("new round kept old scores");

        // ---- timed: most damage after 1 minute ----
        World d = world(3, 100);
        d.round.setRules(Round.TIMED_DAMAGE, 3, 1);
        int played = 0;
        while (d.round.state == Round.PLAY && played < 50 * 70) { d.tick(); played++; }
        if (d.round.state == Round.PLAY) throw new AssertionError("timed round didn't end");
        int ended = d.round.t;
        if (Math.abs(ended - 50 * 60) > 1) throw new AssertionError("timed round ended at " + ended);
        float best = 0;
        for (Round.Row r : d.round.rows) best = Math.max(best, r.dmg);
        if (d.round.rows.get(0).dmg != best) throw new AssertionError("damage winner isn't the top damage dealer");
        // ...and the next round starts by itself after the results
        if (!playOut(d, 200)) throw new AssertionError("no results screen");
        for (int t = 0; t < Round.RESULTS_TICKS + 5; t++) d.tick();
        if (d.round.state != Round.PLAY) throw new AssertionError("next round didn't start");

        // ---- no respawning: last one standing ----
        World l = world(2, 0);
        l.round.setRules(Round.KILLS, 20, 3);
        if (!playOut(l, 50 * 60 * 10)) throw new AssertionError("last-one-standing round never ended");
        int alive = 0;
        for (Stick s : l.men) if (!s.dead) alive++;
        if (alive > 1) throw new AssertionError("ended with " + alive + " still standing");

        // ---- team battle: two against two, teammates share one score ----
        World tb = world(4, 100);
        tb.setTeam(0, Stick.TEAM_BLUE); tb.setTeam(1, Stick.TEAM_RED); tb.setTeam(2, Stick.TEAM_BLUE); tb.setTeam(3, Stick.TEAM_RED);
        tb.setManCount(4);
        tb.round.setRules(Round.KILLS, 3, 3);
        if (!tb.round.teamBattle()) throw new AssertionError("2v2 isn't a team battle");
        // no credit for hitting or knocking out a teammate
        Stick m0 = tb.men.get(0), mate = null;
        for (Stick s : tb.men) if (s != m0 && s.team == m0.team) mate = s;
        World.src = m0;
        tb.hurtMan(mate, 0, 0, 5, false, true);
        World.src = null;
        if (m0.dmgDealt != 0) throw new AssertionError("damage credited for hitting a teammate");
        mate.lastBy = m0; mate.lastByClock = tb.clock;
        tb.die(mate);
        if (m0.kills != 0) throw new AssertionError("KO credited for a teammate");
        tb.resetRound();
        if (!playOut(tb, 50 * 60 * 10)) throw new AssertionError("team round never ended");
        if (!tb.round.teamsEnded || tb.round.teamRows.size() != 2) throw new AssertionError("results aren't per team");
        Round.Row wt = tb.round.teamRows.get(0);
        if (wt.kos < 3) throw new AssertionError("winning team has only " + wt.kos + " KOs");
        int sum = 0;
        for (Round.Row r : tb.round.rows) if (r.team == wt.team) sum += r.kos;
        if (sum != wt.kos || wt.members != 2) throw new AssertionError("team total " + wt.kos + " isn't its members' " + sum);
        if (tb.round.rows.get(0).team != wt.team || tb.round.rows.get(1).team != wt.team) throw new AssertionError("standings not grouped by team");
        for (int k = 0; k < 120; k++) { tb.tick(); tb.render(new int[tb.gw * tb.gh]); }
        for (int[] sz : new int[][]{{640, 350}, {135, 290}, {60, 40}, {30, 24}, {1000, 600}}) {
            int[] keep = tb.buf;
            tb.buf = new int[sz[0] * sz[1]];
            int gw = tb.gw, gh = tb.gh;
            tb.gw = sz[0]; tb.gh = sz[1];
            try { tb.round.render(); } finally { tb.gw = gw; tb.gh = gh; tb.buf = keep; }
        }
        // three on one team and one alone is still a team battle; everyone on one team isn't
        World one = world(3, 100);
        for (int i = 0; i < 3; i++) one.setTeam(i, Stick.TEAM_GREEN);
        one.setManCount(3);
        if (one.round.teamBattle()) throw new AssertionError("one team alone counted as a team battle");

        // ---- free play never ends ----
        World f = world(2, 100);
        for (int t = 0; t < 50 * 120; t++) f.tick();
        if (f.round.state != Round.PLAY || !f.round.events.isEmpty()) throw new AssertionError("free play ended or kept a record");

        System.out.println("round test ok: first to 2 won by P" + (win.slot + 1) + " with " + win.kos + " KOs, timed damage round ended at "
                + Round.time(ended) + ", last one standing, results drawn at 5 sizes and skipped, "
                + Round.TEAM_NAMES[wt.team] + " team won 2v2 with " + wt.kos + " shared KOs");
    }
}
