package com.seth.stickranger;

/**
 * CI check: runs several minutes of mixed battles headless (every class, four
 * teams, enemies spawning fast, respawns on) and fails if any stickman's
 * physics blows up or the simulation throws.
 */
public class SmokeTest {
    public static void main(String[] a) {
        int[][] setups = {
                {Stick.CLASS_NONE, Stick.CLASS_WATER, Stick.CLASS_EARTH, Stick.CLASS_FIRE},
                {Stick.CLASS_TECH, Stick.CLASS_NONE, Stick.CLASS_TECH, Stick.CLASS_FIRE},
                {Stick.CLASS_NONE, Stick.CLASS_NONE, Stick.CLASS_NONE, Stick.CLASS_NONE},
        };
        long ticks = 0;
        for (int[] classes : setups) {
            World w = new World();
            for (int i = 0; i < 4; i++) { w.setTeam(i, i); w.setClass(i, classes[i]); }
            w.setManCount(4);
            w.spawnMult = 10;
            w.respawnTicks = 150;
            w.pvpMult = 0.5f;
            w.resize(135, 290);
            int[] buf = new int[w.gw * w.gh];
            for (int t = 0; t < 50 * 90; t++) {
                w.tick();
                if (t % 10 == 0) w.render(buf);
                for (Stick s : w.men) {
                    if (!s.dead && !s.body.isFinite()) throw new AssertionError("non-finite body at tick " + t);
                }
                ticks++;
            }
        }
        System.out.println("smoke test ok: " + ticks + " ticks");
    }
}
