package com.seth.stickranger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;

import com.seth.stickranger.World.Slime;

/**
 * Bending classes. A bender has no sword or gun: his class gives him moves.
 *
 * Water: tai-chi hand circles that draw water up into a swirling orb, then a
 *   whip of water (a rope of points that ripples behind its head) lashed at
 *   the target; volleys of ice shards that stick where they land and melt;
 *   ice walls that rise to block shots and melt into puddles; a lobbed water
 *   ball that bursts; a geyser that erupts under an enemy; a tidal wave
 *   rolling along the ground. The water is real (Fluid): it splashes, pools
 *   and soaks away.
 * Earth: stomp a boulder out of the ground, lift it, punch it in an arc;
 *   sand waves that roll along the surface and pop enemies up; stalagmites
 *   that shoot up under an enemy and launch him, or rise as shields.
 * Fire: fireball punch combos, a spinning fire kick, orange flame jets, fire
 *   from the feet on every leap, a fire nova bursting out all round him, a
 *   lobbed fire bomb that rains burning embers, a wall of fire rising from the
 *   ground, and rarely a charged lightning bolt. Fire turns water to steam.
 *
 * Ice and lightning are drawn the way TowerDefense's wizard tower draws them:
 * faceted crystal shards lit from the upper left inside one dark outline,
 * shattering into glints; and a pale-cored bolt in a dark-blue halo, jittered
 * most mid-segment, with a gold star where it strikes.
 */
final class Bend {
    static final int NONE = Stick.CLASS_NONE, WATER = Stick.CLASS_WATER, EARTH = Stick.CLASS_EARTH, FIRE = Stick.CLASS_FIRE,
            TECH = Stick.CLASS_TECH;

    // moves
    static final int W_WHIP = 1, W_SHARDS = 2, WALL = 3, E_ROCK = 4, E_WAVE = 5, E_SPIKE = 6,
            F_COMBO = 7, F_JET = 8, F_KICK = 9, F_BOLT = 10,
            T_BLASTER = 11, T_CANNON = 12, T_MISSILES = 13, T_LASER = 14,
            W_BALL = 15, W_GEYSER = 16, W_WAVE = 17, F_RING = 18, F_BOMB = 19, F_WALL = 20,
            W_ICESPIKE = 21, W_FREEZE = 22, E_PIERCE = 23, F_ZAP = 24;      // rare stunning moves

    // tech palette: cyan energy, gunmetal hardware
    static final int[] PLASMA = {0xFF0A1A3A, 0xFF1E5FD0, 0xFF2FA8FF, 0xFF8FF8FF, 0xFFFFFFFF};
    static final int[] JET = {0xFF1A2E5A, 0xFF2F6FD8, 0xFF4FD8FF, 0xFFB8FAFF, 0xFFFFFFFF};
    static final int JET_OUT = 0xFF0A1024;
    static final int[] JET_SMOKE = {0xFF2A2E36, 0xFF3C424C, 0xFF59606C, 0xFF7C8592};
    static final int METAL = 0xFF5A626E, METAL_HI = 0xFF9AA4B2, LASER_SIGHT = 0xFFFF3B3B, MISSILE_TIP = 0xFFE04848;
    static final int DMG_PLASMA = 2, DMG_CANNON = 7, DMG_MISSILE = 2, DMG_LASER = 1;

    // palettes
    static final int ICE_OUT = 0xFF0B1628;
    static final int[] ICE = {0xFF0B1628, 0xFF24508C, 0xFF4B8FD0, 0xFF8FD0F6, 0xFFD4F2FF, 0xFFFFFFFF};
    static final int ROCK_OUT = 0xFF16100C;
    static final int[] ROCK = {0xFF16100C, 0xFF3B2F26, 0xFF5A4636, 0xFF7D6450, 0xFFA3876B, 0xFFC9AD8C};
    static final int[] SAND = {0xFF7A5A32, 0xFFA8814A, 0xFFCFA866, 0xFFE8CF95, 0xFFF6E8C3};
    static final int W_EDGE = 0xFF10305A, W_MID = 0xFF3F9CE8, W_LIGHT = 0xFF8FD8FF, W_FOAM = 0xFFE8FBFF;
    static final int[] FIRE_PAL = {0xFF7A1C10, 0xFFC8452A, 0xFFF08A34, 0xFFF6C75A, 0xFFFFF4C8};
    static final int FIRE_OUT = 0xFF140C0A;
    static final int[] FIRE_SMOKE = {0xFF2A2420, 0xFF3E3530, 0xFF584C44, 0xFF76685C};
    static final int BOLT_HALO = 0xFF395C83, BOLT_CORE = 0xFFD1F0FF, TIP_HALO = 0xFFE7D693, TIP_CORE = 0xFFFFFBE1;

    static final float[] KEY = norm(-0.5f, -0.62f, 0.6f);
    static final float[] HALF = norm(KEY[0], KEY[1], KEY[2] + 1);

    // damage (to stickmen it's scaled by World.pvpMult)
    static final int DMG_WHIP = 4, DMG_SHARD = 2, DMG_ROCK = 6, DMG_WAVE = 3, DMG_SPIKE = 5,
            DMG_FIREBALL = 3, DMG_KICK = 4, DMG_BOLT = 8,
            DMG_BALL = 3, DMG_GEYSER = 4, DMG_TIDE = 3, DMG_RING = 4, DMG_BOMB = 3,
            DMG_PIERCE = 3, DMG_ZAP = 1;

    final World w;
    final Random rnd;
    final ArrayList<Barrier> barriers = new ArrayList<>();
    final ArrayList<WaterLine> lines = new ArrayList<>();
    final ArrayList<IceBolt> iceBolts = new ArrayList<>();
    final ArrayList<Fireball> fireballs = new ArrayList<>();
    final ArrayList<Bolt> bolts = new ArrayList<>();
    final ArrayList<Glint> glints = new ArrayList<>();
    final ArrayList<Plasma> plasma = new ArrayList<>();
    final ArrayList<Missile> missiles = new ArrayList<>();
    final ArrayList<Ring> rings = new ArrayList<>();
    final ArrayList<Lob> lobs = new ArrayList<>();
    final ArrayList<Tide> tides = new ArrayList<>();
    final ArrayList<FireWall> fireWalls = new ArrayList<>();
    final ArrayList<StuckIce> stuckIce = new ArrayList<>();

    Bend(World w) {
        this.w = w;
        this.rnd = w.rnd;
    }

    // ============================================================ AI
    /** A bender's turn: pick a target and a move. Returns whether he should keep walking. */
    boolean decide(Stick s, Stick foe, float foeDist, boolean canLeap) {
        if (s.move >= 0) return false;
        Slime slime = w.nearestSlime(s);
        World.Bat bat = w.nearestBat(s);
        StickBody b = s.body;
        float me = w.perim(s.edge, b.feetX(), b.feetY());
        Object ref = null;
        if (foe != null && foeDist < 220) ref = foe;
        else if (slime != null && Math.abs(w.perimDiff(me, w.perim(slime.floor, slime.x, slime.y))) < 90) ref = slime;
        else if (bat != null) ref = bat;
        else if (foe != null) ref = foe;
        else if (slime != null) ref = slime;
        if (ref == null) return w.patrol(s);
        float[] t = targetOf(ref);
        w.faceToward(s, t[0], t[1]);
        if (ref == foe && canLeap && foeDist > 50 && foeDist < World.LEAP_RANGE && rnd.nextFloat() < 0.02f
                && !(s.onHome() && foe.edge != s.homeEdge)) {
            w.leapAt(s, foe);
            return false;
        }
        if (ref == foe && canLeap && w.acrobatics(s, foe, foeDist, 0.5f)) return false;   // footwork up close
        if (tryStart(s, ref, t)) return false;
        // nothing ready: drift toward a comfortable range along the edge
        float pref = s.cls == FIRE ? 38 : s.cls == EARTH ? 55 : s.cls == TECH ? 75 : 65;
        float d = (float) Math.hypot(t[0] - s.neckX(), t[1] - s.neckY());
        int te = edgeOf(ref);
        if (d > pref && te >= 0 && !(s.onHome() && te != s.homeEdge)) {
            float[] f = feetOf(ref);
            s.dir = w.perimDiff(me, w.perim(te, f[0], f[1])) >= 0 ? 1 : -1;
            return true;
        }
        return false;
    }

    /** [x, y, vx, vy] of a target, or the last known for a vanished one. */
    float[] targetOf(Object ref) {
        if (ref instanceof float[]) { float[] p = (float[]) ref; return new float[]{p[0], p[1], 0, 0}; }
        if (ref instanceof Stick) {
            Stick o = (Stick) ref;
            return new float[]{o.waistX(), o.waistY(),
                    o.waistX() - o.body.px[StickBody.WAIST], o.waistY() - o.body.py[StickBody.WAIST]};
        }
        if (ref instanceof Slime) {
            Slime sl = (Slime) ref;
            return new float[]{sl.cx(), sl.cy(), sl.vx, sl.vy};
        }
        World.Bat bt = (World.Bat) ref;
        return new float[]{bt.x, bt.y, bt.vx, bt.vy};
    }

    float[] feetOf(Object ref) {
        if (ref instanceof float[]) return new float[]{((float[]) ref)[0], ((float[]) ref)[1]};
        if (ref instanceof Stick) return new float[]{((Stick) ref).body.feetX(), ((Stick) ref).body.feetY()};
        if (ref instanceof Slime) return new float[]{((Slime) ref).x, ((Slime) ref).y};
        return targetOf(ref);
    }

    /** The surface a target stands on, or -1 (bats, anyone airborne). */
    int edgeOf(Object ref) {
        if (ref instanceof Stick) { Stick o = (Stick) ref; return o.attached ? o.edge : -1; }
        if (ref instanceof Slime) return ((Slime) ref).floor;
        return -1;
    }

    boolean alive(Object ref) {
        if (ref instanceof float[]) return true;
        if (ref instanceof Stick) return !((Stick) ref).dead;
        if (ref instanceof Slime) return ((Slime) ref).hp > 0 && w.slimes.contains(ref);
        if (ref instanceof World.Bat) return ((World.Bat) ref).hp > 0 && w.bats.contains(ref);
        return false;
    }

    /**
     * The player's bender: J (special=false) is his quick attack; K (special=true)
     * picks a move by direction, dirKey 0 neutral, 1 side, 2 up, 3 down. Ignores
     * the AI's cooldowns (the player has his own), but not stunned limbs.
     * Returns true if a move started.
     */
    boolean playerMove(Stick s, boolean special, int dirKey, Object ref) {
        if (s.move >= 0) return false;
        int[][] table;                          // [neutral, side, up, down] for J, then for K
        switch (s.cls) {
            case WATER: table = new int[][]{{W_SHARDS, W_WHIP, W_SHARDS, W_ICESPIKE}, {W_BALL, W_WAVE, W_GEYSER, W_FREEZE}}; break;
            case EARTH: table = new int[][]{{E_ROCK, E_ROCK, E_SPIKE, E_PIERCE}, {E_WAVE, E_WAVE, E_SPIKE, E_PIERCE}}; break;
            case FIRE: table = new int[][]{{F_COMBO, F_COMBO, F_KICK, F_RING}, {F_ZAP, F_JET, F_BOMB, F_WALL}}; break;
            case TECH: table = new int[][]{{T_BLASTER, T_BLASTER, T_MISSILES, T_LASER}, {T_CANNON, T_LASER, T_MISSILES, T_CANNON}}; break;
            default: return false;
        }
        int move = table[special ? 1 : 0][dirKey];
        if (move == F_KICK ? s.legsOut() : (s.armROut() || s.armLOut())) return false;
        int dur;
        switch (move) {
            case W_WHIP: dur = 34; break; case W_SHARDS: dur = 22; break; case W_BALL: dur = 24; break;
            case W_WAVE: dur = 16; break; case W_GEYSER: dur = 20; break; case W_ICESPIKE: dur = 18; break;
            case W_FREEZE: dur = 30; break; case E_ROCK: dur = 34; break; case E_WAVE: dur = 16; break;
            case E_SPIKE: dur = 14; break; case E_PIERCE: dur = 16; break; case F_COMBO: dur = 26; break;
            case F_JET: dur = 22; break; case F_KICK: dur = 18; break; case F_RING: dur = 20; break;
            case F_BOMB: dur = 24; break; case F_WALL: dur = 14; break; case F_ZAP: dur = 32; break;
            case T_BLASTER: dur = 20; break; case T_CANNON: dur = 40; break; case T_MISSILES: dur = 24; break;
            default: dur = 52;
        }
        // the stunning moves keep a cooldown even for the player
        if (move == W_ICESPIKE || move == W_FREEZE || move == E_PIERCE || move == F_ZAP) {
            if (s.cdG > 0) return false;
            s.cdG = 300;
        }
        start(s, move, dur, ref);
        return true;
    }

    private boolean tryStart(Stick s, Object ref, float[] t) {
        float d = (float) Math.hypot(t[0] - s.neckX(), t[1] - s.neckY());
        int te = edgeOf(ref);
        float along = Float.MAX_VALUE;
        if (s.attached && te == s.edge) {
            float[] f = feetOf(ref);
            along = Math.abs(w.perimDiff(w.perim(s.edge, s.body.feetX(), s.body.feetY()), w.perim(te, f[0], f[1])));
        }
        // every move needs both hands, except the fire kick (legs): stunned limbs rule moves out
        if (s.armROut() || s.armLOut()) {
            if (s.cls == FIRE && !s.legsOut() && d < 20 && s.cdC <= 0) { start(s, F_KICK, 18, ref); s.cdC = 75; return true; }
            return false;
        }
        boolean man = ref instanceof Stick;
        switch (s.cls) {
            case WATER:
                if (man && along < 90 && s.cdF <= 0 && rnd.nextFloat() < 0.35f) { start(s, W_ICESPIKE, 18, ref); s.cdF = 480; return true; }
                if (man && along < 90 && s.cdG <= 0 && rnd.nextFloat() < 0.3f) { start(s, W_FREEZE, 30, ref); s.cdG = 560; return true; }
                if (along < 80 && s.cdC <= 0 && !(ref instanceof World.Bat) && rnd.nextFloat() < 0.5f) {
                    start(s, W_GEYSER, 20, ref); s.cdC = 230; return true;
                }
                if (along < 110 && along > 14 && s.cdD <= 0 && rnd.nextFloat() < 0.5f) { start(s, W_WAVE, 16, ref); s.cdD = 280; return true; }
                if (d < 115 && s.cdA <= 0) { start(s, W_WHIP, 34, ref); s.cdA = 85; return true; }
                if (d < 160 && d > 25 && s.cdE <= 0) { start(s, W_BALL, 24, ref); s.cdE = 150; return true; }
                if (d < 170 && s.cdB <= 0) { start(s, W_SHARDS, 22, ref); s.cdB = 130; return true; }
                return false;
            case EARTH:
                if (man && along < 80 && s.cdD <= 0 && rnd.nextFloat() < 0.4f) { start(s, E_PIERCE, 16, ref); s.cdD = 460; return true; }
                if (along < 70 && s.cdC <= 0 && !(ref instanceof World.Bat)) { start(s, E_SPIKE, 14, ref); s.cdC = 160; return true; }
                if (along < 120 && s.cdB <= 0) { start(s, E_WAVE, 16, ref); s.cdB = 120; return true; }
                if (d < 190 && s.cdA <= 0) { start(s, E_ROCK, 34, ref); s.cdA = 80; return true; }
                return false;
            case FIRE:
                if (man && d < 150 && s.cdG <= 0 && rnd.nextFloat() < 0.35f) { start(s, F_ZAP, 32, ref); s.cdG = 480; return true; }
                if (s.cdD <= 0 && d < 240) {
                    if (rnd.nextFloat() < 0.35f) { start(s, F_BOLT, 62, ref); s.cdD = 650; return true; }
                    s.cdD = 150;
                }
                if (d < 26 && s.cdE <= 0 && rnd.nextFloat() < 0.5f) { start(s, F_RING, 20, ref); s.cdE = 220; return true; }
                if (d < 20 && s.cdC <= 0) { start(s, F_KICK, 18, ref); s.cdC = 75; return true; }
                if (ref instanceof Stick && along > 16 && along < 70 && s.cdWall <= 0 && rnd.nextFloat() < 0.4f) {
                    start(s, F_WALL, 14, ref); s.cdWall = 320; return true;
                }
                if (d > 40 && d < 200 && s.cdF <= 0 && rnd.nextFloat() < 0.5f) { start(s, F_BOMB, 24, ref); s.cdF = 230; return true; }
                if (d < 150 && s.cdA <= 0) { start(s, F_COMBO, 26, ref); s.cdA = 75; return true; }
                if (d < World.FLAME_RANGE && s.cdB <= 0) { start(s, F_JET, 22, ref); s.cdB = 55; return true; }
                return false;
            case TECH: {
                boolean melee = d < 14 && s.swingTick < 0;
                if (melee && s.shieldT <= 0 && s.cdShield <= 0 && s.hp < Stick.MAX_HP * 0.7f) { shieldUp(s); return true; }
                if (melee && s.swingCd <= 0) { w.startSwing(s, t[0], t[1]); return true; }       // energy blade
                if (s.swingTick >= 0) return true;
                if (s.hoverT <= 0 && s.cdF <= 0 && s.attached && d > 30 && !s.onHome()) {
                    if (rnd.nextFloat() < 0.35f) hoverUp(s, t);
                    else rocketJump(s, ref);                    // a big rocket jump somewhere else on the screen
                    return true;
                }
                if (ref instanceof Stick && s.cdE <= 0 && d > 30 && d < 120 && rnd.nextFloat() < 0.5f) {
                    blink(s, (Stick) ref);
                    s.cdE = 260;
                    return true;
                }
                if (s.cdD <= 0 && d < 210) { start(s, T_LASER, 52, ref); s.cdD = 320; return true; }
                if (s.cdB <= 0 && d < 210) { start(s, T_CANNON, 40, ref); s.cdB = 200; return true; }
                if (s.cdC <= 0 && d < 260) { start(s, T_MISSILES, 24, ref); s.cdC = 240; return true; }
                if (s.cdA <= 0) { start(s, T_BLASTER, 20, ref); s.cdA = 45; return true; }
                return false;
            }
        }
        return false;
    }

    private void start(Stick s, int move, int dur, Object ref) {
        s.move = move;
        s.moveT = 0;
        s.moveDur = dur;
        s.mRef = ref;
        float[] t = targetOf(ref);
        s.mTX = t[0]; s.mTY = t[1]; s.mVX = t[2]; s.mVY = t[3];
    }

    /** Water and earth benders block shots with a wall. Returns true if he raised one. */
    boolean tryWall(Stick s, float projX, float projY, float alongSurface) {
        if ((s.cls != WATER && s.cls != EARTH) || s.cdWall > 0 || s.move >= 0 || alongSurface < 0.3f) return false;
        if (s.armROut() || s.armLOut()) return false;
        float side = (projX - s.waistX()) * World.T[s.edge][0] + (projY - s.waistY()) * World.T[s.edge][1];
        float sgn = side >= 0 ? 1 : -1;
        float fx = s.body.feetX() + World.T[s.edge][0] * sgn * 7, fy = s.body.feetY() + World.T[s.edge][1] * sgn * 7;
        if (s.cls == WATER) raise(s, fx, fy, true, false);
        else w.sand.column(s, fx, fy, false);              // grains fly up out of the ground and pack into a wall
        s.move = WALL;
        s.moveT = 0;
        s.moveDur = 10;
        s.mTX = fx; s.mTY = fy;
        s.cdWall = 120;
        return true;
    }

    // ============================================================ moves, per tick
    /** Cooldowns, poses and the timed events of his current move. */
    void update(Stick s, boolean active) {
        if (s.cdA > 0) s.cdA--;
        if (s.cdB > 0) s.cdB--;
        if (s.cdC > 0) s.cdC--;
        if (s.cdD > 0) s.cdD--;
        if (s.cdWall > 0) s.cdWall--;
        if (s.cdE > 0) s.cdE--;
        if (s.cdF > 0) s.cdF--;
        if (s.cdG > 0) s.cdG--;
        if (s.cdShield > 0) s.cdShield--;
        if (s.shieldT > 0 && --s.shieldT == 0) shieldBurst(s);
        if (s.rippleT > 0) s.rippleT--;
        s.beamOn = false;
        StickBody b = s.body;
        if (s.move < 0) {
            b.handBias = 0;
            b.handLBias = 0;
            if (s.cls == TECH && s.hoverT > 0 && rnd.nextFloat() < 0.04f && s.cdA > 10) s.cdA -= 10;   // fly and fight
            return;
        }
        if (!active) { cancel(s); return; }
        if (s.move == F_KICK ? s.legsOut() : (s.armROut() || s.armLOut())) { cancel(s); return; }   // can't finish it
        if (s.mRef != null && alive(s.mRef)) {
            float[] t = targetOf(s.mRef);
            s.mTX = t[0]; s.mTY = t[1]; s.mVX = t[2]; s.mVY = t[3];
        }
        float nx = s.neckX(), ny = s.neckY();
        float dx = World.D[s.edge][0], dy = World.D[s.edge][1];
        if (!s.attached) { dx = 0; dy = 1; }
        float upX = -dx, upY = -dy;
        if (s.move != WALL) w.faceToward(s, s.mTX, s.mTY);
        float fx = World.T[s.edge][0] * s.dir, fy = World.T[s.edge][1] * s.dir;
        float a = (float) Math.atan2(s.mTY - ny, s.mTX - nx);
        float ax = (float) Math.cos(a), ay = (float) Math.sin(a);
        int t = s.moveT;
        b.handDamp = 0.25f;
        b.handLDamp = 0.25f;
        switch (s.move) {
            case W_WHIP: {
                if (t < 26) {
                    // tai chi: both hands trace one slow circle in front of him, opposite each other
                    float th = t * 0.24f;
                    float cx = nx + fx * 3.5f + upX * 0.5f, cy = ny + fy * 3.5f + upY * 0.5f;
                    float r = 4.5f;
                    float c = (float) Math.cos(th), sn = (float) Math.sin(th);
                    setHands(b, cx + (fx * c + upX * sn) * r, cy + (fy * c + upY * sn) * r,
                            cx - (fx * c + upX * sn) * r, cy - (fy * c + upY * sn) * r, 0.22f);
                    if (t % 2 == 0) gatherWater(s, (b.x[StickBody.HAND_R] + b.x[StickBody.HAND_L]) / 2,
                            (b.y[StickBody.HAND_R] + b.y[StickBody.HAND_L]) / 2);
                } else {
                    setHands(b, nx + ax * 8.5f, ny + ay * 8.5f, nx - ax * 3 + dx * 2, ny - ay * 3 + dy * 2, 0.35f);
                    if (t == 26) launchWhip(s);
                }
                break;
            }
            case W_SHARDS: {
                if (t < 10) {
                    float th = t * 0.35f;
                    setHands(b, nx + fx * 3 + upX * 3 * (float) Math.cos(th), ny + fy * 3 + upY * 3 * (float) Math.cos(th),
                            nx + fx * 3 - upX * 3 * (float) Math.cos(th), ny + fy * 3 - upY * 3 * (float) Math.cos(th), 0.25f);
                } else {
                    setHands(b, nx + ax * 8, ny + ay * 8, nx + ax * 6.5f, ny + ay * 6.5f, 0.35f);
                    if (t == 12 || t == 15 || t == 18) {
                        float spread = t == 12 ? -0.14f : t == 15 ? 0 : 0.14f;
                        throwShard(s, spread);
                    }
                }
                break;
            }
            case WALL:
                // both palms up, raising it
                setHands(b, nx + fx * 4 + upX * (2 + t * 0.4f), ny + fy * 4 + upY * (2 + t * 0.4f),
                        nx + fx * 2 + upX * (2 + t * 0.4f), ny + fy * 2 + upY * (2 + t * 0.4f), 0.3f);
                break;
            case E_ROCK: {
                // stomp, tear grains up out of the ground into a boulder, lift it, punch it away
                Sand.Clump c = s.held instanceof Sand.Clump ? (Sand.Clump) s.held : null;
                if (t < 6) {
                    setHands(b, nx + fx * 3 + dx * 6, ny + fy * 3 + dy * 6, nx + fx * 1 + dx * 6, ny + fy * 1 + dy * 6, 0.3f);
                    if (t == 5) {
                        c = w.sand.clump(s, b.feetX() + fx * 7 + upX * 3, b.feetY() + fy * 7 + upY * 3);
                        s.held = c;
                        w.dust(s, 6);
                    }
                } else if (c != null && t < 28) {
                    float k = Math.min(1, (t - 6) / 16f);
                    float e = k * k * (3 - 2 * k);
                    float hx = nx + fx * 6 + upX * 1.5f, hy = ny + fy * 6 + upY * 1.5f;
                    float bob = (float) Math.sin(t * 0.4f) * 0.5f;
                    c.cx = c.sx + (hx - c.sx) * e + upX * bob;
                    c.cy = c.sy + (hy - c.sy) * e + upY * bob;
                    w.sand.gather(c, 4);
                    setHands(b, c.cx + dx * 3.5f + fx * 1.5f, c.cy + dy * 3.5f + fy * 1.5f,
                            c.cx + dx * 3.5f - fx * 1.5f, c.cy + dy * 3.5f - fy * 1.5f, 0.3f);
                } else if (c != null && t == 28) {
                    w.sand.hurl(c, s.mTX, s.mTY, s.mVX, s.mVY);
                    s.held = null;
                    setHands(b, nx + ax * 9, ny + ay * 9, nx - ax * 3, ny - ay * 3, 0.45f);
                } else {
                    setHands(b, nx + ax * 8, ny + ay * 8, nx - ax * 3, ny - ay * 3, 0.3f);
                }
                break;
            }
            case E_WAVE:
                if (t < 8) setHands(b, nx - fx * 3 + dx * 5, ny - fy * 3 + dy * 5, nx - fx * 4 + dx * 4, ny - fy * 4 + dy * 4, 0.3f);
                else {
                    setHands(b, nx + fx * 8 + dx * 5, ny + fy * 8 + dy * 5, nx + fx * 6 + dx * 6, ny + fy * 6 + dy * 6, 0.35f);
                    if (t == 8) {
                        float side = (s.mTX - s.waistX()) * World.T[s.edge][0] + (s.mTY - s.waistY()) * World.T[s.edge][1];
                        w.sand.wave(s, side >= 0 ? 1 : -1);
                    }
                }
                break;
            case E_SPIKE:
                if (t < 4) setHands(b, nx + upX * 7 + fx * 2, ny + upY * 7 + fy * 2, nx + upX * 7 - fx, ny + upY * 7 - fy, 0.3f);
                else {
                    setHands(b, nx + dx * 6 + fx * 3, ny + dy * 6 + fy * 3, nx + dx * 6 - fx, ny + dy * 6 - fy, 0.45f);
                    if (t == 7) {
                        float[] f = feetOf(s.mRef);
                        w.sand.column(s, f[0], f[1], true);              // the ground rises under him
                        w.dust(s, 5);
                    }
                }
                break;
            case F_COMBO: {
                // jab, cross, jab: each punch throws a fireball from that fist
                int punch = t < 9 ? 0 : t < 17 ? 1 : 2;
                int pt = t - (punch == 0 ? 0 : punch == 1 ? 9 : 17);
                boolean right = punch != 1;
                float lead = leadAngle(s, nx, ny, 4.4f);
                float lx = (float) Math.cos(lead), ly = (float) Math.sin(lead);
                float ext = pt < 3 ? 2 : 8.5f;
                float px = nx + lx * ext, py = ny + ly * ext, gx = nx + lx * 2 + dx * 2, gy = ny + ly * 2 + dy * 2;
                if (right) setHands(b, px, py, gx, gy, 0.45f); else setHands(b, gx, gy, px, py, 0.45f);
                if (pt == 3) throwFireball(s, right ? StickBody.HAND_R : StickBody.HAND_L, lead);
                break;
            }
            case F_JET: {
                float lead = leadAngle(s, nx, ny, World.FLAME_SPEED);
                float lx = (float) Math.cos(lead), ly = (float) Math.sin(lead);
                setHands(b, nx + lx * 6.5f, ny + ly * 6.5f, nx + lx * 5.5f - ly, ny + ly * 5.5f + lx, 0.35f);
                s.aimAngle = lead;
                if (t >= 2) for (int k = 0; k < World.FLAME_PER_TICK; k++)
                    w.pour(s, b.x[StickBody.HAND_R], b.y[StickBody.HAND_R], dx, dy, true);
                break;
            }
            case F_KICK:
                if (t == 0) {
                    float side = (s.mTX - s.waistX()) * World.T[s.edge][0] + (s.mTY - s.waistY()) * World.T[s.edge][1];
                    w.hop(s, Math.signum(side == 0 ? 1 : side) * 7, 1);       // jumping spin kick
                }
                setHands(b, nx - fx * 4 + upX * 2, ny - fy * 4 + upY * 2, nx - fx * 3 - upX, ny - fy * 3 - upY, 0.2f);
                // fire streaming off both feet as they whip round
                for (int foot = StickBody.FOOT_L; foot <= StickBody.FOOT_R; foot++) firePuff(s, b.x[foot], b.y[foot],
                        (b.x[foot] - b.px[foot]) * 0.4f, (b.y[foot] - b.py[foot]) * 0.4f, 14);
                if (t == 9) hitAround(s, s.waistX(), s.waistY(), 16, DMG_KICK, 2.5f);
                break;
            case W_BALL: {
                if (t < 14) {
                    // a quick circle drawing water into an orb between the hands
                    float th = t * 0.45f;
                    float cx = nx + fx * 4 + upX * 1, cy = ny + fy * 4 + upY * 1, r = 3.5f;
                    float c = (float) Math.cos(th), sn = (float) Math.sin(th);
                    setHands(b, cx + (fx * c + upX * sn) * r, cy + (fy * c + upY * sn) * r,
                            cx - (fx * c + upX * sn) * r, cy - (fy * c + upY * sn) * r, 0.25f);
                    if (t % 2 == 0) gatherWater(s, (b.x[StickBody.HAND_R] + b.x[StickBody.HAND_L]) / 2,
                            (b.y[StickBody.HAND_R] + b.y[StickBody.HAND_L]) / 2);
                } else {
                    setHands(b, nx + ax * 8.5f, ny + ay * 8.5f, nx + ax * 7, ny + ay * 7, 0.4f);
                    if (t == 14) throwLob(s, false);
                }
                break;
            }
            case W_GEYSER: {
                // palms down, then sweep them up: the ground under him bursts
                float lift = t < 8 ? 0 : Math.min(1, (t - 8) / 4f);
                setHands(b, nx + fx * 4 + dx * (5 - lift * 12), ny + fy * 4 + dy * (5 - lift * 12),
                        nx + fx * 1 + dx * (5 - lift * 12), ny + fy * 1 + dy * (5 - lift * 12), 0.35f);
                if (t == 8) geyser(s);
                break;
            }
            case W_WAVE:
                if (t < 8) setHands(b, nx - fx * 3 + dx * 5, ny - fy * 3 + dy * 5, nx - fx * 4 + dx * 3, ny - fy * 4 + dy * 3, 0.3f);
                else {
                    setHands(b, nx + fx * 8 + dx * 3, ny + fy * 8 + dy * 3, nx + fx * 7 + dx * 1, ny + fy * 7 + dy * 1, 0.35f);
                    if (t == 8) tide(s);
                }
                break;
            case F_RING: {
                // fists pulled in, crouching... then thrown wide as the fire bursts out of him
                if (t < 8) setHands(b, nx + fx * 1.5f + dx * 3, ny + fy * 1.5f + dy * 3, nx - fx * 1.5f + dx * 3, ny - fy * 1.5f + dy * 3, 0.35f);
                else setHands(b, nx + fx * 8 + upX * 3, ny + fy * 8 + upY * 3, nx - fx * 8 + upX * 3, ny - fy * 8 + upY * 3, 0.45f);
                if (t == 8) fireNova(s);
                if (t < 8 && t % 2 == 0) firePuff(s, s.waistX(), s.waistY(), upX * 0.3f, upY * 0.3f, 8);
                break;
            }
            case F_BOMB:
                if (t < 12) {
                    // wind up overhead, a ball of fire growing in the hand
                    setHands(b, nx - fx * 3 + upX * 7, ny - fy * 3 + upY * 7, nx + fx * 3 + upX * 2, ny + fy * 3 + upY * 2, 0.3f);
                    if (t % 2 == 0) firePuff(s, b.x[StickBody.HAND_R], b.y[StickBody.HAND_R], upX * 0.2f, upY * 0.2f, 7);
                } else {
                    setHands(b, nx + ax * 9, ny + ay * 9, nx - ax * 2, ny - ay * 2, 0.45f);
                    if (t == 12) throwLob(s, true);
                }
                break;
            case F_WALL:
                // a stamp and both arms swept up: fire rises out of the ground between them
                if (t < 6) setHands(b, nx + fx * 3 + dx * 6, ny + fy * 3 + dy * 6, nx + fx * 1 + dx * 6, ny + fy * 1 + dy * 6, 0.35f);
                else setHands(b, nx + fx * 6 + upX * 6, ny + fy * 6 + upY * 6, nx + fx * 3 + upX * 7, ny + fy * 3 + upY * 7, 0.4f);
                if (t == 6) fireWall(s);
                break;
            case W_ICESPIKE:
            case E_PIERCE:
                // hands up... and slammed down: spikes burst out of the ground under him
                if (t < 6) setHands(b, nx + upX * 7 + fx * 2, ny + upY * 7 + fy * 2, nx + upX * 7 - fx, ny + upY * 7 - fy, 0.3f);
                else setHands(b, nx + dx * 6 + fx * 3, ny + dy * 6 + fy * 3, nx + dx * 6 - fx, ny + dy * 6 - fy, 0.45f);
                if (t == 8) {
                    float[] f = feetOf(s.mRef);
                    boolean ice = s.move == W_ICESPIKE;
                    float tx = World.T[s.edge][0], ty = World.T[s.edge][1];
                    int n = 2 + rnd.nextInt(2);
                    for (int k = 0; k < n; k++) {
                        float off = (k - (n - 1) / 2f) * 5 + (rnd.nextFloat() - 0.5f) * 2;
                        raiseSpike(s, f[0] + tx * off, f[1] + ty * off, ice);
                    }
                    if (!ice) w.dust(s, 5);
                }
                break;
            case W_FREEZE: {
                // draw the water up out of the ground round him... then clench: it freezes solid
                float[] f = feetOf(s.mRef);
                if (t < 14) {
                    float th = t * 0.45f;
                    float cx = nx + fx * 3, cy = ny + fy * 3, r = 4.5f;
                    float c = (float) Math.cos(th), sn = (float) Math.sin(th);
                    setHands(b, cx + (fx * c + upX * sn) * r, cy + (fy * c + upY * sn) * r,
                            cx - (fx * c + upX * sn) * r, cy - (fy * c + upY * sn) * r, 0.25f);
                    float tx = World.T[s.edge][0], ty = World.T[s.edge][1];
                    for (int k = 0; k < 3; k++) {
                        float side = (rnd.nextFloat() * 2 - 1) * 6, v = 1.5f + rnd.nextFloat() * 1.5f;
                        w.fluid.drop(f[0] + tx * side + upX, f[1] + ty * side + upY, upX * v, upY * v, Fluid.WATER, s.edge, s.team);
                    }
                } else {
                    setHands(b, nx + fx * 6 + upX * 2, ny + fy * 6 + upY * 2, nx + fx * 4 + upX * 2, ny + fy * 4 + upY * 2, 0.45f);
                    if (t == 14) freezeColumn(s, f[0], f[1]);
                }
                break;
            }
            case F_ZAP: {
                if (t < 12) {
                    float th = t * 0.6f;
                    float cx = nx + fx * 2, cy = ny + fy * 2, r = 5;
                    float c = (float) Math.cos(th), sn = (float) Math.sin(th);
                    setHands(b, cx + (fx * c + upX * sn) * r, cy + (fy * c + upY * sn) * r,
                            cx - (fx * c + upX * sn) * r, cy - (fy * c + upY * sn) * r, 0.3f);
                    if (t % 2 == 0) chargeSpark(s);
                    if (t == 0) s.zapsLeft = 1 + rnd.nextInt(3);
                } else {
                    // jabs of lightning, each off on its own wild path
                    boolean jab = (t - 12) % 6 == 0 && s.zapsLeft > 0;
                    float ext = jab ? 9 : 7;
                    setHands(b, nx + ax * ext, ny + ay * ext, nx - ax * 2 + dx * 2, ny - ay * 2 + dy * 2, 0.5f);
                    if (jab) { s.zapsLeft--; zapBolt(s); }
                }
                break;
            }
            case T_BLASTER: {
                float lead = leadAngle(s, nx, ny, 6f);
                float lx = (float) Math.cos(lead), ly = (float) Math.sin(lead);
                boolean shot = t == 4 || t == 9 || t == 14;
                float ext = shot ? 6.5f : 8f;                                  // recoil
                setHands(b, nx + lx * ext, ny + ly * ext, nx + lx * 4.5f + dx * 1.5f, ny + ly * 4.5f + dy * 1.5f, 0.4f);
                if (shot) firePlasma(s, lead, false);
                break;
            }
            case T_CANNON: {
                float lead = leadAngle(s, nx, ny, 3.6f);
                float lx = (float) Math.cos(lead), ly = (float) Math.sin(lead);
                setHands(b, nx + lx * 8, ny + ly * 8, nx + lx * 5 + dx * 1.5f, ny + ly * 5 + dy * 1.5f, 0.35f);
                if (t < 30 && t % 2 == 0) converge(s);
                if (t == 30) {
                    firePlasma(s, lead, true);
                    b.impulse(-lx * 1.3f, -ly * 1.3f);                          // the kick of the cannon
                    ring(b.x[StickBody.HAND_R] + lx * 2, b.y[StickBody.HAND_R] + ly * 2, 5, World.NO_TEAM, 0, 0);
                }
                break;
            }
            case T_MISSILES:
                setHands(b, nx + fx * 2 + upX * 3, ny + fy * 2 + upY * 3, nx - fx * 2 + upX * 2, ny - fy * 2 + upY * 2, 0.3f);
                if (t == 6 || t == 9 || t == 12 || t == 15) launchMissile(s, (t - 6) / 3);
                break;
            case T_LASER: {
                float lx = (float) Math.cos(s.beamA), ly = (float) Math.sin(s.beamA);
                if (t == 0) s.beamA = a;
                // the beam swings round onto the target at a limited rate: a sweep, not a snap
                float want = a, diff = (float) Math.atan2(Math.sin(want - s.beamA), Math.cos(want - s.beamA));
                s.beamA += Math.max(-0.07f, Math.min(0.07f, diff));
                setHands(b, nx + lx * 8.5f, ny + ly * 8.5f, nx + lx * 5.5f + dx * 1.5f, ny + ly * 5.5f + dy * 1.5f, 0.45f);
                traceBeam(s, t >= 12, t % 4 == 0);
                break;
            }
            case F_BOLT: {
                if (t < 48) {
                    // charge: hands whirl, sparks crawl over them
                    float th = t * 0.45f;
                    float cx = nx + fx * 2, cy = ny + fy * 2, r = 6;
                    float c = (float) Math.cos(th), sn = (float) Math.sin(th);
                    setHands(b, cx + (fx * c + upX * sn) * r, cy + (fy * c + upY * sn) * r,
                            cx - (fx * c + upX * sn) * r, cy - (fy * c + upY * sn) * r, 0.3f);
                    if (t % 2 == 0) chargeSpark(s);
                } else {
                    setHands(b, nx + ax * 9, ny + ay * 9, nx - ax * 3 + dx * 2, ny - ay * 3 + dy * 2, 0.5f);
                    if (t == 48) castBolt(s);
                }
                break;
            }
        }
        if (++s.moveT >= s.moveDur) s.move = -1;
    }

    private static void setHands(StickBody b, float rx, float ry, float lx, float ly, float bias) {
        b.handTX = rx; b.handTY = ry; b.handBias = bias;
        b.handLTX = lx; b.handLTY = ly; b.handLBias = bias;
    }

    /** Aim angle from (nx, ny) leading the target for a projectile of this speed. */
    private float leadAngle(Stick s, float nx, float ny, float speed) {
        float t = (float) Math.hypot(s.mTX - nx, s.mTY - ny) / speed;
        return (float) Math.atan2(s.mTY + s.mVY * t - ny, s.mTX + s.mVX * t - nx);
    }

    void cancel(Stick s) {
        s.beamOn = false;
        if (s.held instanceof Sand.Clump) w.sand.drop((Sand.Clump) s.held, 0, 0, 1.5f);
        s.held = null;
        s.move = -1;
        s.body.handLBias = 0;
    }

    /** Leaping firebenders kick fire out of their feet. */
    void leapJets(Stick s) {
        StickBody b = s.body;
        float vx = b.x[StickBody.WAIST] - b.px[StickBody.WAIST], vy = b.y[StickBody.WAIST] - b.py[StickBody.WAIST];
        for (int foot = StickBody.FOOT_L; foot <= StickBody.FOOT_R; foot++) {
            if (rnd.nextFloat() < 0.6f) firePuff(s, b.x[foot], b.y[foot], -vx * 0.35f, -vy * 0.35f, 12);
        }
        // smaller flames streaming off the hands, early in the jump while he's still rising
        if (s.leapT < s.leapDur * 0.6f) {
            for (int hand = StickBody.HAND_L; hand <= StickBody.HAND_R; hand++) {
                if (rnd.nextFloat() < 0.35f) firePuff(s, b.x[hand], b.y[hand], -vx * 0.3f, -vy * 0.3f, 7);
            }
        }
    }

    // ============================================================ element jumps
    /**
     * A bender's takeoff: the element under his feet throws him into the air.
     * (vx, vy) is his launch velocity; the surface is still s.edge.
     */
    void leapLaunch(Stick s, float vx, float vy) {
        StickBody b = s.body;
        float dx = World.D[s.edge][0], dy = World.D[s.edge][1];       // into the surface
        float tx = World.T[s.edge][0], ty = World.T[s.edge][1];
        float fx = b.feetX(), fy = b.feetY();
        switch (s.cls) {
            case EARTH: {
                // the ground bucks up under him: a spray of grains bursting out of the surface
                for (int k = 0; k < 28; k++) {
                    if (w.sand.free.size() >= Sand.MAX_FREE) break;
                    Sand.Grain g = new Sand.Grain();
                    float side = (rnd.nextFloat() * 2 - 1);
                    g.x = fx + tx * side * 4 - dx;
                    g.y = fy + ty * side * 4 - dy;
                    float up = 1.4f + rnd.nextFloat() * 2.0f, out = side * (0.8f + rnd.nextFloat() * 1.0f);
                    g.vx = -dx * up + tx * out + vx * 0.15f;
                    g.vy = -dy * up + ty * out + vy * 0.15f;
                    g.home = (byte) s.edge;
                    g.tone = (byte) (rnd.nextInt(3) | (rnd.nextInt(3) == 0 ? Sand.ROCKY : 0));
                    g.sink = true;                                  // most of it settles back into the ground
                    w.sand.free.add(g);
                }
                w.sand.knock(Math.round(fx), Math.round(fy), 1, -dx * 1.5f, -dy * 1.5f, 0.8f, World.NO_TEAM);
                w.dust(s, 6);
                break;
            }
            case WATER: {
                // a geyser: water bursts from the surface under his feet and lifts him
                for (int k = 0; k < 30; k++) {
                    World.Particle p = new World.Particle();
                    float side = (rnd.nextFloat() * 2 - 1);
                    p.x = fx + tx * side * 3 - dx;
                    p.y = fy + ty * side * 3 - dy;
                    float up = 0.6f + rnd.nextFloat() * 2.0f, out = side * (0.3f + rnd.nextFloat() * 0.9f);
                    p.vx = -dx * up + tx * out + vx * 0.3f;
                    p.vy = -dy * up + ty * out + vy * 0.3f;
                    p.gx = dx * 0.12f; p.gy = dy * 0.12f;
                    int c = rnd.nextInt(4);
                    p.color = c == 0 ? W_FOAM : c == 1 ? W_LIGHT : W_MID;
                    p.life = 18 + rnd.nextInt(14);
                    w.parts.add(p);
                }
                break;
            }
            case FIRE: {
                // a blast of flame down out of his feet kicks him up
                for (int k = 0; k < 10; k++) {
                    float side = (rnd.nextFloat() * 2 - 1);
                    firePuff(s, fx + tx * side * 2, fy + ty * side * 2,
                            dx * 0.4f + tx * side * 1.2f, dy * 0.4f + ty * side * 1.2f, 14);
                }
                break;
            }
            case TECH: {
                bootJets(s, 1f);                                     // a hard kick from the jet boots
                bootJets(s, 1f);
                break;
            }
        }
    }

    /** While a bender is in the air: his element keeps streaming off him. */
    void leapTrail(Stick s) {
        StickBody b = s.body;
        float rising = s.leapT < s.leapDur * 0.5f ? 1 : 0.35f;
        switch (s.cls) {
            case EARTH: {
                // the column of earth he rode up crumbles away under his feet
                if (s.leapT < 6 && w.sand.free.size() < Sand.MAX_FREE) {
                    for (int foot = StickBody.FOOT_L; foot <= StickBody.FOOT_R; foot++) {
                        Sand.Grain g = new Sand.Grain();
                        g.x = b.x[foot]; g.y = b.y[foot];
                        g.vx = (rnd.nextFloat() - 0.5f) * 0.6f;
                        g.vy = (rnd.nextFloat() - 0.5f) * 0.6f;
                        g.home = (byte) (s.leapEdge >= 0 ? s.leapEdge : s.edge);
                        g.tone = (byte) rnd.nextInt(3);
                        g.sink = true;
                        w.sand.free.add(g);
                    }
                }
                break;
            }
            case WATER: {
                // droplets trail off his feet, more while he's still rising on the spout
                for (int foot = StickBody.FOOT_L; foot <= StickBody.FOOT_R; foot++) {
                    if (rnd.nextFloat() > 0.7f * rising) continue;
                    World.Particle p = new World.Particle();
                    p.x = b.x[foot]; p.y = b.y[foot];
                    p.vx = (b.px[foot] - b.x[foot]) * 0.3f + (rnd.nextFloat() - 0.5f) * 0.4f;
                    p.vy = (b.py[foot] - b.y[foot]) * 0.3f + (rnd.nextFloat() - 0.5f) * 0.4f;
                    p.gx = s.leapGX * 0.7f; p.gy = s.leapGY * 0.7f;
                    p.color = rnd.nextBoolean() ? W_LIGHT : W_MID;
                    p.life = 10 + rnd.nextInt(8);
                    w.parts.add(p);
                }
                break;
            }
            case FIRE:
                leapJets(s);
                break;
            case TECH:
                if (s.rocketT > 0) { s.rocketT--; bootJets(s, 1f); bootJets(s, 1f); }   // the rocket burn
                else bootJets(s, 0.3f);
                break;
        }
    }

    // ============================================================ tech
    /**
     * Rocket boots: a huge jump to another part of the screen, on boot thrust.
     * Usually he lands beside or behind his target (on its wall); sometimes
     * he just relocates somewhere else entirely.
     */
    void rocketJump(Stick s, Object ref) {
        int e = edgeOf(ref);
        float tx, ty;
        if (e >= 0 && rnd.nextFloat() < 0.65f) {
            float[] f = feetOf(ref);
            float side = (rnd.nextBoolean() ? 1 : -1) * (14 + rnd.nextFloat() * 22);
            tx = f[0] + World.T[e][0] * side;
            ty = f[1] + World.T[e][1] * side;
        } else {
            e = rnd.nextInt(4);
            for (int k = 0; k < 4 && !w.edgeOn[e]; k++) e = (e + 1) % 4;   // only sides that are switched on
            float along = 0.15f + rnd.nextFloat() * 0.7f;
            switch (e) {
                case World.BOTTOM: tx = w.minC + (w.maxX - w.minC) * along; ty = w.maxY; break;
                case World.TOP: tx = w.minC + (w.maxX - w.minC) * along; ty = w.minC; break;
                case World.RIGHT: tx = w.maxX; ty = w.minC + (w.maxY - w.minC) * along; break;
                default: tx = w.minC; ty = w.minC + (w.maxY - w.minC) * along;
            }
        }
        tx = World.clampF(tx, w.minC + 4, w.maxX - 4);
        ty = World.clampF(ty, w.minC + 4, w.maxY - 4);
        float dist = (float) Math.hypot(tx - s.body.feetX(), ty - s.body.feetY());
        int ticks = Math.round(World.clampF(dist / 3.0f, 22, 48));
        w.startLeap(s, tx - World.D[e][0] * 6, ty - World.D[e][1] * 6, e, rnd.nextFloat() < 0.4f ? 1 : 0, ticks);
        s.rocketT = Math.min(ticks, 30);
        s.cdF = 200 + rnd.nextInt(160);
        for (int k = 0; k < 4; k++) bootJets(s, 1f);
        w.dust(s, 8);
    }

    /** Jetpack boots: lift off and hover a little way off the surface for a few seconds. */
    private void hoverUp(Stick s, float[] t) {
        s.hoverT = 160;
        s.hoverEdge = s.edge;
        s.cdF = 440;
        float tx = World.T[s.edge][0], ty = World.T[s.edge][1];
        float here = s.waistX() * tx + s.waistY() * ty;
        float there = t[0] * tx + t[1] * ty;
        float toward = Math.signum(there - here);
        s.hoverTX = here + toward * (10 + rnd.nextFloat() * 20) + (rnd.nextFloat() - 0.5f) * 20;
        s.attached = false;
        s.body.airborne = StickBody.AIRBORNE_GRACE;
        s.body.impulse(-World.D[s.edge][0] * 2.4f, -World.D[s.edge][1] * 2.4f);
        w.dust(s, 6);
    }

    /**
     * Hover thrust: a damped spring holds his hips about 26 px off the surface
     * (bobbing gently) against the pull of gravity, and a weaker one drifts
     * him toward his chosen spot along it. Applied as accelerations, so the
     * soft body sways under it.
     */
    void hoverForces(Stick s) {
        StickBody b = s.body;
        int e = s.hoverEdge;
        float dx = World.D[e][0], dy = World.D[e][1], tx = World.T[e][0], ty = World.T[e][1];
        float wx = s.waistX(), wy = s.waistY();
        float h;
        switch (e) {
            case World.BOTTOM: h = w.maxY - wy; break;
            case World.TOP: h = wy - w.minC; break;
            case World.RIGHT: h = w.maxX - wx; break;
            default: h = wx - w.minC;
        }
        float vx = wx - b.px[StickBody.WAIST], vy = wy - b.py[StickBody.WAIST];
        float vh = -(vx * dx + vy * dy), vt = vx * tx + vy * ty;
        float H = 26 + (float) Math.sin(w.clock * 0.08f) * 2;
        float lift = Math.max(0, Math.min(0.32f, 0.1f + 0.012f * (H - h) - 0.12f * vh));
        float side = Math.max(-0.06f, Math.min(0.06f, (s.hoverTX - (wx * tx + wy * ty)) * 0.004f - vt * 0.06f));
        float ax = dx * 0.1f - dx * lift + tx * side, ay = dy * 0.1f - dy * lift + ty * side;
        for (int i = 0; i < StickBody.N; i++) { b.px[i] -= ax; b.py[i] -= ay; }
        bootJets(s, lift * 3);
        if (--s.hoverT == 0) { s.attached = false; s.body.airborne = StickBody.AIRBORNE_GRACE; }
    }

    /** Exhaust from both boots, harmless, pointing back at the surface (or back along a leap). */
    void bootJets(Stick s, float strength) {
        StickBody b = s.body;
        float ex, ey;
        if (s.hoverT > 0) { ex = World.D[s.hoverEdge][0]; ey = World.D[s.hoverEdge][1]; }
        else {
            float vx = b.x[StickBody.WAIST] - b.px[StickBody.WAIST], vy = b.y[StickBody.WAIST] - b.py[StickBody.WAIST];
            float l = Math.max(0.1f, (float) Math.hypot(vx, vy));
            ex = -vx / l; ey = -vy / l;
        }
        for (int foot = StickBody.FOOT_L; foot <= StickBody.FOOT_R; foot++) {
            if (rnd.nextFloat() > 0.5f + strength) continue;
            World.Puff p = new World.Puff();
            p.x = b.x[foot]; p.y = b.y[foot];
            float sp = 1.2f + rnd.nextFloat() * 0.8f;
            p.vx = ex * sp + (rnd.nextFloat() - 0.5f) * 0.5f;
            p.vy = ey * sp + (rnd.nextFloat() - 0.5f) * 0.5f;
            p.life = 8 + rnd.nextInt(6);
            p.size = 0.1f + rnd.nextFloat() * 0.08f;
            p.jet = true;
            p.team = s.team;
            w.puffs.add(p);
        }
    }

    void shieldUp(Stick s) {
        s.shieldT = 160;
        s.shieldHp = 6;
        s.cdShield = 420;
        ring(s.waistX(), s.waistY(), 12, World.NO_TEAM, 0, 0);
    }

    /** Called from World.hurtMan: a live shield soaks the hit. Returns true if it did. */
    boolean shieldAbsorb(Stick s, float dmg, float kx, float ky) {
        if (s.shieldT <= 0) return false;
        s.shieldHp -= dmg;
        s.rippleT = 8;
        s.rippleAng = (float) Math.atan2(-ky, -kx);
        if (s.shieldHp <= 0) { s.shieldT = 0; shieldBurst(s); }
        return true;
    }

    private void shieldBurst(Stick s) {
        for (int k = 0; k < 16; k++) {
            World.Particle p = new World.Particle();
            float a = k / 16f * 6.28f;
            p.x = s.waistX() + (float) Math.cos(a) * 12; p.y = s.waistY() + (float) Math.sin(a) * 12;
            p.vx = (float) Math.cos(a) * 0.8f; p.vy = (float) Math.sin(a) * 0.8f;
            p.color = k % 2 == 0 ? PLASMA[3] : PLASMA[2];
            p.life = 10 + rnd.nextInt(6);
            w.parts.add(p);
        }
    }

    /** Blink: dissolve into glitching pixels, rematerialize beside him, blade first. */
    private void blink(Stick s, Stick foe) {
        glitch(s);
        w.recordGhost(s);
        int e = foe.attached ? foe.edge : s.edge;
        float side = rnd.nextBoolean() ? 1 : -1;
        float fx = foe.body.feetX() + World.T[e][0] * side * 9, fy = foe.body.feetY() + World.T[e][1] * side * 9;
        if (!foe.attached) { fx = foe.waistX() + World.T[e][0] * side * 9 + World.D[e][0] * 9.6f; fy = foe.waistY() + World.T[e][1] * side * 9 + World.D[e][1] * 9.6f; }
        fx = World.clampF(fx, w.minC + 4, w.maxX - 4);
        fy = World.clampF(fy, w.minC + 4, w.maxY - 4);
        s.body.reset(fx, fy, World.D[e][0], World.D[e][1]);
        s.edge = e;
        s.attached = foe.attached;
        s.hoverT = 0;
        s.leaping = false;
        s.body.damping = StickBody.DAMPING;
        glitch(s);
        w.faceToward(s, foe.waistX(), foe.waistY());
        if (s.swingCd <= 0) w.startSwing(s, foe.waistX(), foe.waistY());
    }

    private void glitch(Stick s) {
        StickBody b = s.body;
        for (int i = 0; i < StickBody.N; i++) {
            for (int k = 0; k < 2; k++) {
                World.Particle p = new World.Particle();
                p.x = b.x[i] + (rnd.nextFloat() - 0.5f) * 3; p.y = b.y[i] + (rnd.nextFloat() - 0.5f) * 3;
                p.vx = (rnd.nextFloat() - 0.5f) * 2.5f; p.vy = (rnd.nextFloat() - 0.5f) * 0.4f;   // horizontal tearing
                int r = rnd.nextInt(3);
                p.color = r == 0 ? 0xFFFF4FD8 : r == 1 ? PLASMA[3] : 0xFFFFFFFF;
                p.life = 6 + rnd.nextInt(8);
                w.parts.add(p);
            }
        }
    }

    private void converge(Stick s) {
        StickBody b = s.body;
        float hx = b.x[StickBody.HAND_R], hy = b.y[StickBody.HAND_R];
        float a = rnd.nextFloat() * 6.28f, r = 7 + rnd.nextFloat() * 4;
        World.Particle p = new World.Particle();
        p.x = hx + (float) Math.cos(a) * r; p.y = hy + (float) Math.sin(a) * r;
        p.vx = -(float) Math.cos(a) * r / 6; p.vy = -(float) Math.sin(a) * r / 6;
        p.color = rnd.nextBoolean() ? PLASMA[3] : PLASMA[2];
        p.life = 6;
        w.parts.add(p);
    }

    private void firePlasma(Stick s, float a, boolean big) {
        StickBody b = s.body;
        Plasma p = new Plasma();
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
        p.x = b.x[StickBody.HAND_R] + ca * 2; p.y = b.y[StickBody.HAND_R] + sa * 2;
        float sp = (big ? 3.6f : 6f) * s.mProjSpeed;
        if (!big) a += (rnd.nextFloat() - 0.5f) * 0.08f;
        p.vx = (float) Math.cos(a) * sp; p.vy = (float) Math.sin(a) * sp;
        p.big = big;
        p.team = s.team;
        p.life = big ? 90 : 45;
        plasma.add(p);
        // muzzle flash
        for (int k = 0; k < (big ? 6 : 2); k++) {
            World.Particle f = new World.Particle();
            f.x = p.x; f.y = p.y;
            f.vx = ca * (0.5f + rnd.nextFloat()) + (rnd.nextFloat() - 0.5f); f.vy = sa * (0.5f + rnd.nextFloat()) + (rnd.nextFloat() - 0.5f);
            f.color = PLASMA[3 + rnd.nextInt(2)];
            f.life = 4 + rnd.nextInt(4);
            w.parts.add(f);
        }
    }

    private void launchMissile(Stick s, int k) {
        StickBody b = s.body;
        float upX = s.attached ? -World.D[s.edge][0] : 0, upY = s.attached ? -World.D[s.edge][1] : -1;
        float tx = World.T[s.edge][0], ty = World.T[s.edge][1];
        Missile m = new Missile();
        m.x = s.neckX() + upX * 2 - tx * s.dir; m.y = s.neckY() + upY * 2 - ty * s.dir;
        float fan = (k - 1.5f) * 0.6f;                      // a fan of four, up and out
        m.vx = upX * 2.2f + tx * fan; m.vy = upY * 2.2f + ty * fan;
        m.team = s.team;
        m.ref = s.mRef;
        m.tx = s.mTX; m.ty = s.mTY;
        m.life = 130;
        missiles.add(m);
    }

    /** Trace the laser from his fist to the first wall, shield, enemy or screen edge; burn what it touches. */
    private void traceBeam(Stick s, boolean firing, boolean dealDamage) {
        StickBody b = s.body;
        float x = b.x[StickBody.HAND_R], y = b.y[StickBody.HAND_R];
        float dx = (float) Math.cos(s.beamA), dy = (float) Math.sin(s.beamA);
        float ex = x, ey = y;
        Object hit = null;
        for (int i = 0; i < 400; i++) {
            ex += dx; ey += dy;
            if (ex < 0 || ey < 0 || ex > w.gw - 1 || ey > w.gh - 1) break;
            if (!firing) continue;
            if (w.sand.solidFor(ex, ey, s.team)) { if (dealDamage) w.sand.hit(ex, ey, s.team, 1); break; }
            if (blockerAt(ex, ey, s.team) != null) { if (dealDamage) blockerAt(ex, ey, s.team).hp -= 0.6f; break; }
            Stick shielded = shieldAt(ex, ey, s.team);
            if (shielded != null) { if (dealDamage) shieldAbsorb(shielded, 0.4f, dx, dy); break; }
            Stick o = w.manHitAt(ex, ey, s.team, 1.5f, null);
            if (o != null) { hit = o; break; }
            boolean stop = false;
            for (Slime sl : w.slimes) if (Math.hypot(sl.cx() - ex, sl.cy() - ey) < 3) { hit = sl; stop = true; break; }
            if (stop) break;
            for (World.Bat bt : w.bats) if (bt.hp > 0 && Math.hypot(bt.x - ex, bt.y - ey) < 3) { hit = bt; stop = true; break; }
            if (stop) break;
        }
        s.beamOn = true;
        s.beamEX = ex; s.beamEY = ey;
        if (!firing) return;
        if (rnd.nextBoolean()) {
            World.Particle p = new World.Particle();
            p.x = ex; p.y = ey;
            p.vx = -dx * rnd.nextFloat() * 1.5f + (rnd.nextFloat() - 0.5f) * 1.6f; p.vy = -dy * rnd.nextFloat() * 1.5f + (rnd.nextFloat() - 0.5f) * 1.6f;
            p.color = rnd.nextBoolean() ? 0xFFFFFFFF : PLASMA[3];
            p.life = 4 + rnd.nextInt(5);
            w.parts.add(p);
        }
        if (!dealDamage || hit == null) return;
        if (hit instanceof Stick) w.hurtMan((Stick) hit, dx * 0.3f, dy * 0.3f, DMG_LASER, false, true);
        else if (hit instanceof Slime && ((Slime) hit).shielded()) ((Slime) hit).deflect(w, ((Slime) hit).cx(), ((Slime) hit).cy());
        else if (hit instanceof Slime) {
            int d = w.scaleDmg(DMG_LASER);
            ((Slime) hit).hp -= d; ((Slime) hit).lastBy = World.src; ((Slime) hit).flash = 2;
            if (World.src != null) World.src.dmgDealt += d;
        }
        else ((World.Bat) hit).damage(DMG_LASER);
    }

    /** A shielded stickman on another team whose bubble contains this point. */
    Stick shieldAt(float x, float y, int team) {
        for (Stick o : w.men) {
            if (o.dead || o.shieldT <= 0 || (team != World.NO_TEAM && o.team == team)) continue;
            if (Math.hypot(x - o.waistX(), y - o.waistY()) < 12) return o;
        }
        return null;
    }

    /** An expanding shockwave ring; with a team and damage it also knocks back and hurts what it passes. */
    void ring(float x, float y, float maxR, int team, int dmg, float knock) {
        Ring r = new Ring();
        r.x = x; r.y = y; r.maxR = maxR; r.team = team; r.dmg = dmg; r.knock = knock;
        rings.add(r);
    }

    private void explode(float x, float y, int team, float radius, int dmg, float knock) {
        ring(x, y, radius, team, dmg, knock);
        w.sand.blast(x, y, radius * 0.45f, 2.4f);
        for (int k = 0; k < 10; k++) {
            World.Particle p = new World.Particle();
            float a = rnd.nextFloat() * 6.28f, v = 0.6f + rnd.nextFloat() * 1.8f;
            p.x = x; p.y = y;
            p.vx = (float) Math.cos(a) * v; p.vy = (float) Math.sin(a) * v;
            p.color = k % 3 == 0 ? 0xFFFFFFFF : PLASMA[2 + rnd.nextInt(2)];
            p.life = 8 + rnd.nextInt(10);
            w.parts.add(p);
        }
    }

    private void tickTech() {
        for (int i = plasma.size() - 1; i >= 0; i--) {
            Plasma p = plasma.get(i);
            World.src = p.owner;
            p.t++;
            boolean hit = false;
            for (int step = 0; step < 2 && !hit; step++) {
                p.x += p.vx * 0.5f; p.y += p.vy * 0.5f;
                if (blocks(p.x, p.y, p.team, p.big ? 4 : 1)) hit = true;
                else if (p.big ? touches(p.team, p.x, p.y, 5) : hitAt(p.team, p.x, p.y, 3, DMG_PLASMA, p.vx * 0.2f, p.vy * 0.2f)) hit = true;
            }
            if (p.big && p.t % 2 == 0) {
                World.Particle q = new World.Particle();
                q.x = p.x; q.y = p.y;
                q.vx = -p.vx * 0.2f + (rnd.nextFloat() - 0.5f) * 0.6f; q.vy = -p.vy * 0.2f + (rnd.nextFloat() - 0.5f) * 0.6f;
                q.color = PLASMA[2 + rnd.nextInt(2)];
                q.life = 10;
                w.parts.add(q);
            }
            if (!hit && (p.x < 0 || p.x > w.gw - 1 || p.y < 0 || p.y > w.gh - 1 || --p.life <= 0)) hit = true;
            if (hit) {
                float x = World.clampF(p.x, 0, w.gw - 1), y = World.clampF(p.y, 0, w.gh - 1);
                if (p.big) explode(x, y, p.team, 16, DMG_CANNON, 3f);
                else w.sparks(x, y, 0, 0, PLASMA[3]);
                plasma.remove(i);
            }
        }
        for (int i = missiles.size() - 1; i >= 0; i--) {
            Missile m = missiles.get(i);
            World.src = m.owner;
            m.t++;
            if (m.ref != null && alive(m.ref)) { float[] t = targetOf(m.ref); m.tx = t[0]; m.ty = t[1]; }
            if (m.t > 8) {
                // homing: turn the velocity toward the target, accelerating to cruise speed
                float dx = m.tx - m.x, dy = m.ty - m.y, d = Math.max(1, (float) Math.hypot(dx, dy));
                m.vx += (dx / d * 3.6f - m.vx) * 0.09f;
                m.vy += (dy / d * 3.6f - m.vy) * 0.09f;
            } else { m.vx *= 0.96f; m.vy *= 0.96f; }
            m.x += m.vx; m.y += m.vy;
            // smoke trail and a hot nozzle
            World.Particle sm = new World.Particle();
            sm.x = m.x - m.vx * 0.6f; sm.y = m.y - m.vy * 0.6f;
            sm.vx = (rnd.nextFloat() - 0.5f) * 0.3f; sm.vy = (rnd.nextFloat() - 0.5f) * 0.3f;
            sm.color = rnd.nextInt(3) == 0 ? 0xFF9AA0A8 : 0xFF6A707A;
            sm.life = 14 + rnd.nextInt(10);
            w.parts.add(sm);
            boolean hit = blocks(m.x, m.y, m.team, 2) || hitAt(m.team, m.x, m.y, 3.5f, DMG_MISSILE, m.vx * 0.3f, m.vy * 0.3f);
            if (!hit && (m.x < 0 || m.x > w.gw - 1 || m.y < 0 || m.y > w.gh - 1 || --m.life <= 0)) hit = true;
            if (hit) {
                float x = World.clampF(m.x, 0, w.gw - 1), y = World.clampF(m.y, 0, w.gh - 1);
                for (int k = 0; k < 7; k++) {
                    World.Puff q = new World.Puff();
                    float a = rnd.nextFloat() * 6.28f, v = 0.4f + rnd.nextFloat();
                    q.x = x; q.y = y; q.vx = (float) Math.cos(a) * v; q.vy = (float) Math.sin(a) * v;
                    q.life = 10 + rnd.nextInt(8); q.size = 0.16f + rnd.nextFloat() * 0.1f;
                    q.orange = true; q.team = m.team;
                    w.puffs.add(q);
                }
                ring(x, y, 7, World.NO_TEAM, 0, 0);
                w.sand.blast(x, y, 2.5f, 1.8f);
                missiles.remove(i);
            }
        }
        for (int i = rings.size() - 1; i >= 0; i--) {
            Ring r = rings.get(i);
            World.src = r.owner;
            r.t++;
            float rad = r.radius();
            if (r.dmg > 0) {
                for (Stick o : w.men) {
                    if (o.dead || o.team == r.team || r.hit.contains(o)) continue;
                    float dx = o.waistX() - r.x, dy = o.waistY() - r.y, d = (float) Math.hypot(dx, dy);
                    if (d < rad + 2) {
                        r.hit.add(o);
                        o.attached = false;
                        o.body.airborne = StickBody.AIRBORNE_GRACE;
                        w.hurtMan(o, dx / Math.max(1, d) * r.knock, dy / Math.max(1, d) * r.knock, r.dmg, false, true);
                    }
                }
                for (Slime sl : w.slimes) {
                    if (r.hit.contains(sl)) continue;
                    float dx = sl.cx() - r.x, dy = sl.cy() - r.y, d = (float) Math.hypot(dx, dy);
                    if (d < rad + 2) { r.hit.add(sl); sl.hit(r.dmg, dx / Math.max(1, d), dy / Math.max(1, d)); }
                }
                for (World.Bat bt : w.bats) {
                    if (r.hit.contains(bt)) continue;
                    if (Math.hypot(bt.x - r.x, bt.y - r.y) < rad + 2) { r.hit.add(bt); bt.damage(r.dmg); }
                }
            }
            if (r.t >= Ring.LIFE) rings.remove(i);
        }
    }

    // ---- tech drawing ----
    /** His gauntlet, boot lights, an energy blade mid-swing, the laser and his shield. */
    void drawTech(Stick s) {
        StickBody b = s.body;
        float hx = b.x[StickBody.HAND_R], hy = b.y[StickBody.HAND_R];
        float ex = hx - b.x[StickBody.ELBOW_R], ey = hy - b.y[StickBody.ELBOW_R];
        float el = Math.max(0.1f, (float) Math.hypot(ex, ey));
        ex /= el; ey /= el;
        if (s.swingTick >= 0) {
            float bx = (float) Math.cos(s.swingAngle), by = (float) Math.sin(s.swingAngle);
            for (int pass = 0; pass < 2; pass++)
                for (int k = 1; k <= 10; k++) {
                    int x = Math.round(hx + bx * k), y = Math.round(hy + by * k);
                    if (pass == 0) { w.blend(x - 1, y, World.withAlpha(PLASMA[2], 120)); w.blend(x + 1, y, World.withAlpha(PLASMA[2], 120));
                        w.blend(x, y - 1, World.withAlpha(PLASMA[2], 120)); w.blend(x, y + 1, World.withAlpha(PLASMA[2], 120)); }
                    else w.put(x, y, k < 9 ? PLASMA[4] : PLASMA[3]);
                }
        }
        // gauntlet: a chunky forearm with a glowing emitter
        w.line(hx - ex * 2.5f, hy - ey * 2.5f, hx, hy, METAL);
        w.put(Math.round(hx - ex * 1.2f - ey), Math.round(hy - ey * 1.2f + ex), METAL_HI);
        boolean charged = s.move == T_CANNON && s.moveT < 30;
        int glow = charged ? PLASMA[4] : (w.clock / 6) % 2 == 0 ? PLASMA[3] : PLASMA[2];
        w.put(Math.round(hx + ex), Math.round(hy + ey), glow);
        if (charged) {
            int r = Math.max(1, s.moveT / 10);
            int cx = Math.round(hx + ex * 2), cy = Math.round(hy + ey * 2);
            w.puffSquare(cx, cy, r + 1, PLASMA[0], false);
            w.puffSquare(cx, cy, r, PLASMA[2], false);
            w.put(cx, cy, PLASMA[4]);
        }
        // jet boots
        for (int foot = StickBody.FOOT_L; foot <= StickBody.FOOT_R; foot++) {
            w.put(Math.round(b.x[foot]), Math.round(b.y[foot]), s.hoverT > 0 || s.leaping ? PLASMA[4] : METAL_HI);
        }
        if (s.beamOn) drawBeam(s, hx, hy);
        if (s.shieldT > 0) drawShield(s);
    }

    private void drawBeam(Stick s, float hx, float hy) {
        boolean firing = s.moveT >= 12;
        float dx = s.beamEX - hx, dy = s.beamEY - hy;
        int n = Math.max(1, (int) Math.hypot(dx, dy));
        float px = -dy / n, py = dx / n;
        if (!firing) {                                           // dotted red laser sight
            for (int k = 0; k <= n; k++) if (((k + w.clock) / 2) % 2 == 0)
                w.blend(Math.round(hx + dx * k / n), Math.round(hy + dy * k / n), World.withAlpha(LASER_SIGHT, 170));
            return;
        }
        float width = 1.5f + (float) Math.sin(w.clock * 1.3f) * 0.5f;
        for (int k = 0; k <= n; k++) {
            float x = hx + dx * k / n, y = hy + dy * k / n;
            for (int o = -2; o <= 2; o++) {
                float d = Math.abs(o);
                if (d > width + 0.5f) continue;
                int c = d < 0.5f ? PLASMA[4] : d < 1.5f ? PLASMA[3] : PLASMA[2];
                int a = d < 1.5f ? 255 : 140;
                w.blend(Math.round(x + px * o), Math.round(y + py * o), World.withAlpha(c, a));
            }
        }
        w.puffSquare(Math.round(s.beamEX), Math.round(s.beamEY), 2, World.withAlpha(PLASMA[3], 200), true);
        w.put(Math.round(s.beamEX), Math.round(s.beamEY), PLASMA[4]);
    }

    /** A hexagon-latticed bubble, brightest at its rim, flaring where it's been hit. */
    private void drawShield(Stick s) {
        float cx = s.waistX(), cy = s.waistY();
        float grow = Math.min(1, (160 - s.shieldT) / 6f);
        float R = 12 * grow;
        boolean dying = s.shieldT < 25 && (s.shieldT / 2) % 2 == 0;
        int alphaRim = dying ? 90 : 200, alphaFill = dying ? 15 : 34;
        int ri = (int) Math.ceil(R);
        for (int y = -ri; y <= ri; y++)
            for (int x = -ri; x <= ri; x++) {
                float d = (float) Math.hypot(x, y);
                if (d > R) continue;
                int gx = Math.round(cx) + x, gy = Math.round(cy) + y;
                if (d > R - 1) {
                    float ang = (float) Math.atan2(y, x);
                    float hitGlow = s.rippleT > 0 ? Math.max(0, (float) Math.cos(ang - s.rippleAng)) : 0;
                    int c = hitGlow > 0.85f ? PLASMA[4] : PLASMA[3];
                    w.blend(gx, gy, World.withAlpha(c, Math.min(255, alphaRim + (int) (hitGlow * 55))));
                } else {
                    // hex lattice: three families of lines 60 degrees apart
                    int u = x * 2, v = (int) Math.round(y * 1.732);
                    boolean line = ((u + v) % 8 + 8) % 8 == 0 || ((u - v) % 8 + 8) % 8 == 0 || (y % 5 + 5) % 5 == 0 && ((x / 4) % 2 == 0);
                    w.blend(gx, gy, World.withAlpha(PLASMA[2], line ? alphaFill * 2 : alphaFill / 2));
                }
            }
    }

    private void drawTechProjectiles() {
        for (Plasma p : plasma) {
            int x = Math.round(p.x), y = Math.round(p.y);
            if (p.big) {
                int r = 2 + ((p.t / 3) % 2);
                w.puffSquare(x, y, r + 1, PLASMA[0], false);
                w.puffSquare(x, y, r, PLASMA[1], false);
                w.puffSquare(x, y, r - 1, PLASMA[3], false);
                w.put(x, y, PLASMA[4]);
                float a = p.t * 0.5f;                                  // orbiting sparks
                w.put(Math.round(p.x + (float) Math.cos(a) * (r + 2)), Math.round(p.y + (float) Math.sin(a) * (r + 2)), PLASMA[3]);
                w.put(Math.round(p.x - (float) Math.cos(a) * (r + 2)), Math.round(p.y - (float) Math.sin(a) * (r + 2)), PLASMA[4]);
            } else {
                float l = Math.max(0.1f, (float) Math.hypot(p.vx, p.vy)), ux = p.vx / l, uy = p.vy / l;
                w.beam(p.x - ux * 2, p.y - uy * 2, p.x - ux * 7, p.y - uy * 7, PLASMA[2], 230);
                w.line(p.x - ux, p.y - uy, p.x - ux * 2, p.y - uy * 2, PLASMA[3]);
                w.put(x, y, PLASMA[4]);
                w.blend(x + 1, y, World.withAlpha(PLASMA[3], 120)); w.blend(x - 1, y, World.withAlpha(PLASMA[3], 120));
                w.blend(x, y + 1, World.withAlpha(PLASMA[3], 120)); w.blend(x, y - 1, World.withAlpha(PLASMA[3], 120));
            }
        }
        for (Missile m : missiles) {
            float l = Math.max(0.1f, (float) Math.hypot(m.vx, m.vy)), ux = m.vx / l, uy = m.vy / l;
            w.line(m.x - ux * 3, m.y - uy * 3, m.x, m.y, METAL_HI);
            w.put(Math.round(m.x + ux), Math.round(m.y + uy), MISSILE_TIP);
            w.put(Math.round(m.x - ux * 4), Math.round(m.y - uy * 4), m.t % 2 == 0 ? 0xFFFFE08A : 0xFFFF9A3A);
        }
        for (Ring r : rings) {
            float rad = r.radius();
            int a = Math.round(255 * (1 - r.t / (float) Ring.LIFE));
            int n = Math.max(8, (int) (rad * 6.3f));
            for (int k = 0; k < n; k++) {
                float ang = k / (float) n * 6.2832f;
                w.blend(Math.round(r.x + (float) Math.cos(ang) * rad), Math.round(r.y + (float) Math.sin(ang) * rad), World.withAlpha(PLASMA[4], a));
                if (rad > 3) w.blend(Math.round(r.x + (float) Math.cos(ang) * (rad - 1.5f)), Math.round(r.y + (float) Math.sin(ang) * (rad - 1.5f)), World.withAlpha(PLASMA[2], a / 2));
            }
        }
    }

    // ============================================================ spawning effects
    private void gatherWater(Stick s, float ox, float oy) {
        // droplets lift off the surface below and stream into the orb
        float dx = World.D[s.edge][0], dy = World.D[s.edge][1];
        float bx = s.body.feetX() + World.T[s.edge][0] * (rnd.nextFloat() - 0.5f) * 16;
        float by = s.body.feetY() + World.T[s.edge][1] * (rnd.nextFloat() - 0.5f) * 16;
        World.Particle p = new World.Particle();
        p.x = bx - dx; p.y = by - dy;
        float k = 1f / 9;
        p.vx = (ox - p.x) * k; p.vy = (oy - p.y) * k;
        p.color = rnd.nextBoolean() ? W_LIGHT : W_MID;
        p.life = 9;
        w.parts.add(p);
    }

    private void launchWhip(Stick s) {
        WaterLine l = new WaterLine();
        StickBody b = s.body;
        float hx = b.x[StickBody.HAND_R], hy = b.y[StickBody.HAND_R];
        for (int i = 0; i < WaterLine.N; i++) { l.x[i] = l.px[i] = hx; l.y[i] = l.py[i] = hy; }
        l.sx = hx; l.sy = hy;
        l.ref = s.mRef;
        l.tx = s.mTX; l.ty = s.mTY;
        l.curve = (rnd.nextBoolean() ? 1 : -1) * (8 + rnd.nextFloat() * 10);
        l.dur = Math.max(10, Math.min(34, Math.round((float) Math.hypot(s.mTX - hx, s.mTY - hy) / 4.2f)));
        l.team = s.team;
        l.gx = World.D[s.edge][0] * 0.04f; l.gy = World.D[s.edge][1] * 0.04f;
        lines.add(l);
    }

    private void throwShard(Stick s, float spread) {
        float hx = s.body.x[StickBody.HAND_R], hy = s.body.y[StickBody.HAND_R];
        float a = leadAngle(s, hx, hy, 4.6f) + spread;
        IceBolt ib = new IceBolt();
        ib.x = hx + (float) Math.cos(a) * 2; ib.y = hy + (float) Math.sin(a) * 2;
        ib.vx = (float) Math.cos(a) * 4.6f * s.mProjSpeed; ib.vy = (float) Math.sin(a) * 4.6f * s.mProjSpeed;
        ib.team = s.team;
        ib.life = 60;
        iceBolts.add(ib);
    }

    /** Raise a wall (`ice` or stone) on his surface at the point nearest (px, py); `attack` makes it a launching spike. */
    void raise(Stick s, float px, float py, boolean ice, boolean attack) {
        Barrier b = new Barrier();
        b.ice = ice;
        b.attack = attack;
        b.team = s.team;
        b.edge = s.edge;
        float m = 4;
        switch (b.edge) {
            case World.BOTTOM: b.bx = World.clampF(px, w.minC + m, w.maxX - m); b.by = w.maxY + 1; break;
            case World.TOP: b.bx = World.clampF(px, w.minC + m, w.maxX - m); b.by = w.minC - 1; break;
            case World.RIGHT: b.bx = w.maxX + 1; b.by = World.clampF(py, w.minC + m, w.maxY - m); break;
            default: b.bx = w.minC - 1; b.by = World.clampF(py, w.minC + m, w.maxY - m);
        }
        b.maxH = attack ? 13 : ice ? 15 : 14;
        b.halfW = ice ? 4 : 4.5f;
        b.growT = attack ? 6 : 10;
        b.life = attack ? 120 : 230;
        b.hp = ice ? 6 : 10;
        float upX = -World.D[b.edge][0], upY = -World.D[b.edge][1];
        float tx = World.T[b.edge][0], ty = World.T[b.edge][1];
        if (ice) {
            // a fan of crystal shards: tall in the middle, leaning out at the sides
            float[][] spec = {{0, 0, 15, 2.4f}, {-0.36f, -1.6f, 11, 2.0f}, {0.34f, 1.6f, 11.5f, 2.0f},
                    {-0.8f, -2.8f, 6.5f, 1.6f}, {0.78f, 2.8f, 7, 1.6f}};
            b.shards = shardsFrom(spec, upX, upY, tx, ty, 0.12f);
        } else {
            float[][] spec = attack
                    ? new float[][]{{0, 0, 13, 3.4f}, {-0.4f, -2.6f, 7, 2.2f}, {0.42f, 2.6f, 7.5f, 2.2f}}
                    : new float[][]{{0, 0, 14, 3.6f}, {-0.28f, -2.8f, 9, 2.6f}, {0.3f, 2.8f, 8.5f, 2.6f}};
            b.shards = shardsFrom(spec, upX, upY, tx, ty, 0.06f);
        }
        barriers.add(b);
    }

    private Shard[] shardsFrom(float[][] spec, float upX, float upY, float tx, float ty, float jitter) {
        Shard[] out = new Shard[spec.length];
        for (int i = 0; i < spec.length; i++) {
            float a = spec[i][0] + (rnd.nextFloat() - 0.5f) * jitter * 2;
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            Shard sh = new Shard();
            // rotate "up" by a toward the tangent
            sh.ux = upX * c + tx * sn;
            sh.uy = upY * c + ty * sn;
            sh.ox = tx * spec[i][1];
            sh.oy = ty * spec[i][1];
            sh.len = spec[i][2] * (0.92f + rnd.nextFloat() * 0.16f);
            sh.w = spec[i][3];
            sh.phase = rnd.nextFloat() * 6.28f;
            out[i] = sh;
        }
        return out;
    }

    private void throwFireball(Stick s, int hand, float a) {
        Fireball f = new Fireball();
        f.x = s.body.x[hand] + (float) Math.cos(a) * 2;
        f.y = s.body.y[hand] + (float) Math.sin(a) * 2;
        f.vx = (float) Math.cos(a) * 4.4f * s.mProjSpeed; f.vy = (float) Math.sin(a) * 4.4f * s.mProjSpeed;
        f.team = s.team;
        f.life = 60;
        f.home = s.attached ? s.edge : World.BOTTOM;
        fireballs.add(f);
    }

    void firePuff(Stick s, float x, float y, float vx, float vy, float life) {
        World.Puff p = new World.Puff();
        p.x = x; p.y = y;
        p.vx = vx + (rnd.nextFloat() - 0.5f) * 0.6f;
        p.vy = vy + (rnd.nextFloat() - 0.5f) * 0.6f;
        p.age = 0;
        p.life = life * (0.8f + rnd.nextFloat() * 0.4f);
        p.size = 0.16f + rnd.nextFloat() * 0.1f;
        p.upX = s.attached ? -World.D[s.edge][0] : 0;
        p.upY = s.attached ? -World.D[s.edge][1] : -1;
        p.team = s.team;
        p.orange = true;
        p.ember = rnd.nextFloat() < 0.08f;
        w.puffs.add(p);
    }

    private void chargeSpark(Stick s) {
        StickBody b = s.body;
        int hand = rnd.nextBoolean() ? StickBody.HAND_R : StickBody.HAND_L;
        World.Particle p = new World.Particle();
        float a = rnd.nextFloat() * 6.28f;
        p.x = b.x[hand] + (float) Math.cos(a) * 2; p.y = b.y[hand] + (float) Math.sin(a) * 2;
        p.vx = -(float) Math.sin(a) * 0.8f; p.vy = (float) Math.cos(a) * 0.8f;
        p.color = rnd.nextInt(3) == 0 ? TIP_CORE : BOLT_CORE;
        p.life = 5;
        w.parts.add(p);
        if (s.moveT % 6 == 0) {
            // a crackle jumping between his hands
            Bolt crackle = new Bolt();
            crackle.xs = new float[]{b.x[StickBody.HAND_R], (b.x[StickBody.HAND_R] + b.x[StickBody.HAND_L]) / 2 + (rnd.nextFloat() - 0.5f) * 3, b.x[StickBody.HAND_L]};
            crackle.ys = new float[]{b.y[StickBody.HAND_R], (b.y[StickBody.HAND_R] + b.y[StickBody.HAND_L]) / 2 + (rnd.nextFloat() - 0.5f) * 3, b.y[StickBody.HAND_L]};
            crackle.life = 3;
            crackle.seed = rnd.nextInt();
            bolts.add(crackle);
        }
    }

    /** Lightning: a jagged line from his fingers to the target (or the first foreign wall in the way), with forks. */
    private void castBolt(Stick s) {
        float hx = s.body.x[StickBody.HAND_R], hy = s.body.y[StickBody.HAND_R];
        float tx = s.mTX, ty = s.mTY;
        // stopped by a wall?
        int steps = (int) Math.max(1, Math.hypot(tx - hx, ty - hy));
        Barrier wall = null;
        for (int i = 1; i <= steps && wall == null; i++) {
            float k = i / (float) steps;
            wall = blockerAt(hx + (tx - hx) * k, hy + (ty - hy) * k, s.team);
            if (wall != null) { tx = hx + (tx - hx) * k; ty = hy + (ty - hy) * k; }
        }
        Bolt bolt = new Bolt();
        int n = Math.max(4, steps / 9);
        bolt.xs = new float[n + 1];
        bolt.ys = new float[n + 1];
        float len = (float) Math.hypot(tx - hx, ty - hy);
        float px = -(ty - hy) / Math.max(1, len), py = (tx - hx) / Math.max(1, len);
        for (int i = 0; i <= n; i++) {
            float k = i / (float) n;
            float j = (i == 0 || i == n) ? 0 : (rnd.nextFloat() - 0.5f) * 9 * (float) Math.sin(k * Math.PI);
            bolt.xs[i] = hx + (tx - hx) * k + px * j;
            bolt.ys[i] = hy + (ty - hy) * k + py * j;
        }
        bolt.life = 16;
        bolt.seed = rnd.nextInt();
        bolt.strike = true;
        // a couple of forks off the main channel
        for (int f = 0; f < 2; f++) {
            int at = 1 + rnd.nextInt(Math.max(1, n - 1));
            float a = (float) Math.atan2(ty - hy, tx - hx) + (rnd.nextBoolean() ? 1 : -1) * (0.5f + rnd.nextFloat() * 0.6f);
            float[] fxs = new float[4], fys = new float[4];
            fxs[0] = bolt.xs[at]; fys[0] = bolt.ys[at];
            for (int i = 1; i < 4; i++) {
                fxs[i] = fxs[i - 1] + (float) Math.cos(a) * 5 + (rnd.nextFloat() - 0.5f) * 3;
                fys[i] = fys[i - 1] + (float) Math.sin(a) * 5 + (rnd.nextFloat() - 0.5f) * 3;
            }
            bolt.forks.add(new float[][]{fxs, fys});
        }
        bolts.add(bolt);
        w.sand.blast(tx, ty, 2.5f, 2f);
        w.sand.heat(tx, ty, 3);                         // lightning sets things alight
        if (wall != null) wall.hp -= 8;
        else hitAt(s.team, tx, ty, 6, DMG_BOLT, (tx - hx) / Math.max(1, len) * 2.5f, (ty - hy) / Math.max(1, len) * 2.5f);
        for (int k = 0; k < 8; k++) {
            World.Particle p = new World.Particle();
            p.x = tx; p.y = ty;
            p.vx = (rnd.nextFloat() - 0.5f) * 3; p.vy = (rnd.nextFloat() - 0.5f) * 3;
            p.color = k % 2 == 0 ? TIP_CORE : BOLT_CORE;
            p.life = 8 + rnd.nextInt(8);
            w.parts.add(p);
        }
    }

    // ============================================================ hitting things
    /** Damage the first foreign thing within r of (x, y). Returns true if something was hit. */
    boolean hitAt(int team, float x, float y, float r, int dmg, float kx, float ky) {
        Stick o = w.manHitAt(x, y, team, r * 0.6f, null);
        if (o != null) { w.hurtMan(o, kx, ky, dmg, false, true); return true; }
        for (Slime sl : w.slimes) {
            if (Math.hypot(sl.cx() - x, sl.cy() - y) < r) {
                float l = Math.max(0.1f, (float) Math.hypot(kx, ky));
                sl.hit(dmg, kx / l, ky / l);
                return true;
            }
        }
        for (World.Bat b : w.bats) {
            if (b.hp > 0 && Math.hypot(b.x - x, b.y - y) < r + 1) { b.damage(dmg); return true; }
        }
        return false;
    }

    /** Is anything foreign within r of (x, y)? (No damage: the cannon orb detonates on contact.) */
    boolean touches(int team, float x, float y, float r) {
        if (w.manHitAt(x, y, team, r * 0.6f, null) != null) return true;
        for (Slime sl : w.slimes) if (Math.hypot(sl.cx() - x, sl.cy() - y) < r) return true;
        for (World.Bat b : w.bats) if (b.hp > 0 && Math.hypot(b.x - x, b.y - y) < r + 1) return true;
        return false;
    }

    /** Everything foreign within r of a point (the fire kick). */
    private void hitAround(Stick s, float x, float y, float r, int dmg, float knock) {
        for (Stick o : w.men) {
            if (o.dead || o.team == s.team) continue;
            float dx = o.waistX() - x, dy = o.waistY() - y, d = (float) Math.hypot(dx, dy);
            if (d < r) w.hurtMan(o, dx / Math.max(1, d) * knock, dy / Math.max(1, d) * knock, dmg, false, true);
        }
        for (Slime sl : w.slimes) {
            float dx = sl.cx() - x, dy = sl.cy() - y, d = (float) Math.hypot(dx, dy);
            if (d < r) sl.hit(dmg, dx / Math.max(1, d), dy / Math.max(1, d));
        }
        for (World.Bat b : w.bats) if (Math.hypot(b.x - x, b.y - y) < r) b.damage(dmg);
    }

    /** A foreign wall at this point, if any (own team's walls let their shots through). */
    Barrier blockerAt(float x, float y, int team) {
        for (Barrier b : barriers) {
            if (b.dead || (team != World.NO_TEAM && b.team == team)) continue;
            if (b.contains(x, y)) return b;
        }
        return null;
    }

    /** Called by World for every arrow, star, bullet and flame: stopped by a wall? Chips it. */
    boolean blocks(float x, float y, int team, float wallDamage) {
        if (w.sand.hit(x, y, team, wallDamage)) return true;              // knocks grains loose
        Barrier b = blockerAt(x, y, team);
        if (b != null) { b.hp -= wallDamage; return true; }
        Stick sh = shieldAt(x, y, team);
        if (sh != null) {
            shieldAbsorb(sh, wallDamage * 0.5f, sh.waistX() - x, sh.waistY() - y);
            return true;
        }
        return false;
    }

    // ============================================================ simulation
    void tick() {
        tickBarriers();
        tickLines();
        tickIceBolts();
        tickFireballs();
        tickLobs();
        tickTides();
        tickFireWalls();
        tickStuckIce();
        tickTech();
        for (int i = bolts.size() - 1; i >= 0; i--) if (++bolts.get(i).t >= bolts.get(i).life) bolts.remove(i);
        for (int i = glints.size() - 1; i >= 0; i--) {
            Glint g = glints.get(i);
            g.x += g.vx; g.y += g.vy;
            g.vx *= 0.92f; g.vy *= 0.92f;
            if (++g.age >= g.life) glints.remove(i);
        }
    }

    private void tickBarriers() {
        for (int i = barriers.size() - 1; i >= 0; i--) {
            Barrier b = barriers.get(i);
            World.src = b.owner;
            b.t++;
            if (b.ice && b.life - b.t < 70 && b.t % 5 == 0) melt(b, 1, 0.2f);   // dripping as it goes
            if (b.t >= b.life || b.hp <= 0) {
                if (b.ice) melt(b, b.hp <= 0 ? 6 : 16, b.hp <= 0 ? 1.4f : 0.4f);  // into a puddle (or a splash)
                shatter(b);
                b.dead = true;
                w.releaseHolder(b);                                      // lets go of any limbs it held
                barriers.remove(i);
                continue;
            }
            // a piercing spike freezes whatever limbs it runs through as it shoots up;
            // a freezing column catches anything inside it while it stands
            if ((b.pierce && b.t <= b.growT + 1) || b.freezeAll) {
                for (Stick o : w.men) {
                    if (o.dead || o.team == b.team) continue;
                    boolean caught = false;
                    for (int j = 0; j < StickBody.N; j++) {
                        if (o.body.pinned[j] || !b.contains(o.body.x[j], o.body.y[j])) continue;
                        w.freezeJoint(o, j, b);
                        caught = true;
                    }
                    if (caught && b.hit.add(o)) w.hurtMan(o, 0, 0, b.freezeAll ? 1 : DMG_PIERCE, false, true);
                }
            }
            // a rising attack spike throws slimes standing over it
            if (b.attack && b.t <= b.growT) {
                for (Slime sl : w.slimes) {
                    if (b.contains(sl.cx(), sl.cy()) && !b.hit.contains(sl)) {
                        b.hit.add(sl);
                        sl.hit(DMG_SPIKE, -World.D[b.edge][0], -World.D[b.edge][1]);
                    }
                }
            }
        }
    }

    /**
     * Walls are solid to stickmen: a joint inside one is pushed out sideways,
     * or up onto its top. A spike that's still shooting up carries whatever
     * stands over it up with it and flings it off the tip.
     */
    void collideMan(Stick s) {
        if (barriers.isEmpty() || s.dead) return;
        StickBody m = s.body;
        for (Barrier b : barriers) {
            float upX = -World.D[b.edge][0], upY = -World.D[b.edge][1];
            float tx = World.T[b.edge][0], ty = World.T[b.edge][1];
            float h = b.height();
            if (h < 1) continue;
            boolean rising = b.t <= b.growT;
            boolean launched = false;
            for (int i = 0; i < StickBody.N; i++) {
                if (i == m.dragJoint || m.pinned[i]) continue;
                float rx = m.x[i] - b.bx, ry = m.y[i] - b.by;
                float u = rx * tx + ry * ty, v = rx * upX + ry * upY;
                if (v < -0.5f || v > h + 0.5f) continue;
                float hw = b.halfWidthAt(v);
                if (Math.abs(u) > hw) continue;
                float vu = (m.x[i] - m.px[i]) * tx + (m.y[i] - m.py[i]) * ty;
                float vv = (m.x[i] - m.px[i]) * upX + (m.y[i] - m.py[i]) * upY;
                if (rising || v > h - 2) {
                    // onto the top (and up with it, if it's still growing)
                    float nv = h + 0.6f;
                    float lift = rising ? b.maxH / b.growT * (b.attack ? 1.9f : 1.2f) : 0;
                    vv = Math.max(vv, lift);
                    m.x[i] = b.bx + tx * u + upX * nv; m.y[i] = b.by + ty * u + upY * nv;
                    if (!rising) vu *= StickBody.TANGENT_FRICTION;              // grip on top, like the ground
                    m.px[i] = m.x[i] - tx * vu - upX * vv; m.py[i] = m.y[i] - ty * vu - upY * vv;
                    if (!rising) { m.contactAny++; m.contacts[b.edge]++; m.airborne = 0; }
                    if (rising && b.attack && b.team != s.team) launched = true;
                } else {
                    float nu = Math.signum(u == 0 ? 1 : u) * (hw + 0.6f);
                    m.x[i] = b.bx + tx * nu + upX * v; m.y[i] = b.by + ty * nu + upY * v;
                    m.px[i] = m.x[i] - upX * vv; m.py[i] = m.y[i] - upY * vv;
                }
            }
            if (launched && !b.hit.contains(s)) {
                b.hit.add(s);
                s.attached = false;
                m.airborne = StickBody.AIRBORNE_GRACE;
                Stick was = World.src;
                World.src = b.owner;                                   // the spike's earthbender gets the credit
                w.hurtMan(s, upX * 0.5f, upY * 0.5f, DMG_SPIKE, false, true);
                World.src = was;
            }
        }
    }

    private void shatter(Barrier b) {
        float upX = -World.D[b.edge][0], upY = -World.D[b.edge][1];
        float h = b.height();
        if (b.pierce && !b.ice) {
            // stone spikes crumble back into falling sand
            for (int k = 0; k < 14 && w.sand.free.size() < Sand.MAX_FREE; k++) {
                Shard sh = b.shards[rnd.nextInt(b.shards.length)];
                float along = rnd.nextFloat() * sh.len * Math.max(0.3f, h / b.maxH);
                Sand.Grain g = new Sand.Grain();
                g.x = b.bx + sh.ox + sh.ux * along; g.y = b.by + sh.oy + sh.uy * along;
                g.vx = (rnd.nextFloat() - 0.5f) * 0.8f; g.vy = (rnd.nextFloat() - 0.5f) * 0.8f;
                g.home = (byte) b.edge;
                g.tone = (byte) (rnd.nextInt(3) | Sand.ROCKY);
                g.sink = true;
                w.sand.free.add(g);
            }
        }
        for (Shard sh : b.shards) {
            float sc = h / b.maxH;
            for (int k = 0; k < (b.ice ? 3 : 4); k++) {
                float along = rnd.nextFloat() * sh.len * sc;
                float x = b.bx + sh.ox + sh.ux * along, y = b.by + sh.oy + sh.uy * along;
                if (b.ice) {
                    Glint g = new Glint();
                    float a = rnd.nextFloat() * 6.28f, v = 0.3f + rnd.nextFloat() * 1.2f;
                    g.x = x; g.y = y;
                    g.vx = (float) Math.cos(a) * v + upX * 0.4f; g.vy = (float) Math.sin(a) * v + upY * 0.4f;
                    g.life = 15 + rnd.nextInt(18);
                    glints.add(g);
                } else {
                    World.Particle p = new World.Particle();
                    p.x = x; p.y = y;
                    p.vx = (rnd.nextFloat() - 0.5f) * 1.6f + upX * 0.6f; p.vy = (rnd.nextFloat() - 0.5f) * 1.6f + upY * 0.6f;
                    p.gx = -upX * 0.12f; p.gy = -upY * 0.12f;
                    p.color = ROCK[2 + rnd.nextInt(3)];
                    p.life = 30 + rnd.nextInt(25);
                    w.parts.add(p);
                }
            }
        }
    }

    private void tickLines() {
        for (int i = lines.size() - 1; i >= 0; i--) {
            WaterLine l = lines.get(i);
            World.src = l.owner;
            l.t++;
            if (l.ref != null && alive(l.ref)) { float[] t = targetOf(l.ref); l.tx = t[0]; l.ty = t[1]; }
            // the head follows a curving path that bends in toward the target
            float k = Math.min(1, l.t / (float) l.dur);
            float e = k * k * (3 - 2 * k);
            float dx = l.tx - l.sx, dy = l.ty - l.sy, len = Math.max(1, (float) Math.hypot(dx, dy));
            float px = -dy / len, py = dx / len;
            float bend = (float) Math.sin(Math.PI * e) * l.curve + (float) Math.sin(l.t * 0.7f) * 1.2f;
            l.px[0] = l.x[0]; l.py[0] = l.y[0];
            l.x[0] = l.sx + dx * e + px * bend;
            l.y[0] = l.sy + dy * e + py * bend;
            // the body: a rope of points dragged along behind, swinging and settling
            for (int j = 1; j < WaterLine.N; j++) {
                float vx = (l.x[j] - l.px[j]) * 0.88f + l.gx, vy = (l.y[j] - l.py[j]) * 0.88f + l.gy;
                l.px[j] = l.x[j]; l.py[j] = l.y[j];
                l.x[j] += vx; l.y[j] += vy;
            }
            for (int it = 0; it < 2; it++) {
                for (int j = 1; j < WaterLine.N; j++) {
                    float ddx = l.x[j] - l.x[j - 1], ddy = l.y[j] - l.y[j - 1];
                    float d = (float) Math.hypot(ddx, ddy);
                    if (d > 1.7f) { l.x[j] = l.x[j - 1] + ddx / d * 1.7f; l.y[j] = l.y[j - 1] + ddy / d * 1.7f; }
                }
            }
            if (l.t % 2 == 0) {
                int j = rnd.nextInt(WaterLine.N);
                World.Particle p = new World.Particle();
                p.x = l.x[j]; p.y = l.y[j];
                p.vx = (rnd.nextFloat() - 0.5f) * 0.6f; p.vy = (rnd.nextFloat() - 0.5f) * 0.6f;
                p.gx = l.gx * 2; p.gy = l.gy * 2;
                p.color = W_LIGHT;
                p.life = 10;
                w.parts.add(p);
            }
            float hvx = l.x[0] - l.px[0], hvy = l.y[0] - l.py[0];
            boolean splash = blocks(l.x[0], l.y[0], l.team, 2);
            if (!splash && hitAt(l.team, l.x[0], l.y[0], 5, DMG_WHIP, hvx * 0.6f, hvy * 0.6f)) splash = true;
            if (!splash && l.t >= l.dur + 2) splash = true;
            if (splash) {
                // the whip falls apart into real water that splashes down and pools
                int home = homeFor(l.gx, l.gy);
                for (int j = 0; j < WaterLine.N; j += 2) {
                    w.fluid.drop(l.x[j], l.y[j], (l.x[j] - l.px[j]) * 0.35f + (rnd.nextFloat() - 0.5f) * 1.2f,
                            (l.y[j] - l.py[j]) * 0.35f + (rnd.nextFloat() - 0.5f) * 1.2f, Fluid.WATER, home, l.team);
                }
                for (int j = 0; j < WaterLine.N; j++) {
                    for (int c = 0; c < (j < 4 ? 3 : 1); c++) {
                        World.Particle p = new World.Particle();
                        p.x = l.x[j]; p.y = l.y[j];
                        p.vx = (l.x[j] - l.px[j]) * 0.5f + (rnd.nextFloat() - 0.5f) * 1.8f;
                        p.vy = (l.y[j] - l.py[j]) * 0.5f + (rnd.nextFloat() - 0.5f) * 1.8f;
                        p.gx = l.gx * 3; p.gy = l.gy * 3;
                        p.color = c == 0 ? W_LIGHT : rnd.nextBoolean() ? W_FOAM : W_MID;
                        p.life = 20 + rnd.nextInt(20);
                        w.parts.add(p);
                    }
                }
                lines.remove(i);
            }
        }
    }

    private void tickIceBolts() {
        for (int i = iceBolts.size() - 1; i >= 0; i--) {
            IceBolt ib = iceBolts.get(i);
            World.src = ib.owner;
            boolean hit = false, stick = false;
            for (int step = 0; step < 2 && !hit; step++) {
                ib.x += ib.vx * 0.5f; ib.y += ib.vy * 0.5f;
                if (hitAt(ib.team, ib.x, ib.y, 3.5f, DMG_SHARD, ib.vx * 0.2f, ib.vy * 0.2f)) hit = true;
                else if (blocks(ib.x, ib.y, ib.team, 0.5f)) hit = true;
                else if (w.sand.solidFor(ib.x, ib.y, World.NO_TEAM)) { hit = true; stick = true; }
            }
            if (!hit && (ib.x < 0 || ib.x > w.gw - 1 || ib.y < 0 || ib.y > w.gh - 1)) { hit = true; stick = true; }
            if (!hit && --ib.life <= 0) hit = true;
            if (stick) {
                // it drives into the ground and stays there, melting
                StuckIce si = new StuckIce();
                float v = Math.max(0.01f, (float) Math.hypot(ib.vx, ib.vy));
                si.ux = ib.vx / v; si.uy = ib.vy / v;
                si.x = World.clampF(ib.x, 0, w.gw - 1); si.y = World.clampF(ib.y, 0, w.gh - 1);
                si.home = nearestEdge(si.x, si.y);
                si.max = si.life = 220 + rnd.nextInt(120);
                stuckIce.add(si);
                w.sand.freeze(si.x, si.y, 2.5f);
                iceBolts.remove(i);
                continue;
            }
            if (hit) {
                for (int k = 0; k < 4; k++) {
                    Glint g = new Glint();
                    float a = rnd.nextFloat() * 6.28f, v = 0.3f + rnd.nextFloat();
                    g.x = World.clampF(ib.x, 0, w.gw - 1); g.y = World.clampF(ib.y, 0, w.gh - 1);
                    g.vx = (float) Math.cos(a) * v; g.vy = (float) Math.sin(a) * v;
                    g.life = 12 + rnd.nextInt(12);
                    glints.add(g);
                }
                iceBolts.remove(i);
            }
        }
    }

    private void tickFireballs() {
        for (int i = fireballs.size() - 1; i >= 0; i--) {
            Fireball f = fireballs.get(i);
            World.src = f.owner;
            boolean hit = false;
            for (int step = 0; step < 2 && !hit; step++) {
                f.x += f.vx * 0.5f; f.y += f.vy * 0.5f;
                if (hitAt(f.team, f.x, f.y, 3.5f, DMG_FIREBALL, f.vx * 0.3f, f.vy * 0.3f)) hit = true;
                else if (blocks(f.x, f.y, f.team, 2)) hit = true;
                else if (w.fluid.count() > 0 && w.fluid.wet(f.x, f.y)) hit = true;      // doused
            }
            // a tail of fire pixels, each burning out on its own and rising
            w.fluid.flames(f.x - f.vx * 0.5f, f.y - f.vy * 0.5f, 2, -f.vx * 0.15f, -f.vy * 0.15f, 0.3f, f.home);
            if (!hit && (f.x < 0 || f.x > w.gw - 1 || f.y < 0 || f.y > w.gh - 1 || --f.life <= 0)) hit = true;
            if (hit) {
                if (w.fluid.heat(f.x, f.y, 3)) w.fluid.steam(f.x, f.y, 4, nearestEdge(f.x, f.y));
                w.sand.blast(World.clampF(f.x, 0, w.gw - 1), World.clampF(f.y, 0, w.gh - 1), 2, 1.5f);
                // it bursts into flame pixels that scatter and climb...
                w.fluid.flames(World.clampF(f.x, 0, w.gw - 1), World.clampF(f.y, 0, w.gh - 1), 22,
                        f.vx * 0.15f, f.vy * 0.15f, 1.3f, f.home);
                for (int k = 0; k < 5; k++) {                     // ...round a short-lived hot core
                    World.Puff q = new World.Puff();
                    float a = rnd.nextFloat() * 6.28f, v = 0.5f + rnd.nextFloat() * 1.2f;
                    q.x = World.clampF(f.x, 0, w.gw - 1); q.y = World.clampF(f.y, 0, w.gh - 1);
                    q.vx = (float) Math.cos(a) * v; q.vy = (float) Math.sin(a) * v;
                    q.life = 12 + rnd.nextInt(10);
                    q.size = 0.18f + rnd.nextFloat() * 0.12f;
                    q.orange = true;
                    q.team = f.team;
                    q.ember = k == 0;
                    w.puffs.add(q);
                }
                fireballs.remove(i);
            }
        }
    }

    // ============================================================ water and fire, falling-sand style
    /** The screen edge nearest a point (for which way spilled water falls). */
    int nearestEdge(float x, float y) {
        float db = w.gh - 1 - y, dr = w.gw - 1 - x, dt = y, dl = x;
        float m = Math.min(Math.min(db, dr), Math.min(dt, dl));
        return m == db ? World.BOTTOM : m == dr ? World.RIGHT : m == dt ? World.TOP : World.LEFT;
    }

    /** The edge a gravity vector points at. */
    static int homeFor(float gx, float gy) {
        if (Math.abs(gx) > Math.abs(gy)) return gx > 0 ? World.RIGHT : World.LEFT;
        return gy < 0 ? World.TOP : World.BOTTOM;
    }

    /** Everything foreign within r of (x, y): hurt it, pushed outward plus `lift` along (upX, upY). */
    void splash(int team, float x, float y, float r, int dmg, float knock, float upX, float upY, float lift) {
        for (Stick o : w.men) {
            if (o.dead || o.team == team) continue;
            float dx = o.waistX() - x, dy = o.waistY() - y, d = (float) Math.hypot(dx, dy);
            if (d < r) w.hurtMan(o, dx / Math.max(1, d) * knock + upX * lift, dy / Math.max(1, d) * knock + upY * lift, dmg, false, true);
        }
        for (Slime sl : w.slimes) {
            float dx = sl.cx() - x, dy = sl.cy() - y, d = (float) Math.hypot(dx, dy);
            if (d < r) sl.hit(dmg, dx / Math.max(1, d), dy / Math.max(1, d));
        }
        for (World.Bat bt : w.bats) if (bt.hp > 0 && Math.hypot(bt.x - x, bt.y - y) < r) bt.damage(dmg);
    }

    /** Melting ice: n drops of water from random points of the wall's crystals. */
    private void melt(Barrier b, int n, float spray) {
        float h = b.height();
        float upX = -World.D[b.edge][0], upY = -World.D[b.edge][1];
        for (int k = 0; k < n; k++) {
            Shard sh = b.shards[rnd.nextInt(b.shards.length)];
            float along = rnd.nextFloat() * sh.len * (h / b.maxH);
            float x = b.bx + sh.ox + sh.ux * along, y = b.by + sh.oy + sh.uy * along;
            w.fluid.drop(x + upX, y + upY, (rnd.nextFloat() - 0.5f) * spray * 2 + upX * spray,
                    (rnd.nextFloat() - 0.5f) * spray * 2 + upY * spray, Fluid.WATER, b.edge, b.team);
        }
    }

    /** A water ball (or a fire bomb) lobbed in an arc at his target. */
    private void throwLob(Stick s, boolean fire) {
        StickBody b = s.body;
        float hx = b.x[StickBody.HAND_R], hy = b.y[StickBody.HAND_R];
        float speed = (fire ? 3.0f : 3.3f) * s.mProjSpeed, g = 0.07f;
        float dx = World.D[s.edge][0], dy = World.D[s.edge][1];
        if (!s.attached) { dx = 0; dy = 1; }
        // lead the target and aim high for the drop, like the bow
        float t = (float) Math.hypot(s.mTX - hx, s.mTY - hy) / speed;
        float px = s.mTX + s.mVX * t - dx * 0.5f * g * t * t, py = s.mTY + s.mVY * t - dy * 0.5f * g * t * t;
        float a = (float) Math.atan2(py - hy, px - hx);
        Lob l = new Lob();
        l.fire = fire;
        l.x = hx + (float) Math.cos(a) * 2; l.y = hy + (float) Math.sin(a) * 2;
        l.vx = (float) Math.cos(a) * speed; l.vy = (float) Math.sin(a) * speed;
        l.gx = dx * g; l.gy = dy * g;
        l.home = s.attached ? s.edge : World.BOTTOM;
        l.team = s.team;
        l.life = 120;
        lobs.add(l);
    }

    private void tickLobs() {
        for (int i = lobs.size() - 1; i >= 0; i--) {
            Lob l = lobs.get(i);
            World.src = l.owner;
            l.t++;
            l.vx += l.gx; l.vy += l.gy;
            boolean hit = false;
            for (int step = 0; step < 2 && !hit; step++) {
                l.x += l.vx * 0.5f; l.y += l.vy * 0.5f;
                if (touches(l.team, l.x, l.y, 4)) hit = true;
                else if (blocks(l.x, l.y, l.team, l.fire ? 2 : 1)) hit = true;
                else if (w.sand.solidFor(l.x, l.y, l.team)) hit = true;
                else if (l.fire && w.fluid.count() > 0 && w.fluid.wet(l.x, l.y)) hit = true;
            }
            if (l.x < 0 || l.x > w.gw - 1 || l.y < 0 || l.y > w.gh - 1 || --l.life <= 0) hit = true;
            if (l.fire) {
                if (l.t % 2 == 0) {   // smoke and sparks trailing behind
                    World.Puff p = new World.Puff();
                    p.x = l.x; p.y = l.y;
                    p.vx = -l.vx * 0.15f; p.vy = -l.vy * 0.15f;
                    p.life = 9 + rnd.nextInt(5);
                    p.size = 0.14f;
                    p.orange = true;
                    p.jet = true;
                    w.puffs.add(p);
                }
            } else if (l.t % 3 == 0) {
                World.Particle p = new World.Particle();
                p.x = l.x; p.y = l.y;
                p.vx = (rnd.nextFloat() - 0.5f) * 0.5f; p.vy = (rnd.nextFloat() - 0.5f) * 0.5f;
                p.gx = l.gx * 2; p.gy = l.gy * 2;
                p.color = W_LIGHT;
                p.life = 10;
                w.parts.add(p);
            }
            if (!hit) continue;
            float x = World.clampF(l.x, 0, w.gw - 1), y = World.clampF(l.y, 0, w.gh - 1);
            float upX = -World.D[l.home][0], upY = -World.D[l.home][1];
            if (l.fire) {
                // it bursts: a ball of flame, and burning embers raining down
                splash(l.team, x, y, 9, DMG_BOMB, 2f, upX, upY, 0.8f);
                w.fluid.flames(x, y, 34, upX * 0.6f, upY * 0.6f, 1.6f, l.home);
                if (w.fluid.heat(x, y, 4)) w.fluid.steam(x, y, 6, l.home);
                w.sand.blast(x, y, 3, 2f);
                for (int k = 0; k < 16; k++) {
                    World.Puff q = new World.Puff();
                    float a = rnd.nextFloat() * 6.28f, v = 0.6f + rnd.nextFloat() * 1.4f;
                    q.x = x; q.y = y;
                    q.vx = (float) Math.cos(a) * v; q.vy = (float) Math.sin(a) * v;
                    q.life = 12 + rnd.nextInt(10);
                    q.size = 0.2f + rnd.nextFloat() * 0.12f;
                    q.orange = true;
                    q.team = l.team;
                    q.upX = upX; q.upY = upY;
                    w.puffs.add(q);
                }
                for (int k = 0; k < 18; k++) {
                    float a = rnd.nextFloat() * 6.28f, v = 0.5f + rnd.nextFloat() * 1.6f;
                    w.fluid.drop(x, y, (float) Math.cos(a) * v + upX * 1.2f, (float) Math.sin(a) * v + upY * 1.2f,
                            Fluid.FIRE, l.home, l.team);
                }
            } else {
                // the ball breaks apart into water that splashes out and pools
                splash(l.team, x, y, 8, DMG_BALL, 2.2f, upX, upY, 0.6f);
                for (int k = 0; k < 34; k++) {
                    float a = rnd.nextFloat() * 6.28f, v = 0.4f + rnd.nextFloat() * 1.8f;
                    w.fluid.drop(x, y, (float) Math.cos(a) * v + upX * 0.8f + l.vx * 0.15f,
                            (float) Math.sin(a) * v + upY * 0.8f + l.vy * 0.15f, Fluid.WATER, l.home, l.team);
                }
            }
            lobs.remove(i);
        }
    }

    /** Water erupts from the ground under his target and throws it up. */
    private void geyser(Stick s) {
        float[] f = feetOf(s.mRef);
        int e = s.edge;
        float upX = -World.D[e][0], upY = -World.D[e][1], tx = World.T[e][0], ty = World.T[e][1];
        for (int k = 0; k < 42; k++) {
            float side = (rnd.nextFloat() * 2 - 1);
            float v = 2.2f + rnd.nextFloat() * 2.6f;
            w.fluid.drop(f[0] + tx * side * 2 + upX, f[1] + ty * side * 2 + upY,
                    upX * v + tx * side * 0.7f, upY * v + ty * side * 0.7f, Fluid.WATER, e, s.team);
        }
        splash(s.team, f[0] + upX * 6, f[1] + upY * 6, 9, DMG_GEYSER, 0.6f, upX, upY, 3.2f);
    }

    /** A tidal wave rolling along his surface toward the target. */
    private void tide(Stick s) {
        Tide td = new Tide();
        float side = (s.mTX - s.waistX()) * World.T[s.edge][0] + (s.mTY - s.waistY()) * World.T[s.edge][1];
        td.dir = side >= 0 ? 1 : -1;
        td.edge = s.edge;
        td.x = s.body.feetX() + World.T[s.edge][0] * td.dir * 6;
        td.y = s.body.feetY() + World.T[s.edge][1] * td.dir * 6;
        td.team = s.team;
        td.life = 50;
        tides.add(td);
    }

    private void tickTides() {
        for (int i = tides.size() - 1; i >= 0; i--) {
            Tide td = tides.get(i);
            World.src = td.owner;
            float tx = World.T[td.edge][0] * td.dir, ty = World.T[td.edge][1] * td.dir;
            float upX = -World.D[td.edge][0], upY = -World.D[td.edge][1];
            td.x += tx * 2.2f; td.y += ty * 2.2f;
            td.t++;
            boolean done = td.t >= td.life || td.x < w.minC || td.x > w.maxX || td.y < w.minC || td.y > w.maxY
                    || blocks(td.x + upX * 2, td.y + upY * 2, td.team, 1);
            // the crest: water thrown forward and up from the ground as it rolls
            float grow = Math.min(1, td.t / 8f) * (done ? 0 : 1);
            for (int k = 0; k < 3; k++) {
                float h = rnd.nextFloat() * 3;
                w.fluid.drop(td.x + upX * h, td.y + upY * h,
                        tx * (1.2f + rnd.nextFloat()) + upX * (1.4f + rnd.nextFloat() * 1.6f) * grow,
                        ty * (1.2f + rnd.nextFloat()) + upY * (1.4f + rnd.nextFloat() * 1.6f) * grow,
                        Fluid.WATER, td.edge, td.team);
            }
            for (Stick o : w.men) {
                if (o.dead || o.team == td.team || td.hit.contains(o)) continue;
                float rx = o.body.feetX() - td.x, ry = o.body.feetY() - td.y;
                float rel = rx * tx + ry * ty, hgt = rx * upX + ry * upY;
                if (rel > -4 && rel < 5 && hgt > -2 && hgt < 12) {
                    td.hit.add(o);
                    o.attached = false;
                    o.body.airborne = StickBody.AIRBORNE_GRACE;
                    w.hurtMan(o, tx * 2.2f + upX * 1.6f, ty * 2.2f + upY * 1.6f, DMG_TIDE, false, true);
                }
            }
            for (Slime sl : w.slimes) {
                if (td.hit.contains(sl)) continue;
                float rel = (sl.cx() - td.x) * tx + (sl.cy() - td.y) * ty;
                if (Math.abs(rel) < 5 && Math.hypot(sl.cx() - td.x, sl.cy() - td.y) < 10) { td.hit.add(sl); sl.hit(DMG_TIDE, tx + upX, ty + upY); }
            }
            if (done) tides.remove(i);
        }
    }

    /** A burst of fire out of him in every direction. */
    private void fireNova(Stick s) {
        float cx = s.waistX(), cy = s.waistY();
        float upX = s.attached ? -World.D[s.edge][0] : 0, upY = s.attached ? -World.D[s.edge][1] : -1;
        for (int k = 0; k < 30; k++) {
            float a = k / 30f * 6.28f + rnd.nextFloat() * 0.2f, v = 1.6f + rnd.nextFloat() * 0.9f;
            World.Puff p = new World.Puff();
            p.x = cx; p.y = cy;
            p.vx = (float) Math.cos(a) * v; p.vy = (float) Math.sin(a) * v;
            p.life = 11 + rnd.nextInt(5);
            p.size = 0.18f + rnd.nextFloat() * 0.1f;
            p.upX = upX; p.upY = upY;
            p.orange = true;
            p.team = s.team;
            p.ember = k % 7 == 0;
            w.puffs.add(p);
        }
        hitAround(s, cx, cy, 20, DMG_RING, 3.2f);
        for (int k = 0; k < 36; k++) {                         // and a ring of flame pixels flung out with it
            float a = rnd.nextFloat() * 6.28f, v = 1.2f + rnd.nextFloat() * 1.4f;
            w.fluid.flames(cx, cy, 1, (float) Math.cos(a) * v, (float) Math.sin(a) * v, 0.2f, s.attached ? s.edge : World.BOTTOM);
        }
        if (w.fluid.heat(cx, cy, 10)) w.fluid.steam(cx, cy, 8, s.attached ? s.edge : World.BOTTOM);
        w.sand.blast(cx, cy, 6, 1.5f);
    }

    /** A wall of fire rising out of the ground between him and his target. */
    private void fireWall(Stick s) {
        float side = (s.mTX - s.waistX()) * World.T[s.edge][0] + (s.mTY - s.waistY()) * World.T[s.edge][1];
        float dist = Math.min(Math.abs(side) * 0.55f, 22);
        float sg = side >= 0 ? 1 : -1;
        FireWall fw = new FireWall();
        fw.edge = s.edge;
        fw.x = World.clampF(s.body.feetX() + World.T[s.edge][0] * sg * Math.max(8, dist), w.minC + 3, w.maxX - 3);
        fw.y = World.clampF(s.body.feetY() + World.T[s.edge][1] * sg * Math.max(8, dist), w.minC + 3, w.maxY - 3);
        fw.team = s.team;
        fw.life = 150;
        fireWalls.add(fw);
        // embers burning along its foot
        float tx = World.T[s.edge][0], ty = World.T[s.edge][1];
        for (int k = -3; k <= 3; k++) {
            w.fluid.drop(fw.x + tx * k, fw.y + ty * k, 0, 0, Fluid.FIRE, s.edge, s.team);
        }
    }

    private void tickFireWalls() {
        for (int i = fireWalls.size() - 1; i >= 0; i--) {
            FireWall fw = fireWalls.get(i);
            World.src = fw.owner;
            fw.t++;
            float upX = -World.D[fw.edge][0], upY = -World.D[fw.edge][1], tx = World.T[fw.edge][0], ty = World.T[fw.edge][1];
            float grow = Math.min(1, fw.t / 10f) * Math.min(1, (fw.life - fw.t) / 25f);
            float h = FireWall.H * grow;
            // flames licking up the whole height
            for (int k = 0; k < 3; k++) {
                float along = rnd.nextFloat() * h, sideways = (rnd.nextFloat() - 0.5f) * 5;
                World.Puff p = new World.Puff();
                p.x = fw.x + upX * along + tx * sideways; p.y = fw.y + upY * along + ty * sideways;
                p.vx = upX * (0.4f + rnd.nextFloat() * 0.5f) + (rnd.nextFloat() - 0.5f) * 0.3f;
                p.vy = upY * (0.4f + rnd.nextFloat() * 0.5f) + (rnd.nextFloat() - 0.5f) * 0.3f;
                p.life = 8 + rnd.nextInt(6);
                p.size = 0.16f + rnd.nextFloat() * 0.12f;
                p.upX = upX; p.upY = upY;
                p.orange = true;
                p.jet = true;                    // the wall itself does the burning, below
                w.puffs.add(p);
            }
            // flame pixels climbing off it
            if (h > 2) for (int k = 0; k < 2; k++) {
                float along = rnd.nextFloat() * h, sideways = (rnd.nextFloat() - 0.5f) * 5;
                w.fluid.flames(fw.x + upX * along + tx * sideways, fw.y + upY * along + ty * sideways, 1,
                        upX * 0.5f, upY * 0.5f, 0.25f, fw.edge);
            }
            // anything foreign inside it burns
            for (Stick o : w.men) {
                if (o.dead || o.team == fw.team || o.burnCd > 0) continue;
                float rx = o.waistX() - fw.x, ry = o.waistY() - fw.y;
                float u = rx * tx + ry * ty, v = rx * upX + ry * upY;
                if (Math.abs(u) < 4.5f && v > -3 && v < h + 3) {
                    o.burnCd = 14;
                    w.hurtMan(o, tx * Math.signum(u == 0 ? 1 : u) * 1.4f + upX * 0.6f, ty * Math.signum(u == 0 ? 1 : u) * 1.4f + upY * 0.6f,
                            2, false, true);
                }
            }
            for (Slime sl : w.slimes) {
                if (sl.burnCd > 0) continue;
                float rx = sl.cx() - fw.x, ry = sl.cy() - fw.y;
                if (Math.abs(rx * tx + ry * ty) < 5 && (rx * upX + ry * upY) < h + 3) { sl.hit(2, tx, ty); sl.burnCd = 14; }
            }
            for (World.Bat bt : w.bats) {
                float rx = bt.x - fw.x, ry = bt.y - fw.y;
                if (bt.burnCd <= 0 && Math.abs(rx * tx + ry * ty) < 5 && (rx * upX + ry * upY) < h + 3) { bt.damage(2); bt.burnCd = 14; }
            }
            // water that runs into it boils away
            if (fw.t % 3 == 0 && w.fluid.count() > 0) {
                for (int k = 0; k < (int) h; k += 3) {
                    float px = fw.x + upX * k, py = fw.y + upY * k;
                    if (w.fluid.heat(px, py, 3, false)) w.fluid.steam(px, py, 1, fw.edge);
                }
            }
            if (fw.t >= fw.life) fireWalls.remove(i);
        }
    }

    private void tickStuckIce() {
        for (int i = stuckIce.size() - 1; i >= 0; i--) {
            StuckIce si = stuckIce.get(i);
            si.life--;
            float len = StuckIce.LEN * si.life / (float) si.max;
            // melting: drips run off it, and the last of it slumps into a little puddle
            if (si.life < si.max - 40 && si.life % 14 == 0) {
                w.fluid.drop(si.x - si.ux * len * 0.6f, si.y - si.uy * len * 0.6f, 0, 0, Fluid.WATER, si.home, World.NO_TEAM);
            }
            if (si.life <= 0) {
                for (int k = 0; k < 3; k++) w.fluid.drop(si.x - si.ux * k, si.y - si.uy * k, 0, 0, Fluid.WATER, si.home, World.NO_TEAM);
                stuckIce.remove(i);
            }
        }
    }

    private void drawLob(Lob l) {
        int x = Math.round(l.x), y = Math.round(l.y);
        if (l.fire) {
            boolean flick = (l.t / 2) % 2 == 0;
            w.puffSquare(x, y, 3, FIRE_OUT, false);
            w.puffSquare(x, y, 2, flick ? FIRE_PAL[2] : FIRE_PAL[1], false);
            w.puffSquare(x, y, 1, FIRE_PAL[3], false);
            w.put(x - 1, y - 1, FIRE_PAL[4]);
        } else {
            w.puffSquare(x, y, 3, W_EDGE, false);
            w.puffSquare(x, y, 2, W_MID, false);
            w.puffSquare(x, y, 1, W_LIGHT, false);
            float a = l.t * 0.4f;
            w.put(Math.round(l.x + (float) Math.cos(a) * 2), Math.round(l.y + (float) Math.sin(a) * 2), W_FOAM);
            w.put(x - 1, y - 1, W_FOAM);
        }
    }

    private void drawStuckIce(StuckIce si) {
        float len = Math.max(1, StuckIce.LEN * si.life / (float) si.max);
        // the shard pokes out backwards from where it went in
        float bx = si.x - si.ux * len, by = si.y - si.uy * len;
        w.line(si.x, si.y, bx, by, ICE[3]);
        float px = -si.uy, py = si.ux;
        if (len > 3) w.line(si.x + px * 0.6f, si.y + py * 0.6f, si.x - si.ux * len * 0.6f, si.y - si.uy * len * 0.6f, ICE[2]);
        w.put(Math.round(bx), Math.round(by), si.life % 40 < 3 ? ICE[5] : ICE[4]);
    }

    /** Between ticks (see World.render(out, alpha)): move every flying thing by k ticks of its velocity. */
    void shiftMovers(float k) {
        for (IceBolt b : iceBolts) { b.x += b.vx * k; b.y += b.vy * k; }
        for (Fireball f : fireballs) { f.x += f.vx * k; f.y += f.vy * k; }
        for (Plasma p : plasma) { p.x += p.vx * k; p.y += p.vy * k; }
        for (Missile m : missiles) { m.x += m.vx * k; m.y += m.vy * k; }
        for (Lob l : lobs) { l.x += l.vx * k; l.y += l.vy * k; }
        for (Glint g : glints) { g.x += g.vx * k; g.y += g.vy * k; }
    }

    /** A new round: every wall, spike, projectile and effect gone. */
    void clearAll() {
        for (Barrier b : barriers) b.dead = true;
        barriers.clear(); lines.clear(); iceBolts.clear(); fireballs.clear(); bolts.clear(); glints.clear();
        plasma.clear(); missiles.clear(); rings.clear(); lobs.clear(); tides.clear(); fireWalls.clear(); stuckIce.clear();
    }

    // ============================================================ stunning moves
    /** Has the ice or stone holding a frozen limb melted or broken? */
    boolean holderGone(Object h) {
        if (h instanceof Barrier) return ((Barrier) h).dead;
        return true;
    }

    boolean holderIce(Object h) { return !(h instanceof Barrier) || ((Barrier) h).ice; }

    /** A frozen limb wrenched free: chips of ice or stone. */
    void stunBurst(float x, float y, Object h) {
        for (int k = 0; k < 3; k++) {
            if (holderIce(h)) {
                Glint g = new Glint();
                float a = rnd.nextFloat() * 6.28f, v = 0.4f + rnd.nextFloat();
                g.x = x; g.y = y; g.vx = (float) Math.cos(a) * v; g.vy = (float) Math.sin(a) * v;
                g.life = 10 + rnd.nextInt(10);
                glints.add(g);
            } else {
                World.Particle p = new World.Particle();
                p.x = x; p.y = y; p.vx = (rnd.nextFloat() - 0.5f) * 1.5f; p.vy = (rnd.nextFloat() - 0.5f) * 1.5f;
                p.color = ROCK[3 + rnd.nextInt(2)];
                p.life = 15;
                w.parts.add(p);
            }
        }
    }

    /** A slim spike of ice or stone shooting up out of his surface at the point nearest (px, py); it holds what it pierces. */
    void raiseSpike(Stick s, float px, float py, boolean ice) {
        Barrier b = new Barrier();
        b.ice = ice;
        b.pierce = true;
        b.team = s.team;
        b.edge = s.edge;
        float m = 3;
        switch (b.edge) {
            case World.BOTTOM: b.bx = World.clampF(px, w.minC + m, w.maxX - m); b.by = w.maxY + 1; break;
            case World.TOP: b.bx = World.clampF(px, w.minC + m, w.maxX - m); b.by = w.minC - 1; break;
            case World.RIGHT: b.bx = w.maxX + 1; b.by = World.clampF(py, w.minC + m, w.maxY - m); break;
            default: b.bx = w.minC - 1; b.by = World.clampF(py, w.minC + m, w.maxY - m);
        }
        b.maxH = 11 + rnd.nextFloat() * 3;
        b.halfW = 2.2f;
        b.growT = 4;
        b.life = (ice ? 170 : 210) + rnd.nextInt(70);
        b.hp = ice ? 4 : 7;
        float upX = -World.D[b.edge][0], upY = -World.D[b.edge][1];
        float tx = World.T[b.edge][0], ty = World.T[b.edge][1];
        float lean = (rnd.nextFloat() - 0.5f) * 0.3f;
        float[][] spec = ice
                ? new float[][]{{lean, 0, b.maxH, 1.8f}, {lean - 0.5f, -1.2f, b.maxH * 0.45f, 1.3f}, {lean + 0.5f, 1.2f, b.maxH * 0.4f, 1.3f}}
                : new float[][]{{lean, 0, b.maxH, 1.5f}, {lean + (rnd.nextBoolean() ? 0.45f : -0.45f), 0.8f, b.maxH * 0.35f, 0.9f}};
        b.shards = shardsFrom(spec, upX, upY, tx, ty, 0.05f);
        barriers.add(b);
        if (ice) w.sand.freeze(b.bx + upX * 4, b.by + upY * 4, 4);
    }

    /** A column of water bursting up round the target and freezing solid: it holds everything inside. */
    private void freezeColumn(Stick s, float px, float py) {
        Barrier b = new Barrier();
        b.ice = true;
        b.freezeAll = true;
        b.rect = true;
        b.team = s.team;
        b.edge = s.edge;
        switch (b.edge) {
            case World.BOTTOM: b.bx = World.clampF(px, w.minC + 7, w.maxX - 7); b.by = w.maxY + 1; break;
            case World.TOP: b.bx = World.clampF(px, w.minC + 7, w.maxX - 7); b.by = w.minC - 1; break;
            case World.RIGHT: b.bx = w.maxX + 1; b.by = World.clampF(py, w.minC + 7, w.maxY - 7); break;
            default: b.bx = w.minC - 1; b.by = World.clampF(py, w.minC + 7, w.maxY - 7);
        }
        b.maxH = 15;
        b.halfW = 6;
        b.growT = 6;
        b.life = 170 + rnd.nextInt(40);
        b.hp = 8;
        float upX = -World.D[b.edge][0], upY = -World.D[b.edge][1];
        float tx = World.T[b.edge][0], ty = World.T[b.edge][1];
        // a block of upright crystals side by side
        float[][] spec = {{0, -4.8f, 14, 2.4f}, {0, -2.4f, 15.5f, 2.6f}, {0, 0, 15, 2.6f}, {0, 2.4f, 15.5f, 2.6f}, {0, 4.8f, 13.5f, 2.4f}};
        b.shards = shardsFrom(spec, upX, upY, tx, ty, 0.03f);
        barriers.add(b);
        w.sand.freeze(b.bx - World.D[b.edge][0] * 8, b.by - World.D[b.edge][1] * 8, 9);   // and the water and plants round it freeze
        for (int k = 0; k < 6; k++) {                    // the last of the water spraying off as it sets
            Glint g = new Glint();
            g.x = b.bx + upX * (4 + rnd.nextFloat() * 10) + tx * (rnd.nextFloat() - 0.5f) * 12;
            g.y = b.by + upY * (4 + rnd.nextFloat() * 10) + ty * (rnd.nextFloat() - 0.5f) * 12;
            g.vx = (rnd.nextFloat() - 0.5f) * 0.6f; g.vy = (rnd.nextFloat() - 0.5f) * 0.6f;
            g.life = 14 + rnd.nextInt(10);
            glints.add(g);
        }
    }

    /**
     * One wild bolt of lightning: roughly at his target, but it wanders (it can
     * miss, or jump to someone else close by). Limbs it strikes go slack.
     */
    private void zapBolt(Stick s) {
        float hx = s.body.x[StickBody.HAND_R], hy = s.body.y[StickBody.HAND_R];
        float tx = s.mTX + (rnd.nextFloat() - 0.5f) * 16, ty = s.mTY + (rnd.nextFloat() - 0.5f) * 16;
        if (rnd.nextFloat() < 0.25f) {                    // unpredictable: sometimes it finds another target
            Stick other = null;
            for (Stick o : w.men) {
                if (o.dead || o.team == s.team || o == s.mRef) continue;
                if (Math.hypot(o.waistX() - s.mTX, o.waistY() - s.mTY) < 60 && (other == null || rnd.nextBoolean())) other = o;
            }
            if (other != null) { tx = other.waistX(); ty = other.waistY(); }
        }
        // stopped by a wall?
        int steps = (int) Math.max(1, Math.hypot(tx - hx, ty - hy));
        Barrier wall = null;
        for (int i = 1; i <= steps && wall == null; i++) {
            float k = i / (float) steps;
            wall = blockerAt(hx + (tx - hx) * k, hy + (ty - hy) * k, s.team);
            if (wall != null) { tx = hx + (tx - hx) * k; ty = hy + (ty - hy) * k; }
        }
        float[][] path = boltPath(hx, hy, tx, ty, 7);
        if (wall != null) wall.hp -= 3;
        // strike: every foreign limb near the end, or touching the channel near the end
        HashSet<Stick> struck = new HashSet<>();
        for (Stick o : w.men) {
            if (o.dead || o.team == s.team) continue;
            for (int j = 0; j < StickBody.N; j++) {
                float jx = o.body.x[j], jy = o.body.y[j];
                boolean hit = Math.hypot(jx - tx, jy - ty) < 5;
                for (int p = path[0].length / 2; p < path[0].length && !hit; p++) hit = Math.hypot(jx - path[0][p], jy - path[1][p]) < 2.5f;
                if (!hit) continue;
                w.zapJoint(o, j);
                struck.add(o);
            }
        }
        for (Stick o : struck) w.hurtMan(o, (tx - hx) * 0.02f, (ty - hy) * 0.02f, DMG_ZAP, false, true);
        // and from one he struck, it may leap on to another
        for (Stick o : struck) {
            if (rnd.nextFloat() > 0.3f) continue;
            for (Stick o2 : w.men) {
                if (o2.dead || o2.team == s.team || struck.contains(o2)) continue;
                if (Math.hypot(o2.waistX() - o.waistX(), o2.waistY() - o.waistY()) > 32) continue;
                boltPath(o.waistX(), o.waistY(), o2.waistX(), o2.waistY(), 5);
                w.zapJoint(o2, rnd.nextInt(StickBody.N));
                w.zapJoint(o2, rnd.nextInt(StickBody.N));
                w.hurtMan(o2, 0, 0, DMG_ZAP, false, true);
                break;
            }
            break;
        }
        if (struck.isEmpty()) {
            for (Slime sl : w.slimes) if (Math.hypot(sl.cx() - tx, sl.cy() - ty) < 6) { sl.hit(2, 0, 0); break; }
            for (World.Bat bt : w.bats) if (bt.hp > 0 && Math.hypot(bt.x - tx, bt.y - ty) < 6) { bt.damage(2); break; }
            w.sand.blast(tx, ty, 1.5f, 1.5f);
            w.sand.heat(tx, ty, 2);
        }
        for (int k = 0; k < 6; k++) {
            World.Particle p = new World.Particle();
            p.x = tx; p.y = ty;
            p.vx = (rnd.nextFloat() - 0.5f) * 2.5f; p.vy = (rnd.nextFloat() - 0.5f) * 2.5f;
            p.color = k % 2 == 0 ? TIP_CORE : BOLT_CORE;
            p.life = 6 + rnd.nextInt(6);
            w.parts.add(p);
        }
    }

    /** A jagged lightning channel from a to b (drawn as a short-lived Bolt); returns its points. */
    private float[][] boltPath(float ax, float ay, float bx, float by, float jag) {
        float len = (float) Math.hypot(bx - ax, by - ay);
        int n = Math.max(3, (int) (len / 6));
        Bolt bolt = new Bolt();
        bolt.xs = new float[n + 1];
        bolt.ys = new float[n + 1];
        float px = -(by - ay) / Math.max(1, len), py = (bx - ax) / Math.max(1, len);
        for (int i = 0; i <= n; i++) {
            float k = i / (float) n;
            float j = (i == 0 || i == n) ? 0 : (rnd.nextFloat() - 0.5f) * jag * 2 * (float) Math.sin(k * Math.PI);
            bolt.xs[i] = ax + (bx - ax) * k + px * j;
            bolt.ys[i] = ay + (by - ay) * k + py * j;
        }
        bolt.life = 9;
        bolt.seed = rnd.nextInt();
        bolt.strike = true;
        if (rnd.nextBoolean()) {                          // a stray fork
            int at = 1 + rnd.nextInt(Math.max(1, n - 1));
            float a = (float) Math.atan2(by - ay, bx - ax) + (rnd.nextBoolean() ? 1 : -1) * (0.6f + rnd.nextFloat() * 0.6f);
            float[] fxs = new float[3], fys = new float[3];
            fxs[0] = bolt.xs[at]; fys[0] = bolt.ys[at];
            for (int i = 1; i < 3; i++) {
                fxs[i] = fxs[i - 1] + (float) Math.cos(a) * 4 + (rnd.nextFloat() - 0.5f) * 3;
                fys[i] = fys[i - 1] + (float) Math.sin(a) * 4 + (rnd.nextFloat() - 0.5f) * 3;
            }
            bolt.forks.add(new float[][]{fxs, fys});
        }
        bolts.add(bolt);
        return new float[][]{bolt.xs, bolt.ys};
    }

    // ============================================================ drawing
    void render() {
        // walls: one dark outline round them all, then the crystal and stone
        for (Barrier b : barriers) drawBarrier(b, true);
        for (Barrier b : barriers) drawBarrier(b, false);
        for (WaterLine l : lines) drawLine(l);
        for (IceBolt ib : iceBolts) drawIceBolt(ib);
        for (Fireball f : fireballs) drawFireball(f);
        for (Lob l : lobs) drawLob(l);
        for (StuckIce si : stuckIce) drawStuckIce(si);
        drawTechProjectiles();
        for (Stick s : w.men) if (!s.dead && ((s.move == W_WHIP && s.moveT < 26) || (s.move == W_BALL && s.moveT < 14))) drawOrb(s);
        for (Bolt b : bolts) drawBolt(b);
        for (Glint g : glints) {
            int x = Math.round(g.x), y = Math.round(g.y);
            w.put(x, y, ICE[5]);
            if (g.age / (float) g.life < 0.45f) {
                w.put(x - 1, y, ICE[4]); w.put(x + 1, y, ICE[4]);
                w.put(x, y - 1, ICE[4]); w.put(x, y + 1, ICE[4]);
            }
        }
    }

    /** Little flames on a firebender's fists while there's someone to fight. */
    void drawFists(Stick s) {
        if (s.cls != FIRE || s.move >= 0) return;
        if (w.nearestFoe(s) == null && w.slimes.isEmpty() && w.bats.isEmpty()) return;
        for (int hand = StickBody.HAND_L; hand <= StickBody.HAND_R; hand++) {
            int x = Math.round(s.body.x[hand]), y = Math.round(s.body.y[hand]);
            float upX = s.attached ? -World.D[s.edge][0] : 0, upY = s.attached ? -World.D[s.edge][1] : -1;
            w.put(x, y, FIRE_PAL[3]);
            if ((w.clock / 3 + hand) % 2 == 0) w.put(Math.round(x + upX), Math.round(y + upY), FIRE_PAL[4]);
        }
    }

    private void drawBarrier(Barrier b, boolean outline) {
        float scale = b.scale();
        int step = Math.round(scale * Barrier.STEPS);
        if (step <= 0) return;
        if (b.baked[step] == null) b.baked[step] = rasterShards(b.shards, step / (float) Barrier.STEPS, b.ice);
        int[] img = b.baked[step];
        int N = Barrier.R * 2 + 1;
        int ox = Math.round(b.bx) - Barrier.R, oy = Math.round(b.by) - Barrier.R;
        int outCol = b.ice ? ICE_OUT : ROCK_OUT;
        int[] pal = b.ice ? ICE : ROCK;
        // crumbling: flicker for its last moments
        if (!outline && b.life - b.t < 20 && (b.t / 2) % 2 == 0 && !b.ice) return;
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++) {
                int tone = img[y * N + x];
                if (outline) { if (tone == -2) w.put(ox + x, oy + y, outCol); }
                else if (tone >= 0) w.put(ox + x, oy + y, pal[tone]);
            }
        // glints twinkling at the lit tips of the ice
        if (!outline && b.ice && step == Barrier.STEPS) {
            float t = b.t * 0.1f;
            for (Shard sh : b.shards) {
                if (Math.sin(t * 5 + sh.phase) < 0.93 || sh.len < 6) continue;
                int x = Math.round(b.bx + sh.ox + sh.ux * sh.len * 0.75f), y = Math.round(b.by + sh.oy + sh.uy * sh.len * 0.75f);
                w.put(x - 1, y, ICE[5]); w.put(x, y, ICE[5]); w.put(x + 1, y, ICE[5]);
                w.put(x, y - 1, ICE[5]); w.put(x, y + 1, ICE[5]);
            }
        }
    }

    /**
     * wizard-art.ts iceClusterPixels: every shard two long facets either side
     * of its spine and a bevel at its tip, each shaded by its own normal
     * against the key light; the spine catches extra light and the root
     * sinks into shadow. Stone gets the same facets in rock colors, roughened
     * with a few darker flecks. -2 marks the outline ring, -1 empty.
     */
    static int[] rasterShards(Shard[] shards, float scale, boolean ice) {
        int R = Barrier.R, N = R * 2 + 1;
        int[] grid = new int[N * N];
        java.util.Arrays.fill(grid, -1);
        for (Shard s : shards) {
            float len = s.len * scale, wdt = Math.max(0.9f, s.w * Math.min(1, scale * 1.4f));
            float nx = -s.uy, ny = s.ux;
            float[] left = norm(nx * 0.75f, ny * 0.75f, 0.66f), right = norm(-nx * 0.75f, -ny * 0.75f, 0.66f);
            float[] bevL = norm(nx * 0.45f + s.ux * 0.55f, ny * 0.45f + s.uy * 0.55f, 0.7f);
            float[] bevR = norm(-nx * 0.45f + s.ux * 0.55f, -ny * 0.45f + s.uy * 0.55f, 0.7f);
            for (int y = 0; y < N; y++)
                for (int x = 0; x < N; x++) {
                    float dx = x - R - s.ox, dy = y - R - s.oy;
                    float along = (dx * s.ux + dy * s.uy) / len, side = (dx * nx + dy * ny) / wdt;
                    if (along < -0.05f || along > 1) continue;
                    float hw = along < 0.74f ? 1 : (1 - along) / 0.26f;
                    if (Math.abs(side) > hw + 0.15f) continue;
                    float[] n = along >= 0.74f ? (side >= 0 ? bevL : bevR) : side >= 0 ? left : right;
                    float lit = Math.max(0, dot(n, KEY)) + (float) Math.pow(Math.max(0, dot(n, HALF)), 28) * 0.8f;
                    int tone = lit < 0.3f ? 1 : lit < 0.55f ? 2 : lit < 0.8f ? 3 : 4;
                    if (ice && Math.abs(side) < 0.3f && along > 0.2f && along < 0.85f && tone >= 2) tone = Math.min(5, tone + 1);
                    if (along < 0.25f) tone = Math.max(1, tone - 1);
                    if (!ice && ((x * 7 + y * 13) % 11 == 0)) tone = Math.max(1, tone - 1);   // grit
                    grid[y * N + x] = tone;
                }
        }
        // one outline ring round the whole cluster
        int[] out = grid.clone();
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++) {
                if (grid[y * N + x] >= 0) continue;
                boolean edge = (x > 0 && grid[y * N + x - 1] >= 0) || (x < N - 1 && grid[y * N + x + 1] >= 0)
                        || (y > 0 && grid[(y - 1) * N + x] >= 0) || (y < N - 1 && grid[(y + 1) * N + x] >= 0);
                if (edge) out[y * N + x] = -2;
            }
        return out;
    }

    /** The water whip: a dark edge, a body thinning toward the tail, a bright core and foam running along it. */
    private void drawLine(WaterLine l) {
        int N = WaterLine.N;
        for (int pass = 0; pass < 3; pass++) {
            for (int j = N - 1; j >= 1; j--) {
                float t0 = 1 - j / (float) (N - 1);
                int r = Math.round(2.2f * (float) Math.pow(t0, 0.7f));
                float ax = l.x[j], ay = l.y[j], bx = l.x[j - 1], by = l.y[j - 1];
                int n = Math.max(1, Math.round(Math.max(Math.abs(bx - ax), Math.abs(by - ay))));
                for (int k = 0; k <= n; k++) {
                    float f = k / (float) n;
                    int x = Math.round(ax + (bx - ax) * f), y = Math.round(ay + (by - ay) * f);
                    if (pass == 0) w.puffSquare(x, y, r + 1, W_EDGE, false);
                    else if (pass == 1) w.puffSquare(x, y, r, W_MID, false);
                    else {
                        boolean foam = ((j * 3 + k - l.t) % 5 + 5) % 5 == 0;
                        w.put(x, y, foam ? W_FOAM : W_LIGHT);
                    }
                }
            }
        }
        w.put(Math.round(l.x[0]), Math.round(l.y[0]), W_FOAM);
    }

    /** Swirling water gathered between the hands while he circles them. */
    private void drawOrb(Stick s) {
        float cx = (s.body.x[StickBody.HAND_R] + s.body.x[StickBody.HAND_L]) / 2;
        float cy = (s.body.y[StickBody.HAND_R] + s.body.y[StickBody.HAND_L]) / 2;
        float k = Math.min(1, s.moveT / 20f);
        int r = Math.max(1, Math.round(1 + 2 * k));
        int x = Math.round(cx), y = Math.round(cy);
        w.puffSquare(x, y, r + 1, W_EDGE, false);
        w.puffSquare(x, y, r, W_MID, false);
        if (r > 1) w.puffSquare(x, y, r - 1, W_LIGHT, false);
        float a = s.moveT * 0.5f;
        w.put(Math.round(cx + (float) Math.cos(a) * r), Math.round(cy + (float) Math.sin(a) * r), W_FOAM);
        w.put(Math.round(cx - (float) Math.cos(a) * (r - 1)), Math.round(cy - (float) Math.sin(a) * (r - 1)), W_FOAM);
    }

    private final java.util.HashMap<Integer, int[]> shardSprites = new java.util.HashMap<>();

    private void drawIceBolt(IceBolt ib) {
        int step = (int) Math.round(Math.atan2(ib.vy, ib.vx) / (Math.PI * 2) * 16);
        step = ((step % 16) + 16) % 16;
        int[] img = shardSprites.get(step);
        if (img == null) {
            double a = step / 16.0 * Math.PI * 2;
            Shard sh = new Shard();
            sh.ux = (float) Math.cos(a); sh.uy = (float) Math.sin(a);
            sh.ox = -sh.ux * 3.5f; sh.oy = -sh.uy * 3.5f;
            sh.len = 7; sh.w = 1.4f;
            img = rasterShards(new Shard[]{sh}, 1, true);
            shardSprites.put(step, img);
        }
        int N = Barrier.R * 2 + 1, ox = Math.round(ib.x) - Barrier.R, oy = Math.round(ib.y) - Barrier.R;
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++) {
                int t = img[y * N + x];
                if (t == -2) w.put(ox + x, oy + y, ICE_OUT);
                else if (t >= 0) w.put(ox + x, oy + y, ICE[t]);
            }
    }

    private void drawFireball(Fireball f) {
        int x = Math.round(f.x), y = Math.round(f.y);
        boolean flick = ((int) (f.life + f.x)) % 3 == 0;
        w.puffSquare(x, y, 3, FIRE_OUT, false);
        w.puffSquare(x, y, 2, flick ? FIRE_PAL[3] : FIRE_PAL[2], false);
        w.puffSquare(x, y, 1, FIRE_PAL[3], false);
        w.put(x, y, FIRE_PAL[4]);
        w.put(x - 1, y - 1, FIRE_PAL[4]);
    }

    /** mage-art.ts drawMageBolts: a 3x3 dark-blue halo with a pale core, jittered most mid-segment; a gold star where it strikes. */
    private void drawBolt(Bolt b) {
        float fade = Math.max(0, 1 - b.t / (float) b.life);
        int a = Math.round(255 * fade);
        int seed = b.seed + b.t / 3;                           // re-crackle every few ticks
        drawChannel(b.xs, b.ys, seed, a);
        for (float[][] f : b.forks) drawChannel(f[0], f[1], seed * 31, Math.round(a * 0.8f));
        if (b.strike) {
            int x = Math.round(b.xs[b.xs.length - 1]), y = Math.round(b.ys[b.ys.length - 1]);
            int c = World.withAlpha(TIP_CORE, a);
            for (int k = -2; k <= 2; k++) { w.blend(x + k, y, c); w.blend(x, y + k, c); }
            w.blend(x - 1, y - 1, World.withAlpha(TIP_HALO, a)); w.blend(x + 1, y + 1, World.withAlpha(TIP_HALO, a));
            w.blend(x + 1, y - 1, World.withAlpha(TIP_HALO, a)); w.blend(x - 1, y + 1, World.withAlpha(TIP_HALO, a));
        }
    }

    private void drawChannel(float[] xs, float[] ys, int seed, int a) {
        int halo = World.withAlpha(BOLT_HALO, a), core = World.withAlpha(BOLT_CORE, a);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 1; i < xs.length; i++) {
                float dx = xs[i] - xs[i - 1], dy = ys[i] - ys[i - 1];
                int n = Math.max(1, (int) Math.ceil(Math.hypot(dx, dy)));
                for (int j = 0; j <= n; j++) {
                    float t = j / (float) n;
                    float jit = (hash01(seed, i, j / 3) - 0.5f) * 3 * (float) Math.sin(t * Math.PI);
                    int x = Math.round(xs[i - 1] + dx * t + (Math.abs(dy) > Math.abs(dx) ? jit : 0));
                    int y = Math.round(ys[i - 1] + dy * t + (Math.abs(dx) >= Math.abs(dy) ? jit : 0));
                    if (pass == 0) { for (int oy = -1; oy <= 1; oy++) for (int ox = -1; ox <= 1; ox++) w.blend(x + ox, y + oy, halo); }
                    else w.blend(x, y, core);
                }
            }
        }
    }

    // ============================================================ helpers
    static float hash01(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 2147483647;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    static float[] norm(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    // ============================================================ types
    static final class Shard {
        float ox, oy, ux, uy, len, w, phase;
    }

    /** A wall rising out of a surface: ice (water) or stone (earth). */
    static final class Barrier {
        Stick owner = World.src;
        static final int R = 16, STEPS = 5;
        boolean ice, attack, dead;
        boolean pierce, freezeAll, rect;   // stunning spikes and columns: hold the limbs they catch
        int edge, team, t, growT, life;
        float bx, by, maxH, halfW, hp;
        Shard[] shards;
        final int[][] baked = new int[STEPS + 1][];
        final HashSet<Object> hit = new HashSet<>();

        /** Grows in, then shrinks away as it breaks up. */
        float scale() {
            float grow = Math.min(1, t / (float) growT);
            float g = 1 - (1 - grow) * (1 - grow);
            float end = Math.min(1, (life - t) / 12f);
            return g * Math.max(0, end);
        }

        float height() { return maxH * scale(); }

        float halfWidthAt(float v) {
            if (rect) return halfW + 0.5f;
            float h = Math.max(1, height());
            return halfW * (1 - 0.55f * Math.max(0, v) / h) + 0.5f;
        }

        boolean contains(float x, float y) {
            float h = height();
            if (h < 1) return false;
            float rx = x - bx, ry = y - by;
            float u = rx * World.T[edge][0] + ry * World.T[edge][1];
            float v = -(rx * World.D[edge][0] + ry * World.D[edge][1]);
            return v >= -0.5f && v <= h && Math.abs(u) <= halfWidthAt(v);
        }
    }

    static final class WaterLine {
        Stick owner = World.src;
        static final int N = 18;
        final float[] x = new float[N], y = new float[N], px = new float[N], py = new float[N];
        float sx, sy, tx, ty, curve, gx, gy;
        int t, dur, team;
        Object ref;
    }

    /** A lobbed water ball or fire bomb, falling in an arc. */
    static final class Lob {
        Stick owner = World.src;
        float x, y, vx, vy, gx, gy;
        int team, life, t, home;
        boolean fire;
    }

    /** A tidal wave rolling along a surface. */
    static final class Tide {
        Stick owner = World.src;
        float x, y;
        int edge, dir, team, t, life;
        final HashSet<Object> hit = new HashSet<>();
    }

    /** A wall of fire standing on a surface. */
    static final class FireWall {
        static final float H = 14;
        Stick owner = World.src;
        float x, y;
        int edge, team, t, life;
    }

    /** An ice shard driven into the ground, melting. */
    static final class StuckIce {
        static final float LEN = 6;
        float x, y, ux, uy;
        int home, life, max;
    }

    static final class IceBolt {
        Stick owner = World.src;
        float x, y, vx, vy;
        int team, life;
    }

    static final class Fireball {
        Stick owner = World.src;
        float x, y, vx, vy;
        int team, life, home;
    }

    static final class Bolt {
        float[] xs, ys;
        final ArrayList<float[][]> forks = new ArrayList<>();
        int t, life, seed;
        boolean strike;
    }

    static final class Plasma {
        Stick owner = World.src;
        float x, y, vx, vy;
        int team, life, t;
        boolean big;
    }

    static final class Missile {
        Stick owner = World.src;
        float x, y, vx, vy, tx, ty;
        int team, life, t;
        Object ref;
    }

    static final class Ring {
        Stick owner = World.src;
        static final int LIFE = 12;
        float x, y, maxR, knock;
        int t, team, dmg;
        final HashSet<Object> hit = new HashSet<>();

        float radius() { float k = Math.min(1, t / (float) LIFE); return maxR * (1 - (1 - k) * (1 - k)); }
    }

    static final class Glint {
        float x, y, vx, vy;
        int age, life;
    }
}
