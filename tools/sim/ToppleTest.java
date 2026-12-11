package com.seth.stickranger;

/**
 * CI check for falling terrain (Topple): freshly generated terrain stays put;
 * a tower cut through near its foot falls over; a loose boulder rolls down a
 * slope (and turns as it goes); an island whose crystal is smashed comes
 * down; nothing's lost or blows up on the way.
 *
 *   java ... ToppleTest frames   also saves tower and boulder frames to tools/sim/out_topple
 */
public class ToppleTest {
    static String out;

    static World flat(int W, int H) {
        World w = new World();
        w.terrainMode = Terrain.NONE;
        w.setManCount(0);
        w.spawnMult = 0;
        w.resize(W, H);
        return w;
    }

    static int count(World w, byte m) {
        int n = 0;
        for (int i = 0; i < w.sand.cell.length; i++) if ((w.sand.cell[i] == Sand.TERRAIN || w.sand.cell[i] == Sand.BODY) && w.sand.mat[i] == m) n++;
        return n;
    }

    static void run(World w, int ticks, String name) throws Exception {
        int[] buf = new int[w.gw * w.gh];
        for (int t = 0; t < ticks; t++) {
            w.tick();
            if (t % 3 == 0) w.render(buf);
            for (Topple.Body b : w.sand.topple.bodies)
                if (!Float.isFinite(b.x) || !Float.isFinite(b.y) || !Float.isFinite(b.a)) throw new AssertionError(name + ": non-finite body");
            if (out != null && t % 4 == 0) Sim.save(w, buf, String.format("%s/%s_%04d.png", out, name, t / 4));
        }
    }

    public static void main(String[] a) throws Exception {
        if (a.length > 0 && a[0].equals("frames")) { out = "tools/sim/out_topple"; new java.io.File(out).mkdirs(); }

        // ---- generated terrain holds itself up ----
        for (int seed = 1; seed <= 12; seed++) {
            World w = new World();
            w.terrainMode = Terrain.LOTS;
            w.terrainSeed = seed;
            w.setManCount(1);
            w.spawnMult = 0;
            w.terrainDrift = 0;
            w.resize(220, 130);
            int before = w.sand.terrainCount;
            for (int t = 0; t < 60; t++) w.tick();
            if (!w.sand.topple.bodies.isEmpty() || w.sand.terrainCount < before * 0.99f)
                throw new AssertionError("seed " + seed + ": fresh terrain fell: " + w.sand.topple.made + " bodies, " + before + " -> " + w.sand.terrainCount);
        }

        // ---- every level's maps hold themselves up too ----
        for (int lv = 0; lv < Level.ALL.length; lv++)
            for (int seed = 1; seed <= 6; seed++) {
                World w = new World();
                w.setManCount(0);
                w.resize(seed % 2 == 0 ? 192 : 120, seed % 2 == 0 ? 108 : 256);
                w.setTerrain(Level.FIRST + lv, false);
                w.replay(seed * 7919);
                int before = w.sand.terrainCount;
                for (int t = 0; t < 30; t++) w.tick();
                if (w.sand.topple.made > 0)
                    throw new AssertionError(Level.ALL[lv].name + " seed " + seed * 7919 + ": " + w.sand.topple.made + " pieces fell at the start (" + before + " cells)");
            }

        // ---- a top-heavy tower, cut near its foot, falls over ----
        {
            World w = flat(160, 120);
            Sand s = w.sand;
            for (int y = 30; y < 120; y++) for (int x = 60; x < 66; x++) s.placeTerrain(x, y, Sand.M_ROCK, World.BOTTOM, (x + y) & 3);
            for (int y = 30; y < 37; y++) for (int x = 66; x < 90; x++) s.placeTerrain(x, y, Sand.M_ROCK, World.BOTTOM, (x + y) & 3);
            run(w, 20, "tower");
            if (s.topple.made != 0) throw new AssertionError("standing tower fell");
            for (int y = 100; y < 102; y++) for (int x = 60; x < 66; x++) s.breakCell(y * s.gw + x, 0, 0);
            int rock = count(w, Sand.M_ROCK);
            run(w, 50 * 12, "tower");
            if (s.topple.made < 1) throw new AssertionError("cut tower didn't come loose");
            if (!s.topple.bodies.isEmpty()) throw new AssertionError("tower never settled");
            int high = 0;
            for (int y = 0; y < 70; y++) for (int x = 0; x < s.gw; x++) if (s.cell[y * s.gw + x] == Sand.TERRAIN) high++;
            if (high > 20) throw new AssertionError("tower top didn't fall over: " + high + " cells still high up");
            int after = count(w, Sand.M_ROCK);
            if (after < rock * 0.85f) throw new AssertionError("tower lost too much on the way down: " + rock + " -> " + after);
            System.out.println("tower: " + rock + " rock cells -> " + after + " after toppling");
        }

        // ---- a boulder rolls down a slope ----
        {
            World w = flat(200, 110);
            Sand s = w.sand;
            for (int x = 0; x < 200; x++) {
                int h = Math.max(4, Math.round(70 - x * 0.33f));
                for (int v = 0; v < h; v++) s.placeTerrain(x, 109 - v, v == h - 1 ? Sand.M_GRASS : Sand.M_DIRT, World.BOTTOM, (x * 7 + v) & 3);
            }
            int bx = 24, by = 109 - 70 + 8 - 8 - 8;
            for (int oy = -6; oy <= 6; oy++) for (int ox = -6; ox <= 6; ox++)
                if (ox * ox + oy * oy <= 36) s.placeTerrain(bx + ox, by + oy, Sand.M_ROCK, World.BOTTOM, (ox * 3 + oy) & 3);
            float spin = 0;
            int[] buf = new int[w.gw * w.gh];
            for (int t = 0; t < 50 * 10; t++) {
                w.tick();
                if (out != null && t % 4 == 0) { w.render(buf); Sim.save(w, buf, String.format("%s/boulder_%04d.png", out, t / 4)); }
                for (Topple.Body b : s.topple.bodies) spin = Math.max(spin, Math.abs(b.a));
            }
            long sx = 0; int n = 0;
            for (int i = 0; i < s.cell.length; i++) if ((s.cell[i] == Sand.TERRAIN || s.cell[i] == Sand.BODY) && s.mat[i] == Sand.M_ROCK) { sx += i % s.gw; n++; }
            float cx = n == 0 ? 0 : sx / (float) n;
            if (n < 100) throw new AssertionError("boulder fell apart: " + n);
            if (cx < bx + 30) throw new AssertionError("boulder didn't roll downhill: x " + bx + " -> " + cx);
            if (spin < 1.5f) throw new AssertionError("boulder slid instead of rolling: turned " + spin);
            System.out.println("boulder: rolled from x " + bx + " to " + Math.round(cx) + ", turning " + String.format("%.1f", spin) + " rad");
        }

        // ---- smash an island's crystal and it falls ----
        {
            World w = new World();
            w.terrainMode = Terrain.LOTS;
            w.terrainSeed = 3;
            w.setManCount(1);
            w.spawnMult = 0;
            w.resize(220, 130);
            Sand s = w.sand;
            if (s.isles.isEmpty()) throw new AssertionError("no islands to test");
            int crystals = count(w, Sand.M_CRYSTAL);
            if (crystals < s.isles.size()) throw new AssertionError("islands without crystals");
            for (int i = 0; i < s.cell.length; i++) if (s.cell[i] == Sand.TERRAIN && s.mat[i] == Sand.M_CRYSTAL) s.breakCell(i, 0, 0);
            for (int t = 0; t < 10; t++) w.tick();
            if (s.topple.made < 1) throw new AssertionError("islands didn't fall without their crystals");
            for (int t = 0; t < 50 * 20; t++) w.tick();
            System.out.println("islands: " + s.topple.made + " fell, " + s.topple.settled + " settled, " + s.topple.bodies.size() + " still moving");
        }
        System.out.println("topple test ok");
    }
}
