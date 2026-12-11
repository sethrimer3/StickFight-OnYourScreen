package com.seth.stickranger;

/**
 * CI check for armadillos: one rolls right round the screen (all four walls,
 * smoothly through the corners, never leaving the screen), shrugs off hits
 * while it's a ball, and can be killed when it isn't.
 */
public class ArmadilloTest {
    public static void main(String[] a) {
        World w = new World();
        w.terrainMode = Terrain.NONE;          // flat ground: these check controls, not terrain
        w.setManCount(1);
        w.setLoadout(0, Stick.MELEE_NONE, Stick.RANGED_NONE);   // a dummy: it won't fight back
        w.spawnMult = 0;
        w.resize(160, 100);
        for (int t = 0; t < 10; t++) w.tick();
        w.spawnArmadillo();
        World.Armadillo arm = null;
        for (World.Slime sl : w.slimes) if (sl instanceof World.Armadillo) arm = (World.Armadillo) sl;
        if (arm == null) throw new AssertionError("no armadillo spawned");
        boolean[] walls = new boolean[4];
        float maxJump = 0, px = arm.bx, py = arm.by;
        int rollTicks = 0, shieldedHits = 0;
        for (int t = 0; t < 50 * 120; t++) {
            if (arm.state == World.Armadillo.ROLL) {
                rollTicks++;
                int hp = arm.hp;
                arm.hurtCd = 0;
                arm.hit(3, 1, 0);
                if (arm.hp != hp) throw new AssertionError("hurt while rolled up");
                shieldedHits++;
            }
            w.tick();
            if (!w.slimes.contains(arm)) throw new AssertionError("armadillo vanished");
            walls[arm.floor] = true;
            maxJump = Math.max(maxJump, (float) Math.hypot(arm.bx - px, arm.by - py));
            px = arm.bx; py = arm.by;
            if (arm.bx < w.minC || arm.bx > w.maxX || arm.by < w.minC || arm.by > w.maxY) throw new AssertionError("left the screen");
        }
        for (int e = 0; e < 4; e++) if (!walls[e]) throw new AssertionError("never reached wall " + e);
        if (rollTicks == 0) throw new AssertionError("never rolled");
        if (maxJump > 3.5f) throw new AssertionError("jerky movement: " + maxJump + " px in one tick");
        // and it can be killed when it's walking
        while (arm.state != World.Armadillo.WALK) w.tick();
        for (int k = 0; k < 20 && arm.hp > 0; k++) { arm.hurtCd = 0; arm.hit(3, 1, 0); arm.state = World.Armadillo.WALK; }
        w.tick();
        if (w.slimes.contains(arm)) throw new AssertionError("couldn't be killed");
        System.out.println("armadillo test ok: rolled " + rollTicks + " ticks round all 4 walls, max step " + String.format("%.1f", maxJump)
                + " px, " + shieldedHits + " hits shrugged off");
    }
}
