package com.seth.stickranger;

/**
 * CI check for level ups: long battles with levels on (every class, enemies
 * spawning fast). Fails if the simulation throws or blows up, if nobody ever
 * levels, or if levels show up while the option is off.
 */
public class LevelTest {
    public static void main(String[] a) {
        int[][] setups = {
                {Stick.CLASS_NONE, Stick.CLASS_NONE, Stick.CLASS_NONE, Stick.CLASS_NONE},
                {Stick.CLASS_NONE, Stick.CLASS_EARTH, Stick.CLASS_FIRE, Stick.CLASS_TECH},
                {Stick.CLASS_WATER, Stick.CLASS_NONE, Stick.CLASS_EARTH, Stick.CLASS_NONE},
        };
        int levels = 0, maxLevel = 1;
        StringBuilder report = new StringBuilder();
        for (int[] classes : setups) {
            World w = new World();
            w.setLevels(true);
            for (int i = 0; i < 4; i++) { w.setTeam(i, i); w.setClass(i, classes[i]); }
            w.setManCount(4);
            w.spawnMult = 12;
            w.respawnTicks = 150;
            w.pvpMult = 0.6f;
            w.resize(200, 140);
            int[] buf = new int[w.gw * w.gh];
            for (int t = 0; t < 50 * 180; t++) {
                w.tick();
                if (t % 10 == 0) w.render(buf);
                for (Stick s : w.men) {
                    if (!s.dead && !s.body.isFinite()) throw new AssertionError("non-finite body at tick " + t);
                }
            }
            for (Stick s : w.men) {
                levels += s.level - 1;
                maxLevel = Math.max(maxLevel, s.level);
                report.append(String.format("  cls %d lvl %d: melee x%.2f rate x%.2f len x%.2f heal x%.2f | ranged x%.2f rate x%.2f proj x%.2f +%d | bend x%.2f rate x%.2f%n",
                        s.cls, s.level, s.mMeleeDmg, s.mMeleeRate, s.mLen, s.mHeal, s.mRangedDmg, s.mRangedRate, s.mProjSpeed, s.extraProj, s.mBendDmg, s.mBendRate));
            }
            w.setLevels(false);
            for (Stick s : w.men) if (s.level != 1 || s.mMeleeDmg != 1 || s.extraProj != 0) throw new AssertionError("levels not reset when turned off");
        }
        if (levels == 0) throw new AssertionError("nobody levelled up");
        // off: nobody levels
        World w = new World();
        for (int i = 0; i < 4; i++) w.setTeam(i, i);
        w.setManCount(4);
        w.spawnMult = 12;
        w.respawnTicks = 150;
        w.resize(200, 140);
        for (int t = 0; t < 50 * 60; t++) w.tick();
        for (Stick s : w.men) if (s.level != 1) throw new AssertionError("levelled up with levels off");
        System.out.print(report);
        System.out.println("level test ok: " + levels + " level ups, highest level " + maxLevel);
    }
}
