package com.seth.stickranger;

import java.util.Random;

/**
 * CI check for the desktop window mode: keeps resizing a busy world (every
 * class, enemies, respawns), down to the smallest window size, and fails if
 * the simulation throws, a body blows up, or a stickman ends up outside the
 * world once it has settled.
 *
 *   args: [minW minH]   smallest size in game pixels (default 32 24, the desktop window minimum)
 */
public class ResizeTest {
    public static void main(String[] a) {
        int minW = a.length > 1 ? Integer.parseInt(a[0]) : 32, minH = a.length > 1 ? Integer.parseInt(a[1]) : 24;
        Random r = new Random(7);
        World w = new World();
        int[] cls = {Stick.CLASS_EARTH, Stick.CLASS_TECH, Stick.CLASS_FIRE, Stick.CLASS_WATER};
        for (int i = 0; i < 4; i++) { w.setTeam(i, i); w.setClass(i, cls[i]); }
        w.setManCount(4);
        w.spawnMult = 10;
        w.respawnTicks = 100;
        w.pvpMult = 0.5f;
        w.resize(200, 150);
        long ticks = 0;
        for (int round = 0; round < 160; round++) {
            int W, H;
            switch (round % 4) {
                case 0: W = minW; H = minH; break;                                  // smallest
                case 1: W = minW + r.nextInt(400); H = minH + r.nextInt(300); break;
                case 2: W = minW + r.nextInt(30); H = minH + r.nextInt(30); break;   // small
                default: W = minW + r.nextInt(60); H = minH + r.nextInt(250);        // tall and thin
            }
            // a drag-resize: many small steps toward the target size
            int sw = w.gw, sh = w.gh;
            for (int k = 1; k <= 8; k++) {
                w.resize(sw + (W - sw) * k / 8, sh + (H - sh) * k / 8);
                w.tick();
                ticks++;
            }
            int[] buf = new int[w.gw * w.gh];
            for (int t = 0; t < 250; t++) {
                w.tick();
                ticks++;
                if (t % 10 == 0) w.render(buf);
                for (Stick s : w.men) {
                    if (!s.dead && !s.body.isFinite()) throw new AssertionError("non-finite body, round " + round);
                }
            }
            for (Stick s : w.men) {
                if (s.dead || s.hidden() || s.body.dragJoint >= 0) continue;
                float x = w.manCenterX(s), y = w.manCenterY(s);
                if (x < -2 || y < -2 || x > w.gw + 2 || y > w.gh + 2)
                    throw new AssertionError("stickman outside " + w.gw + "x" + w.gh + " at " + x + "," + y + ", round " + round);
            }
        }
        System.out.println("resize test ok: " + ticks + " ticks, down to " + minW + "x" + minH);
    }
}
