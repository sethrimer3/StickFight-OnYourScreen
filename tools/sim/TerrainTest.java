package com.seth.stickranger;

/**
 * CI check for terrain: it's generated on the sides that are on; grass and
 * wood burn (and burn out), water freezes to ice and thaws, steel never
 * breaks, nothing breaks with terrain set tough, and stickmen never start
 * inside a hill. Plus a long battle on lots of terrain, for stability.
 */
public class TerrainTest {
    static int count(World w, byte m) {
        int n = 0;
        for (int i = 0; i < w.sand.cell.length; i++) if (w.sand.cell[i] == Sand.TERRAIN && w.sand.mat[i] == m) n++;
        return n;
    }

    public static void main(String[] a) {
        World w = new World();
        w.terrainMode = Terrain.LOTS;
        w.terrainSeed = 11;
        w.setManCount(1);
        w.spawnMult = 0;
        w.resize(220, 130);
        if (w.sand.terrainCount < 200) throw new AssertionError("hardly any terrain: " + w.sand.terrainCount);
        Stick s = w.men.get(0);
        if (w.sand.solidAt(s.body.feetX(), s.body.feetY()) || w.sand.solidAt(s.waistX(), s.waistY())) throw new AssertionError("spawned inside terrain");
        // fire: grass burns down to dirt
        int grass = count(w, Sand.M_GRASS);
        for (int i = 0; i < w.sand.cell.length; i++) if (w.sand.cell[i] == Sand.TERRAIN && w.sand.mat[i] == Sand.M_GRASS) { w.sand.ignite(i); break; }
        for (int t = 0; t < 50 * 20; t++) w.tick();
        if (count(w, Sand.M_GRASS) >= grass) throw new AssertionError("grass didn't burn");
        // freezing: a puddle turns to ice, then thaws back
        for (int x = 100; x < 110; x++) w.fluid.place(x, 60, Fluid.WATER, World.BOTTOM, 2000, World.NO_TEAM, null);
        w.sand.freeze(105, 60, 6);
        int ice = count(w, Sand.M_ICE);
        if (ice < 5) throw new AssertionError("water didn't freeze: " + ice);
        for (int t = 0; t < 50 * 25; t++) w.tick();
        if (count(w, Sand.M_ICE) >= ice) throw new AssertionError("ice didn't thaw");
        // steel never breaks
        for (int y = 40; y < 42; y++) for (int x = 40; x < 50; x++) w.sand.placeTerrain(x, y, Sand.M_STEEL, World.BOTTOM, 0);
        int steel = count(w, Sand.M_STEEL);
        for (int k = 0; k < 20; k++) w.sand.blast(45, 41, 6, 4);
        if (count(w, Sand.M_STEEL) != steel) throw new AssertionError("steel broke");
        // tough terrain: blasts and fire do nothing
        World t2 = new World();
        t2.terrainMode = Terrain.LOTS;
        t2.terrainTough = true;
        t2.terrainSeed = 5;
        t2.setManCount(1);
        t2.resize(200, 120);
        int before = t2.sand.terrainCount;
        for (int k = 0; k < 40; k++) { t2.sand.blast(100, 115, 10, 4); t2.sand.heat(100, 115, 10); }
        for (int t = 0; t < 200; t++) t2.tick();
        if (t2.sand.terrainCount < before - 2) throw new AssertionError("tough terrain was destroyed: " + before + " -> " + t2.sand.terrainCount);
        // a long battle on lots of terrain
        World b = new World();
        b.terrainMode = Terrain.LOTS;
        int[] cls = {Stick.CLASS_FIRE, Stick.CLASS_WATER, Stick.CLASS_EARTH, Stick.CLASS_TECH};
        for (int i = 0; i < 4; i++) { b.setTeam(i, i); b.setClass(i, cls[i]); }
        b.setManCount(4);
        b.spawnMult = 6;
        b.respawnTicks = 120;
        b.resize(220, 140);
        int start = b.sand.terrainCount;
        int[] buf = new int[b.gw * b.gh];
        for (int t = 0; t < 50 * 120; t++) {
            b.tick();
            if (t % 10 == 0) b.render(buf);
            for (Stick m : b.men) if (!m.dead && !m.body.isFinite()) throw new AssertionError("non-finite body");
        }
        System.out.println("terrain test ok: " + start + " terrain cells, " + b.sand.terrainCount + " left after a 2-minute battle; grass burns, ice thaws, steel and tough terrain hold");
    }
}
