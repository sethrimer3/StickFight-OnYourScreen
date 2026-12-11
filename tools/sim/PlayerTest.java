package com.seth.stickranger;

/**
 * CI check for the player's stickman (desktop keyboard control) and for
 * stickmen with no weapons: walking, jumping, attacking and specials respond
 * to the keys, and fists-only fighters still get stuck in.
 */
public class PlayerTest {
    static World world(int cls, int melee, int ranged) {
        World w = new World();
        w.setTeam(0, 0); w.setTeam(1, 1);
        w.setClass(0, cls);
        w.setLoadout(0, melee, ranged);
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
        float x0 = p.waistX();
        p.inRight = true;
        for (int t = 0; t < 100; t++) w.tick();
        p.inRight = false;
        if (p.waistX() - x0 < 15 && p.edge == World.BOTTOM) throw new AssertionError("didn't walk right: " + (p.waistX() - x0));
        // jumping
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
        wf.setTeam(0, 0); wf.setTeam(1, 1);
        wf.setLoadout(0, Stick.MELEE_NONE, Stick.RANGED_NONE);
        wf.setLoadout(1, Stick.MELEE_NONE, Stick.RANGED_NONE);
        wf.setManCount(2);
        wf.spawnMult = 0;
        wf.respawnTicks = 100;
        wf.pvpMult = 0.5f;
        wf.resize(200, 90);
        for (int t = 0; t < 50 * 40; t++) wf.tick();
        float dealt = wf.men.get(0).dmgDealt + wf.men.get(1).dmgDealt;
        if (dealt <= 0) throw new AssertionError("fists-only stickmen never hit each other");
        for (Stick s : wf.men) if (s.usingRanged) throw new AssertionError("used a ranged weapon he hasn't got");
        System.out.println("player test ok: walked " + Math.round(p.waistX() - x0) + " px, fists dealt " + Math.round(dealt));
    }
}
