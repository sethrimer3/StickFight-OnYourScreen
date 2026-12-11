package com.seth.stickranger;

/**
 * CI check for stunning moves: water, earth and fire benders (and a sword
 * fighter) fight for a while. Fails if nobody is ever frozen or zapped, if a
 * limb stays frozen after the ice or stone holding it is gone (or for absurdly
 * long), or if anyone attacks with a frozen or zapped arm.
 */
public class StunTest {
    public static void main(String[] a) {
        int[][] setups = {
                {Stick.CLASS_WATER, Stick.CLASS_EARTH, Stick.CLASS_FIRE, Stick.CLASS_NONE},
                {Stick.CLASS_WATER, Stick.CLASS_WATER, Stick.CLASS_FIRE, Stick.CLASS_FIRE},
                {Stick.CLASS_EARTH, Stick.CLASS_NONE, Stick.CLASS_EARTH, Stick.CLASS_NONE},
        };
        int frozenTicks = 0, zappedTicks = 0, wholeFrozen = 0, wholeLimp = 0;
        for (int si = 0; si < setups.length; si++) {
            World w = new World();
            for (int i = 0; i < 4; i++) { w.setTeam(i, i); w.setClass(i, setups[si][i]); }
            w.setManCount(4);
            w.spawnMult = 4;
            w.respawnTicks = 150;
            w.pvpMult = 0.3f;
            w.resize(200, 120);
            int[][] pinnedFor = new int[4][StickBody.N];
            int[] buf = new int[w.gw * w.gh];
            for (int t = 0; t < 50 * 150; t++) {
                w.tick();
                if (t % 10 == 0) w.render(buf);
                for (int i = 0; i < 4; i++) {
                    Stick s = w.men.get(i);
                    if (!s.dead && !s.body.isFinite()) throw new AssertionError("non-finite body");
                    StickBody b = s.body;
                    for (int j = 0; j < StickBody.N; j++) {
                        if (b.pinned[j]) {
                            if (s.holder[j] == null || w.bend.holderGone(s.holder[j])) throw new AssertionError("limb held by nothing");
                            if (++pinnedFor[i][j] > 400) throw new AssertionError("limb frozen for 8 s");
                            frozenTicks++;
                        } else pinnedFor[i][j] = 0;
                        if (b.slack[j]) zappedTicks++;
                    }
                    if (s.torsoOut() && b.pinned[StickBody.WAIST]) wholeFrozen++;
                    if (s.torsoOut() && b.slack[StickBody.WAIST]) wholeLimp++;
                    if (s.armROut() && s.cls == Stick.CLASS_NONE && (s.swingTick >= 0 || s.rangedTick >= 0 || s.castTick >= 0))
                        throw new AssertionError("attacked with a stunned weapon arm");
                    if ((s.armROut() || s.armLOut()) && s.cls != Stick.CLASS_NONE && s.move >= 0 && s.move != Bend.F_KICK)
                        throw new AssertionError("bending with a stunned arm (move " + s.move + ")");
                }
            }
        }
        if (frozenTicks == 0) throw new AssertionError("nobody was ever frozen");
        if (zappedTicks == 0) throw new AssertionError("nobody was ever zapped");
        System.out.println("stun test ok: frozen joint-ticks " + frozenTicks + ", zapped " + zappedTicks
                + ", whole-body frozen ticks " + wholeFrozen + ", limp ticks " + wholeLimp);
    }
}
