package com.seth.stickranger;

/**
 * CI check for screen sides and home sides: with sides switched off, no
 * stickman or armadillo ever stands on them; a stickman put on a side keeps
 * going back to it (and doesn't, when that option is off).
 */
public class SidesTest {
    public static void main(String[] a) {
        World w = new World();
        int[] cls = {Stick.CLASS_TECH, Stick.CLASS_EARTH, Stick.CLASS_NONE, Stick.CLASS_FIRE};
        for (int i = 0; i < 4; i++) { w.setTeam(i, i); w.setClass(i, cls[i]); }
        w.setManCount(4);
        w.spawnMult = 8;
        w.respawnTicks = 100;
        w.resize(200, 120);
        w.setEdge(World.TOP, false);
        w.setEdge(World.LEFT, false);
        w.spawnArmadillo();
        long onOff = 0, attachedTicks = 0;
        for (int t = 0; t < 50 * 120; t++) {
            if (t % 600 == 0) w.spawnArmadillo();
            w.tick();
            for (Stick s : w.men) {
                if (s.dead || !s.attached) continue;
                attachedTicks++;
                if (!w.edgeOn[s.edge]) onOff++;
            }
            for (World.Slime sl : w.slimes)
                if (sl instanceof World.Armadillo && !w.edgeOn[sl.floor]) throw new AssertionError("armadillo on a switched-off side");
        }
        if (onOff > 0) throw new AssertionError(onOff + " ticks standing on a switched-off side");
        // home sides: put on the right wall, dropped on the floor, he goes back
        int back = 0;
        for (int trial = 0; trial < 6; trial++) {
            World h = new World();
            h.rnd.setSeed(trial);
            h.setManCount(1);
            h.spawnMult = 0;
            h.resize(150, 220);
            Stick s = h.men.get(0);
            h.spawnMan(s, h.maxX, h.maxY * 0.5f, World.RIGHT);
            s.homeEdge = World.RIGHT;
            for (int t = 0; t < 20; t++) h.tick();
            h.spawnMan(s, h.gw * 0.3f, h.maxY, World.BOTTOM);
            int t;
            for (t = 0; t < 50 * 40; t++) { h.tick(); if (s.attached && s.edge == World.RIGHT) break; }
            if (t < 50 * 40) back++;
        }
        if (back < 5) throw new AssertionError("only " + back + "/6 made it back to their side");
        // placing him with stay-put off sets no home
        World o = new World();
        o.stayPut = false;
        o.setManCount(1);
        o.resize(150, 100);
        Stick p = o.men.get(0);
        o.grab(p, p.waistX(), p.waistY());
        for (int t = 0; t < 30; t++) { o.moveGrab(p, o.gw / 2f, 0); o.tick(); }
        o.release(p);
        if (p.homeEdge >= 0) throw new AssertionError("got a home side with stay-put off");
        System.out.println("sides test ok: " + attachedTicks + " attached ticks, none on switched-off sides; " + back + "/6 went home");
    }
}
