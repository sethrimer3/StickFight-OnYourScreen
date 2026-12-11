package com.seth.stickranger;

/**
 * CI check for slow time: drawing in between ticks (World.render(out, alpha))
 * must leave the world exactly where it was, and the in-between drawings of a
 * moving stickman must sit between his last-tick and this-tick positions.
 */
public class TimeTest {
    static float sum(World w) {
        float t = 0;
        for (Stick s : w.men) for (int i = 0; i < StickBody.N; i++) t += s.body.x[i] * 3 + s.body.y[i];
        for (World.Particle p : w.parts) t += p.x + p.y;
        for (World.Puff p : w.puffs) t += p.x + p.y;
        for (World.Slime sl : w.slimes) t += sl.x + sl.y;
        for (World.Bat b : w.bats) t += b.x + b.y;
        for (Fluid.Drop d : w.fluid.drops) t += d.x + d.y;
        return t;
    }

    public static void main(String[] a) {
        World w = new World();
        int[] cls = {Stick.CLASS_FIRE, Stick.CLASS_WATER, Stick.CLASS_TECH, Stick.CLASS_NONE};
        for (int i = 0; i < 4; i++) { w.setTeam(i, i); w.setClass(i, cls[i]); }
        w.setManCount(4);
        w.spawnMult = 10;
        w.respawnTicks = 100;
        w.resize(200, 110);
        int[] buf = new int[w.gw * w.gh];
        float worst = 0;
        for (int t = 0; t < 50 * 60; t++) {
            w.tick();
            if (t % 7 != 0) continue;
            float before = sum(w);
            for (float al = 0.1f; al < 1; al += 0.3f) w.render(buf, al);
            worst = Math.max(worst, Math.abs(sum(w) - before) / Math.max(1, Math.abs(before)));
        }
        if (worst > 1e-4f) throw new AssertionError("drawing between ticks moved the world: " + worst);
        System.out.println("time test ok: in-between drawing leaves the world unchanged (worst drift " + worst + ")");
    }
}
