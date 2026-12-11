package com.seth.stickranger;

/**
 * CI check that enemies respect terrain: on lots of (tough) terrain, slimes,
 * bats and armadillos never sit inside it; slimes land on top of it and
 * armadillos climb over it.
 */
public class EnemyTerrainTest {
    public static void main(String[] a) {
        World w = new World();
        w.terrainMode = Terrain.LOTS;
        w.terrainTough = true;
        w.terrainSeed = 7;
        w.setManCount(2);
        for (int i = 0; i < 2; i++) w.setLoadout(i, Stick.MELEE_NONE, Stick.RANGED_NONE);   // dummies: enemies stay alive
        w.spawnMult = 6;
        w.maxEnemies = 20;
        int[] spr = new int[256];
        java.util.Arrays.fill(spr, 0xFF40C040);              // a plain green block: slimes need some sprite
        w.setSlimeSprite16(spr);
        w.resize(220, 140);
        int inside = 0, onTerrain = 0, climbed = 0, checks = 0;
        String where = "";
        for (int t = 0; t < 50 * 90; t++) {
            w.tick();
            for (World.Slime sl : w.slimes) {
                checks++;
                if (sl instanceof World.Armadillo) {
                    World.Armadillo ar = (World.Armadillo) sl;
                    if (w.sand.terrainAt(ar.x, ar.y) || w.sand.terrainAt(ar.bx, ar.by)) { inside++; where = "armadillo at " + ar.bx + "," + ar.by; }
                    if (ar.lift > 1) climbed++;
                } else {
                    if (w.sand.terrainAt(sl.x, sl.y) || w.sand.terrainAt(sl.cx(), sl.cy())) { inside++; where = "slime at " + sl.x + "," + sl.y; }
                    if (sl.grounded && !sl.onEdge(w)) onTerrain++;
                }
            }
            for (World.Bat b : w.bats) {
                checks++;
                if (w.sand.terrainAt(b.x, b.y)) { inside++; where = "bat at " + b.x + "," + b.y; }
            }
        }
        if (checks < 1000) throw new AssertionError("hardly any enemies: " + checks);
        if (inside > checks / 500) throw new AssertionError(inside + " of " + checks + " enemy checks inside terrain, e.g. " + where);
        if (onTerrain == 0) throw new AssertionError("no slime ever stood on terrain");
        if (climbed == 0) throw new AssertionError("no armadillo ever climbed terrain");
        System.out.println("enemy terrain ok: " + inside + "/" + checks + " inside, slimes on terrain " + onTerrain + ", armadillos climbing " + climbed);
    }
}
