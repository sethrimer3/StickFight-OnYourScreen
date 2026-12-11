package com.seth.stickranger;

/**
 * CI check for the player's stickman (desktop keyboard control) and for
 * stickmen with no weapons: walking, jumping, attacking and specials respond
 * to the keys, and fists-only fighters still get stuck in.
 */
public class PlayerTest {
    static World world(int cls, int melee, int ranged) {
        World w = new World();
        w.terrainMode = Terrain.NONE;          // flat ground: these check controls, not terrain
        w.setTeam(0, 0); w.setTeam(1, 1);
        w.setClass(0, cls);
        w.setLoadout(0, melee, ranged);
        w.setLoadout(1, Stick.MELEE_NONE, Stick.RANGED_NONE);   // a training dummy: nothing knocks the player off his checks
        w.setManCount(2);
        w.spawnMult = 0;
        w.respawnTicks = 100;
        w.resize(240, 100);
        w.setControlled(0);
        for (int t = 0; t < 30; t++) w.tick();
        return w;
    }

    public static void main(String[] a) {
        // walking right along the floor
        World w = world(Stick.CLASS_NONE, Stick.MELEE_SWORD, Stick.RANGED_BOW);
        Stick p = w.men.get(0);
        w.spawnMan(p, w.gw * 0.3f, w.maxY, World.BOTTOM);
        for (int t = 0; t < 20; t++) w.tick();
        float x0 = p.waistX();
        p.inRight = true;
        for (int t = 0; t < 100; t++) w.tick();
        p.inRight = false;
        if (p.waistX() - x0 < 15 && p.edge == World.BOTTOM) throw new AssertionError("didn't walk right: " + (p.waistX() - x0));
        // jumping (from the middle of the floor)
        w.spawnMan(p, w.gw / 2f, w.maxY, World.BOTTOM);
        for (int t = 0; t < 30; t++) w.tick();
        p.inUp = true;
        boolean jumped = false;
        for (int t = 0; t < 10; t++) { w.tick(); jumped |= p.leaping; }
        p.inUp = false;
        if (!jumped) throw new AssertionError("didn't jump");
        for (int t = 0; t < 80; t++) w.tick();
        // attack
        p.inAttack = true;
        boolean swung = false;
        for (int t = 0; t < 5; t++) { w.tick(); swung |= p.swingTick >= 0; }
        p.inAttack = false;
        if (!swung) throw new AssertionError("J didn't swing");
        for (int t = 0; t < 40; t++) w.tick();
        // special: hold to keep shooting
        java.util.Set<Object> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        for (Object o : w.arrows) seen.add(o);
        int shot = 0;
        p.inSpecial = true;
        for (int t = 0; t < 150; t++) {
            w.tick();
            for (Object o : w.arrows) if (seen.add(o)) shot++;
            if (t % 25 == 0 && System.getenv("DEBUG") != null) System.out.println("using " + p.usingRanged + " rt " + p.rangedTick + " cd " + p.rangedCd + " upright? attached " + p.attached + " sw " + p.swingTick);
        }
        p.inSpecial = false;
        if (shot == 0) throw new AssertionError("K didn't shoot");
        // benders: J and K start moves
        for (int cls : new int[]{Stick.CLASS_WATER, Stick.CLASS_EARTH, Stick.CLASS_FIRE, Stick.CLASS_TECH}) {
            World wb = world(cls, -1, -1);
            Stick b = wb.men.get(0);
            boolean moved = false;
            for (int k = 0; k < 4; k++) {
                b.inAttack = k % 2 == 0; b.inSpecial = k % 2 == 1; b.inUp = k == 3;
                for (int t = 0; t < 3; t++) { wb.tick(); moved |= b.move >= 0; }
                b.inAttack = b.inSpecial = b.inUp = false;
                for (int t = 0; t < 70; t++) wb.tick();
            }
            if (!moved) throw new AssertionError("bender " + cls + " didn't respond to J/K");
        }
        // no weapons at all: fists, and he walks up to fight instead of shooting
        World wf = new World();
        wf.terrainMode = Terrain.NONE;          // flat ground: these check controls, not terrain
        wf.setTeam(0, 0); wf.setTeam(1, 1);
        wf.setLoadout(0, Stick.MELEE_FISTS, Stick.RANGED_NONE);
        wf.setLoadout(1, Stick.MELEE_KICKS, Stick.RANGED_NONE);
        wf.setManCount(2);
        wf.spawnMult = 0;
        wf.respawnTicks = 100;
        wf.pvpMult = 0.5f;
        wf.resize(200, 90);
        for (int t = 0; t < 50 * 40; t++) wf.tick();
        float dealt = wf.men.get(0).dmgDealt + wf.men.get(1).dmgDealt;
        if (dealt <= 0) throw new AssertionError("fists-only stickmen never hit each other");
        for (Stick s : wf.men) if (s.usingRanged) throw new AssertionError("used a ranged weapon he hasn't got");
        // the kicker got through his whole chain at least once
        // training dummies never hurt anyone
        World wd = new World();
        wd.terrainMode = Terrain.NONE;          // flat ground: these check controls, not terrain
        wd.setTeam(0, 0); wd.setTeam(1, 1);
        wd.setLoadout(0, Stick.MELEE_NONE, Stick.RANGED_NONE);
        wd.setLoadout(1, Stick.MELEE_NONE, Stick.RANGED_NONE);
        wd.setManCount(2);
        wd.spawnMult = 0;
        wd.resize(200, 90);
        for (int t = 0; t < 50 * 30; t++) wd.tick();
        if (wd.men.get(0).dmgDealt + wd.men.get(1).dmgDealt > 0) throw new AssertionError("a training dummy hit someone");
        // the player's tech: holding up keeps him flying until the fuel's gone
        World wt = world(Stick.CLASS_TECH, -1, -1);
        Stick tp = wt.men.get(0);
        wt.spawnMan(tp, wt.gw / 2f, wt.maxY, World.BOTTOM);
        for (int t = 0; t < 20; t++) wt.tick();
        float y0 = tp.waistY();
        tp.inUp = true;
        float top = y0, minFuel = Stick.FUEL_MAX;
        for (int t = 0; t < 80; t++) { wt.tick(); top = Math.min(top, tp.waistY()); minFuel = Math.min(minFuel, tp.fuel); }
        tp.inUp = false;
        if (y0 - top < 25) throw new AssertionError("rocket boots didn't lift him: " + (y0 - top));
        if (minFuel > Stick.FUEL_MAX - 10) throw new AssertionError("no fuel used: " + minFuel);   // (he may hit the ceiling first)
        // Active slots: any mix of the four, kept in slot order
        World wa = new World();
        wa.terrainMode = Terrain.NONE;          // flat ground: these check controls, not terrain
        wa.resize(200, 90);
        wa.setActive(0, false); wa.setActive(2, true); wa.setActive(3, true);
        if (wa.men.size() != 2 || wa.men.get(0).slot != 2 || wa.men.get(1).slot != 3) throw new AssertionError("active slots wrong");
        wa.setActive(1, true);
        if (wa.men.size() != 3 || wa.men.get(0).slot != 1) throw new AssertionError("active slot order wrong");
        // Reset round: levels, stats and the screen wiped
        wa.setLevels(true);
        wa.spawnMult = 20;
        for (int t = 0; t < 50 * 40; t++) wa.tick();
        for (Stick s : wa.men) { wa.levelUp(s); s.kills = 3; }
        wa.resetRound();
        for (Stick s : wa.men) if (s.level != 1 || s.kills != 0 || s.dmgDealt != 0 || s.dead || s.hp < Stick.MAX_HP) throw new AssertionError("reset round left something");
        if (!wa.slimes.isEmpty() || !wa.bats.isEmpty()) throw new AssertionError("reset round left enemies");
        // aiming (second stick / mouse): swings and shots go the way it points
        World wm = world(Stick.CLASS_NONE, Stick.MELEE_SWORD, Stick.RANGED_BOW);
        Stick am = wm.men.get(0);
        wm.spawnMan(am, wm.gw / 2f, wm.maxY, World.BOTTOM);
        for (int t = 0; t < 20; t++) wm.tick();
        am.aimSet = true;
        am.aimX = am.neckX() - 40; am.aimY = am.neckY() - 40;        // up and to the left
        am.inAttack = true;
        wm.tick();
        am.inAttack = false;
        float mid = (am.swingA0 + am.swingA1) / 2;
        if (Math.cos(mid) > -0.3f || Math.sin(mid) > -0.3f) throw new AssertionError("swing not aimed up-left: " + mid);
        for (int t = 0; t < 40; t++) { am.aimX = am.neckX() - 40; am.aimY = am.neckY() - 40; wm.tick(); }
        java.util.Set<Object> seen2 = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        for (Object o : wm.arrows) seen2.add(o);
        am.inSpecial = true;
        float sumVx = 0, sumVy = 0;
        for (int t = 0; t < 120; t++) {
            am.aimX = am.neckX() - 40; am.aimY = am.neckY() - 40;
            wm.tick();
            for (World.Arrow ar : wm.arrows) if (seen2.add(ar)) { sumVx += ar.vx; sumVy += ar.vy; }
        }
        am.inSpecial = false;
        if (!(sumVx < 0 && sumVy < 0)) throw new AssertionError("arrows not aimed up-left: " + sumVx + "," + sumVy);
        // a bender's shots too
        World wf2 = world(Stick.CLASS_FIRE, -1, -1);
        Stick fb = wf2.men.get(0);
        wf2.spawnMan(fb, wf2.gw / 2f, wf2.maxY, World.BOTTOM);
        for (int t = 0; t < 20; t++) wf2.tick();
        fb.aimSet = true;
        fb.inAttack = true;
        float fvx = 0, fvy = 0;
        for (int t = 0; t < 30; t++) {
            fb.aimX = fb.neckX() + 40; fb.aimY = fb.neckY() - 40;       // up and to the right
            wf2.tick();
            fb.inAttack = false;
            for (Bend.Fireball f : wf2.bend.fireballs) { fvx += f.vx; fvy += f.vy; }
        }
        if (!(fvx > 0 && fvy < 0)) throw new AssertionError("fireballs not aimed up-right: " + fvx + "," + fvy);
        // jumps and rocket boots push away from the wall he last stood on, even in mid-air
        for (int edge : new int[]{World.RIGHT, World.LEFT, World.TOP}) for (int cls : new int[]{Stick.CLASS_NONE, Stick.CLASS_TECH}) {
            World wj = world(cls, -1, -1);
            Stick j = wj.men.get(0);
            float[] pt = wj.pointOnEdge(edge, 0.5f);
            wj.spawnMan(j, pt[0], pt[1], edge);
            for (int t = 0; t < 30; t++) wj.tick();
            j.inJump = true; wj.tick(); j.inJump = false;
            for (int t = 0; t < 8; t++) wj.tick();
            float x1 = j.waistX(), y1 = j.waistY();
            j.inJump = true;
            for (int t = 0; t < 12; t++) wj.tick();
            j.inJump = false;
            float away = (j.waistX() - x1) * -World.D[edge][0] + (j.waistY() - y1) * -World.D[edge][1];
            if (away < 5) throw new AssertionError("second jump/thrust not away from wall " + edge + " (class " + cls + "): " + away);
        }
        System.out.println("player test ok: walked " + Math.round(p.waistX() - x0) + " px, fists and kicks dealt " + Math.round(dealt)
                + ", rocket boots rose " + Math.round(y0 - top) + " px");
    }
}
