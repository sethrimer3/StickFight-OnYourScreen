package com.seth.stickranger;

/**
 * CI check for living terrain: floating islands drift (and keep every cell),
 * a hand picks up a clump of an island, carries it and throws it, and the
 * throw knocks a stickman about; tough terrain can't be torn; springs pour a
 * waterfall that never floods the ground and stop when hit.
 */
public class GrabTest {
    static World world(int mode, boolean tough, long seed) {
        World w = new World();
        w.terrainMode = mode;
        w.terrainTough = tough;
        w.terrainSeed = seed;
        w.setManCount(1);
        w.setLoadout(0, Stick.MELEE_NONE, Stick.RANGED_NONE);
        w.spawnMult = 0;
        w.resize(400, 240);
        return w;
    }

    static int isleCells(World w) {
        int n = 0;
        for (int i = 0; i < w.sand.cell.length; i++) if (w.sand.cell[i] == Sand.TERRAIN && w.sand.isle[i] != 0) n++;
        return n;
    }

    public static void main(String[] a) {
        // ---- islands drift, whole ----
        World w = world(Terrain.SOME, true, 21);
        if (w.sand.isles.isEmpty()) throw new AssertionError("no floating islands");
        int cells = isleCells(w);
        int moved = 0;
        for (int t = 0; t < 50 * 60; t++) {
            w.tick();
            if (t % 100 == 0) for (Sand.Isle s : w.sand.isles) if (s.ox != 0 || s.oy != 0) moved++;
        }
        if (moved == 0) throw new AssertionError("islands never drifted");
        if (isleCells(w) != cells) throw new AssertionError("a drifting island lost cells: " + cells + " -> " + isleCells(w));

        // ---- tough terrain can't be torn off, loose sand still can ----
        Sand.Isle is = w.sand.isles.get(0);
        int ci = is.cells[is.n / 2];
        float ix = ci % w.gw, iy = ci / w.gw;
        if (w.grabTerrain(ix, iy)) throw new AssertionError("tore tough terrain");
        for (int x = 190; x < 200; x++) w.sand.place(5 * w.gw + x, Sand.LOOSE, World.BOTTOM, (byte) 0, World.NO_TEAM, 0);
        if (!w.grabTerrain(195, 5)) throw new AssertionError("couldn't pick up loose sand from tough terrain");
        w.releaseTerrain();

        // ---- tear a clump off an island, carry it, throw it at a stickman ----
        World g = world(Terrain.SOME, false, 21);
        g.terrainDrift = 0;
        Sand.Isle isl = g.sand.isles.get(0);
        int c0 = isl.cells[isl.n / 2];
        float gx = c0 % g.gw, gy = c0 / g.gw;
        int before = isleCells(g);
        g.grabSize = 5;
        if (!g.grabTerrain(gx, gy)) throw new AssertionError("couldn't grab an island");
        int taken = before - isleCells(g);
        if (taken < 20) throw new AssertionError("hardly any terrain picked up: " + taken);
        Stick man = g.men.get(0);
        g.spawnMan(man, 330, g.maxY, World.BOTTOM);
        float hx = gx, hy = gy;
        for (int t = 0; t < 40; t++) {                       // carry it over to above him
            float ax = man.waistX(), ay = man.waistY() - 30;
            hx += (ax - hx) * 0.15f; hy += (ay - hy) * 0.15f;
            g.moveTerrainGrab(hx, hy);
            g.tick();
        }
        float mx = 0, my = 0; int m = 0;
        for (Sand.Grain gr : g.sand.free) if (gr.ctl == g.sand.hand) { mx += gr.x; my += gr.y; m++; }
        if (m < taken / 2) throw new AssertionError("dropped most of it on the way: " + m + " of " + taken);
        mx /= m; my /= m;
        if (Math.hypot(mx - hx, my - hy) > 6) throw new AssertionError("clump didn't follow the hand: " + mx + "," + my + " vs " + hx + "," + hy);
        man.invuln = 0;
        float hp = man.hp;
        for (int t = 0; t < 4; t++) {                        // fling it down at him
            hx += (man.waistX() - hx) * 0.5f; hy += 5;
            g.moveTerrainGrab(hx, hy);
            g.tick();
        }
        g.releaseTerrain();
        if (g.holdingTerrain()) throw new AssertionError("still holding after letting go");
        for (int t = 0; t < 200; t++) g.tick();
        if (man.hp >= hp && !man.dead) throw new AssertionError("the thrown clump didn't hit him");
        int stillFlying = 0;
        for (Sand.Grain gr : g.sand.free) if (gr.mode == Sand.BOUND) stillFlying++;
        if (stillFlying > 0) throw new AssertionError(stillFlying + " grains still stuck to the hand");

        // ---- springs: a waterfall that doesn't flood, and stops when hit ----
        World s = world(Terrain.LOTS, false, 8);
        s.terrainDrift = 0;
        boolean opened = false;
        for (int k = 0; k < 5 && !opened; k++) opened = s.fluid.openSpring();
        if (!opened) throw new AssertionError("nowhere for a spring");
        Fluid.Spring sp = s.fluid.springs.get(0);
        sp.life = 50 * 60;
        int maxCells = 0, maxDrops = 0;
        for (int t = 0; t < 50 * 40; t++) {
            s.tick();
            maxCells = Math.max(maxCells, s.fluid.occN);
            maxDrops = Math.max(maxDrops, s.fluid.drops.size());
        }
        if (maxDrops < 30) throw new AssertionError("hardly any waterfall: " + maxDrops + " drops");
        int water = 0;
        for (int i = 0; i < s.fluid.type.length; i++) if (s.fluid.type[i] == Fluid.WATER) water++;
        if (water > 400) throw new AssertionError("the waterfall is flooding: " + water + " water cells");
        s.sand.hit(sp.mx, sp.my, World.NO_TEAM, 2);
        for (int t = 0; t < 60; t++) s.tick();
        if (s.fluid.springs.contains(sp)) throw new AssertionError("spring kept running after being hit");
        System.out.println("grab test ok: islands drift whole (" + cells + " cells), tore off " + taken + " cells and threw them, "
                + "waterfall peaked at " + maxDrops + " drops / " + water + " water cells, stopped when hit");
    }
}
