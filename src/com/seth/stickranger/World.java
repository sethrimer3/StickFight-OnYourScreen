package com.seth.stickranger;

import java.util.ArrayList;
import java.util.Random;

/**
 * The whole pixel scene: up to four stickmen on up to four teams, slimes, bats,
 * arrows, shuriken and particles on a low-res grid whose border is the phone's
 * screen edge. Pure Java, no Android types, so it can be stepped from a desktop test.
 *
 * Gravity rules: everything "falls" toward the surface it belongs to. Only a
 * stickman who has been picked up and let go falls with the phone's real
 * (accelerometer) gravity, until he lands somewhere.
 */
final class World {
    static final int BOTTOM = 0, RIGHT = 1, TOP = 2, LEFT = 3;
    /** Outward ("down") vector of each edge. */
    static final float[][] D = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
    /** Tangent of each edge: walking direction for dir = +1 (counter-clockwise loop). Also the sprite "right" axis. */
    static final float[][] T = {{1, 0}, {0, -1}, {-1, 0}, {0, 1}};

    // colors
    static final int BODY = 0xFFFFFFFF, HURT = 0xFFFF7070;
    static final int WOOD = 0xFFC8A06E, WOOD_HI = 0xFFE4CBA0, WOOD_DARK = 0xFF8B6A44;
    static final int STRING = 0xFFE8E8E8, STEEL = 0xFFB4B4B4;
    static final int BAR_FULL = 0xFF5BE35B, BAR_EMPTY = 0xFF7A1F1F;
    static final int RAY = 0xFFF6E7A8;

    // damage
    static final int SLIME_HP = 10, BAT_HP = 4;
    static final int DMG_SWORD = 5, DMG_ARROW = 4, DMG_SHARD = 1;
    static final int DMG_SLIME_BUMP = 3, DMG_BAT_BUMP = 2, DMG_ARMADILLO = 3;
    static final int NO_TEAM = -1;   // projectiles from nobody (none yet)

    // sword (StickBladeRPG "sword": 550 ms cooldown; we sweep a wider chop)
    static final int SWING_TICKS = 15;              // 300 ms at 50 Hz
    static final float SWING_WINDUP = 0.2f;         // weaponSwing.ts SWING_WINDUP_FRACTION
    static final float SWING_ARC = 1.9f;
    static final int SWING_COOLDOWN = 28;           // 550 ms
    static final float SWING_REACH = 7.6f;          // SWING_ARM_REACH
    static final float SWING_BIAS = 0.35f, SWING_DAMP = 0.25f;
    static final float CARRY_FORWARD = 5.5f, CARRY_BELOW = 1.2f, CARRY_BIAS = 0.2f, CARRY_DAMP = 0.2f;
    static final float BLADE_LEN = 9;

    // bow
    static final int BOW_DRAW = 22, BOW_COOLDOWN = 30;
    static final float BOW_REACH = 6f, ARROW_SPEED = 5.5f, ARROW_G = 0.03f;

    // shuriken (Breakout-BallsAndSquares SHURIKEN config, converted to 50 Hz ticks and game pixels)
    static final int STAR_WINDUP = 10;
    static final int STAR_COOLDOWN = 36;            // fireRate 1.4 / s
    static final float STAR_SPEED = 5.2f;           // 260 units/s
    static final int STAR_LIFE = 55;                // 1.1 s in flight, then it shatters in the air
    static final int PLAIN_STAR_LIFE = 250;         // a plain shuriken: gone 5 s after it's thrown
    static final int STAR_FADE = 40;                // ...fading out over its last 0.8 s
    static final int STAR_FUSE = 150;               // 3 s stuck, then it shatters
    static final float STAR_SPIN = 0.36f;           // 18 rad/s
    static final float SHARD_SPEED = 4.2f;          // 210 units/s
    static final int SHARD_LIFE = 10;               // 0.2 s

    // blue flames (TowerDefense wizard tower fire, recoloured): a burst of puffs poured along the aim
    static final int FLAME_BURST = 22;              // ticks of pouring per burst
    static final int FLAME_COOLDOWN = 40;
    static final float FLAME_RANGE = 45;            // game pixels
    static final int FLAME_PER_TICK = 3;            // FIRE_RATE 150 / s at 50 Hz
    static final float FLAME_SPEED = 2.2f;
    static final float FLAME_CELL = 9;              // game pixels per TowerDefense cell, for puff sizes
    static final int FLAME_DMG = 1, FLAME_BURN_CD = 10;
    /** Flame, coolest to hottest (pixel-fx.ts FLAME, hue-shifted to blue), its outline and smoke. */
    static final int[] BLUE_FLAME = {0xFF102A7A, 0xFF2A5AC8, 0xFF3A92F0, 0xFF7ACCF6, 0xFFE8F8FF};
    static final int FLAME_OUTLINE = 0xFF0A0C16;
    static final int[] BLUE_SMOKE = {0xFF20242C, 0xFF30363F, 0xFF454E5A, 0xFF5E6A78};

    // machine gun: weak, fast, scattered, every round a tracer
    static final int GUN_INTERVAL = 5;              // 10 rounds / s
    static final int GUN_BURST = 12;                // rounds per burst
    static final int GUN_COOLDOWN = 45;             // reload between bursts
    static final float GUN_SCATTER = 0.35f;         // total cone (about +/- 10 degrees)
    static final float BULLET_SPEED = 7f;
    static final int BULLET_LIFE = 40;
    static final int DMG_BULLET = 1;
    static final int GUNMETAL = 0xFF4E545C, GUNMETAL_HI = 0xFF8A929C, BRASS = 0xFFD9A441;
    static final int TRACER_HEAD = 0xFFFFF6C8, TRACER_MID = 0xFFFFD25A, TRACER_TAIL = 0xFFFF8A30;

    // staff: a light bonk up close, and a heal cast for his team
    static final float STAFF_LEN = 10;
    static final int DMG_STAFF = 3, DMG_PUNCH = 2;
    static final int HEAL_CD = 125;                 // 2.5 s between casts
    static final int CAST_TICKS = 18, CAST_RELEASE = 10;
    static final float HEAL_RANGE = 80, HEAL_AMOUNT = 4, HEAL_SELF = 1.5f;
    static final int STAFF_GEM = 0xFF7CFFB0, HEAL_GREEN = 0xFF9CFFB8, HEAL_CORE = 0xFFE8FFF0;

    static final int NOTICE_TICKS = 120;            // a new bat flutters ~2 s before anyone reacts

    final Random rnd = new Random();
    final Bend bend = new Bend(this);
    final Sand sand = new Sand(this);
    final Fluid fluid = new Fluid(this);
    final Round round = new Round(this);

    // ---- levels ----
    boolean levelsOn = false;
    /**
     * Whose attack is being worked out right now: the stickman being ticked, or
     * the owner of the projectile being moved. Projectiles copy it when they're
     * made, so every hit can be credited to (and scaled by) the right stickman.
     * Static so projectile field initialisers can read it; one World runs at a time.
     */
    static Stick src;
    boolean srcMelee;                               // inside a sword or staff hit
    int gw, gh;              // grid size in game pixels
    float minC = 1, maxX, maxY;
    int clock = 0;

    // accelerometer, in g units, screen coords (y down)
    float gX = 0, gY = 1;

    int spawnMult = 1;       // 0..50
    int maxEnemies = 8;      // slimes and bats on screen at once, 1..100
    float timeScale = 1f;
    /** Which sides of the screen stickmen may use (BOTTOM, RIGHT, TOP, LEFT). */
    final boolean[] edgeOn = {true, true, true, true};
    /** Put (or thrown) onto a side, a stickman stays on it and fights his way back if he's knocked off. */
    boolean stayPut = true;
    /** Terrain: Terrain.NONE, SOME or LOTS; tough = nothing breaks, burns or melts. */
    Level.Map map;
    int terrainMode = Terrain.SOME;
    boolean terrainTough = false;
    long terrainSeed = new java.util.Random().nextLong();
    float terrainDrift = 1;  // how fast floating islands drift (0: they stay put)
    int grabSize = 6;        // radius (game px) of the circle of terrain the mouse or a finger picks up; 0: off
    int springTimer = 50 * 20;
    float hoverX, hoverY;    // where the mouse is, for the grab circle (desktop)
    boolean hoverOn;
    private int terrainW = -1, terrainH = -1;    // game speed, 0..1: the host feeds ticks this much slower and draws in between
    final boolean[] slotActive = {true, false, false, false};   // which of the four stickmen are out
    int respawnTicks = 250;  // 0 = no respawning
    float pvpMult = 0.1f;    // damage multiplier when a stickman hits a stickman
    final int[] slotTeam = new int[4];
    final int[] slotMelee = {-1, -1, -1, -1};   // -1 = random
    final int[] slotRanged = {-1, -1, -1, -1};
    final int[] slotClass = new int[4];          // Stick.CLASS_*

    final ArrayList<Stick> men = new ArrayList<>();
    final ArrayList<Slime> slimes = new ArrayList<>();
    final ArrayList<Bat> bats = new ArrayList<>();
    final ArrayList<Arrow> arrows = new ArrayList<>();
    final ArrayList<Star> stars = new ArrayList<>();
    final ArrayList<Shard> shards = new ArrayList<>();
    final ArrayList<Puff> puffs = new ArrayList<>();
    final ArrayList<Bullet> bullets = new ArrayList<>();
    final ArrayList<HealOrb> orbs = new ArrayList<>();
    final ArrayList<float[]> zzz = new ArrayList<>();      // {x, y, upX, upY, age}
    final ArrayList<Particle> parts = new ArrayList<>();
    int[] slimeSprite;        // 8x8 ARGB (half-size of the 16x16 GreenSlime), may be null
    int slimeTimer, batTimer, armTimer = 50 * 45;

    World() {
        slimeTimer = 50 * (20 + rnd.nextInt(25));
        batTimer = 50 * (40 + rnd.nextInt(30));
    }

    /** Takes the 16x16 GreenSlime sprite and shrinks it to 8x8 (2x2 blocks, opaque if half the block is). */
    void setSlimeSprite16(int[] s16) {
        int[] out = new int[64];
        for (int by = 0; by < 8; by++) {
            for (int bx = 0; bx < 8; bx++) {
                int n = 0, r = 0, g = 0, b = 0;
                for (int k = 0; k < 4; k++) {
                    int c = s16[(by * 2 + k / 2) * 16 + bx * 2 + k % 2];
                    if ((c >>> 24) < 128) continue;
                    n++;
                    r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255;
                }
                out[by * 8 + bx] = n >= 2 ? 0xFF000000 | ((r / n) << 16) | ((g / n) << 8) | (b / n) : 0;
            }
        }
        slimeSprite = out;
    }

    void resize(int w, int h) {
        gw = w;
        gh = h;
        maxX = gw - 2;
        maxY = gh - 2;
        sand.resize(gw, gh);
        fluid.resize(gw, gh);
        if (gw != terrainW || gh != terrainH) regenerateTerrain();
        for (Stick m : men) if (m.anyStun()) m.clearStuns();   // ice and stone don't survive the walls moving
        syncMen();
    }

    /** The first n stickmen out, the rest put away. */
    void setManCount(int n) {
        for (int i = 0; i < 4; i++) slotActive[i] = i < n;
        syncMen();
    }

    /** Put one stickman out or away. */
    void setActive(int slot, boolean on) {
        slotActive[slot] = on;
        syncMen();
    }

    Stick manInSlot(int slot) {
        for (Stick s : men) if (s.slot == slot) return s;
        return null;
    }

    /** Pick a stickman's weapons (-1 = random each time he spawns). Applies right away. */
    void setLoadout(int slot, int melee, int ranged) {
        slotMelee[slot] = melee;
        slotRanged[slot] = ranged;
        Stick s = manInSlot(slot);
        if (s != null) {
            if (melee >= 0 && s.melee != melee) { s.melee = melee; s.swingTick = -1; s.castTick = -1; }
            if (ranged >= 0 && s.ranged != ranged) { s.ranged = ranged; s.rangedTick = -1; s.starPoints = starPointsFor(s); }
        }
    }

    /** A bending class replaces both weapons. Applies right away. */
    void setClass(int slot, int cls) {
        slotClass[slot] = cls;
        Stick s = manInSlot(slot);
        if (s != null) {
            if (s.cls != cls) {
                bend.cancel(s);
                s.cls = cls;
                s.swingTick = s.rangedTick = s.castTick = -1;
                s.usingRanged = false;
                s.body.handBias = 0;
            }
        }
    }

    void setTeam(int slot, int team) {
        slotTeam[slot] = Math.max(0, Math.min(3, team));
        Stick s = manInSlot(slot);
        if (s != null) s.team = slotTeam[slot];
    }

    void syncMen() {
        if (gw < 20) return;
        for (int i = men.size() - 1; i >= 0; i--) if (!slotActive[men.get(i).slot]) men.remove(i);
        for (int slot = 0; slot < 4; slot++) {
            if (!slotActive[slot] || manInSlot(slot) != null) continue;
            Stick s = new Stick();
            s.slot = slot;
            s.controlled = controlledSlots[s.slot];
            int e = spawnEdge();
            float[] pt = pointOnEdge(e, 0.2f + 0.6f * ((s.slot * 0.37f + rnd.nextFloat() * 0.2f) % 1f));
            spawnMan(s, pt[0], pt[1], e);
            int at = 0;
            while (at < men.size() && men.get(at).slot < slot) at++;
            men.add(at, s);                               // kept in slot order
        }
    }

    // Falling rubble or player-built walls may cover the original spawn.
    // Prefer the original column, then search outward within the play space.
    int mapSpawn(Stick s) {
        int origin = map.x[s.slot];
        for (int offset=0; offset<gw; offset++) {
            for (int sign=-1; sign<=1; sign+=2) {
                int x = origin+sign*offset;
                if (x<map.left+3 || x>=gw-map.left-3) continue;
                int free = 0;
                for (int y=map.y[s.slot]; y>=map.top; y--) {
                    free++;
                    for (int u=x-3; u<=x+3; u++) {
                        if (sand.isSolid(y*gw+u)) { free=0; break; }
                    }
                    if (free==20) return (y+19)*gw+x;
                }
            }
        }
        return map.y[s.slot]*gw+origin;
    }

    void positionOnMap(Stick s) {
        s.edge = BOTTOM;
        s.body.reset(map.x[s.slot],map.y[s.slot],0,1);
        s.attached = true;
        s.thrown = false;
    }

    /** Fresh stickman standing on edge `e` with his feet at (fx, fy). */
    void spawnMan(Stick s, float fx, float fy, int e) {
        s.clearStuns();
        if (map != null) {
            e = BOTTOM;
            int spawn = mapSpawn(s);
            fx = spawn%gw;
            fy = spawn/gw;
        } else if (sand.terrainCount > 0) { float[] p = clearOfTerrain(fx, fy, e); fx = p[0]; fy = p[1]; }   // stand on the hill, not in it
        s.body.reset(fx, fy, D[e][0], D[e][1]);
        s.body.dragJoint = -1;
        s.team = slotTeam[s.slot];
        s.edge = e;
        s.attached = true;
        s.thrown = false;                 // (homeEdge stays: a stickman who lives on a side goes back there)
        s.dir = rnd.nextBoolean() ? 1 : -1;
        s.turnTimer = 50 * (6 + rnd.nextInt(12));
        s.hp = Stick.MAX_HP;
        s.dead = false;
        s.deadTimer = s.barTimer = s.hurtFlash = 0;
        s.rayStart = -1;
        s.invuln = 50;
        s.swingTick = s.rangedTick = -1;
        s.swingCd = s.rangedCd = 0;
        s.trailN = 0;
        s.usingRanged = false;
        s.melee = slotMelee[s.slot] >= 0 ? slotMelee[s.slot] : Stick.MELEE_POOL[rnd.nextInt(Stick.MELEE_POOL.length)];
        s.ranged = slotRanged[s.slot] >= 0 ? slotRanged[s.slot] : Stick.RANGED_POOL[rnd.nextInt(Stick.RANGED_POOL.length)];
        s.castTick = -1;
        s.healCd = 60;
        bend.cancel(s);
        s.cls = slotClass[s.slot];
        s.cdA = 20; s.cdB = 40; s.cdC = 60; s.cdD = 300 + rnd.nextInt(300); s.cdWall = 0;
        s.cdE = 120; s.cdF = 150; s.cdShield = 0;
        s.cdG = 250 + rnd.nextInt(300);
        s.hoverT = 0; s.shieldT = 0; s.beamOn = false;
        s.leaping = false;
        s.rollT = 0;
        s.leapCd = 50;
        s.body.damping = StickBody.DAMPING;
        java.util.Arrays.fill(s.ghAge, 99);
        s.healFlash = 0;
        s.starPoints = starPointsFor(s);
        s.aggro = 0.3f + rnd.nextFloat() * 0.7f;
        s.caution = rnd.nextFloat();
        s.agility = 0.7f + rnd.nextFloat() * 0.6f;
        s.act = Stick.ACT_NONE;
        s.idleT = 0;
        s.flinchT = s.staggerT = s.retreatT = 0;
        s.foeLock = null;
    }

    float ggX() { return Math.hypot(gX, gY) < 0.25 ? 0 : gX; }
    float ggY() { return Math.hypot(gX, gY) < 0.25 ? 0.6f : gY; }

    int maxSlimes() { return Math.min(maxEnemies - bats.size(), Math.max(1, Math.round(maxEnemies * 0.7f))); }
    int maxBats() { return Math.min(maxEnemies - slimes.size(), Math.max(1, Math.round(maxEnemies * 0.35f))); }

    // ================= tick =================
    void tick() {
        if (gw < 20 || gh < 20) return;
        if (!round.preTick()) return;                    // the round's over: slow motion, then the results
        clock++;
        syncMen();

        slimeTimer -= spawnMult;
        if (slimeSprite != null && slimeTimer <= 0) {
            slimeTimer = 50 * (60 + rnd.nextInt(120));
            if (slimes.size() < maxSlimes()) spawnSlime();
        }
        armTimer -= spawnMult;
        if (armTimer <= 0) {
            armTimer = 50 * (80 + rnd.nextInt(120));
            if (armadilloCount() < Math.max(1, Math.round(maxEnemies * 0.25f)) && slimes.size() + bats.size() < maxEnemies) spawnArmadillo();
        }
        batTimer -= spawnMult;
        if (batTimer <= 0) {
            batTimer = 50 * (90 + rnd.nextInt(110));
            if (bats.size() < maxBats()) spawnBat();
        }

        for (Stick s : men) tickMan(s);
        src = null;
        if (clock % 50 == 0) for (Stick s : men) sampleStats(s);
        bend.tick();
        if (map != null) {
            map.tick(this);
            for (Stick s : men) if (!s.dead) {
                StickBody b = s.body;
                for (int j=0;j<StickBody.N;j++)
                    if (Math.abs(b.x[j]-b.px[j])+Math.abs(b.y[j]-b.py[j])>.35f)
                        map.gust(b.x[j],b.y[j],6);
            }
        }
        sand.tick();
        src = null;
        fluid.tick();
        src = null;
        // now and then a spring opens in a cliff and pours a waterfall
        if (terrainMode != Terrain.NONE && sand.terrainCount > 0 && --springTimer <= 0) {
            springTimer = 50 * (25 + rnd.nextInt(45));
            if (fluid.springs.size() < (terrainMode == Terrain.LOTS ? 2 : 1)) fluid.openSpring();
        }
        round.postTick();

        for (int i = slimes.size() - 1; i >= 0; i--) {
            Slime sl = slimes.get(i);
            src = null;
            sl.tick(this);
            if (sl.hp <= 0) {
                creditMonster(sl.lastBy);
                if (sl instanceof Armadillo) ((Armadillo) sl).burst(this); else burstSlime(sl);
                slimes.remove(i);
                cheerNear(sl.cx(), sl.cy());
            }
        }
        for (int i = bats.size() - 1; i >= 0; i--) {
            Bat b = bats.get(i);
            src = null;
            b.tick(this);
            if (b.hp <= 0) { creditMonster(b.lastBy); burstBat(b); bats.remove(i); cheerNear(b.x, b.y); }
        }
        tickArrows();
        tickStars();
        tickShards();
        tickPuffs();
        tickBullets();
        tickOrbs();
        src = null;
        tickParticles();
        for (int i = zzz.size() - 1; i >= 0; i--) {
            float[] z = zzz.get(i);
            z[4]++;
            z[0] += z[2] * 0.25f + (float) Math.sin(z[4] * 0.12f) * 0.15f * -z[3];
            z[1] += z[3] * 0.25f + (float) Math.sin(z[4] * 0.12f) * 0.15f * z[2];
            if (z[4] > 70) zzz.remove(i);
        }
    }

    void tickMan(Stick s) {
        src = s;
        StickBody man = s.body;
        if (s.bumpCd > 0) s.bumpCd--;
        if (s.hitCd > 0) s.hitCd--;
        if (s.burnCd > 0) s.burnCd--;
        if (s.invuln > 0) s.invuln--;
        if (s.swingCd > 0) s.swingCd--;
        if (s.rangedCd > 0) s.rangedCd--;
        if (s.barTimer > 0) s.barTimer--;
        if (s.hurtFlash > 0) s.hurtFlash--;
        if (s.raysAfter > 0) {
            s.raysAfter--;
            if (s.raysFollow) {                       // level-up light stays over him as he moves
                if (s.attached) s.rayEdge = s.edge;
                s.rayX = s.body.feetX();
                s.rayY = s.body.feetY();
                if (s.raysAfter == 0) s.raysFollow = false;
            }
        }
        if (s.muzzle > 0) s.muzzle--;
        if (s.healCd > 0) s.healCd--;
        if (levelsOn) levelTick(s);
        if (s.healFlash > 0) s.healFlash--;
        if (s.leapCd > 0) s.leapCd--;
        if (s.dodgeCd > 0) s.dodgeCd--;
        for (int i = 0; i < s.ghAge.length; i++) s.ghAge[i]++;

        if (s.dead) { tickDead(s); return; }
        updateStuns(s);

        if (man.dragJoint >= 0 && (s.leaping || s.rollT > 0)) {   // grabbed mid-move
            s.leaping = false;
            s.rollT = 0;
            man.damping = StickBody.DAMPING;
        }
        if ((s.leaping || s.rollT > 0) && clock % 2 == 0) recordGhost(s);

        Stick foe = chooseFoe(s);
        updateMind(s, foe != null || !slimes.isEmpty() || !bats.isEmpty());
        boolean torsoOut = s.torsoOut(), legsOut = s.legsOut();
        boolean upright = s.attached && man.dragJoint < 0 && man.airborne < StickBody.AIRBORNE_GRACE
                && !s.leaping && s.rollT <= 0 && s.act != Stick.ACT_SLEEP && !torsoOut;
        if (s.cls == Stick.CLASS_NONE && (s.armROut() || torsoOut)) {
            // his weapon arm is frozen or zapped: no swing, no shot, no heal until it's free
            s.swingTick = s.rangedTick = s.castTick = -1;
            s.swingCd = Math.max(s.swingCd, 2);
            s.rangedCd = Math.max(s.rangedCd, 2);
            s.healCd = Math.max(s.healCd, 2);
        }
        if (upright && !legsOut && !s.controlled) {
            tryDodge(s);
            upright = !s.leaping && s.rollT <= 0;
        }
        float dx = D[s.edge][0], dy = D[s.edge][1];

        // ---- decide what to do ----
        float fwdX = 0, fwdY = 0;
        boolean aim = false;
        float tX = 0, tY = 0, tVX = 0, tVY = 0;
        float foeDist = foe == null ? Float.MAX_VALUE
                : (float) Math.hypot(foe.waistX() - s.waistX(), foe.waistY() - s.waistY());
        if (s.controlled && man.dragJoint < 0 && !torsoOut) {
            // the player's stickman: keys instead of a mind
            boolean walk = playerControl(s, upright, legsOut, foe);
            if (s.usingRanged && (s.inSpecial || s.rangedTick >= 0)) {
                aim = true;
                tX = s.playerTX; tY = s.playerTY;
            }
            if (walk && upright && !s.leaping && !legsOut) {
                fwdX = T[s.edge][0] * s.dir;
                fwdY = T[s.edge][1] * s.dir;
            }
            if (aim && s.rangedTick < 0 && s.rangedCd <= 0 && !s.armROut()) s.rangedTick = 0;
        } else if (upright) {
            boolean walk = true;
            Slime slime = nearestSlime(s);
            Bat bat = nearestBat(s);
            float me = perim(s.edge, man.feetX(), man.feetY());
            float slimeP = slime == null ? Float.MAX_VALUE
                    : Math.abs(perimDiff(me, perim(slime.floor, slime.x, slime.y)));
            float foeDiff = foe == null || !foe.attached ? Float.MAX_VALUE
                    : perimDiff(me, perim(foe.edge, foe.body.feetX(), foe.body.feetY()));
            boolean foeReachable = foe != null && foe.attached && !(s.onHome() && foe.edge != s.homeEdge);
            boolean free = s.swingTick < 0 && s.castTick < 0 && s.rangedTick < 0;
            boolean canLeap = free && s.leapCd <= 0 && !legsOut;
            boolean onTopHome = s.onHome();
            boolean goHome = s.homeEdge >= 0 && s.edge != s.homeEdge && edgeOn[s.homeEdge];   // knocked off his side: get back

            Stick hurtMate = s.cls == Stick.CLASS_NONE && s.melee == Stick.MELEE_STAFF && s.healCd <= 0 && free
                    ? pickHealTarget(s) : null;
            s.running = false;
            boolean busyActing = s.swingTick >= 0 || s.castTick >= 0 || s.move >= 0;
            if (goHome && !busyActing && !(foe != null && foeDist < 14)) {
                walk = true;                                   // fight his way back to the top
                s.running = true;
                s.dir = dirToEdge(s, s.homeEdge);
                if (s.cls == Stick.CLASS_NONE && s.rangedTick < 0) s.usingRanged = false;
                if (canLeap && rnd.nextFloat() < 0.05f * s.agility) leapHome(s);
            } else if (!busyActing && considerRetreat(s, foe, foeDist, foeDiff, foeReachable)) {
                walk = true;                                   // hurt: break off and run (to a healer if there is one)
                s.running = true;
                if (s.cls == Stick.CLASS_NONE && s.rangedTick < 0) s.usingRanged = false;
                if (canLeap && foeDist < 30 && rnd.nextFloat() < 0.04f * s.agility) jumpBack(s, foe, true);
            } else if (s.act == Stick.ACT_CELEBRATE || s.act == Stick.ACT_SIT || s.act == Stick.ACT_STRETCH
                    || s.act == Stick.ACT_WAVE || s.act == Stick.ACT_LOOK) {
                walk = false;                                  // busy being a person
            } else if (s.cls == Stick.CLASS_NONE && !s.hasMelee() && !s.hasRanged()) {
                if (s.rangedTick < 0) s.usingRanged = false;    // a training dummy: just wanders about
                walk = patrol(s);
            } else if (s.cls != Stick.CLASS_NONE) {
                walk = bend.decide(s, foe, foeDist, canLeap && s.move < 0 && !onTopHome);   // benders: their own moves
                if (walk && foe != null) s.running = foeDist > 60;
            } else if (s.swingTick >= 0 || s.castTick >= 0) {
                walk = false;                                  // finish the swing or the cast
            } else if (hurtMate != null) {
                walk = false;                                  // staff: heal before fighting
                s.usingRanged = false;
                s.castTick = 0;
                s.healTarget = hurtMate;
                if (hurtMate != s) faceToward(s, hurtMate.waistX(), hurtMate.waistY());
            } else if (foe != null && foeDist < 14 && s.hasMelee()) {   // enemy stickman in sword reach
                s.usingRanged = false;
                walk = false;
                faceToward(s, foe.waistX(), foe.waistY());
                // toe to toe: now and then flip over him, hop back, or jump clear; otherwise swing
                if (!(canLeap && acrobatics(s, foe, foeDist, 1f)) && s.swingCd <= 0)
                    startSwing(s, foe.waistX(), foe.waistY());
            } else if (canLeap && foe != null && foeDist < 40 && acrobatics(s, foe, foeDist, 0.6f)) {
                walk = false;                                  // closing in: vault over him or jump in
            } else if (canLeap && foe != null && foeDist > 40 && foeDist < LEAP_RANGE
                    && !(onTopHome && foe.edge != TOP)
                    && rnd.nextFloat() < 0.03f * s.agility * (0.5f + s.aggro)) {
                leapAt(s, foe);                                // ninja leap at him
                walk = false;
            } else if (slime != null && slimeP < 45 && s.hasMelee()) {
                s.usingRanged = false;
                float cx = slime.cx(), cy = slime.cy();
                if (Math.hypot(cx - s.neckX(), cy - s.neckY()) < 14) {
                    walk = false;
                    faceToward(s, cx, cy);
                    if (s.swingCd <= 0) startSwing(s, cx, cy);
                } else {
                    s.dir = perimDiff(me, perim(slime.floor, slime.x, slime.y)) >= 0 ? 1 : -1;
                }
            } else if (bat != null && s.hasRanged()) {
                s.usingRanged = true;
                walk = false;
                aim = true;
                tX = bat.x; tY = bat.y; tVX = bat.vx; tVY = bat.vy;
            } else if (foe != null && foeReachable && Math.abs(foeDiff) < 50
                    && !(isKiter(s) && Math.abs(foeDiff) >= 38)) {
                if (isKiter(s)) {                              // cautious shooter: back off to range first
                    s.usingRanged = false;
                    s.dir = foeDiff >= 0 ? -1 : 1;
                    s.running = true;
                    if (aheadRoom(s) < 10) { s.dir = -s.dir; s.usingRanged = false; }   // cornered: go through him
                } else {
                    s.usingRanged = false;                     // close in with the blade
                    s.dir = foeDiff >= 0 ? 1 : -1;
                    s.running = Math.abs(foeDiff) > 22;
                }
            } else if (foe != null && !s.hasRanged()) {
                s.usingRanged = false;                         // nothing to shoot with: go and get him
                if (foeReachable) { s.dir = foeDiff >= 0 ? 1 : -1; s.running = Math.abs(foeDiff) > 22; }
                else walk = patrol(s);
            } else if (foe != null) {
                s.usingRanged = true;                          // too far: shoot at him
                walk = false;
                aim = true;
                tX = foe.waistX(); tY = foe.waistY();
                tVX = foe.waistX() - foe.body.px[StickBody.WAIST];
                tVY = foe.waistY() - foe.body.py[StickBody.WAIST];
            } else if (slime != null) {
                s.usingRanged = false;
                s.dir = perimDiff(me, perim(slime.floor, slime.x, slime.y)) >= 0 ? 1 : -1;
                s.running = slimeP > 40;
            } else {
                if (s.rangedTick < 0) s.usingRanged = false;
                walk = patrol(s);
            }
            if (aim) {
                faceToward(s, tX, tY);
                boolean inRange = s.ranged != Stick.RANGED_FLAME
                        || Math.hypot(tX - s.neckX(), tY - s.neckY()) < FLAME_RANGE;
                if (!inRange && s.rangedTick < 0) walk = true;             // flames are short: close in
                else if (s.rangedTick < 0 && s.rangedCd <= 0) s.rangedTick = 0;
            }
            if (s.staggerT > 0) walk = false;                  // reeling from a hit
            if (walk && !s.leaping && !legsOut) {
                fwdX = T[s.edge][0] * s.dir;
                fwdY = T[s.edge][1] * s.dir;
            }
        } else if (s.hoverT > 0 && man.dragJoint < 0) {
            bend.decide(s, foe, foeDist, false);                           // flying and fighting
        } else if (s.leaping && foe != null && s.cls == Stick.CLASS_NONE) {
            // in the air: slash him if he's in reach, or let fly with stars and bullets
            if (foeDist < 16 && s.swingTick < 0 && s.swingCd <= 0) {
                s.usingRanged = false;
                startSwing(s, foe.waistX(), foe.waistY());
            } else if (s.swingTick < 0 && (s.throwsStars() || s.ranged == Stick.RANGED_GUN)
                    && foeDist > 20) {
                s.usingRanged = true;
                aim = true;
                tX = foe.waistX(); tY = foe.waistY();
                tVX = foe.waistX() - foe.body.px[StickBody.WAIST];
                tVY = foe.waistY() - foe.body.py[StickBody.WAIST];
                if (s.rangedTick < 0 && s.rangedCd <= 0) s.rangedTick = 0;
            }
        }

        boolean hovering = s.hoverT > 0 && man.dragJoint < 0;
        if (s.controlled && aim) faceToward(s, tX, tY);
        if (s.cls == Stick.CLASS_NONE) updateWeapon(s, upright || s.leaping, aim, tX, tY, tVX, tVY, dx, dy);
        else {
            bend.update(s, upright || s.leaping || hovering);
            if (s.swingTick >= 0) updateWeapon(s, true, false, 0, 0, 0, 0, dx, dy);   // tech energy blade
        }

        // ---- forces ----
        float gx, gy;
        if (s.leaping) {
            gx = s.leapGX; gy = s.leapGY;
            if (s.leapT < s.leapDur * 0.7f) tuck(s, 0.12f);
            if (s.cls != Stick.CLASS_NONE) bend.leapTrail(s);              // their element carries them   // knees up through the flip, legs out to land
        } else if (s.rollT > 0) {
            gx = dx * 0.15f; gy = dy * 0.15f;
            driveRoll(s);
            s.rollT--;
        } else if (hovering) {
            gx = 0; gy = 0;
            bend.hoverForces(s);                                          // jetpack: thrust vs gravity
        } else if (s.thrown || man.dragJoint >= 0) { gx = ggX() * 0.1f; gy = ggY() * 0.1f; }
        else { gx = dx * 0.1f; gy = dy * 0.1f; }

        if (hovering) {
            float hdx = D[s.hoverEdge][0], hdy = D[s.hoverEdge][1];
            man.tick(true, hdx, hdy, 0, 0, 0, 0, 14, 1, minC, minC, maxX, maxY);   // stance forces keep him upright in the air
        } else
        {
            // gait: a stroll when it's peaceful, a run when chasing or fleeing, a limp when badly hurt
            boolean peaceful = foe == null && slimes.isEmpty() && bats.isEmpty();
            s.gait = s.hp < Stick.MAX_HP * 0.3f ? Stick.GAIT_LIMP : s.running ? Stick.GAIT_RUN
                    : peaceful ? Stick.GAIT_STROLL : Stick.GAIT_WALK;
            int stepEvery = s.gait == Stick.GAIT_RUN ? 9 : s.gait == Stick.GAIT_LIMP ? 19 : s.gait == Stick.GAIT_STROLL ? 17 : 13;
            float kick = s.gait == Stick.GAIT_RUN ? 1.5f : s.gait == Stick.GAIT_LIMP ? 0.95f : s.gait == Stick.GAIT_STROLL ? 0.9f : 1.15f;
            man.limp = s.gait == Stick.GAIT_LIMP;
            animate(s, upright, fwdX, fwdY, foe, foeDist);
            if (s.swingTick >= 0 && s.melee == Stick.MELEE_KICKS && s.cls == Stick.CLASS_NONE) kickPose(s);
            man.tick(upright, dx, dy, gx, gy, fwdX, fwdY, stepEvery, kick, minC, minC, maxX, maxY);
        }
        man.clampSpeed(14);
        if (!man.isFinite()) { spawnMan(s, gw * 0.5f, maxY, BOTTOM); return; }
        bend.collideMan(s);                                     // ice walls are solid
        sand.collideMan(s);                                     // so is sand, unless he kicks through it
        man.applyPins();                                        // frozen limbs stay put

        // ---- landing a leap ----
        if (s.leaping) {
            s.leapT++;
            if (s.leapT > 4 && man.contactAny > 0) land(s);
            else if (s.leapT > 150) { s.leaping = false; man.damping = StickBody.DAMPING; }
            return;
        }

        // ---- attach / detach ----
        if (man.airborne >= StickBody.AIRBORNE_GRACE || man.dragJoint >= 0) s.attached = false;
        if (!s.attached && man.dragJoint < 0 && man.contactAny > 0 && s.hoverT <= 0) {
            int e = chooseEdge(s);
            if (edgeOn[e]) {
                s.attached = true;
                s.edge = e;
                if (s.thrown) s.homeEdge = stayPut ? e : -1;   // thrown somewhere: that's where he lives now
                s.thrown = false;
            } else s.edge = fallbackEdge(e);           // a side that's switched off: he falls away to another
        }
        if (s.attached && !edgeOn[s.edge]) {            // his side was just switched off
            s.attached = false;
            man.airborne = StickBody.AIRBORNE_GRACE;
            s.edge = fallbackEdge(s.edge);
        }
        // corners: hand over to the next edge, or turn around if parked on the top
        if (s.attached && (fwdX != 0 || fwdY != 0)) {
            float fx = man.feetX(), fy = man.feetY();
            float ahead = fwdX > 0 ? maxX - fx : fwdX < 0 ? fx - minC : fwdY > 0 ? maxY - fy : fy - minC;
            if (s.onHome() || !edgeOn[(s.edge + s.dir + 4) % 4]) {   // stay on his side; never round onto a switched-off one
                if (ahead < 6) { s.dir = -s.dir; s.turnTimer = 50 * (6 + rnd.nextInt(12)); }
            } else if (ahead < 3.5f) {
                s.edge = (s.edge + s.dir + 4) % 4;
            }
        }
    }

    // ================= mind and body language =================
    /**
     * Who to fight: nearer is better, weaker is better (finish him), and a foe
     * standing over a hurt teammate gets dealt with first. A small bonus for
     * whoever he's already fighting keeps him from flip-flopping.
     */
    Stick chooseFoe(Stick s) {
        Stick best = null;
        float bestScore = Float.MAX_VALUE;
        for (Stick o : men) {
            if (o == s || o.dead || o.team == s.team) continue;
            float d = (float) Math.hypot(o.waistX() - s.waistX(), o.waistY() - s.waistY());
            float score = d + (o.hp / Stick.MAX_HP) * 35 * s.aggro;
            for (Stick m : men) {
                if (m == s || m.dead || m.team != s.team || m.hp > Stick.MAX_HP * 0.5f) continue;
                if (Math.hypot(o.waistX() - m.waistX(), o.waistY() - m.waistY()) < 30) { score -= 25; break; }
            }
            if (o == s.foeLock) score -= 20;
            if (score < bestScore) { bestScore = score; best = o; }
        }
        s.foeLock = best;
        return best;
    }

    /** Cautious ranged fighters keep their distance instead of closing in. */
    boolean isKiter(Stick s) {
        return s.cls == Stick.CLASS_NONE && s.caution > 0.5f && s.aggro < 0.75f && s.ranged != Stick.RANGED_FLAME && s.hasRanged();
    }

    /** Room left along his surface in the direction he's facing. */
    float aheadRoom(Stick s) {
        float fx = T[s.edge][0] * s.dir, fy = T[s.edge][1] * s.dir;
        float x = s.body.feetX(), y = s.body.feetY();
        return fx > 0.5f ? maxX - x : fx < -0.5f ? x - minC : fy > 0.5f ? maxY - y : y - minC;
    }

    /**
     * Badly hurt (how badly depends on how cautious he is) with a foe close:
     * run away along the surface, toward a staff-carrying teammate if he has
     * one. Gives up if he's backed into a corner.
     */
    boolean considerRetreat(Stick s, Stick foe, float foeDist, float foeDiff, boolean foeReachable) {
        if (s.retreatT > 0) s.retreatT--;
        if (foe == null || s.homeEdge >= 0) { s.retreatT = 0; return false; }
        if (s.hp < Stick.MAX_HP * (0.15f + 0.3f * s.caution) && foeDist < 70 && s.retreatT == 0 && rnd.nextFloat() < 0.05f)
            s.retreatT = 60 + rnd.nextInt(60);
        if (s.retreatT <= 0) return false;
        Stick healer = null;
        for (Stick m : men) if (m != s && !m.dead && m.team == s.team && m.melee == Stick.MELEE_STAFF
                && m.cls == Stick.CLASS_NONE && m.attached) healer = m;
        float me = perim(s.edge, s.body.feetX(), s.body.feetY());
        if (healer != null) {
            float hd = perimDiff(me, perim(healer.edge, healer.body.feetX(), healer.body.feetY()));
            if (Math.abs(hd) < 12) { s.retreatT = 0; return false; }            // made it to the healer
            s.dir = hd >= 0 ? 1 : -1;
        } else if (foeReachable) {
            s.dir = foeDiff >= 0 ? -1 : 1;
        }
        if (aheadRoom(s) < 10) { s.retreatT = 0; return false; }                 // cornered: turn and fight
        return true;
    }

    /** Peaceful wandering: drift back toward teammates, linger near them, otherwise stroll and turn now and then. */
    boolean patrol(Stick s) {
        Stick mate = null;
        float md = Float.MAX_VALUE, me = perim(s.edge, s.body.feetX(), s.body.feetY());
        float mdiff = 0;
        for (Stick m : men) {
            if (m == s || m.dead || m.team != s.team || !m.attached) continue;
            float d = perimDiff(me, perim(m.edge, m.body.feetX(), m.body.feetY()));
            if (Math.abs(d) < md && !(s.onHome() && m.edge != s.homeEdge)) { md = Math.abs(d); mdiff = d; mate = m; }
        }
        if (mate != null && md > 60) { s.dir = mdiff >= 0 ? 1 : -1; return true; }
        if (mate != null && md < 22 && rnd.nextFloat() < 0.98f) {
            if (rnd.nextFloat() < 0.01f) s.dir = mdiff >= 0 ? 1 : -1;          // turn to face him now and then
            return false;
        }
        if (--s.turnTimer <= 0) {
            s.dir = -s.dir;
            s.turnTimer = 50 * (6 + rnd.nextInt(12));
        }
        return true;
    }

    /** Idle life when there's nothing to fight: look around, stretch, wave, sit, and eventually nod off. */
    void updateMind(Stick s, boolean anyEnemy) {
        if (s.controlled) anyEnemy = true;               // the player's stickman never nods off
        if (s.flinchT > 0) s.flinchT--;
        if (s.staggerT > 0) s.staggerT--;
        if (anyEnemy) {
            s.idleT = 0;
            if (s.act != Stick.ACT_NONE && s.act != Stick.ACT_CELEBRATE) wake(s);
        } else s.idleT++;
        if (s.body.dragJoint >= 0 && s.act != Stick.ACT_NONE) wake(s);
        if (s.act != Stick.ACT_NONE) {
            s.actT++;
            if (s.act == Stick.ACT_CELEBRATE && s.actT == 0) s.body.impulse(-D[s.edge][0] * 1.9f, -D[s.edge][1] * 1.9f);
            if (s.act == Stick.ACT_LOOK && (s.actT == 12 || s.actT == 40)) s.dir = -s.dir;
            if (s.act == Stick.ACT_SLEEP && s.actT % 45 == 0) {
                float[] z = {s.body.x[StickBody.HEAD], s.body.y[StickBody.HEAD], -D[s.edge][0], -D[s.edge][1], 0};
                zzz.add(z);
            }
            if (s.act != Stick.ACT_SLEEP && s.actT >= s.actDur) {
                if (s.act == Stick.ACT_SIT && s.idleT > 1500 && rnd.nextFloat() < 0.6f) startAct(s, Stick.ACT_SLEEP, 0);
                else s.act = Stick.ACT_NONE;
            }
            return;
        }
        if (anyEnemy || !s.attached || s.idleT < 150) return;
        if (s.idleT > 2250 && rnd.nextFloat() < 1 / 500f) { startAct(s, Stick.ACT_SLEEP, 0); return; }
        if (rnd.nextFloat() > 1 / 260f) return;
        Stick mate = null;
        for (Stick m : men)
            if (m != s && !m.dead && m.team == s.team && Math.hypot(m.waistX() - s.waistX(), m.waistY() - s.waistY()) < 140) mate = m;
        float r = rnd.nextFloat();
        if (mate != null && r < 0.28f) {
            s.waveAt = mate;
            faceToward(s, mate.waistX(), mate.waistY());
            startAct(s, Stick.ACT_WAVE, 60);
            if (mate.act == Stick.ACT_NONE && mate.attached && rnd.nextFloat() < 0.75f) {   // he waves back
                mate.waveAt = s;
                faceToward(mate, s.waistX(), s.waistY());
                startAct(mate, Stick.ACT_WAVE, 55);
                mate.actT = -15 - rnd.nextInt(15);
            }
        } else if (r < 0.5f) startAct(s, Stick.ACT_LOOK, 60);
        else if (r < 0.72f) startAct(s, Stick.ACT_STRETCH, 70);
        else startAct(s, Stick.ACT_SIT, 300 + rnd.nextInt(300));
    }

    void startAct(Stick s, int act, int dur) {
        s.act = act;
        s.actT = 0;
        s.actDur = dur;
    }

    void wake(Stick s) {
        if (s.act == Stick.ACT_SLEEP || s.act == Stick.ACT_SIT)
            s.body.impulse(-D[s.edge][0] * 1.4f, -D[s.edge][1] * 1.4f);          // up with a start
        s.act = Stick.ACT_NONE;
    }

    void celebrate(Stick s) {
        if (s.dead || !s.attached || s.act == Stick.ACT_SLEEP) return;
        Stick f = nearestFoe(s);
        if (f != null && Math.hypot(f.waistX() - s.waistX(), f.waistY() - s.waistY()) < 40) return;   // not mid-fight
        startAct(s, Stick.ACT_CELEBRATE, 45);
        s.actT = -rnd.nextInt(12);
    }

    void cheerNear(float x, float y) {
        Stick best = null;
        float bd = 70;
        for (Stick s : men) {
            if (s.dead) continue;
            float d = (float) Math.hypot(s.waistX() - x, s.waistY() - y);
            if (d < bd) { bd = d; best = s; }
        }
        if (best != null && rnd.nextFloat() < 0.35f) celebrate(best);
    }

    private static void pose(StickBody b, int j, float x, float y, float k) {
        b.poseX[j] = x; b.poseY[j] = y; b.poseK[j] = k;
    }

    /**
     * Body language, as gentle pose targets on top of the physics: the head
     * watches what he's watching and breathes; arms swing with his steps; he
     * leans into a run and hunches into a limp; in a fight he drops into a
     * wide, bouncing stance; and the idle acts (stretch, wave, sit, cheer).
     */
    void animate(Stick s, boolean upright, float fwdX, float fwdY, Stick foe, float foeDist) {
        StickBody b = s.body;
        java.util.Arrays.fill(b.poseK, 0);
        boolean benderBusy = s.cls != Stick.CLASS_NONE && s.move >= 0;
        if (!benderBusy && s.cls != Stick.CLASS_NONE) b.handLBias = 0;
        if (s.cls == Stick.CLASS_NONE) b.handLBias = 0;
        if (!upright) return;
        float dx = D[s.edge][0], dy = D[s.edge][1], upX = -dx, upY = -dy;
        float fx = T[s.edge][0] * s.dir, fy = T[s.edge][1] * s.dir;
        float nx = s.neckX(), ny = s.neckY();
        float footX = b.feetX(), footY = b.feetY();
        boolean walking = fwdX != 0 || fwdY != 0;
        boolean busyR = s.cls == Stick.CLASS_NONE ? (s.usingRanged || s.swingTick >= 0 || s.castTick >= 0)
                : (s.move >= 0 || s.swingTick >= 0);
        boolean busyL = benderBusy;
        int t = s.actT;
        boolean acting = s.act != Stick.ACT_NONE && t >= 0;

        // --- what he's looking at ---
        float lookX = 0, lookY = 0;
        float px = Float.NaN, py = 0;
        if (s.act == Stick.ACT_WAVE && s.waveAt != null && !s.waveAt.dead) { px = s.waveAt.neckX(); py = s.waveAt.neckY(); }
        else if (s.act == Stick.ACT_LOOK) { px = nx + fx * 20 + upX * 6; py = ny + fy * 20 + upY * 6; }
        else if (foe != null && foeDist < 160) { px = foe.neckX(); py = foe.neckY(); }
        else if (!slimes.isEmpty()) { Slime sl = slimes.get(0); px = sl.cx(); py = sl.cy(); }
        else if (!bats.isEmpty()) { Bat bt = bats.get(0); px = bt.x; py = bt.y; }
        if (!Float.isNaN(px)) {
            float vx = px - nx, vy = py - ny, l = Math.max(1, (float) Math.hypot(vx, vy));
            lookX = vx / l * 1.1f; lookY = vy / l * 1.1f;
        }
        // --- head: look, breathe, lean, hunch, flinch ---
        float breathe = walking ? 0 : (float) Math.sin(clock * 0.07f + s.slot * 1.7f) * 0.45f;
        float lean = s.gait == Stick.GAIT_RUN && walking ? 1.8f : s.gait == Stick.GAIT_LIMP ? 1.1f : 0;
        float hunch = s.gait == Stick.GAIT_LIMP ? -0.9f : 0;
        if (acting && s.act == Stick.ACT_STRETCH) { lookX = upX * 1.2f; lookY = upY * 1.2f; }
        float hx = nx + upX * (3.6f + breathe + hunch) + fx * lean + lookX;
        float hy = ny + upY * (3.6f + breathe + hunch) + fy * lean + lookY;
        if (s.flinchT > 0) { hx += s.flinchX * s.flinchT * 0.25f; hy += s.flinchY * s.flinchT * 0.25f; }
        pose(b, StickBody.HEAD, hx, hy, 0.12f);

        // --- idle acts ---
        if (acting) {
            switch (s.act) {
                case Stick.ACT_SIT: {
                    // sat on the ground, legs out in front, hands on his knees
                    float wx = footX + upX * 3 - fx, wy = footY + upY * 3 - fy;
                    pose(b, StickBody.WAIST, wx, wy, 0.25f);
                    pose(b, StickBody.KNEE_L, wx + fx * 3.5f + upX * 2.5f, wy + fy * 3.5f + upY * 2.5f, 0.25f);
                    pose(b, StickBody.KNEE_R, wx + fx * 4 + upX * 2, wy + fy * 4 + upY * 2, 0.25f);
                    pose(b, StickBody.FOOT_L, footX + fx * 6, footY + fy * 6, 0.2f);
                    pose(b, StickBody.FOOT_R, footX + fx * 7, footY + fy * 7, 0.2f);
                    b.handLTX = b.x[StickBody.KNEE_L]; b.handLTY = b.y[StickBody.KNEE_L]; b.handLBias = 0.2f; b.handLDamp = 0.2f;
                    if (!busyR) { b.handTX = b.x[StickBody.KNEE_R]; b.handTY = b.y[StickBody.KNEE_R]; b.handBias = 0.2f; b.handDamp = 0.2f; }
                    return;
                }
                case Stick.ACT_STRETCH: {
                    float k = Math.min(1, t / 15f) * Math.min(1, (s.actDur - t) / 15f);
                    float reach = 3 + 4.5f * k;
                    b.handLTX = nx + upX * reach - fx; b.handLTY = ny + upY * reach - fy; b.handLBias = 0.25f; b.handLDamp = 0.2f;
                    if (!busyR) { b.handTX = nx + upX * reach + fx; b.handTY = ny + upY * reach + fy; b.handBias = 0.25f; b.handDamp = 0.2f; }
                    pose(b, StickBody.WAIST, footX + upX * (9.6f + k), footY + upY * (9.6f + k), 0.05f);   // up on tiptoe
                    return;
                }
                case Stick.ACT_WAVE: {
                    float side = (float) Math.sin(t * 0.55f) * 2.5f;
                    b.handLTX = nx + upX * 6.5f + fx * (2 + side); b.handLTY = ny + upY * 6.5f + fy * (2 + side);
                    b.handLBias = 0.3f; b.handLDamp = 0.2f;
                    return;
                }
                case Stick.ACT_CELEBRATE: {
                    // fist pumps (with whatever he's holding)
                    float up = (t / 6) % 2 == 0 ? 7.5f : 4.5f;
                    b.handTX = nx + upX * up + fx; b.handTY = ny + upY * up + fy; b.handBias = 0.35f; b.handDamp = 0.25f;
                    b.handLTX = nx + upX * 1 - fx * 2; b.handLTY = ny + upY * 1 - fy * 2; b.handLBias = 0.2f; b.handLDamp = 0.2f;
                    return;
                }
            }
        }

        // --- fighting stance: crouched, feet wide, bouncing on his toes ---
        boolean fightNear = foe != null && foeDist < 70;
        if (!walking && fightNear && s.swingTick < 0) {
            float bob = (float) Math.sin(clock * 0.16f + s.slot) * 0.6f;
            pose(b, StickBody.WAIST, footX + upX * (7.8f + bob), footY + upY * (7.8f + bob), 0.08f);
            float aL = b.x[StickBody.FOOT_L] * fx + b.y[StickBody.FOOT_L] * fy;
            float aR = b.x[StickBody.FOOT_R] * fx + b.y[StickBody.FOOT_R] * fy;
            int rear = aL < aR ? StickBody.FOOT_L : StickBody.FOOT_R, front = rear == StickBody.FOOT_L ? StickBody.FOOT_R : StickBody.FOOT_L;
            pose(b, rear, footX - fx * 3.4f, footY - fy * 3.4f, 0.07f);
            pose(b, front, footX + fx * 3.4f, footY + fy * 3.4f, 0.07f);
            if (!busyL) {   // guard hand up
                b.handLTX = nx + fx * 3 + upX * 0.5f; b.handLTY = ny + fy * 3 + upY * 0.5f; b.handLBias = 0.15f; b.handLDamp = 0.2f;
            }
        }

        // --- arms swing opposite the stepping leg ---
        if (walking) {
            float every = s.gait == Stick.GAIT_RUN ? 9 : s.gait == Stick.GAIT_LIMP ? 19 : s.gait == Stick.GAIT_STROLL ? 17 : 13;
            float phase = 1 - Math.max(0, b.stepCooldown) / every;
            float sw = (float) Math.cos(phase * Math.PI) * (b.lastKnee == StickBody.KNEE_L ? 1 : -1);
            float amp = s.gait == Stick.GAIT_RUN ? 4 : 2.6f;
            if (!busyL && s.gait != Stick.GAIT_LIMP) {
                b.handLTX = nx + dx * 4.5f + fx * sw * amp; b.handLTY = ny + dy * 4.5f + fy * sw * amp;
                b.handLBias = 0.15f; b.handLDamp = 0.2f;
            }
            if (s.cls != Stick.CLASS_NONE && !busyR) {
                b.handTX = nx + dx * 4.5f - fx * sw * amp; b.handTY = ny + dy * 4.5f - fy * sw * amp;
                b.handBias = 0.15f; b.handDamp = 0.2f;
            }
        }
        // --- badly hurt: a hand pressed to his chest ---
        if (s.gait == Stick.GAIT_LIMP && !busyL) {
            b.handLTX = nx + dx * 2 + fx * 1.2f; b.handLTY = ny + dy * 2 + fy * 1.2f; b.handLBias = 0.2f; b.handLDamp = 0.2f;
        }
    }

    // ================= acrobatics =================
    static final float LEAP_G = 0.16f;          // arc gravity, toward the surface he leapt from
    static final float DODGE_CHANCE = 0.65f, PARRY_DODGE_CHANCE = 0.4f;

    /**
     * Ballistic leap: launch his whole body so his waist arrives at (tx, ty)
     * along a parabola, spinning `flips` times (negative = backflip). No air
     * drag while he flies, so the arc lands where it was aimed.
     */
    void startLeap(Stick s, float tx, float ty, int targetEdge, float flips, int forceTicks) {
        StickBody b = s.body;
        float fx = s.waistX(), fy = s.waistY();
        float ddx = tx - fx, ddy = ty - fy;
        float dist = (float) Math.hypot(ddx, ddy);
        float t = forceTicks > 0 ? forceTicks : Math.max(12, Math.min(30, dist / 4.2f));
        float gx = D[s.edge][0] * LEAP_G, gy = D[s.edge][1] * LEAP_G;
        float vx = ddx / t - 0.5f * gx * t, vy = ddy / t - 0.5f * gy * t;
        // front flip toward where he's going (around the surface's own sense of forward)
        float along = vx * T[s.edge][0] + vy * T[s.edge][1];
        float om = (float) (flips * Math.PI * 2 / t) * (along >= 0 ? 1 : -1);
        for (int i = 0; i < StickBody.N; i++) {
            float rx = b.x[i] - fx, ry = b.y[i] - fy;
            float vix = vx - om * ry, viy = vy + om * rx;
            b.px[i] = b.x[i] - vix;
            b.py[i] = b.y[i] - viy;
        }
        if (s.cls != Stick.CLASS_NONE) bend.leapLaunch(s, vx, vy);   // benders spring off with their element
        b.damping = 1f;
        b.airborne = StickBody.AIRBORNE_GRACE;
        s.leaping = true;
        s.leapT = 0;
        s.leapDur = t;
        s.leapGX = gx; s.leapGY = gy;
        s.leapEdge = targetEdge;
        s.attached = false;
        s.rangedTick = -1;
        recordGhost(s);
        dust(s, 4);
    }

    /** Leap at a foe: land beside him on his surface, or meet him in the air. */
    void leapAt(Stick s, Stick foe) {
        faceToward(s, foe.waistX(), foe.waistY());
        if (!foe.attached) {
            startLeap(s, foe.waistX(), foe.waistY(), -1, 1, 0);
        } else {
            int e = foe.edge;
            float side = (s.waistX() - foe.body.feetX()) * T[e][0] + (s.waistY() - foe.body.feetY()) * T[e][1];
            float sgn = Math.abs(side) < 1 ? (rnd.nextBoolean() ? 1 : -1) : Math.signum(side);
            float fx = foe.body.feetX() + T[e][0] * sgn * 9, fy = foe.body.feetY() + T[e][1] * sgn * 9;
            fx = clampF(fx, minC + 4, maxX - 4);
            fy = clampF(fy, minC + 4, maxY - 4);
            startLeap(s, fx - D[e][0] * 6, fy - D[e][1] * 6, e, rnd.nextFloat() < 0.3f ? 2 : 1, 0);
        }
        s.leapCd = 60 + rnd.nextInt(60);
    }

    static final float LEAP_RANGE = 130;        // farthest he'll leap at a foe from

    /**
     * Close-quarters footwork against a foe on his own surface. Picks one of a
     * few jumps (flip over him, vault over him, quick hop back, big flip back
     * to make space) and returns true if he jumped. `eager` scales how often.
     */
    boolean acrobatics(Stick s, Stick foe, float foeDist, float eager) {
        if (foe == null || !foe.attached || foe.edge != s.edge || s.leaping) return false;
        float side = (foe.waistX() - s.waistX()) * T[s.edge][0] + (foe.waistY() - s.waistY()) * T[s.edge][1];
        float gap = Math.abs(side);
        if (gap > 36) return false;
        if (rnd.nextFloat() > 0.06f * eager * s.agility) return false;
        float toward = side >= 0 ? 1 : -1;
        boolean hurt = s.hp < Stick.MAX_HP * 0.4f;
        float roll = rnd.nextFloat();
        // room behind him, and past the foe
        float behind = roomAlong(s, -toward), past = roomAlong(s, toward) - gap;
        if (hurt) roll = 0.55f + roll * 0.45f;              // hurt: mostly the backing-off moves
        if (roll < 0.30f && past > 14) {
            // front flip over his head, slashing on the way past, landing behind him
            jumpAlong(s, toward * (gap + 11), 24, 1);
            s.dir = (int) -toward;
        } else if (roll < 0.45f && past > 14) {
            // tucked vault over him, no spin
            jumpAlong(s, toward * (gap + 10), 22, 0);
            s.dir = (int) -toward;
        } else if (roll < 0.55f && gap > 14) {
            // short, low lunge in at him
            jumpAlong(s, toward * (gap - 7), 6, 0);
        } else if (roll < 0.80f && behind > 10) {
            // quick hop back out of reach
            jumpAlong(s, -toward * Math.min(behind - 2, 9 + rnd.nextFloat() * 4), 5, 0);
            s.dir = (int) toward;
        } else if (behind > 18) {
            jumpBack(s, foe, false);                          // big flip or jump back to make space
        } else if (past > 14) {
            jumpAlong(s, toward * (gap + 11), 24, 1);           // cornered: go over him instead
            s.dir = (int) -toward;
        } else return false;
        s.leapCd = 40 + rnd.nextInt(50);
        return true;
    }

    /** A big backflip (or plain jump) away from him along the surface, to make space. */
    void jumpBack(Stick s, Stick foe, boolean fleeing) {
        float side = foe == null ? -s.dir
                : (foe.waistX() - s.waistX()) * T[s.edge][0] + (foe.waistY() - s.waistY()) * T[s.edge][1];
        float away = side >= 0 ? -1 : 1;
        float room = roomAlong(s, away);
        if (room < 12) { if (foe != null && fleeing) acrobatics(s, foe, 0, 40); return; }
        float dist = Math.min(room - 3, (fleeing ? 32 : 22) + rnd.nextFloat() * 10);
        boolean flip = rnd.nextFloat() < 0.6f;
        jumpAlong(s, away * dist, flip ? 14 : 11, flip ? -1 : 0);
        s.dir = (int) -away;
        s.leapCd = 60 + rnd.nextInt(50);
    }

    /** How far he can go along his surface in direction `sgn` before the corner. */
    float roomAlong(Stick s, float sgn) {
        float fx = s.body.feetX(), fy = s.body.feetY();
        float tx = T[s.edge][0] * sgn, ty = T[s.edge][1] * sgn;
        if (tx > 0.5f) return maxX - fx;
        if (tx < -0.5f) return fx - minC;
        if (ty > 0.5f) return maxY - fy;
        return fy - minC;
    }

    /**
     * A jump along his own surface: lands `shift` pixels along it (sign = direction)
     * after an arc peaking about `height` pixels up, with `flips` turns.
     */
    void jumpAlong(Stick s, float shift, float height, float flips) {
        float fx = s.body.feetX() + T[s.edge][0] * shift, fy = s.body.feetY() + T[s.edge][1] * shift;
        fx = clampF(fx, minC + 3, maxX - 3);
        fy = clampF(fy, minC + 3, maxY - 3);
        int t = Math.max(8, Math.round((float) Math.sqrt(8 * height / LEAP_G)));   // apex = g t^2 / 8
        startLeap(s, fx - D[s.edge][0] * 6, fy - D[s.edge][1] * 6, s.edge, flips, t);
    }

    void land(Stick s) {
        StickBody b = s.body;
        s.leaping = false;
        b.damping = StickBody.DAMPING;
        int best = s.edge;
        float bestScore = -1;
        for (int e = 0; e < 4; e++) {
            if (b.contacts[e] == 0 || !edgeOn[e]) continue;
            float score = b.contacts[e] + (e == s.leapEdge ? 3 : 0);
            if (score > bestScore) { bestScore = score; best = e; }
        }
        if (!edgeOn[best]) {                     // came down on a side that's switched off: fall away from it
            s.edge = fallbackEdge(best);
            s.attached = false;
            b.airborne = StickBody.AIRBORNE_GRACE;
            return;
        }
        s.edge = best;
        s.attached = true;
        s.thrown = false;
        b.airborne = 0;
        dust(s, 6);
    }

    /** Pull the limbs in toward the hips (a tuck), moving their previous positions too so it adds no speed. */
    void tuck(Stick s, float k) {
        StickBody b = s.body;
        float cx = s.waistX(), cy = s.waistY();
        int[] js = {StickBody.KNEE_L, StickBody.KNEE_R, StickBody.FOOT_L, StickBody.FOOT_R, StickBody.HAND_L};
        for (int j : js) {
            float sx = (cx - b.x[j]) * k, sy = (cy - b.y[j]) * k;
            b.x[j] += sx; b.y[j] += sy; b.px[j] += sx; b.py[j] += sy;
        }
    }

    /** Combat roll: tucked into a ball, tumbling along the surface. */
    void driveRoll(Stick s) {
        StickBody b = s.body;
        tuck(s, 0.2f);
        float cx = s.waistX(), cy = s.waistY();
        float tx = T[s.edge][0] * s.rollDir, ty = T[s.edge][1] * s.rollDir;
        float om = 0.38f * s.rollDir;
        for (int i = 0; i < StickBody.N; i++) {
            float rx = b.x[i] - cx, ry = b.y[i] - cy;
            float wantX = tx * 2.2f - om * ry, wantY = ty * 2.2f + om * rx;
            float vx = (b.x[i] - b.px[i]) * 0.4f + wantX * 0.6f;
            float vy = (b.y[i] - b.py[i]) * 0.4f + wantY * 0.6f;
            b.px[i] = b.x[i] - vx;
            b.py[i] = b.y[i] - vy;
        }
    }

    /**
     * Watch for incoming enemy rounds and blades. A threat gets one roll of the
     * dice: hop over shots skimming along his surface, roll aside from ones
     * dropping in, backflip away from a swing.
     */
    void tryDodge(Stick s) {
        if (s.dodgeCd > 0 || s.swingTick >= 0 || s.castTick >= 0) return;
        float wx = s.waistX(), wy = s.waistY();
        float bestT = Float.MAX_VALUE, tvx = 0, tvy = 0, offX = 0, offY = 0, bpx = 0, bpy = 0;
        // gather threats: anything foreign flying at him in the next ~0.3 s
        for (int k = 0; k < 3; k++) {
            int n = k == 0 ? arrows.size() : k == 1 ? stars.size() : bullets.size();
            for (int i = 0; i < n; i++) {
                float px, py, vx, vy; int team;
                if (k == 0) { Arrow a = arrows.get(i); if (a.stuck) continue; px = a.x; py = a.y; vx = a.vx; vy = a.vy; team = a.team; }
                else if (k == 1) { Star a = stars.get(i); if (a.stuck) continue; px = a.x; py = a.y; vx = a.vx; vy = a.vy; team = a.team; }
                else { Bullet a = bullets.get(i); px = a.x; py = a.y; vx = a.vx; vy = a.vy; team = a.team; }
                if (team == s.team || team == NO_TEAM) continue;
                float rx = wx - px, ry = wy - py, v2 = vx * vx + vy * vy;
                if (v2 < 0.01f) continue;
                float tc = (rx * vx + ry * vy) / v2;
                if (tc < 1 || tc > 15) continue;
                float cx = rx - vx * tc, cy = ry - vy * tc;
                if (cx * cx + cy * cy > 36) continue;
                if (tc < bestT) { bestT = tc; tvx = vx; tvy = vy; offX = cx; offY = cy; bpx = px; bpy = py; }
            }
        }
        if (bestT < Float.MAX_VALUE) {
            s.dodgeCd = 35;
            float v = (float) Math.hypot(tvx, tvy);
            float alongSurface = Math.abs((tvx * T[s.edge][0] + tvy * T[s.edge][1]) / v);
            if (rnd.nextFloat() < 0.85f && bend.tryWall(s, bpx, bpy, alongSurface)) return;   // water/earth: wall it
            if (s.cls == Stick.CLASS_TECH && s.cdShield <= 0 && s.shieldT <= 0 && rnd.nextFloat() < 0.8f) {
                bend.shieldUp(s);                                                              // tech: shield
                return;
            }
            if (rnd.nextFloat() > DODGE_CHANCE * (0.7f + 0.35f * s.agility)) return;
            float side = offX * T[s.edge][0] + offY * T[s.edge][1];
            float sgn = Math.abs(side) < 0.5f ? (rnd.nextBoolean() ? 1 : -1) : Math.signum(side);
            if (s.onHome() && s.edge == TOP) alongSurface = 0;         // stay on the ceiling: roll
            if (alongSurface > 0.6f) hop(s, sgn * 6, 1);                 // jump the shot
            else { s.rollT = 16; s.rollDir = (int) sgn; s.dir = (int) sgn; recordGhost(s); }
            return;
        }
        // an enemy blade starting its swing right next to him
        for (Stick o : men) {
            if (o == s || o.dead || o.team == s.team || o.swingTick != 1) continue;
            if (Math.hypot(o.neckX() - wx, o.neckY() - wy) > 20) continue;
            s.dodgeCd = 35;
            if (rnd.nextFloat() > PARRY_DODGE_CHANCE) return;
            float side = (wx - o.waistX()) * T[s.edge][0] + (wy - o.waistY()) * T[s.edge][1];
            float away = side >= 0 ? 1 : -1;
            if (rnd.nextBoolean()) jumpAlong(s, away * 10, 5, 0);      // quick hop back
            else hop(s, away * 14, -1);                                // backflip clear
            return;
        }
    }

    /** A short hop along his surface: `shift` pixels sideways, a flip (or backflip) on the way. */
    void hop(Stick s, float shift, float flips) {
        jumpAlong(s, shift, 8, flips);
    }

    void recordGhost(Stick s) {
        int g = s.ghHead;
        System.arraycopy(s.body.x, 0, s.ghX[g], 0, StickBody.N);
        System.arraycopy(s.body.y, 0, s.ghY[g], 0, StickBody.N);
        s.ghAge[g] = 0;
        s.ghHead = (g + 1) % s.ghAge.length;
    }

    void dust(Stick s, int n) {
        float fx = s.body.feetX(), fy = s.body.feetY();
        for (int k = 0; k < n; k++) {
            Particle p = new Particle();
            p.x = fx; p.y = fy;
            float side = (k % 2 == 0 ? 1 : -1) * (0.6f + rnd.nextFloat() * 0.8f);
            p.vx = T[s.edge][0] * side - D[s.edge][0] * 0.3f;
            p.vy = T[s.edge][1] * side - D[s.edge][1] * 0.3f;
            p.gx = D[s.edge][0] * 0.03f; p.gy = D[s.edge][1] * 0.03f;
            p.color = 0xFFB8BCC4;
            p.life = 10 + rnd.nextInt(6);
            parts.add(p);
        }
    }

    /** Afterimages of a leap or roll, in his team color, fading fast. */
    void drawGhosts(Stick s) {
        int col = Stick.TEAM_HEAD[s.team];
        for (int g = 0; g < s.ghAge.length; g++) {
            int age = s.ghAge[g];
            if (age >= 10) continue;
            int a = Math.round(120 * (1 - age / 10f));
            for (int[] b : StickBody.BONES) {
                if (b[0] == StickBody.HEAD) continue;
                ghostLine(s.ghX[g][b[0]], s.ghY[g][b[0]], s.ghX[g][b[1]], s.ghY[g][b[1]], withAlpha(col, a));
            }
        }
    }

    void ghostLine(float ax, float ay, float bx, float by, int c) {
        int n = Math.max(1, Math.round(Math.max(Math.abs(bx - ax), Math.abs(by - ay))));
        for (int k = 0; k <= n; k++) {
            float t = k / (float) n;
            blend(Math.round(ax + (bx - ax) * t), Math.round(ay + (by - ay) * t), c);
        }
    }

    void faceToward(Stick s, float tx, float ty) {
        float side = (tx - s.waistX()) * T[s.edge][0] + (ty - s.waistY()) * T[s.edge][1];
        if (Math.abs(side) > 1) s.dir = side > 0 ? 1 : -1;
    }

    int chooseEdge(Stick s) {
        int best = s.edge;
        float bestScore = -1;
        float x = ggX(), y = ggY();
        for (int e = 0; e < 4; e++) {
            if (s.body.contacts[e] == 0 || !edgeOn[e]) continue;
            float score = s.body.contacts[e];
            if (s.thrown) score += 2f * Math.max(0, D[e][0] * x + D[e][1] * y);
            else if (e == s.edge) score += 5;
            if (score > bestScore) { bestScore = score; best = e; }
        }
        return best;
    }

    // ---- perimeter coordinates (counter-clockwise from bottom-left) ----
    float perimLen() { return 2 * ((maxX - minC) + (maxY - minC)); }

    float perim(int e, float x, float y) {
        float W = maxX - minC, H = maxY - minC;
        x -= minC; y -= minC;
        switch (e) {
            case BOTTOM: return x;
            case RIGHT: return W + (H - y);
            case TOP: return W + H + (W - x);
            default: return 2 * W + H + y;
        }
    }

    float perimDiff(float from, float to) {
        float L = perimLen();
        float d = (to - from) % L;
        if (d > L / 2) d -= L;
        if (d < -L / 2) d += L;
        return d;
    }

    Slime nearestSlime(Stick s) {
        Slime best = null;
        float bd = Float.MAX_VALUE;
        float me = perim(s.edge, s.body.feetX(), s.body.feetY());
        for (Slime sl : slimes) {
            if (sl.spawnT < Slime.SPAWN_TICKS) continue;
            if (s.onHome() && sl.floor != s.homeEdge) continue;      // won't leave his side
            float d = Math.abs(perimDiff(me, perim(sl.floor, sl.x, sl.y)));
            if (d < bd) { bd = d; best = sl; }
        }
        return best;
    }

    Bat nearestBat(Stick s) {
        Bat best = null;
        float bd = Float.MAX_VALUE;
        for (Bat b : bats) {
            if (b.spawnT < NOTICE_TICKS) continue;
            float d = (float) Math.hypot(b.x - s.neckX(), b.y - s.neckY());
            if (d < bd) { bd = d; best = b; }
        }
        return best;
    }

    /** Nearest living stickman on another team. */
    Stick nearestFoe(Stick s) {
        Stick best = null;
        float bd = Float.MAX_VALUE;
        for (Stick o : men) {
            if (o == s || o.dead || o.team == s.team) continue;
            float d = (float) Math.hypot(o.waistX() - s.waistX(), o.waistY() - s.waistY());
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }

    /** Nearest living stickman to a point (for enemies). */
    Stick nearestMan(float x, float y) {
        Stick best = null;
        float bd = Float.MAX_VALUE;
        for (Stick s : men) {
            if (s.dead) continue;
            float d = (float) Math.hypot(s.body.feetX() - x, s.body.feetY() - y);
            if (d < bd) { bd = d; best = s; }
        }
        return best;
    }

    // ================= weapons =================
    void startSwing(Stick s, float tx, float ty) {
        if (s.cls == Stick.CLASS_NONE && s.melee == Stick.MELEE_NONE) return;     // a training dummy doesn't hit back
        if (s.cls == Stick.CLASS_NONE && s.melee == Stick.MELEE_KICKS) { startCombo(s, tx, ty); return; }
        float nx = s.neckX(), ny = s.neckY();
        float aim = (float) Math.atan2(ty - ny, tx - nx);
        float h = SWING_ARC / 2;
        float a = aim - h, b = aim + h;
        // start from whichever end is more "up" (away from the wall he stands on): an overhead chop
        float upX = -D[s.edge][0], upY = -D[s.edge][1];
        float da = (float) (Math.cos(a) * upX + Math.sin(a) * upY);
        float db = (float) (Math.cos(b) * upX + Math.sin(b) * upY);
        if (da >= db) { s.swingA0 = a; s.swingA1 = b; } else { s.swingA0 = b; s.swingA1 = a; }
        s.swingAngle = s.swingA0;
        s.swingTick = 0;
        s.swingHit = false;
        s.swingCd = SWING_COOLDOWN;
        s.trailN = 0;
    }

    // ================= fists and kicks =================
    static final int[] COMBO_LIMB = {StickBody.HAND_R, StickBody.HAND_L, StickBody.FOOT_R, StickBody.FOOT_L};
    static final int[] COMBO_DUR = {9, 9, 12, 14};
    static final int[] COMBO_DMG = {2, 2, 3, 4};

    /** Next strike of the chain if he's still in rhythm (jab, cross, front kick, roundhouse), else a fresh jab. */
    void startCombo(Stick s, float tx, float ty) {
        if (s.swingTick >= 0) return;
        s.comboStep = clock - s.comboLast < 28 ? (s.comboStep + 1) % 4 : 0;
        s.swingAngle = (float) Math.atan2(ty - s.neckY(), tx - s.neckX());
        s.swingTick = 0;
        s.swingHit = false;
        s.swingCd = s.comboStep == 3 ? 36 : 3;
        s.trailN = 0;
        if (s.comboStep == 3 && s.attached) s.body.impulse(-D[s.edge][0] * 1.1f, -D[s.edge][1] * 1.1f);   // a hop into the roundhouse
    }

    void updateCombo(Stick s, float nx, float ny, float dx, float dy) {
        StickBody b = s.body;
        int step = s.comboStep, dur = COMBO_DUR[step];
        float k = s.swingTick / (float) dur, ext = (float) Math.sin(Math.PI * Math.min(1, k));
        float ax = (float) Math.cos(s.swingAngle), ay = (float) Math.sin(s.swingAngle);
        int limb = COMBO_LIMB[step];
        if (step < 2) {
            float hx = nx + ax * (2.5f + 7 * ext) + dx * 1.5f, hy = ny + ay * (2.5f + 7 * ext) + dy * 1.5f;
            if (step == 0) { b.handTX = hx; b.handTY = hy; b.handBias = 0.5f; b.handDamp = 0.35f; }
            else { b.handLTX = hx; b.handLTY = hy; b.handLBias = 0.5f; b.handLDamp = 0.35f; }
        }
        // a burning trail off the striking fist or foot
        if (ext > 0.3f) {
            if (s.trailN == s.trailX.length) popTrail(s);
            s.trailX[s.trailN] = b.x[limb];
            s.trailY[s.trailN] = b.y[limb];
            s.trailN++;
            if (rnd.nextInt(2) == 0) fluid.flames(b.x[limb], b.y[limb], 1, 0, 0, 0.2f, s.attached ? s.edge : BOTTOM);
        }
        if (!s.swingHit && s.swingTick >= dur / 2) {
            s.swingHit = true;
            float px = step < 2 ? nx + ax * 9 : s.waistX() + ax * 9, py = step < 2 ? ny + ay * 9 : s.waistY() + ay * 9;
            comboHit(s, px, py, ax, ay, COMBO_DMG[step], step == 3 ? 2.6f : step == 2 ? 1.8f : 1.1f);
        }
        if (++s.swingTick > dur) {
            s.swingTick = -1;
            s.comboLast = clock;
            b.handLBias = 0;
        }
    }

    /** Legs: the kicking foot (and its knee) thrown out at the target, after the walk/stance pose is set. */
    void kickPose(Stick s) {
        int step = s.comboStep;
        if (step < 2) return;
        StickBody b = s.body;
        float k = s.swingTick / (float) COMBO_DUR[step], ext = (float) Math.sin(Math.PI * Math.min(1, k));
        float ax = (float) Math.cos(s.swingAngle), ay = (float) Math.sin(s.swingAngle);
        int foot = COMBO_LIMB[step], knee = foot == StickBody.FOOT_R ? StickBody.KNEE_R : StickBody.KNEE_L;
        float wx = s.waistX(), wy = s.waistY();
        b.poseX[foot] = wx + ax * (2 + 8 * ext); b.poseY[foot] = wy + ay * (2 + 8 * ext);
        b.poseK[foot] = 0.15f + 0.5f * ext;
        b.poseX[knee] = wx + ax * (2 + 4 * ext); b.poseY[knee] = wy + ay * (2 + 4 * ext);
        b.poseK[knee] = 0.1f + 0.4f * ext;
    }

    /** A punch or kick landing near (px, py). */
    void comboHit(Stick s, float px, float py, float ax, float ay, int dmg, float knock) {
        srcMelee = true;
        for (Stick o : men) {
            if (o == s || o.dead || o.team == s.team) continue;
            for (int i = 0; i < StickBody.N; i++) {
                if (Math.hypot(o.body.x[i] - px, o.body.y[i] - py) < 5.5f) {
                    hurtMan(o, ax * knock - D[o.edge][0] * 0.6f, ay * knock - D[o.edge][1] * 0.6f, dmg, false, true);
                    sparks(o.body.x[i], o.body.y[i], D[o.edge][0], D[o.edge][1], Bend.FIRE_PAL[3]);
                    break;
                }
            }
        }
        for (Slime sl : slimes) if (Math.hypot(sl.cx() - px, sl.cy() - py) < 7) sl.hit(dmg, ax, ay);
        for (Bat bt : bats) if (bt.hp > 0 && Math.hypot(bt.x - px, bt.y - py) < 6) bt.damage(dmg);
        srcMelee = false;
    }

    static void popTrail(Stick s) {
        if (s.trailN == 0) return;
        System.arraycopy(s.trailX, 1, s.trailX, 0, s.trailN - 1);
        System.arraycopy(s.trailY, 1, s.trailY, 0, s.trailN - 1);
        s.trailN--;
    }

    void updateWeapon(Stick s, boolean upright, boolean aim, float tX, float tY, float tVX, float tVY,
                              float dx, float dy) {
        StickBody man = s.body;
        float nx = s.neckX(), ny = s.neckY();
        if (s.castTick >= 0) {
            // raise the staff high, then send the heal
            float fx = T[s.edge][0] * s.dir, fy = T[s.edge][1] * s.dir;
            man.handTX = nx - dx * 6 + fx * 2;
            man.handTY = ny - dy * 6 + fy * 2;
            man.handBias = 0.3f;
            man.handDamp = 0.25f;
            if (s.castTick == CAST_RELEASE) castHeal(s);
            if (s.castTick % 2 == 0) {
                Particle p = new Particle();
                float gxp = man.x[StickBody.HAND_R] - dx * STAFF_LEN, gyp = man.y[StickBody.HAND_R] - dy * STAFF_LEN;
                p.x = gxp + (rnd.nextFloat() - 0.5f) * 4; p.y = gyp + (rnd.nextFloat() - 0.5f) * 4;
                p.vx = -dx * 0.3f; p.vy = -dy * 0.3f;
                p.color = rnd.nextBoolean() ? STAFF_GEM : HEAL_CORE;
                p.life = 12;
                parts.add(p);
            }
            if (++s.castTick > CAST_TICKS || !upright) { s.castTick = -1; s.healCd = HEAL_CD; }
            return;
        }
        if (s.swingTick >= 0 && s.melee == Stick.MELEE_KICKS && s.cls == Stick.CLASS_NONE) { updateCombo(s, nx, ny, dx, dy); return; }
        if (s.swingTick >= 0) {
            float t = Math.min(1f, s.swingTick / (float) SWING_TICKS);
            float sweep = t <= SWING_WINDUP ? 0 : (t - SWING_WINDUP) / (1 - SWING_WINDUP);
            s.swingAngle = s.swingA0 + (s.swingA1 - s.swingA0) * sweep;
            man.handTX = nx + (float) Math.cos(s.swingAngle) * SWING_REACH;
            man.handTY = ny + (float) Math.sin(s.swingAngle) * SWING_REACH;
            man.handBias = SWING_BIAS;
            man.handDamp = SWING_DAMP;
            if (!s.swingHit && sweep >= 0.5f) { s.swingHit = true; swordHits(s, nx, ny); }
            if (sweep > 0) {
                float spin = (s.swingA1 - s.swingA0) / (SWING_TICKS * (1 - SWING_WINDUP));
                float c = (float) Math.cos(s.swingAngle), sn = (float) Math.sin(s.swingAngle);
                float blade = s.unarmed() ? 1.5f : BLADE_LEN * s.mLen;
                float tipV = Math.max(-4.5f, Math.min(4.5f, spin * (SWING_REACH + blade)));
                sand.swipe(nx + c * SWING_REACH, ny + sn * SWING_REACH, nx + c * (SWING_REACH + blade),
                        ny + sn * (SWING_REACH + blade), -sn * tipV, c * tipV, s.team);
                if (s.trailN == s.trailX.length) popTrail(s);
                s.trailX[s.trailN] = nx + (float) Math.cos(s.swingAngle) * (SWING_REACH + blade);
                s.trailY[s.trailN] = ny + (float) Math.sin(s.swingAngle) * (SWING_REACH + blade);
                s.trailN++;
                if (s.unarmed() && rnd.nextInt(2) == 0)            // fists leave a thin burning trail
                    fluid.flames(s.trailX[s.trailN - 1], s.trailY[s.trailN - 1], 1, 0, 0, 0.2f, s.attached ? s.edge : BOTTOM);
            }
            if (++s.swingTick > SWING_TICKS) s.swingTick = -1;
            return;
        }
        if (s.trailN > 0 && rnd.nextInt(2) == 0) popTrail(s);

        if (s.usingRanged && upright && aim) {
            float hx = man.x[StickBody.HAND_R], hy = man.y[StickBody.HAND_R];
            float speed = (s.ranged == Stick.RANGED_BOW ? ARROW_SPEED
                    : s.ranged == Stick.RANGED_GUN ? BULLET_SPEED : STAR_SPEED) * s.mProjSpeed;
            float g = s.ranged == Stick.RANGED_BOW ? ARROW_G : 0;
            // lead the target, and aim a little high for arrow drop
            float t = (float) Math.hypot(tX - hx, tY - hy) / speed;
            float px = tX + tVX * t - dx * 0.5f * g * t * t;
            float py = tY + tVY * t - dy * 0.5f * g * t * t;
            s.aimAngle = (float) Math.atan2(py - ny, px - nx);
            float ax = (float) Math.cos(s.aimAngle), ay = (float) Math.sin(s.aimAngle);
            man.handBias = 0.3f;
            man.handDamp = 0.25f;
            if (s.ranged == Stick.RANGED_BOW) {
                man.handTX = nx + ax * BOW_REACH;
                man.handTY = ny + ay * BOW_REACH;
                if (s.rangedTick >= 0 && ++s.rangedTick >= BOW_DRAW) {
                    for (int k = 0; k <= s.extraProj; k++) {   // levelled up: a fan of arrows
                        float wob = s.aimAngle + (rnd.nextFloat() - 0.5f) * 0.3f + fan(k);   // he doesn't always hit
                        Arrow a = new Arrow();
                        a.x = hx + (float) Math.cos(wob) * 2; a.y = hy + (float) Math.sin(wob) * 2;
                        a.vx = (float) Math.cos(wob) * speed; a.vy = (float) Math.sin(wob) * speed;
                        a.gx = dx * ARROW_G; a.gy = dy * ARROW_G;
                        a.team = s.team;
                        arrows.add(a);
                    }
                    s.rangedTick = -1;
                    s.rangedCd = BOW_COOLDOWN;
                }
            } else if (s.ranged == Stick.RANGED_GUN) {
                float kick = s.muzzle > 0 ? 1.2f : 0;          // recoil
                man.handTX = nx + ax * (BOW_REACH - kick);
                man.handTY = ny + ay * (BOW_REACH - kick);
                if (s.rangedTick == 0) s.shotsLeft = GUN_BURST;
                if (s.rangedTick >= 0) {
                    if (s.rangedTick % GUN_INTERVAL == 0 && s.shotsLeft > 0) {
                        for (int k = 0; k <= s.extraProj; k++) fireBullet(s, hx, hy, dx, dy);
                        s.shotsLeft--;
                    }
                    s.rangedTick++;
                    if (s.shotsLeft <= 0) { s.rangedTick = -1; s.rangedCd = GUN_COOLDOWN; }
                }
            } else if (s.ranged == Stick.RANGED_FLAME) {
                man.handTX = nx + ax * BOW_REACH;
                man.handTY = ny + ay * BOW_REACH;
                if (s.rangedTick >= 0) {
                    for (int k = 0; k < FLAME_PER_TICK + s.extraProj; k++) pour(s, hx, hy, dx, dy, false);
                    if (++s.rangedTick >= FLAME_BURST) { s.rangedTick = -1; s.rangedCd = FLAME_COOLDOWN; }
                }
            } else {
                // shuriken: wind the hand back past the shoulder, then whip it through and let go
                boolean winding = s.rangedTick >= 0 && s.rangedTick < STAR_WINDUP;
                float reach = winding ? -3.5f : s.rangedCd > STAR_COOLDOWN - 6 ? 7.5f : 4.5f;
                man.handTX = nx + ax * reach - dx * (winding ? 2 : 0);
                man.handTY = ny + ay * reach - dy * (winding ? 2 : 0);
                if (s.rangedTick >= 0 && ++s.rangedTick >= STAR_WINDUP) {
                    for (int k = 0; k <= s.extraProj; k++) {   // levelled up: several stars at once
                        float wob = s.aimAngle + (rnd.nextFloat() - 0.5f) * 0.25f + fan(k);
                        Star st = new Star();
                        st.points = s.starPoints;
                        st.explodes = s.ranged == Stick.RANGED_BOMBSTAR;
                        st.radius = starRadius(st.points);
                        st.x = nx + (float) Math.cos(wob) * 6; st.y = ny + (float) Math.sin(wob) * 6;
                        st.vx = (float) Math.cos(wob) * speed; st.vy = (float) Math.sin(wob) * speed;
                        st.spinDir = rnd.nextBoolean() ? 1 : -1;
                        st.life = st.explodes ? STAR_LIFE : PLAIN_STAR_LIFE;
                        st.damage = st.points - 1;
                        st.team = s.team;
                        stars.add(st);
                    }
                    s.rangedTick = -1;
                    s.rangedCd = STAR_COOLDOWN;
                }
            }
            return;
        }
        s.rangedTick = -1;
        if (upright) {
            float fx = T[s.edge][0] * s.dir, fy = T[s.edge][1] * s.dir;
            man.handTX = nx + fx * CARRY_FORWARD + dx * CARRY_BELOW;
            man.handTY = ny + fy * CARRY_FORWARD + dy * CARRY_BELOW;
            man.handBias = CARRY_BIAS;
            man.handDamp = CARRY_DAMP;
        } else {
            man.handBias = 0;
        }
    }

    void swordHits(Stick s, float nx, float ny) {
        srcMelee = true;
        swordHitsInner(s, nx, ny);
        srcMelee = false;
    }

    void swordHitsInner(Stick s, float nx, float ny) {
        float mid = s.swingA0 + (s.swingA1 - s.swingA0) * 0.5f;
        float ax = (float) Math.cos(mid), ay = (float) Math.sin(mid);
        boolean staff = s.melee == Stick.MELEE_STAFF && s.cls == Stick.CLASS_NONE;
        boolean fists = s.melee == Stick.MELEE_FISTS && s.cls == Stick.CLASS_NONE;
        float reach = SWING_REACH + (staff ? STAFF_LEN : fists ? 1 : BLADE_LEN * s.mLen) + 3;
        int dmg = staff ? DMG_STAFF : fists ? DMG_PUNCH : DMG_SWORD;
        for (Slime sl : slimes) {
            float rx = sl.cx() - nx, ry = sl.cy() - ny;
            float d = (float) Math.hypot(rx, ry);
            if (d < reach && (rx * ax + ry * ay) > -2) {
                sl.hit(dmg, rx / Math.max(1, d), ry / Math.max(1, d));
                sparks(sl.cx() - rx * 0.2f, sl.cy() - ry * 0.2f, D[sl.floor][0], D[sl.floor][1], WOOD_HI);
            }
        }
        for (Bat b : bats) {   // a bat that swoops into the swing gets chopped too
            float rx = b.x - nx, ry = b.y - ny;
            float d = (float) Math.hypot(rx, ry);
            if (d < reach && (rx * ax + ry * ay) > -2) {
                b.damage(dmg);
                sparks(b.x, b.y, D[s.edge][0], D[s.edge][1], WOOD_HI);
            }
        }
        for (Stick o : men) {  // enemy stickmen
            if (o == s || o.dead || o.team == s.team) continue;
            for (int i = 0; i < StickBody.N; i++) {
                float rx = o.body.x[i] - nx, ry = o.body.y[i] - ny;
                float d = (float) Math.hypot(rx, ry);
                if (d < reach - 2 && (rx * ax + ry * ay) > -2) {
                    float k = 1.4f / Math.max(1, d);
                    hurtMan(o, rx * k - D[o.edge][0] * 0.8f, ry * k - D[o.edge][1] * 0.8f, dmg, false, true);
                    sparks(o.body.x[i], o.body.y[i], D[o.edge][0], D[o.edge][1], WOOD_HI);
                    break;
                }
            }
        }
    }

    void sparks(float x, float y, float gx, float gy, int color) {
        for (int k = 0; k < 5; k++) {
            Particle p = new Particle();
            p.x = x; p.y = y;
            p.vx = (rnd.nextFloat() - 0.5f) * 3; p.vy = (rnd.nextFloat() - 0.5f) * 3;
            p.gx = gx * 0.1f; p.gy = gy * 0.1f;
            p.color = k % 2 == 0 ? 0xFFFFFFFF : color;
            p.life = 8 + rnd.nextInt(8);
            parts.add(p);
        }
    }

    /**
     * Damage a stickman and show his health bar. Enemy body contact has a long
     * cooldown; weapon hits only a short one so a flurry of shards all lands.
     */
    void hurtMan(Stick s, float vx, float vy, float dmg, boolean contact, boolean byMan) {
        if (s.dead || s.invuln > 0) return;
        if (contact) { if (s.bumpCd > 0) return; s.bumpCd = 60; }
        else { if (s.hitCd > 0) return; s.hitCd = 4; }
        if (byMan) dmg *= pvpMult;
        if (src != null && src != s && src.team != s.team) {
            if (byMan) dmg *= dmgMul(src);
            s.lastBy = src;
            s.lastByClock = clock;
        }
        if (bend.shieldAbsorb(s, dmg, vx, vy)) return;                   // energy shield
        s.body.impulse(vx, vy);
        // flinch: the head snaps with the blow, he reels for a moment; a sleeper or sitter is up at once
        float kl = Math.max(0.3f, (float) Math.hypot(vx, vy));
        s.flinchX = vx / kl; s.flinchY = vy / kl;
        s.flinchT = 8;
        if (dmg >= 1) s.staggerT = 10;                                   // only a real blow makes him reel
        s.body.px[StickBody.HEAD] -= s.flinchX * 0.8f;
        s.body.py[StickBody.HEAD] -= s.flinchY * 0.8f;
        if (s.act != Stick.ACT_NONE && s.act != Stick.ACT_CELEBRATE) wake(s);
        s.hp -= dmg;
        s.dmgTaken += dmg;
        if (src != null && src != s && src.team != s.team) src.dmgDealt += dmg;
        s.barTimer = Stick.BAR_TICKS;
        s.hurtFlash = 8;
        if (s.hp <= 0) die(s);
    }

    /** Pointy end near any joint of a stickman on another team? Returns him, or null. */
    Stick manHitAt(float x, float y, int team, float r, Stick skip) {
        for (Stick o : men) {
            if (o.dead || o == skip || (team != NO_TEAM && o.team == team)) continue;
            for (int i = 0; i < StickBody.N; i++) {
                if (Math.abs(o.body.x[i] - x) < r && Math.abs(o.body.y[i] - y) < r) return o;
            }
        }
        return null;
    }

    // ================= death, god rays, reassembly =================
    /** He falls apart: every bone becomes its own little rigid stick, flung outward. */
    void die(Stick s) {
        s.clearStuns();
        s.raysFollow = false;
        s.raysAfter = 0;
        s.deaths++;
        if (s.lastBy != null && s.lastBy != s && s.lastBy.team != s.team
                && clock - s.lastByClock < 250 && men.contains(s.lastBy)) {
            s.lastBy.kills++;
            round.event(Round.EV_KO, s.lastBy, s);
            if (levelsOn) levelUp(s.lastBy);
        } else round.event(Round.EV_FALL, null, s);
        s.lastBy = null;
        s.hp = 0;
        s.dead = true;
        s.deadTimer = 0;
        s.rayStart = -1;
        s.swingTick = s.rangedTick = -1;
        s.trailN = 0;
        s.body.dragJoint = -1;
        s.leaping = false;
        s.rollT = 0;
        s.body.damping = StickBody.DAMPING;
        bend.cancel(s);
        s.hoverT = 0;
        s.shieldT = 0;
        StickBody b = s.body;
        float cx = s.waistX(), cy = s.waistY();
        float upX = -D[s.edge][0], upY = -D[s.edge][1];
        for (int i = 0; i < Stick.PIECES; i++) {
            int ja = StickBody.BONES[i][0], jb = StickBody.BONES[i][1];
            s.ax[i] = b.x[ja]; s.ay[i] = b.y[ja];
            s.bx[i] = b.x[jb]; s.by[i] = b.y[jb];
            s.plen[i] = (float) Math.hypot(s.bx[i] - s.ax[i], s.by[i] - s.ay[i]);
            float mx = (s.ax[i] + s.bx[i]) / 2 - cx, my = (s.ay[i] + s.by[i]) / 2 - cy;
            float ml = Math.max(1, (float) Math.hypot(mx, my));
            float pop = 1 + rnd.nextFloat() * 1.5f;
            float vx = mx / ml * pop + upX * 1.6f + (b.x[ja] - b.px[ja]);
            float vy = my / ml * pop + upY * 1.6f + (b.y[ja] - b.py[ja]);
            float spin = (rnd.nextFloat() - 0.5f) * 1.6f;
            float ux = (s.bx[i] - s.ax[i]) / Math.max(0.1f, s.plen[i]), uy = (s.by[i] - s.ay[i]) / Math.max(0.1f, s.plen[i]);
            s.apx[i] = s.ax[i] - vx + uy * spin; s.apy[i] = s.ay[i] - vy - ux * spin;
            s.bpx[i] = s.bx[i] - vx - uy * spin; s.bpy[i] = s.by[i] - vy + ux * spin;
        }
        sparks(cx, cy, D[s.edge][0], D[s.edge][1], Stick.TEAM_HEAD[s.team]);
        for (Stick o : men) {                       // his enemies nearby cheer
            if (o.dead || o.team == s.team) continue;
            if (Math.hypot(o.waistX() - cx, o.waistY() - cy) < 140 && rnd.nextFloat() < 0.6f) celebrate(o);
        }
    }

    static float ease(float t) { return t * t * (3 - 2 * t); }

    void tickDead(Stick s) {
        s.deadTimer++;
        int R = respawnTicks;
        if (R > 0 && s.rayStart < 0 && s.deadTimer >= Math.max(1, R - Stick.RAYS_LEAD - Stick.GATHER_TICKS)) {
            beginRays(s);
        }
        int rt = s.rayStart < 0 ? -1 : s.deadTimer - s.rayStart;

        if (rt >= Stick.RAYS_LEAD) {
            if (rt == Stick.RAYS_LEAD) {   // remember where every piece starts from
                System.arraycopy(s.ax, 0, s.sax, 0, Stick.PIECES);
                System.arraycopy(s.ay, 0, s.say, 0, Stick.PIECES);
                System.arraycopy(s.bx, 0, s.sbx, 0, Stick.PIECES);
                System.arraycopy(s.by, 0, s.sby, 0, Stick.PIECES);
            }
            // the pieces lift and fly back into his standing pose
            float t = Math.min(1f, (rt - Stick.RAYS_LEAD) / (float) Stick.GATHER_TICKS);
            float e = ease(t);
            float lift = (float) Math.sin(Math.PI * t) * 5;
            float upX = -D[s.rayEdge][0], upY = -D[s.rayEdge][1];
            for (int i = 0; i < Stick.PIECES; i++) {
                int ja = StickBody.BONES[i][0], jb = StickBody.BONES[i][1];
                s.ax[i] = s.sax[i] + (s.tx[ja] - s.sax[i]) * e + upX * lift;
                s.ay[i] = s.say[i] + (s.ty[ja] - s.say[i]) * e + upY * lift;
                s.bx[i] = s.sbx[i] + (s.tx[jb] - s.sbx[i]) * e + upX * lift;
                s.by[i] = s.sby[i] + (s.ty[jb] - s.sby[i]) * e + upY * lift;
            }
            if (t >= 1) {
                spawnMan(s, s.rayX, s.rayY, s.rayEdge);
                s.raysAfter = Stick.RAYS_AFTER;
                s.raysFollow = false;
                sparks(s.waistX(), s.waistY(), D[s.edge][0], D[s.edge][1], RAY);
            }
            return;
        }

        // loose pieces: little rigid sticks falling toward his surface
        float gx = D[s.edge][0] * 0.12f, gy = D[s.edge][1] * 0.12f;
        for (int i = 0; i < Stick.PIECES; i++) {
            float vx = (s.ax[i] - s.apx[i]) * 0.985f + gx, vy = (s.ay[i] - s.apy[i]) * 0.985f + gy;
            s.apx[i] = s.ax[i]; s.apy[i] = s.ay[i]; s.ax[i] += vx; s.ay[i] += vy;
            vx = (s.bx[i] - s.bpx[i]) * 0.985f + gx; vy = (s.by[i] - s.bpy[i]) * 0.985f + gy;
            s.bpx[i] = s.bx[i]; s.bpy[i] = s.by[i]; s.bx[i] += vx; s.by[i] += vy;
            float ddx = s.bx[i] - s.ax[i], ddy = s.by[i] - s.ay[i];
            float d = (float) Math.hypot(ddx, ddy);
            if (d > 0.001f) {
                float k = (d - s.plen[i]) / d * 0.5f;
                s.ax[i] += ddx * k; s.ay[i] += ddy * k;
                s.bx[i] -= ddx * k; s.by[i] -= ddy * k;
            }
            collidePoint(s.ax, s.ay, s.apx, s.apy, i);
            collidePoint(s.bx, s.by, s.bpx, s.bpy, i);
        }
        if (rt >= 0 && rnd.nextInt(3) == 0) raySparkle(s);
    }

    void collidePoint(float[] x, float[] y, float[] px, float[] py, int i) {
        float vx = x[i] - px[i], vy = y[i] - py[i];
        boolean hit = false;
        if (x[i] < minC) { x[i] = minC; vx = -vx * 0.3f; vy *= 0.6f; hit = true; }
        else if (x[i] > maxX) { x[i] = maxX; vx = -vx * 0.3f; vy *= 0.6f; hit = true; }
        if (y[i] < minC) { y[i] = minC; vy = -vy * 0.3f; vx *= 0.6f; hit = true; }
        else if (y[i] > maxY) { y[i] = maxY; vy = -vy * 0.3f; vx *= 0.6f; hit = true; }
        if (hit) { px[i] = x[i] - vx; py[i] = y[i] - vy; }
    }

    /** Pick where he'll stand back up (on his surface, under his pieces) and light it. */
    void beginRays(Stick s) {
        s.rayStart = s.deadTimer;
        s.rayEdge = s.edge;
        float cx = 0, cy = 0;
        for (int i = 0; i < Stick.PIECES; i++) { cx += s.ax[i] + s.bx[i]; cy += s.ay[i] + s.by[i]; }
        cx /= Stick.PIECES * 2; cy /= Stick.PIECES * 2;
        float m = 10;
        switch (s.rayEdge) {
            case BOTTOM: s.rayX = clampF(cx, minC + m, maxX - m); s.rayY = maxY; break;
            case TOP: s.rayX = clampF(cx, minC + m, maxX - m); s.rayY = minC; break;
            case RIGHT: s.rayX = maxX; s.rayY = clampF(cy, minC + m, maxY - m); break;
            default: s.rayX = minC; s.rayY = clampF(cy, minC + m, maxY - m);
        }
        if (map != null) {
            int spawn = mapSpawn(s);
            s.rayX = spawn%gw;
            s.rayY = spawn/gw;
            s.rayEdge = BOTTOM;
        }
        StickBody.restPose(s.rayX, s.rayY, D[s.rayEdge][0], D[s.rayEdge][1], s.tx, s.ty);
    }

    static float clampF(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    void raySparkle(Stick s) {
        float upX = -D[s.rayEdge][0], upY = -D[s.rayEdge][1];
        float px = -upY, py = upX;
        Particle p = new Particle();
        float along = 4 + rnd.nextFloat() * (RAY_LEN - 6);              // height above the spot
        float half = RAY_TOP_HALF + (RAY_BOTTOM_HALF - RAY_TOP_HALF) * (1 - along / RAY_LEN);
        float side = (rnd.nextFloat() * 2 - 1) * half * 0.8f;
        p.x = s.rayX + upX * along + px * side;
        p.y = s.rayY + upY * along + py * side;
        p.vx = -upX * 0.35f; p.vy = -upY * 0.35f;                       // drifting down with the light
        p.color = rnd.nextInt(3) == 0 ? 0xFFFFFFFF : RAY;
        p.life = 14 + rnd.nextInt(12);
        parts.add(p);
    }

    // ================= projectiles =================
    void tickArrows() {
        for (int i = arrows.size() - 1; i >= 0; i--) {
            Arrow a = arrows.get(i);
            src = a.owner;
            if (a.stuck) { if (--a.life <= 0) arrows.remove(i); continue; }
            float ox = a.x, oy = a.y;
            a.vx += a.gx; a.vy += a.gy;
            a.x += a.vx; a.y += a.vy;
            if (bend.blocks(a.x, a.y, a.team, 1)) { a.stuck = true; a.life = 80; continue; }   // thunk, into the wall
            float mx = (a.x + ox) / 2, my = (a.y + oy) / 2;
            boolean hit = false;
            for (Bat b : bats) {
                if (b.hp <= 0) continue;
                // test the end and middle of this step so fast arrows can't skip through
                if (Math.hypot(a.x - b.x, a.y - b.y) < 3.5f || Math.hypot(mx - b.x, my - b.y) < 3.5f) {
                    b.damage(DMG_ARROW);
                    hit = true;
                    break;
                }
            }
            if (!hit) for (Slime sl : slimes) {
                if (Math.hypot(a.x - sl.cx(), a.y - sl.cy()) < 3.5f) {
                    sl.hit(DMG_ARROW, a.vx / ARROW_SPEED, a.vy / ARROW_SPEED);
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                Stick o = manHitAt(a.x, a.y, a.team, 2.5f, null);
                if (o == null) o = manHitAt(mx, my, a.team, 2.5f, null);
                if (o != null) {
                    hurtMan(o, a.vx * 0.25f, a.vy * 0.25f, DMG_ARROW, false, true);
                    hit = true;
                }
            }
            if (hit) { arrows.remove(i); continue; }
            if (a.x < 0 || a.x > gw - 1 || a.y < 0 || a.y > gh - 1) {
                a.x = Math.max(0, Math.min(gw - 1, a.x));
                a.y = Math.max(0, Math.min(gh - 1, a.y));
                a.stuck = true;
                a.life = 80;
            }
        }
    }

    /** Outer radius in game pixels: Breakout's shurikenRadius (4.2 + 0.4 per extra point), scaled to fit him. */
    static float starRadius(int points) { return (4.2f + 0.4f * (points - 3)) * 0.7f; }

    /**
     * Breakout-BallsAndSquares ShurikenSystem: a star flies straight and spins,
     * sticks into the first bat, slime, stickman or wall it hits (impact damage)
     * and rides along with anything that moves. After a short fuse it shatters
     * into one shard per point; a miss shatters in the air, and a star whose
     * host dies shatters at once.
     */
    void tickStars() {
        for (int i = stars.size() - 1; i >= 0; i--) {
            Star st = stars.get(i);
            src = st.owner;
            if (!st.explodes) {
                // a plain shuriken never bursts: it sticks where it lands and fades away
                if (--st.life <= 0) { stars.remove(i); continue; }
                if (st.stuck) {
                    boolean gone = (st.hostBat != null && st.hostBat.hp <= 0) || (st.hostSlime != null && st.hostSlime.hp <= 0)
                            || (st.hostMan != null && st.hostMan.dead);
                    if (gone) {                     // its host is gone: it drops out of the air, fading fast
                        st.hostBat = null; st.hostSlime = null; st.hostMan = null;
                        st.life = Math.min(st.life, STAR_FADE / 2);
                    } else if (st.hostBat != null) { st.x = st.hostBat.x + st.offX; st.y = st.hostBat.y + st.offY; }
                    else if (st.hostSlime != null) { st.x = st.hostSlime.cx() + st.offX; st.y = st.hostSlime.cy() + st.offY; }
                    else if (st.hostMan != null) { st.x = st.hostMan.waistX() + st.offX; st.y = st.hostMan.waistY() + st.offY; }
                    continue;
                }
            }
            if (st.stuck) {
                if (st.hostBat != null) {
                    if (st.hostBat.hp <= 0) { shatter(st); stars.remove(i); continue; }
                    st.x = st.hostBat.x + st.offX; st.y = st.hostBat.y + st.offY;
                } else if (st.hostSlime != null) {
                    if (st.hostSlime.hp <= 0) { shatter(st); stars.remove(i); continue; }
                    st.x = st.hostSlime.cx() + st.offX; st.y = st.hostSlime.cy() + st.offY;
                } else if (st.hostMan != null) {
                    if (st.hostMan.dead) { shatter(st); stars.remove(i); continue; }
                    st.x = st.hostMan.waistX() + st.offX; st.y = st.hostMan.waistY() + st.offY;
                }
                if (--st.fuse <= 0) { shatter(st); stars.remove(i); }
                continue;
            }
            st.rot += STAR_SPIN * st.spinDir;
            float ox = st.x, oy = st.y;
            st.x += st.vx; st.y += st.vy;
            if (bend.blocks(st.x, st.y, st.team, 1)) { st.stuck = true; st.fuse = STAR_FUSE; continue; }
            float mx = (st.x + ox) / 2, my = (st.y + oy) / 2;
            float r = st.radius + 1.5f;
            for (Bat b : bats) {
                if (b.hp <= 0) continue;
                if (Math.hypot(st.x - b.x, st.y - b.y) < r || Math.hypot(mx - b.x, my - b.y) < r) {
                    b.damage(st.damage);
                    stick(st, b.x, b.y);
                    st.hostBat = b;
                    break;
                }
            }
            if (!st.stuck) for (Slime sl : slimes) {
                if (Math.hypot(st.x - sl.cx(), st.y - sl.cy()) < st.radius + 2) {
                    sl.hit(st.damage, st.vx / STAR_SPEED, st.vy / STAR_SPEED);
                    stick(st, sl.cx(), sl.cy());
                    st.hostSlime = sl;
                    break;
                }
            }
            if (!st.stuck) {
                Stick o = manHitAt(st.x, st.y, st.team, st.radius, null);
                if (o == null) o = manHitAt(mx, my, st.team, st.radius, null);
                if (o != null) {
                    hurtMan(o, st.vx * 0.2f, st.vy * 0.2f, st.damage, false, true);
                    if (!o.dead) {
                        stick(st, o.waistX(), o.waistY());
                        st.hostMan = o;
                    } else {
                        st.stuck = true;
                        st.fuse = 1;
                    }
                }
            }
            if (!st.stuck && (st.x < 0 || st.x > gw - 1 || st.y < 0 || st.y > gh - 1)) {
                st.x = Math.max(0, Math.min(gw - 1, st.x));
                st.y = Math.max(0, Math.min(gh - 1, st.y));
                st.stuck = true;
                st.fuse = STAR_FUSE;
            }
            if (st.explodes && !st.stuck && --st.life <= 0) { shatter(st); stars.remove(i); }
        }
    }

    // ================= the player's stickman =================
    /** Only one stickman at a time is the player's (slot, or -1 for none). */
    void setControlled(int slot) {
        boolean[] m = new boolean[4];
        if (slot >= 0) m[slot] = true;
        setControlled(m);
    }

    /** Which stickmen the players have (one per player). */
    void setControlled(boolean[] mask) {
        for (int i = 0; i < 4; i++) controlledSlots[i] = mask[i];
        for (Stick s : men) {
            boolean on = controlledSlots[s.slot];
            if (s.controlled && !on) { s.inLeft = s.inRight = s.inUp = s.inDown = s.inAttack = s.inSpecial = false; }
            s.controlled = on;
            if (on && !s.controlled) { s.act = Stick.ACT_NONE; s.homeEdge = -1; }
            if (!on) { s.inLeft = s.inRight = s.inUp = s.inDown = s.inAttack = s.inSpecial = s.inJump = false; s.aimSet = false; }
            s.controlled = on;
        }
    }

    final boolean[] controlledSlots = new boolean[4];

    /**
     * Smash-style keys. The arrows (WASD) are screen directions: along his
     * surface they walk, away from it they jump (again in the air for a double
     * jump with a flip). J attacks: a swing aimed the way you're holding (or the
     * way he faces). K is the special: his ranged weapon, held to keep firing,
     * or for benders a move picked by direction (neutral, side, up, down).
     * Returns whether he should walk this tick.
     */
    boolean playerControl(Stick s, boolean upright, boolean legsOut, Stick foe) {
        StickBody b = s.body;
        float ix = (s.inRight ? 1 : 0) - (s.inLeft ? 1 : 0), iy = (s.inDown ? 1 : 0) - (s.inUp ? 1 : 0);
        int e = s.edge;                 // in the air too: "up" is away from the last surface he stood on (his gravity)
        float upX = -D[e][0], upY = -D[e][1], tx = T[e][0], ty = T[e][1];
        float along = ix * tx + iy * ty, away = ix * upX + iy * upY;
        boolean awayNow = away > 0.5f, jump = (awayNow && !s.prevAway) || (s.inJump && !s.prevJump);
        s.prevJump = s.inJump;
        if (s.inJump) awayNow = true;                    // a jump button: "away from his wall", whichever wall
        boolean attack = s.inAttack && !s.prevAttack, special = s.inSpecial && !s.prevSpecial;
        s.prevAway = awayNow;
        s.prevAttack = s.inAttack;
        s.prevSpecial = s.inSpecial;
        if (s.playerCdJ > 0) s.playerCdJ--;
        if (s.playerCdK > 0) s.playerCdK--;
        s.act = Stick.ACT_NONE;
        s.running = true;
        boolean walk = false;
        boolean tech = s.cls == Stick.CLASS_TECH;
        if (tech) {
            // rocket boots: hold "up" (away from his wall) to keep thrusting until the fuel runs out
            if (s.attached && !awayNow) s.fuel = Math.min(Stick.FUEL_MAX, s.fuel + 0.6f);
            if (awayNow && s.fuel > 0 && !legsOut) {
                if (upright && jump) jumpAlong(s, along * 12, 6, 0);       // lift off
                else if (!upright || s.leaping) {
                    float vUp = (b.x[StickBody.WAIST] - b.px[StickBody.WAIST]) * upX + (b.y[StickBody.WAIST] - b.py[StickBody.WAIST]) * upY;
                    float push = vUp < 3.2f ? 0.3f : 0.12f;
                    b.impulse(upX * push + tx * along * 0.07f, upY * push + ty * along * 0.07f);
                    s.fuel -= 1;
                    bend.bootJets(s, 1f);
                    if (s.leaping) s.leapT = Math.min(s.leapT, 100);   // keep flying while there's thrust
                }
            }
        }
        if (upright) {
            s.usedDoubleJump = false;
            if (Math.abs(along) > 0.5f) { s.dir = along > 0 ? 1 : -1; walk = true; }
            if (jump && !legsOut && !tech) {
                jumpAlong(s, along * 22, 17, 0);
                walk = false;
            }
        } else if (s.leaping || !s.attached) {
            // a little air control, and one double jump with a flip
            if (Math.abs(ix) > 0 || Math.abs(iy) > 0) b.impulse(ix * 0.05f, iy * 0.03f);
            if (Math.abs(along) > 0.5f) s.dir = along > 0 ? 1 : -1;
            if (jump && !tech && !s.usedDoubleJump && !legsOut && s.attached == false) {
                s.usedDoubleJump = true;
                b.impulse(upX * 2.4f - (b.x[StickBody.WAIST] - b.px[StickBody.WAIST]) * 0.5f + tx * along * 1.2f,
                        upY * 2.4f - (b.y[StickBody.WAIST] - b.py[StickBody.WAIST]) * 0.5f + ty * along * 1.2f);
                recordGhost(s);
                dust(s, 4);
            }
        }
        // where he's aiming: the way you're holding, or the way he faces
        float ax = ix, ay = iy;
        float nx = s.neckX(), ny = s.neckY();
        if (s.aimSet && Math.hypot(s.aimX - nx, s.aimY - ny) > 2) { ax = s.aimX - nx; ay = s.aimY - ny; }   // the mouse
        if (ax == 0 && ay == 0) { ax = tx * s.dir; ay = ty * s.dir; }
        float al = (float) Math.hypot(ax, ay);
        ax /= al; ay /= al;
        s.playerTX = nx + ax * 60; s.playerTY = ny + ay * 60;
        if (s.cls == Stick.CLASS_NONE) {
            if (attack && !s.armROut() && s.swingTick < 0 && s.castTick < 0 && s.swingCd <= 0) {
                s.usingRanged = false;
                s.rangedTick = -1;
                if (s.melee == Stick.MELEE_STAFF && away < -0.5f && s.healCd <= 0) {
                    s.castTick = 0;                                  // down + attack with the staff: heal
                    Stick t = pickHealTarget(s);
                    s.healTarget = t != null ? t : s;
                } else startSwing(s, nx + ax * 10, ny + ay * 10);
            }
            if (s.inSpecial && s.hasRanged() && s.swingTick < 0 && s.castTick < 0) s.usingRanged = true;
            else if (s.rangedTick < 0) s.usingRanged = false;
        } else if ((attack || special) && s.move < 0) {
            int dirKey = away > 0.5f ? 2 : away < -0.5f ? 3 : Math.abs(along) > 0.5f ? 1 : 0;
            Object ref = playerTarget(s, ax, ay, nx, ny);
            if (attack && s.playerCdJ <= 0) { if (bend.playerMove(s, false, dirKey, ref)) s.playerCdJ = 12; }
            else if (special && s.playerCdK <= 0) { if (bend.playerMove(s, true, dirKey, ref)) s.playerCdK = 30; }
        }
        return walk;
    }

    /** What a bender's move should go for: the nearest enemy roughly the way he's aiming, or a spot that way. */
    Object playerTarget(Stick s, float ax, float ay, float nx, float ny) {
        if (s.aimSet) return new float[]{clampF(nx + ax * 50, minC, maxX), clampF(ny + ay * 50, minC, maxY), 0, 0};
        Object best = null;
        float bd = 170;
        for (Stick o : men) {
            if (o.dead || o.team == s.team) continue;
            float rx = o.waistX() - nx, ry = o.waistY() - ny, d = (float) Math.hypot(rx, ry);
            if (d < bd && (rx * ax + ry * ay) > d * 0.3f) { bd = d; best = o; }
        }
        for (Slime sl : slimes) {
            float rx = sl.cx() - nx, ry = sl.cy() - ny, d = (float) Math.hypot(rx, ry);
            if (d < bd && (rx * ax + ry * ay) > d * 0.3f) { bd = d; best = sl; }
        }
        for (Bat bt : bats) {
            float rx = bt.x - nx, ry = bt.y - ny, d = (float) Math.hypot(rx, ry);
            if (d < bd && (rx * ax + ry * ay) > d * 0.3f) { bd = d; best = bt; }
        }
        if (best != null) return best;
        return new float[]{clampF(nx + ax * 45, minC, maxX), clampF(ny + ay * 45, minC, maxY), 0, 0};
    }

    // ================= stuns =================
    static final int ZAP_MIN = 80, ZAP_SPREAD = 70;

    /**
     * Freeze a joint in place, held by `by` (an ice or rock spike, or an ice
     * column) until that's gone. A frozen torso freezes all of him.
     */
    void freezeJoint(Stick s, int j, Object by) {
        if (s.dead || s.body.dragJoint == j) return;
        s.body.pin(j);
        s.holder[j] = by;
        if (j == StickBody.NECK || j == StickBody.WAIST) {
            for (int k = 0; k < StickBody.N; k++) if (!s.body.pinned[k]) { s.body.pin(k); s.holder[k] = by; }
        }
        stopStunnedMoves(s);
    }

    /** Zap a joint: it goes slack for a while. A zapped torso drops all of him in a heap. */
    void zapJoint(Stick s, int j) {
        if (s.dead) return;
        int t = ZAP_MIN + rnd.nextInt(ZAP_SPREAD);
        s.zapT[j] = Math.max(s.zapT[j], t);
        if (j == StickBody.NECK || j == StickBody.WAIST) {
            for (int k = 0; k < StickBody.N; k++) s.zapT[k] = Math.max(s.zapT[k], t - rnd.nextInt(20));
        }
        for (int k = 0; k < StickBody.N; k++) if (s.zapT[k] > 0) s.body.slack[k] = true;
        s.body.anySlack = true;
        stopStunnedMoves(s);
    }

    /** The ice or stone `h` is gone: every limb it held is free. */
    void releaseHolder(Object h) {
        for (Stick s : men) {
            boolean any = false;
            for (int j = 0; j < StickBody.N; j++) {
                if (s.holder[j] != h) continue;
                s.body.pinned[j] = false;
                s.holder[j] = null;
            }
            for (int j = 0; j < StickBody.N; j++) any |= s.body.pinned[j];
            s.body.anyPinned = any;
        }
    }

    /** Whatever he was doing with a limb that's just been stunned stops right now. */
    void stopStunnedMoves(Stick s) {
        if (s.cls == Stick.CLASS_NONE) {
            if (s.armROut() || s.torsoOut()) s.swingTick = s.rangedTick = s.castTick = -1;
        } else if (s.move >= 0) {
            boolean out = s.move == Bend.F_KICK ? s.legsOut() : (s.armROut() || s.armLOut());
            if (out || s.torsoOut()) bend.cancel(s);
        }
        if (s.torsoOut()) s.swingTick = -1;                          // tech energy blade
    }

    /** Count zaps down; let go of limbs whose ice or rock has melted or broken. */
    void updateStuns(Stick s) {
        StickBody b = s.body;
        boolean anySlack = false, anyPin = false;
        for (int j = 0; j < StickBody.N; j++) {
            if (s.zapT[j] > 0) s.zapT[j]--;
            b.slack[j] = s.zapT[j] > 0;
            anySlack |= b.slack[j];
            if (b.pinned[j] && (s.holder[j] == null || bend.holderGone(s.holder[j]))) {
                b.pinned[j] = false;
                s.holder[j] = null;
            }
            anyPin |= b.pinned[j];
        }
        b.anySlack = anySlack;
        b.anyPinned = anyPin;
        if (anySlack && clock % 3 == 0) {
            for (int j = 0; j < StickBody.N; j++) {
                if (!b.slack[j] || rnd.nextInt(3) != 0) continue;   // crackling: sparks jumping off zapped limbs
                Particle p = new Particle();
                p.x = b.x[j]; p.y = b.y[j];
                p.vx = (rnd.nextFloat() - 0.5f) * 1.2f; p.vy = (rnd.nextFloat() - 0.5f) * 1.2f;
                p.color = rnd.nextInt(3) == 0 ? Bend.TIP_CORE : Bend.BOLT_CORE;
                p.life = 3 + rnd.nextInt(3);
                parts.add(p);
            }
        }
    }

    /** Colour of a bone with stunned ends: ice-blue, stone, or flickering with electricity. */
    int stunBone(Stick s, int a, int b, int normal) {
        Object h = s.body.pinned[a] ? s.holder[a] : s.body.pinned[b] ? s.holder[b] : null;
        if (h != null) return bend.holderIce(h) ? Bend.ICE[4] : Bend.ROCK[4];
        if (s.body.slack[a] || s.body.slack[b]) {
            int f = (clock + a * 3) % 7;
            return f < 2 ? Bend.BOLT_CORE : f < 3 ? Bend.TIP_CORE : normal;
        }
        return normal;
    }

    /** Ice or stone crusted round each frozen joint; little arcs of lightning on zapped ones. */
    void drawStuns(Stick s) {
        StickBody b = s.body;
        for (int j = 0; j < StickBody.N; j++) {
            int x = Math.round(b.x[j]), y = Math.round(b.y[j]);
            if (b.pinned[j]) {
                boolean ice = bend.holderIce(s.holder[j]);
                int[] pal = ice ? Bend.ICE : Bend.ROCK;
                put(x - 1, y, pal[3]); put(x + 1, y, pal[2]); put(x, y - 1, pal[4]); put(x, y + 1, pal[2]);
                put(x, y, ice ? Bend.ICE[5] : Bend.ROCK[5]);
                if ((x + y) % 2 == 0) { put(x - 1, y - 1, pal[4]); put(x + 1, y + 1, pal[1]); }
            } else if (b.slack[j] && (clock + j) % 4 < 2) {
                int k = StickBody.BONES[j % StickBody.BONES.length][1];
                float mx = (b.x[j] + b.x[k]) / 2 + (rnd.nextFloat() - 0.5f) * 3, my = (b.y[j] + b.y[k]) / 2 + (rnd.nextFloat() - 0.5f) * 3;
                line(b.x[j], b.y[j], mx, my, Bend.BOLT_CORE);
                put(Math.round(mx), Math.round(my), Bend.TIP_CORE);
            }
        }
    }

    /** The surface whose "up" is (ux, uy): fire rises away from it. (0, 0) counts as the floor. */
    static int edgeForUp(float ux, float uy) {
        if (ux < -0.5f) return RIGHT;
        if (ux > 0.5f) return LEFT;
        if (uy > 0.5f) return TOP;
        return BOTTOM;
    }

    /**
     * Which way to walk round the screen to reach side `e`: the shorter way,
     * unless that way crosses a side that's switched off.
     */
    int dirToEdge(Stick s, int e) {
        if (s.edge == e) return s.dir;
        float[] mid = edgeMid(e);
        int pref = perimDiff(perim(s.edge, s.body.feetX(), s.body.feetY()), perim(e, mid[0], mid[1])) >= 0 ? 1 : -1;
        for (int d : new int[]{pref, -pref}) {
            boolean ok = true;
            for (int k = (s.edge + d + 4) % 4; k != e; k = (k + d + 4) % 4) if (!edgeOn[k]) { ok = false; break; }
            if (ok) return d;
        }
        return pref;
    }

    float[] edgeMid(int e) {
        switch (e) {
            case BOTTOM: return new float[]{(minC + maxX) / 2, maxY};
            case TOP: return new float[]{(minC + maxX) / 2, minC};
            case RIGHT: return new float[]{maxX, (minC + maxY) / 2};
            default: return new float[]{minC, (minC + maxY) / 2};
        }
    }

    /** A leap back to his home side, aimed at the nearest point of it, when it's within reach. */
    void leapHome(Stick s) {
        int e = s.homeEdge;
        if (e < 0) return;
        float fx = s.body.feetX(), fy = s.body.feetY(), tx, ty;
        switch (e) {
            case BOTTOM: tx = clampF(fx + (rnd.nextFloat() - 0.5f) * 30, minC + 8, maxX - 8); ty = maxY; break;
            case TOP: tx = clampF(fx + (rnd.nextFloat() - 0.5f) * 30, minC + 8, maxX - 8); ty = minC; break;
            case RIGHT: tx = maxX; ty = clampF(fy + (rnd.nextFloat() - 0.5f) * 30, minC + 8, maxY - 8); break;
            default: tx = minC; ty = clampF(fy + (rnd.nextFloat() - 0.5f) * 30, minC + 8, maxY - 8);
        }
        if (Math.hypot(tx - fx, ty - fy) > LEAP_RANGE * 1.3f) return;
        startLeap(s, tx - D[e][0] * 6, ty - D[e][1] * 6, e, 1, 0);
        s.leapCd = 70 + rnd.nextInt(50);
    }

    /** Where to fall to from a side that's switched off: the opposite side if it's on, else any that is. */
    int fallbackEdge(int e) {
        int o = (e + 2) % 4;
        if (edgeOn[o]) return o;
        for (int k : new int[]{BOTTOM, TOP, LEFT, RIGHT}) if (edgeOn[k]) return k;
        return BOTTOM;
    }

    /** The side new stickmen start on: the floor if it's on. */
    int spawnEdge() { return edgeOn[BOTTOM] ? BOTTOM : fallbackEdge(BOTTOM); }

    /** A point `frac` of the way along side e (feet position). */
    float[] pointOnEdge(int e, float frac) {
        switch (e) {
            case BOTTOM: return new float[]{minC + (maxX - minC) * frac, maxY};
            case TOP: return new float[]{minC + (maxX - minC) * frac, minC};
            case RIGHT: return new float[]{maxX, minC + (maxY - minC) * frac};
            default: return new float[]{minC, minC + (maxY - minC) * frac};
        }
    }

    void setEdge(int e, boolean on) {
        if (edgeOn[e] == on) return;
        edgeOn[e] = on;
        boolean any = false;
        for (boolean b : edgeOn) any |= b;
        if (!any) edgeOn[BOTTOM] = true;                 // there's always somewhere to stand
        regenerateTerrain();                             // hills grow from the sides that are on
    }

    // ================= terrain =================
    void setTerrain(int mode, boolean tough) {
        terrainTough = tough;
        if (mode == terrainMode) return;
        terrainMode = mode;
        if (mode >= Level.FIRST) { newTerrain(); return; }
        regenerateTerrain();
    }

    /** A different landscape (same settings). */
    void newTerrain() {
        terrainSeed = rnd.nextInt(100000000);
        regenerateTerrain();
    }

    void replay(int seed) {
        if (seed < 0 || seed >= 100000000 || terrainMode < Level.FIRST) return;
        terrainSeed = seed;
        regenerateTerrain();
    }

    /** Lay the landscape down again for this size; anyone now inside a hill is lifted out on top. */
    void regenerateTerrain() {
        terrainW = gw;
        terrainH = gh;
        if (sand.cell == null || gw < 20) return;
        map = null;
        if (terrainMode >= Level.FIRST && gw >= 32 && gh >= 24) {
            sand.clearAll();
            fluid.clearAll();
            map = Level.ALL[terrainMode-Level.FIRST].generate(terrainSeed,gw,gh);
            java.util.Random texture = new java.util.Random(terrainSeed);
            for (int i=0;i<map.grid.length;i++) if (map.grid[i]!=0)
                sand.placeTerrain(i%gw,i/gw,map.grid[i],BOTTOM,texture.nextInt(4));
            for (Stick s : men) if (!s.dead) positionOnMap(s);
            return;
        }
        Terrain.generate(this, terrainMode >= Level.FIRST ? Terrain.NONE : terrainMode, terrainSeed);
        for (Stick s : men) {
            if (s.dead) continue;
            if (sand.solidAt(s.body.feetX(), s.body.feetY()) || sand.solidAt(s.waistX(), s.waistY()))
                spawnMan(s, s.body.feetX(), s.body.feetY(), s.edge);
        }
    }

    /** A floating island moved (dx, dy): whoever's standing on it goes with it. */
    void carry(int isleId, int dx, int dy) {
        for (Stick s : men) {
            if (s.dead || s.body.dragJoint >= 0) continue;
            StickBody b = s.body;
            boolean on = false;
            float ddx = D[s.edge][0], ddy = D[s.edge][1];
            for (int j = 0; j < StickBody.N && !on; j++)
                for (int k = 1; k <= 2 && !on; k++) {
                    int i = sand.idx(b.x[j] + ddx * k, b.y[j] + ddy * k);
                    on = i >= 0 && sand.cell[i] == Sand.TERRAIN && sand.isle[i] == isleId;
                }
            if (!on) continue;
            for (int j = 0; j < StickBody.N; j++) { b.x[j] += dx; b.y[j] += dy; b.px[j] += dx; b.py[j] += dy; }
        }
        for (Slime sl : slimes) {
            if (sl instanceof Armadillo) continue;
            int i = sl.grounded ? sand.idx(sl.x + D[sl.floor][0], sl.y + D[sl.floor][1]) : -1;
            if (i >= 0 && sand.cell[i] == Sand.TERRAIN && sand.isle[i] == isleId) { sl.x += dx; sl.y += dy; continue; }
            // in its way: shoved aside, and knocked off its feet
            int a = sand.idx(sl.x - dx, sl.y - dy), c = sand.idx(sl.cx() - dx, sl.cy() - dy);
            if ((a >= 0 && sand.cell[a] == Sand.TERRAIN && sand.isle[a] == isleId) || (c >= 0 && sand.cell[c] == Sand.TERRAIN && sand.isle[c] == isleId)) {
                sl.x += dx; sl.y += dy;
                sl.grounded = false;
                sl.hopWind = 0;
            }
        }
        for (Bat b : bats) {                                        // a bat in its way is nudged along
            int i = sand.idx(b.x - dx, b.y - dy);
            if (i >= 0 && sand.cell[i] == Sand.TERRAIN && sand.isle[i] == isleId) { b.x += dx; b.y += dy; }
        }
    }

    // ================= picking up terrain (mouse or finger) =================
    /** Pick up the terrain in the grab circle at (x, y). False if there's nothing there (or grabbing is off). */
    boolean grabTerrain(float x, float y) {
        if (grabSize <= 0) return false;
        if (sand.hand != null) sand.hand.release(sand);
        return sand.grab(x, y, grabSize) != null;
    }

    void moveTerrainGrab(float x, float y) { if (sand.hand != null) sand.hand.moveTo(x, y); }

    /** Let go: it's thrown with the pointer's speed. */
    void releaseTerrain() { if (sand.hand != null) sand.hand.release(sand); }

    boolean holdingTerrain() { return sand.hand != null && sand.hand.holding(); }

    /** Is there terrain under (x, y) for the mouse or a finger to pick up? */
    boolean terrainGrabbableAt(float x, float y) { return grabSize > 0 && sand.grabbable(x, y, 1); }

    /** A faint dotted circle: what you're holding, or (with a mouse) what you'd pick up. */
    private void drawGrabCircle() {
        float cx, cy;
        if (holdingTerrain()) { cx = sand.hand.hx; cy = sand.hand.hy; }
        else if (hoverOn && terrainGrabbableAt(hoverX, hoverY)) { cx = hoverX; cy = hoverY; }   // (where a click would take it)
        else return;
        float r = grabSize + 1.5f;                       // just outside what it holds
        int n = Math.max(12, Math.round(r * 6.3f));
        for (int k = 0; k < n; k += 2) {
            double a = k * 2 * Math.PI / n;
            blend(Math.round(cx + (float) Math.cos(a) * r), Math.round(cy + (float) Math.sin(a) * r), 0x90FFFFFF);
        }
    }

    /** From (fx, fy), up (away from edge e) until clear of terrain: where a stickman can stand. */
    float[] clearOfTerrain(float fx, float fy, int e) {
        int k = 0;
        while (k < 60 && (sand.solidAt(fx - D[e][0] * k, fy - D[e][1] * k) || sand.solidAt(fx - D[e][0] * (k + 8), fy - D[e][1] * (k + 8)))) k++;
        return new float[]{fx - D[e][0] * k, fy - D[e][1] * k};
    }

    /** Plain shurikens have 3 or 4 points; the exploding kind 3 to 5. */
    int starPointsFor(Stick s) {
        return s.ranged == Stick.RANGED_SHURIKEN ? 3 + rnd.nextInt(2) : 3 + rnd.nextInt(3);
    }

    void stick(Star st, float hx, float hy) {
        st.stuck = true;
        st.fuse = STAR_FUSE;
        float ox = st.x - hx, oy = st.y - hy, d = (float) Math.hypot(ox, oy);
        if (d > 2) { ox *= 2 / d; oy *= 2 / d; }   // lodge it in the body, not floating off to the side
        st.offX = ox; st.offY = oy;
    }

    void shatter(Star st) {
        for (int k = 0; k < st.points; k++) {
            double a = st.rot + Math.PI * 2 * k / st.points;
            Shard sh = new Shard();
            sh.x = st.x; sh.y = st.y;
            sh.vx = (float) Math.cos(a) * SHARD_SPEED;
            sh.vy = (float) Math.sin(a) * SHARD_SPEED;
            sh.life = SHARD_LIFE;
            sh.team = st.team;
            sh.skipBat = st.hostBat;
            sh.skipSlime = st.hostSlime;
            sh.skipMan = st.hostMan;
            shards.add(sh);
        }
        Particle p = new Particle();
        p.x = st.x; p.y = st.y; p.color = 0xFFF4F8FB; p.life = 4;
        parts.add(p);
    }

    void tickShards() {
        for (int i = shards.size() - 1; i >= 0; i--) {
            Shard sh = shards.get(i);
            src = sh.owner;
            sh.x += sh.vx; sh.y += sh.vy;
            if (rnd.nextInt(3) != 0) {         // a little fire streaming off each dart
                Particle p = new Particle();
                p.x = sh.x - sh.vx * (0.4f + rnd.nextFloat() * 0.4f); p.y = sh.y - sh.vy * (0.4f + rnd.nextFloat() * 0.4f);
                p.vx = -sh.vx * 0.08f + (rnd.nextFloat() - 0.5f) * 0.3f; p.vy = -sh.vy * 0.08f + (rnd.nextFloat() - 0.5f) * 0.3f;
                p.color = Bend.FIRE_PAL[1 + rnd.nextInt(3)];
                p.life = 3 + rnd.nextInt(4);
                parts.add(p);
            }
            boolean hit = false;
            for (Bat b : bats) {
                if (b == sh.skipBat || b.hp <= 0) continue;
                if (Math.hypot(sh.x - b.x, sh.y - b.y) < 3.5f) { b.damage(DMG_SHARD); hit = true; break; }
            }
            if (!hit) for (Slime sl : slimes) {
                if (sl == sh.skipSlime) continue;
                if (Math.hypot(sh.x - sl.cx(), sh.y - sl.cy()) < 3.5f) {
                    sl.hit(DMG_SHARD, sh.vx / SHARD_SPEED, sh.vy / SHARD_SPEED);
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                Stick o = manHitAt(sh.x, sh.y, sh.team, 2f, sh.skipMan);
                if (o != null) { hurtMan(o, sh.vx * 0.1f, sh.vy * 0.1f, DMG_SHARD, false, true); hit = true; }
            }
            if (hit || --sh.life <= 0 || sh.x < 0 || sh.x > gw - 1 || sh.y < 0 || sh.y > gh - 1) shards.remove(i);
        }
    }

    void tickParticles() {
        for (int i = parts.size() - 1; i >= 0; i--) {
            Particle p = parts.get(i);
            if (--p.life <= 0) { parts.remove(i); continue; }
            p.vx += p.gx; p.vy += p.gy;
            p.vx *= 0.99f; p.vy *= 0.99f;
            p.x += p.vx; p.y += p.vy;
            if (p.x < 0) { p.x = 0; p.vx = -p.vx * 0.4f; p.vy *= 0.7f; }
            if (p.x > gw - 1) { p.x = gw - 1; p.vx = -p.vx * 0.4f; p.vy *= 0.7f; }
            if (p.y < 0) { p.y = 0; p.vy = -p.vy * 0.4f; p.vx *= 0.7f; }
            if (p.y > gh - 1) { p.y = gh - 1; p.vy = -p.vy * 0.4f; p.vx *= 0.7f; }
        }
    }

    // ================= staff healing =================
    /** Most-hurt living teammate (himself included) within reach of the staff, or null. */
    Stick pickHealTarget(Stick s) {
        Stick best = null;
        float worst = 1;
        for (Stick o : men) {
            if (o.dead || o.team != s.team) continue;
            if (o != s && Math.hypot(o.waistX() - s.waistX(), o.waistY() - s.waistY()) > HEAL_RANGE) continue;
            float ratio = o.hp / Stick.MAX_HP;
            if (o.hp <= Stick.MAX_HP - 1 && ratio < worst) { worst = ratio; best = o; }
        }
        return best;
    }

    void castHeal(Stick s) {
        Stick t = s.healTarget;
        if (t == null || t.dead) return;
        if (t == s) { heal(s, HEAL_AMOUNT * s.mHeal); return; }
        heal(s, HEAL_SELF * s.mHeal);                  // every cast mends the caster a little too
        HealOrb o = new HealOrb();
        StickBody b = s.body;
        float dx = D[s.edge][0], dy = D[s.edge][1];
        o.x = b.x[StickBody.HAND_R] - dx * STAFF_LEN;
        o.y = b.y[StickBody.HAND_R] - dy * STAFF_LEN;
        o.target = t;
        o.amount = HEAL_AMOUNT * s.mHeal;
        o.life = 120;
        orbs.add(o);
    }

    void heal(Stick t, float amount) {
        if (t.dead) return;
        t.hp = Math.min(Stick.MAX_HP, t.hp + amount);
        t.barTimer = Stick.BAR_TICKS;
        t.healFlash = 12;
        float upX = t.attached ? -D[t.edge][0] : 0, upY = t.attached ? -D[t.edge][1] : -1;
        for (int k = 0; k < 6; k++) {
            Particle p = new Particle();
            p.x = t.waistX() + (rnd.nextFloat() - 0.5f) * 8;
            p.y = t.waistY() + (rnd.nextFloat() - 0.5f) * 8;
            p.vx = upX * (0.4f + rnd.nextFloat() * 0.4f);
            p.vy = upY * (0.4f + rnd.nextFloat() * 0.4f);
            p.color = k % 3 == 0 ? HEAL_CORE : HEAL_GREEN;
            p.life = 20 + rnd.nextInt(15);
            parts.add(p);
        }
    }

    /** Healing orbs home in on their teammate. */
    void tickOrbs() {
        for (int i = orbs.size() - 1; i >= 0; i--) {
            HealOrb o = orbs.get(i);
            if (o.target.dead || --o.life <= 0) { orbs.remove(i); continue; }
            float rx = o.target.waistX() - o.x, ry = o.target.waistY() - o.y;
            float d = (float) Math.hypot(rx, ry);
            if (d < 3) { heal(o.target, o.amount); orbs.remove(i); continue; }
            float sp = Math.min(3.2f, d);
            o.x += rx / d * sp; o.y += ry / d * sp;
            if (o.life % 2 == 0) {
                Particle p = new Particle();
                p.x = o.x; p.y = o.y;
                p.vx = (rnd.nextFloat() - 0.5f) * 0.4f; p.vy = (rnd.nextFloat() - 0.5f) * 0.4f;
                p.color = HEAL_GREEN;
                p.life = 10;
                parts.add(p);
            }
        }
    }

    void drawOrbs() {
        for (HealOrb o : orbs) {
            int x = Math.round(o.x), y = Math.round(o.y);
            put(x, y, HEAL_CORE);
            put(x + 1, y, HEAL_GREEN); put(x - 1, y, HEAL_GREEN);
            put(x, y + 1, HEAL_GREEN); put(x, y - 1, HEAL_GREEN);
        }
    }

    /** Wooden staff with a green gem at its head. */
    void drawStaff(Stick s, float hx, float hy) {
        float bx, by;
        if (s.castTick >= 0) {
            bx = s.attached ? -D[s.edge][0] : 0; by = s.attached ? -D[s.edge][1] : -1;
        } else if (s.swingTick >= 0) {
            bx = (float) Math.cos(s.swingAngle); by = (float) Math.sin(s.swingAngle);
        } else {
            // carried upright beside him, leaning a little forward
            float upX = s.attached ? -D[s.edge][0] : 0, upY = s.attached ? -D[s.edge][1] : -1;
            float fx = s.attached ? T[s.edge][0] * s.dir : 0, fy = s.attached ? T[s.edge][1] * s.dir : 0;
            bx = upX + fx * 0.25f; by = upY + fy * 0.25f;
            float l = (float) Math.hypot(bx, by);
            bx /= l; by /= l;
        }
        // a little of the shaft below the hand, the rest above
        line(hx - bx * 3, hy - by * 3, hx + bx * (STAFF_LEN - 1), hy + by * (STAFF_LEN - 1), WOOD_DARK);
        put(Math.round(hx + bx * 3), Math.round(hy + by * 3), WOOD);
        int gx = Math.round(hx + bx * STAFF_LEN), gy = Math.round(hy + by * STAFF_LEN);
        boolean glow = s.castTick >= 0 && (clock / 2) % 2 == 0;
        put(gx, gy, glow ? HEAL_CORE : STAFF_GEM);
        put(Math.round(gx - by), Math.round(gy + bx), STAFF_GEM);
        put(Math.round(gx + by), Math.round(gy - bx), STAFF_GEM);
        put(Math.round(gx + bx), Math.round(gy + by), glow ? HEAL_GREEN : 0xFF3FB878);
    }

    // ================= machine gun =================
    void fireBullet(Stick s, float hx, float hy, float dx, float dy) {
        float a = s.aimAngle + (rnd.nextFloat() - 0.5f) * GUN_SCATTER;
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
        float bx = hx + (float) Math.cos(s.aimAngle) * 4, by = hy + (float) Math.sin(s.aimAngle) * 4;
        Bullet b = new Bullet();
        b.x = b.px = bx; b.y = b.py = by;
        b.vx = ca * BULLET_SPEED * s.mProjSpeed * (0.92f + rnd.nextFloat() * 0.16f);
        b.vy = sa * BULLET_SPEED * s.mProjSpeed * (0.92f + rnd.nextFloat() * 0.16f);
        b.life = BULLET_LIFE;
        b.team = s.team;
        bullets.add(b);
        s.muzzle = 2;
        // a brass casing flicked out of the side, falling toward his surface
        Particle c = new Particle();
        float px = -(float) Math.sin(s.aimAngle), py = (float) Math.cos(s.aimAngle);
        if (px * -dx + py * -dy < 0) { px = -px; py = -py; }   // eject "upward"
        c.x = hx; c.y = hy;
        c.vx = px * (0.8f + rnd.nextFloat() * 0.6f) - (float) Math.cos(s.aimAngle) * 0.4f;
        c.vy = py * (0.8f + rnd.nextFloat() * 0.6f) - (float) Math.sin(s.aimAngle) * 0.4f;
        c.gx = dx * 0.12f; c.gy = dy * 0.12f;
        c.color = BRASS;
        c.life = 30 + rnd.nextInt(15);
        parts.add(c);
    }

    void tickBullets() {
        for (int i = bullets.size() - 1; i >= 0; i--) {
            Bullet b = bullets.get(i);
            src = b.owner;
            b.px = b.x; b.py = b.y;
            boolean hit = false;
            // two half-steps so fast rounds can't skip through a bat or a thin stickman
            for (int step = 0; step < 2 && !hit; step++) {
                b.x += b.vx * 0.5f; b.y += b.vy * 0.5f;
                if (bend.blocks(b.x, b.y, b.team, 0.5f)) { hit = true; break; }
                for (Bat bat : bats) {
                    if (bat.hp > 0 && Math.hypot(b.x - bat.x, b.y - bat.y) < 3.5f) { bat.damage(DMG_BULLET); hit = true; break; }
                }
                if (!hit) for (Slime sl : slimes) {
                    if (Math.hypot(b.x - sl.cx(), b.y - sl.cy()) < 3.5f) { if (sl.shielded()) { sl.deflect(this, b.x, b.y); hit = true; break; } int d = scaleDmg(DMG_BULLET); sl.hp -= d; sl.lastBy = src; if (src != null) src.dmgDealt += d; sl.flash = 2; hit = true; break; }
                }
                if (!hit) {
                    Stick o = manHitAt(b.x, b.y, b.team, 2f, null);
                    if (o != null) { hurtMan(o, b.vx * 0.05f, b.vy * 0.05f, DMG_BULLET, false, true); hit = true; }
                }
            }
            if (hit) { puff2(b.x, b.y, TRACER_MID); bullets.remove(i); continue; }
            if (b.x < 0 || b.x > gw - 1 || b.y < 0 || b.y > gh - 1 || --b.life <= 0) {
                if (b.life > 0) puff2(Math.max(0, Math.min(gw - 1, b.x)), Math.max(0, Math.min(gh - 1, b.y)), TRACER_HEAD);
                bullets.remove(i);
            }
        }
    }

    /** Two quick sparks where a round lands. */
    void puff2(float x, float y, int color) {
        for (int k = 0; k < 2; k++) {
            Particle p = new Particle();
            p.x = x; p.y = y;
            p.vx = (rnd.nextFloat() - 0.5f) * 2; p.vy = (rnd.nextFloat() - 0.5f) * 2;
            p.color = color;
            p.life = 4 + rnd.nextInt(4);
            parts.add(p);
        }
    }

    /** Tracer: an orange tail fading out behind a yellow body and a white-hot tip. */
    void drawBullets() {
        for (Bullet b : bullets) {
            float l = (float) Math.hypot(b.vx, b.vy);
            float ux = b.vx / l, uy = b.vy / l;
            beam(b.x - ux * 3, b.y - uy * 3, b.x - ux * 10, b.y - uy * 10, TRACER_TAIL, 255);
            line(b.x - ux, b.y - uy, b.x - ux * 3, b.y - uy * 3, TRACER_MID);
            put(Math.round(b.x), Math.round(b.y), TRACER_HEAD);
        }
    }

    void drawGun(Stick s, float hx, float hy) {
        float ax = (float) Math.cos(s.aimAngle), ay = (float) Math.sin(s.aimAngle);
        float downX = s.attached ? D[s.edge][0] : 0, downY = s.attached ? D[s.edge][1] : 1;
        // stock behind the hand, barrel ahead, a grip and a magazine hanging "down"
        line(hx - ax * 2, hy - ay * 2, hx + ax * 4, hy + ay * 4, GUNMETAL);
        put(Math.round(hx + ax * 2), Math.round(hy + ay * 2), GUNMETAL_HI);
        put(Math.round(hx + downX), Math.round(hy + downY), GUNMETAL);
        put(Math.round(hx + ax * 1.5f + downX), Math.round(hy + ay * 1.5f + downY), GUNMETAL_HI);
        if (s.muzzle > 0) {
            int mx = Math.round(hx + ax * 5.5f), my = Math.round(hy + ay * 5.5f);
            put(mx, my, TRACER_HEAD);
            put(Math.round(mx + ax), Math.round(my + ay), TRACER_MID);
            put(Math.round(mx - ay), Math.round(my + ax), TRACER_MID);
            put(Math.round(mx + ay), Math.round(my - ax), TRACER_MID);
        }
    }

    // ================= blue flames =================
    /**
     * TowerDefense WizardArt.pour: one puff along the aim with a triangular
     * spread, its speed jittered, 8% of them long-lived embers, spread over
     * the tick so the jet is continuous.
     */
    void pour(Stick s, float hx, float hy, float dx, float dy, boolean orange) {
        float spread = (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat() - 1.5f) * 0.36f;
        float a = s.aimAngle + spread;
        float speed = FLAME_SPEED * s.mProjSpeed * (0.75f + rnd.nextFloat() * 0.45f);   // faster flames reach further
        Puff p = new Puff();
        p.ember = rnd.nextFloat() < 0.08f;
        float head = rnd.nextFloat();
        p.vx = (float) Math.cos(a) * speed;
        p.vy = (float) Math.sin(a) * speed;
        p.x = hx + (float) Math.cos(s.aimAngle) * 1.5f + p.vx * head;
        p.y = hy + (float) Math.sin(s.aimAngle) * 1.5f + p.vy * head;
        p.age = head;
        p.life = (FLAME_RANGE / FLAME_SPEED) * (1.15f + rnd.nextFloat() * 0.45f) * (p.ember ? 1.4f : 1);
        p.size = 0.2f + rnd.nextFloat() * 0.16f;
        p.upX = -dx; p.upY = -dy;
        p.team = s.team;
        p.orange = orange;
        puffs.add(p);
    }

    /** A flame puff's radius as it spreads, in game pixels (wizard-art.ts fireRadius). */
    static int puffRadius(Puff p) {
        return Math.max(0, Math.round((p.size + (p.age / p.life) * 0.6f) * FLAME_CELL * 0.36f));
    }

    void tickPuffs() {
        for (int i = puffs.size() - 1; i >= 0; i--) {
            Puff p = puffs.get(i);
            src = p.owner;
            p.age += 1;
            boolean fiery = p.orange || !p.jet;                 // fire and the blue flames (not jet exhaust)
            if (p.age >= p.life) {
                // a burnt-out puff breaks up into flame pixels that rise and die on their own
                if (fiery && fluid.count() < 1500) fluid.flames(p.x, p.y, 1 + rnd.nextInt(2), p.vx * 0.5f, p.vy * 0.5f, 0.35f,
                        edgeForUp(p.upX, p.upY), !p.orange);
                puffs.remove(i);
                continue;
            }
            if (fiery && p.age > p.life * 0.6f && rnd.nextInt(7) == 0 && fluid.count() < 1500)
                fluid.flames(p.x, p.y, 1, p.vx * 0.4f, p.vy * 0.4f, 0.3f, edgeForUp(p.upX, p.upY), !p.orange);
            p.x += p.vx; p.y += p.vy;
            // fire slows and billows as it spreads, and rises away from the surface
            float drag = p.ember ? 0.990f : 0.984f;
            p.vx *= drag; p.vy *= drag;
            if (!p.ember) { p.vx += p.upX * 0.01f; p.vy += p.upY * 0.01f; }
            if (bend.blocks(p.x, p.y, p.team, 0.02f)) {
                p.x -= p.vx; p.y -= p.vy; p.vx *= -0.2f; p.vy *= -0.2f;
                if (fiery && rnd.nextInt(3) == 0) fluid.flames(p.x, p.y, 1, 0, 0, 0.5f, edgeForUp(p.upX, p.upY), !p.orange);   // splashing off a wall
            }
            if (p.x < 0 || p.x > gw - 1) { p.x = Math.max(0, Math.min(gw - 1, p.x)); p.vx = 0; }
            if (p.y < 0 || p.y > gh - 1) { p.y = Math.max(0, Math.min(gh - 1, p.y)); p.vy = 0; }

            float k = p.age / p.life;
            if (p.ember || p.jet || k >= 0.62f) continue;          // only the hot part of the jet burns
            if (p.orange && fluid.occN > 0 && ((i + clock) & 1) == 0 && fluid.heat(p.x, p.y, 1, false))
                fluid.steam(p.x, p.y, 1, edgeForUp(p.upX, p.upY));
            float r = puffRadius(p) + 1.5f;
            for (Bat b : bats) {
                if (b.burnCd <= 0 && Math.hypot(b.x - p.x, b.y - p.y) < r + 2) { b.damage(FLAME_DMG); b.burnCd = FLAME_BURN_CD; }
            }
            for (Slime sl : slimes) {
                if (sl.burnCd <= 0 && !sl.shielded() && Math.hypot(sl.cx() - p.x, sl.cy() - p.y) < r + 2) {
                    int d = scaleDmg(FLAME_DMG);
                    sl.hp -= d; sl.lastBy = src; if (src != null) src.dmgDealt += d; sl.flash = 3; sl.burnCd = FLAME_BURN_CD;
                }
            }
            Stick o = manHitAt(p.x, p.y, p.team, r, null);
            if (o != null && o.burnCd <= 0) {
                o.burnCd = FLAME_BURN_CD;
                hurtMan(o, 0, 0, FLAME_DMG, false, true);
            }
        }
        if (puffs.size() > 900) puffs.subList(0, puffs.size() - 900).clear();
    }

    /** Cut-cornered square of radius r (puff-art.ts puffPixels). */
    void puffSquare(int cx, int cy, int r, int c, boolean blendIt) {
        for (int y = -r; y <= r; y++)
            for (int x = -r; x <= r; x++) {
                if (r > 0 && Math.abs(x) == r && Math.abs(y) == r) continue;
                if (blendIt) blend(cx + x, cy + y, c); else put(cx + x, cy + y, c);
            }
    }

    static int tone(float k) { return k < 0.08f ? 4 : k < 0.22f ? 3 : k < 0.4f ? 2 : k < 0.62f ? 1 : 0; }

    final ArrayList<Puff> livePuffs = new ArrayList<>();

    /**
     * WizardArt.drawFire in blue: smoke behind, then one dark outline round
     * the whole jet, then each puff from coolest to hottest so the white-hot
     * core shows through (each with a hotter lick at its upper left), and
     * embers as single bright pixels.
     */
    void drawFlames() {
        if (puffs.isEmpty()) return;
        for (Puff p : puffs) {
            float k = p.age / p.life;
            if (k < 0.62f || p.ember) continue;
            int r = Math.max(1, Math.round((p.size + k * 0.5f) * FLAME_CELL * 0.5f));
            int ax = Math.round(p.x), ay = Math.round(p.y);
            int a = (1 - k) < 0.2f ? 90 : 150;
            int[] smoke = p.jet ? Bend.JET_SMOKE : p.orange ? Bend.FIRE_SMOKE : BLUE_SMOKE;
            puffSquare(ax, ay, r, withAlpha(smoke[1], a), true);
            for (int i = 0; i < Math.max(1, r - 1); i++) blend(ax - r + 1 + i, ay - r + 1, withAlpha(smoke[3], a));
        }
        livePuffs.clear();
        for (Puff p : puffs) if (!p.ember && p.age / p.life < 0.85f) livePuffs.add(p);
        livePuffs.sort((p, q) -> Float.compare(q.age / q.life, p.age / p.life));
        for (Puff p : livePuffs) puffSquare(Math.round(p.x), Math.round(p.y), puffRadius(p) + 1,
                p.jet ? Bend.JET_OUT : p.orange ? Bend.FIRE_OUT : FLAME_OUTLINE, false);
        for (Puff p : livePuffs) {
            int[] pal = p.jet ? Bend.JET : p.orange ? Bend.FIRE_PAL : BLUE_FLAME;
            int t = tone(p.age / p.life), r = puffRadius(p);
            int x = Math.round(p.x), y = Math.round(p.y);
            puffSquare(x, y, r, pal[t], false);
            if (r > 0 && t < 4) {
                int lick = pal[t + 1];
                for (int i = 0; i < r; i++) { put(x - r + 1 + i, y - r + 1, lick); put(x - r + 1, y - r + 1 + i, lick); }
            }
        }
        for (Puff p : puffs) {
            if (!p.ember) continue;
            float k = p.age / p.life;
            int[] pal = p.jet ? Bend.JET : p.orange ? Bend.FIRE_PAL : BLUE_FLAME;
            put(Math.round(p.x), Math.round(p.y), k < 0.4f ? pal[4] : k < 0.75f ? pal[3] : pal[2]);
        }
    }

    // ================= spawning =================
    void spawnSlime() {
        if (slimeSprite == null || gw < 40 || men.isEmpty()) return;
        // on the surface one of the stickmen is on
        ArrayList<Stick> live = new ArrayList<>();
        for (Stick s : men) if (!s.dead) live.add(s);
        if (live.isEmpty()) return;
        Stick host = live.get(rnd.nextInt(live.size()));
        Slime sl = new Slime();
        sl.w = this;
        sl.floor = host.edge;
        float len = (sl.floor == BOTTOM || sl.floor == TOP) ? (maxX - minC) : (maxY - minC);
        for (int tries = 0; tries < 10; tries++) {
            sl.placeOnFloor(this, 8 + rnd.nextFloat() * Math.max(1, len - 16));
            boolean clear = true;
            for (Stick s : live) {
                if (Math.hypot(s.body.feetX() - sl.x, s.body.feetY() - sl.y) < 30) clear = false;
            }
            if (clear) break;
        }
        sl.liftOut(this);                                  // stand on any terrain there
        sl.grounded = true;
        sl.pause = 60;
        sl.facing = rnd.nextBoolean() ? 1 : -1;
        slimes.add(sl);
    }

    int armadilloCount() {
        int n = 0;
        for (Slime sl : slimes) if (sl instanceof Armadillo) n++;
        return n;
    }

    void spawnArmadillo() {
        if (gw < 40 || men.isEmpty()) return;
        Armadillo a = new Armadillo();
        a.w = this;
        a.hp = a.maxHp = Armadillo.HP;
        float L = a.pathLen(this);
        Stick far = men.get(rnd.nextInt(men.size()));
        for (int tries = 0; tries < 12; tries++) {
            a.p = rnd.nextFloat() * L;
            a.place(this);
            if (!edgeOn[a.floor]) continue;
            if (far.dead || Math.hypot(far.body.feetX() - a.x, far.body.feetY() - a.y) > 40) break;
        }
        // every try near him or on a side that's off: the first spot on a side that's on will do
        for (int k = 0; k < 64 && !edgeOn[a.floor]; k++) {
            a.p = k * L / 64;
            a.place(this);
        }
        a.rest(this, true);
        a.dir = rnd.nextBoolean() ? 1 : -1;
        a.facing = a.dir;
        slimes.add(a);
    }

    void spawnBat() {
        if (gw < 40) return;
        Bat b = new Bat();
        b.w = this;
        b.x = 10 + rnd.nextFloat() * (gw - 20);
        b.y = 10 + rnd.nextFloat() * (gh * 0.5f);
        for (int k = 0; k < 10 && sand.terrainAt(b.x, b.y); k++) {
            b.x = 10 + rnd.nextFloat() * (gw - 20);
            b.y = 10 + rnd.nextFloat() * (gh * 0.5f);
        }
        b.pickTarget(this);
        b.spawnT = 0;
        bats.add(b);
    }

    void burstSprite(int[] spr, int size, int facing, float ax, float ay, int floor,
                             float cx, float cy, float gx, float gy, boolean centered) {
        float tx = T[floor][0], ty = T[floor][1], ddx = D[floor][0], ddy = D[floor][1];
        for (int sy = 0; sy < size; sy++) {
            for (int sx = 0; sx < size; sx++) {
                int c = spr[sy * size + (facing < 0 ? size - 1 - sx : sx)];
                if ((c >>> 24) < 128) continue;
                Particle p = new Particle();
                float lx = sx - (size - 1) / 2f;
                float ly = centered ? sy - (size - 1) / 2f : sy - size + 1;
                p.x = ax + tx * lx + ddx * ly;
                p.y = ay + ty * lx + ddy * ly;
                float ox = p.x - cx, oy = p.y - cy;
                p.vx = ox * 0.3f + (rnd.nextFloat() - 0.5f) * 1.2f - gx * 12;
                p.vy = oy * 0.3f + (rnd.nextFloat() - 0.5f) * 1.2f - gy * 12;
                p.gx = gx; p.gy = gy;
                p.color = c | 0xFF000000;
                p.life = 45 + rnd.nextInt(40);
                parts.add(p);
            }
        }
    }

    void burstSlime(Slime s) {
        burstSprite(slimeSprite, 8, s.facing, s.x, s.y, s.floor, s.cx(), s.cy(),
                D[s.floor][0] * 0.15f, D[s.floor][1] * 0.15f, false);
    }

    void burstBat(Bat b) {
        Stick near = nearestMan(b.x, b.y);
        int e = near != null ? near.edge : BOTTOM;
        burstSprite(Bat.frame(b.flap), Bat.W, 1, b.x, b.y, BOTTOM, b.x, b.y,
                D[e][0] * 0.15f, D[e][1] * 0.15f, true);
    }

    // ================= input =================
    void grab(Stick s, float x, float y) {
        if (s.dead) return;
        if (s.anyStun()) {                    // your finger breaks him out of the ice and shakes off the shock
            for (int j = 0; j < StickBody.N; j++) if (s.body.pinned[j]) bend.stunBurst(s.body.x[j], s.body.y[j], s.holder[j]);
            s.clearStuns();
        }
        s.homeBeforeGrab = s.homeEdge;
        s.homeEdge = -1;
        s.body.grab(x, y);
        s.attached = false;
        bend.cancel(s);
        s.hoverT = 0;
        s.leaping = false;
        s.rollT = 0;
        s.body.damping = StickBody.DAMPING;
        s.swingTick = s.rangedTick = -1;
    }

    void moveGrab(Stick s, float x, float y) { s.body.dragX = x; s.body.dragY = y; }

    /**
     * Let go. Released gently next to an edge, he's been "put" there and grabs on
     * (and if that's the top, he stays up there). Otherwise he's been thrown and
     * falls with the phone's real gravity until he lands.
     */
    void release(Stick s) {
        StickBody man = s.body;
        int j = man.dragJoint;
        float speed = j >= 0 ? (float) Math.hypot(man.x[j] - man.px[j], man.y[j] - man.py[j]) : 0;
        man.dragJoint = -1;
        if (s.dead) return;
        man.clampSpeed(10);
        int[] near = new int[4];
        for (int i = 0; i < StickBody.N; i++) {
            if (man.y[i] > maxY - 1.5f) near[BOTTOM]++;
            if (man.x[i] > maxX - 1.5f) near[RIGHT]++;
            if (man.y[i] < minC + 1.5f) near[TOP]++;
            if (man.x[i] < minC + 1.5f) near[LEFT]++;
        }
        int best = -1;
        for (int e = 0; e < 4; e++) if (near[e] > 0 && (best < 0 || near[e] > near[best])) best = e;
        if (best >= 0 && speed < 3 && edgeOn[best]) {
            s.edge = best;
            s.attached = true;
            s.thrown = false;
            s.homeEdge = stayPut ? best : -1;
            man.airborne = 0;
        } else {
            s.thrown = true;
        }
    }

    /** A quick tap (grab + release in place): hop and turn around, staying on this surface. */
    void tap(Stick s) {
        if (s.dead) return;
        s.thrown = false;
        s.homeEdge = s.homeBeforeGrab;
        s.dir = -s.dir;
        s.turnTimer = 50 * (6 + rnd.nextInt(12));
        s.body.impulse(-D[s.edge][0] * 2.2f, -D[s.edge][1] * 2.2f);
    }

    // ================= render =================
    int[] buf;

    /**
     * Draw the world `alpha` (0..1) of the way from the last tick to the
     * current one. When time runs slow, ticks are further apart than frames;
     * drawing everything that moves at its in-between position keeps motion
     * smooth instead of stepping. (Grid sand, water and fire stay on their cells.)
     */
    void render(int[] out, float alpha) {
        if (alpha >= 0.999f) { render(out); return; }
        float k = alpha - 1;                              // how far back from "now" (negative)
        // stickmen: Verlet's previous positions are where they were last tick
        int need = men.size() * StickBody.N * 2;
        if (saveBody.length < need) saveBody = new float[need];
        int n = 0;
        for (Stick s : men) {
            StickBody b = s.body;
            for (int i = 0; i < StickBody.N; i++) {
                saveBody[n++] = b.x[i]; saveBody[n++] = b.y[i];
                if (b.pinned[i] || i == b.dragJoint) continue;
                b.x[i] += (b.x[i] - b.px[i]) * k;
                b.y[i] += (b.y[i] - b.py[i]) * k;
            }
        }
        shiftMovers(k);
        render(out);
        shiftMovers(-k);
        n = 0;
        for (Stick s : men) {
            StickBody b = s.body;
            for (int i = 0; i < StickBody.N; i++) { b.x[i] = saveBody[n++]; b.y[i] = saveBody[n++]; }
        }
    }

    private float[] saveBody = new float[0];

    /** Move everything with a velocity by k ticks of it (and back again with -k). */
    private void shiftMovers(float k) {
        for (Arrow a : arrows) if (!a.stuck) { a.x += a.vx * k; a.y += a.vy * k; }
        for (Star st : stars) if (!st.stuck) { st.x += st.vx * k; st.y += st.vy * k; }
        for (Shard sh : shards) { sh.x += sh.vx * k; sh.y += sh.vy * k; }
        for (Bullet b : bullets) { b.x += b.vx * k; b.y += b.vy * k; b.px += b.vx * k; b.py += b.vy * k; }
        for (Puff p : puffs) { p.x += p.vx * k; p.y += p.vy * k; }
        for (Particle p : parts) { p.x += p.vx * k; p.y += p.vy * k; }
        for (Bat b : bats) { b.x += b.vx * k; b.y += b.vy * k; }
        for (Slime sl : slimes) {
            if (sl instanceof Armadillo) ((Armadillo) sl).shift(k);
            else if (!sl.grounded) { sl.x += sl.vx * k; sl.y += sl.vy * k; }
        }
        bend.shiftMovers(k);
        for (Sand.Grain g : sand.free) { g.x += g.vx * k; g.y += g.vy * k; }
        for (Fluid.Drop d : fluid.drops) { d.x += d.vx * k; d.y += d.vy * k; }
    }

    void render(int[] out) {
        buf = out;
        java.util.Arrays.fill(out, 0, gw * gh, 0);

        for (Stick s : men) drawRays(s);

        for (Particle p : parts) {
            int a = p.life < 15 ? 255 * p.life / 15 : 255;
            put(Math.round(p.x), Math.round(p.y), (a << 24) | (p.color & 0xFFFFFF));
        }
        for (Arrow a : arrows) {
            float l = (float) Math.hypot(a.vx, a.vy);
            float ux = l > 0.01f ? a.vx / l : 1, uy = l > 0.01f ? a.vy / l : 0;
            int alpha = a.stuck && a.life < 20 ? 255 * a.life / 20 : 255;
            int fade = alpha << 24;
            line(a.x - ux * 4, a.y - uy * 4, a.x - ux, a.y - uy, fade | (WOOD & 0xFFFFFF));
            put(Math.round(a.x), Math.round(a.y), fade | (STEEL & 0xFFFFFF));
            put(Math.round(a.x - ux * 5), Math.round(a.y - uy * 5), fade | 0xFFFFFF);
        }
        sand.render();
        if (map != null) map.render(this);
        fluid.render();
        drawGrabCircle();
        for (Slime s : slimes) s.render(this);
        for (Bat b : bats) b.render(this);

        for (Stick s : men) {
            boolean burning = s.unarmed();
            for (int i = 1; i < s.trailN; i++) {
                int alpha = 40 + 160 * i / s.trailN;
                int c = burning ? Bend.FIRE_PAL[1 + Math.min(3, 3 * i / s.trailN + ((clock + i) & 1))] : WOOD_HI;
                line(s.trailX[i - 1], s.trailY[i - 1], s.trailX[i], s.trailY[i], (alpha << 24) | (c & 0xFFFFFF));
            }
        }
        for (Stick s : men) if (!s.dead) drawGhosts(s);
        for (float[] z : zzz) {                                 // little z's drifting up off a sleeper
            int a = z[4] < 50 ? 220 : Math.round(220 * (70 - z[4]) / 20f);
            int c = withAlpha(0xFFD8D8FF, a);
            int x = Math.round(z[0]), y = Math.round(z[1]);
            int[][] glyph = {{0, 0}, {1, 0}, {2, 0}, {1, 1}, {0, 2}, {1, 2}, {2, 2}};
            for (int[] g : glyph) blend(x + g[0] - 1, y + g[1] - 1, c);
        }
        for (Stick s : men) {
            if (s.dead) drawPieces(s);
            else drawMan(s);
        }
        bend.render();
        drawFlames();
        drawBullets();
        drawOrbs();
        for (Star st : stars) {
            if (!st.explodes) {
                int a = st.life >= STAR_FADE ? 255 : Math.max(0, 255 * st.life / STAR_FADE);
                drawStar(st.x, st.y, st.points, st.radius, st.rot, false, a);
                continue;
            }
            boolean flash = st.stuck && (st.fuse < 4 || (st.fuse < 25 && (st.fuse / 3) % 2 == 0));
            drawStar(st.x, st.y, st.points, st.radius, st.rot, flash, 255);
        }
        for (Shard sh : shards) {      // white-hot dart, glowing orange behind
            put(Math.round(sh.x), Math.round(sh.y), Bend.FIRE_PAL[4]);
            put(Math.round(sh.x - sh.vx * 0.3f), Math.round(sh.y - sh.vy * 0.3f), Bend.FIRE_PAL[2]);
        }
        if (map != null) {
            drawNumber((int)terrainSeed,1,gh-3,1,0,0,1,0xff101020);
            drawNumber((int)terrainSeed,0,gh-4,1,0,0,1,0xffffffff);
        }
        round.render();                                  // the scoreboard, "GAME!", the results
    }

    void put(int x, int y, int c) {
        if (x < 0 || y < 0 || x >= gw || y >= gh) return;
        buf[y * gw + x] = c;
    }

    /** Alpha-composite c over what's already in the buffer (for light). */
    void blend(int x, int y, int c) {
        if (x < 0 || y < 0 || x >= gw || y >= gh) return;
        int sa = c >>> 24;
        if (sa == 0) return;
        int i = y * gw + x, d = buf[i], da = d >>> 24;
        if (da == 0) { buf[i] = c; return; }
        int oa = sa + da * (255 - sa) / 255;
        int r = (((c >> 16) & 255) * sa + ((d >> 16) & 255) * da * (255 - sa) / 255) / oa;
        int g = (((c >> 8) & 255) * sa + ((d >> 8) & 255) * da * (255 - sa) / 255) / oa;
        int b = ((c & 255) * sa + (d & 255) * da * (255 - sa) / 255) / oa;
        buf[i] = (oa << 24) | (r << 16) | (g << 8) | b;
    }

    /** Bresenham line, exactly one pixel wide (StickSimulation pixels.ts). */
    void line(float ax, float ay, float bx, float by, int c) {
        int x0 = Math.round(ax), y0 = Math.round(ay), x1 = Math.round(bx), y1 = Math.round(by);
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        for (int guard = 0; guard < 2048; guard++) {
            put(x0, y0, c);
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    /** Same as line() but each pixel alpha-blends, fading out toward the far end. */
    void beam(float ax, float ay, float bx, float by, int rgb, int a0) {
        float len = (float) Math.hypot(bx - ax, by - ay);
        int n = Math.max(1, Math.round(len));
        int lx = Integer.MIN_VALUE, ly = 0;
        for (int k = 0; k <= n; k++) {
            float t = k / (float) n;
            int x = Math.round(ax + (bx - ax) * t), y = Math.round(ay + (by - ay) * t);
            if (x == lx && y == ly) continue;
            lx = x; ly = y;
            int a = Math.round(a0 * (1 - t) * (1 - t));
            if (a > 0) blend(x, y, (a << 24) | (rgb & 0xFFFFFF));
        }
    }

    // god rays: a short, soft cone of light shining down onto the spot from above
    static final float RAY_LEN = 30;            // height of the light above the spot (a stickman is ~17)
    static final float RAY_TOP_HALF = 3, RAY_BOTTOM_HALF = 11;
    static final int RAY_ALPHA = 85;

    /** God rays shining down from above onto the spot where a fallen stickman is coming back. */
    void drawRays(Stick s) {
        float strength;
        if (s.dead && s.rayStart >= 0) {
            int rt = s.deadTimer - s.rayStart;
            strength = Math.min(1f, rt / 20f);
        } else if (!s.dead && s.raysAfter > 0) {
            strength = s.raysFollow ? Math.min(1f, s.raysAfter / 30f) : s.raysAfter / (float) Stick.RAYS_AFTER;
        } else return;
        float upX = -D[s.rayEdge][0], upY = -D[s.rayEdge][1];
        float px = -upY, py = upX;
        int r = Math.round(RAY_LEN + RAY_BOTTOM_HALF) + 1;
        int cx = Math.round(s.rayX), cy = Math.round(s.rayY);
        for (int y = cy - r; y <= cy + r; y++) {
            for (int x = cx - r; x <= cx + r; x++) {
                float rx = x - s.rayX, ry = y - s.rayY;
                float h = rx * upX + ry * upY;                 // height above the spot
                if (h < -1 || h > RAY_LEN) continue;
                float u = Math.max(0, h) / RAY_LEN;              // 0 at the spot, 1 at the light's top
                float side = rx * px + ry * py;
                float half = RAY_TOP_HALF + (RAY_BOTTOM_HALF - RAY_TOP_HALF) * (1 - u);
                float q = Math.abs(side) / half;
                if (q >= 1) continue;
                // soft everywhere: fades in from nothing at the top, out at the sides,
                // and eases off just above the ground; faint shafts drift through it
                float vert = (1 - u) * (1 - u) * (float) Math.min(1, u * 6 + 0.35f);
                float lat = (1 - q * q);
                lat *= lat;
                float shafts = 0.7f + 0.3f * (float) Math.sin(side * 1.1f / (0.4f + 0.6f * (1 - u)) + clock * 0.05f);
                int a = Math.round(RAY_ALPHA * strength * vert * lat * shafts);
                if (a > 0) blend(x, y, (a << 24) | (RAY & 0xFFFFFF));
            }
        }
        // soft glow pooled on the ground where he'll stand
        int ga = Math.round(60 * strength);
        for (int y = -4; y <= 4; y++)
            for (int x = -10; x <= 10; x++) {
                float d = (float) Math.hypot(x / 10f, y / 4f);
                if (d > 1) continue;
                int a = Math.round(ga * (1 - d) * (1 - d));
                if (a > 0) blend(Math.round(s.rayX + x), Math.round(s.rayY + y), (a << 24) | (RAY & 0xFFFFFF));
            }
    }

    static int withAlpha(int c, int a) { return (a << 24) | (c & 0xFFFFFF); }

    void drawHead(int cxh, int cyh, int head) {
        for (int i = -2; i <= 2; i++) {
            put(cxh + i, cyh - 2, head);
            put(cxh + i, cyh + 2, head);
        }
        for (int i = -1; i <= 1; i++) {
            put(cxh - 2, cyh + i, head);
            put(cxh + 2, cyh + i, head);
        }
    }

    /** The loose bones of a fallen stickman (and, while gathering, glowing as they fly home). */
    void drawPieces(Stick s) {
        int rt = s.rayStart < 0 ? -1 : s.deadTimer - s.rayStart;
        boolean gathering = rt >= Stick.RAYS_LEAD;
        int body = gathering && (clock / 3) % 2 == 0 ? RAY : BODY;
        int head = gathering && (clock / 3) % 2 == 0 ? 0xFFFFFFFF : Stick.TEAM_HEAD[s.team];
        for (int i = 0; i < Stick.PIECES; i++) {
            if (i == 0) {
                // head piece: the head square at its end, with a short neck
                float hdx = s.ax[i] - s.bx[i], hdy = s.ay[i] - s.by[i];
                float hl = Math.max(0.01f, (float) Math.hypot(hdx, hdy));
                int cxh = Math.round(s.ax[i] + hdx / hl * 0.8f), cyh = Math.round(s.ay[i] + hdy / hl * 0.8f);
                drawHead(cxh, cyh, head);
                continue;
            }
            line(s.ax[i], s.ay[i], s.bx[i], s.by[i], body);
        }
    }

    void drawMan(Stick s) {
        float[] x = s.body.x, y = s.body.y;
        boolean flash = s.hurtFlash > 0;
        boolean blink = s.invuln > 0 && (clock / 4) % 2 == 0 && s.raysAfter == 0;
        int alpha = blink ? 150 : 255;
        int body = withAlpha(flash ? HURT : s.healFlash > 0 && (clock / 3) % 2 == 0 ? HEAL_GREEN : BODY, alpha);
        int head = withAlpha(flash ? HURT : Stick.TEAM_HEAD[s.team], alpha);

        float hx = x[StickBody.HAND_R], hy = y[StickBody.HAND_R];
        if (s.cls == Stick.CLASS_TECH) { /* drawn over the body below */ }
        else if (s.cls != Stick.CLASS_NONE) bend.drawFists(s);
        else if (s.usingRanged && s.ranged == Stick.RANGED_BOW) drawBow(s, hx, hy);
        else if (s.usingRanged && s.throwsStars()) {
            if (s.rangedCd < STAR_COOLDOWN - 8)                 // a fresh star in his hand
                drawStar(hx, hy, s.starPoints, starRadius(s.starPoints) * 0.8f, 0.3f, false, 255);
        } else if (s.usingRanged && s.ranged == Stick.RANGED_GUN) {
            drawGun(s, hx, hy);
        } else if (s.usingRanged && s.ranged == Stick.RANGED_FLAME) {
            if (s.rangedTick < 0) {                             // a little blue flame cupped in his hand
                float upX = s.attached ? -D[s.edge][0] : 0, upY = s.attached ? -D[s.edge][1] : -1;
                int fx = Math.round(hx), fy = Math.round(hy);
                put(fx, fy, BLUE_FLAME[2]);
                put(Math.round(fx + upX), Math.round(fy + upY), (clock / 4) % 2 == 0 ? BLUE_FLAME[4] : BLUE_FLAME[3]);
                if ((clock / 6) % 3 != 0) put(Math.round(fx + upX * 2), Math.round(fy + upY * 2), BLUE_FLAME[3]);
            }
        } else if (s.melee == Stick.MELEE_STAFF) drawStaff(s, hx, hy);
        else if (s.melee == Stick.MELEE_SWORD) drawSword(s, hx, hy);   // (fists, kicks and dummies carry nothing)

        // body, with the head handled like StickSimulation's render.ts
        float hdx = x[StickBody.HEAD] - x[StickBody.NECK], hdy = y[StickBody.HEAD] - y[StickBody.NECK];
        float hl = (float) Math.hypot(hdx, hdy);
        if (hl < 0.01f) hl = 1;
        hdx /= hl; hdy /= hl;
        int cxh = Math.round(x[StickBody.HEAD] + hdx * 0.8f);
        int cyh = Math.round(y[StickBody.HEAD] + hdy * 0.8f);
        boolean stun = s.anyStun();
        for (int[] b : StickBody.BONES) {
            if (b[0] == StickBody.HEAD || b[1] == StickBody.HEAD) continue;
            line(x[b[0]], y[b[0]], x[b[1]], y[b[1]], stun ? withAlpha(stunBone(s, b[0], b[1], body), alpha) : body);
        }
        float nx = x[StickBody.NECK], ny = y[StickBody.NECK];
        float ddx = nx - cxh, ddy = ny - cyh;
        float along = Math.max(Math.abs(ddx), Math.abs(ddy));
        if (along > 2.5f) {
            float k = 2.5f / along;
            line(nx, ny, cxh + ddx * k, cyh + ddy * k, body);
        }
        drawHead(cxh, cyh, head);
        if (stun) drawStuns(s);
        if (s.controlled && s.aimLine && s.aimSet) {
            // a faint dotted aiming line from his shoulders the way he's aiming
            float ox = x[StickBody.NECK], oy = y[StickBody.NECK];
            float ax = s.aimX - ox, ay = s.aimY - oy, al = (float) Math.hypot(ax, ay);
            if (al > 1) {
                ax /= al; ay /= al;
                for (int k = 3; k < 26; k += 2) blend(Math.round(ox + ax * k), Math.round(oy + ay * k), ((90 - k * 2) << 24) | 0xFFFFFF);
            }
        }
        if (s.controlled && s.cls == Stick.CLASS_TECH && s.fuel < Stick.FUEL_MAX) {
            // the rocket boots' fuel, a little cyan gauge over his head
            float upX = s.attached ? -D[s.edge][0] : 0, upY = s.attached ? -D[s.edge][1] : -1;
            float tx = s.attached ? T[s.edge][0] : 1, ty = s.attached ? T[s.edge][1] : 0;
            float gx = cxh + upX * 7, gy = cyh + upY * 7;
            int filled = Math.round(9 * s.fuel / Stick.FUEL_MAX);
            for (int i = 0; i < 9; i++)
                put(Math.round(gx + tx * (i - 4)), Math.round(gy + ty * (i - 4)), i < filled ? Bend.PLASMA[3] : 0xFF1A2230);
        }
        if (s.cls == Stick.CLASS_TECH) bend.drawTech(s);

        // health bar above his head, along the surface he stands on
        if (s.barTimer > 0) {
            int ba = s.barTimer < 25 ? 255 * s.barTimer / 25 : 255;
            float upX = s.attached ? -D[s.edge][0] : 0, upY = s.attached ? -D[s.edge][1] : -1;
            float tx = s.attached ? T[s.edge][0] : 1, ty = s.attached ? T[s.edge][1] : 0;
            float bx = cxh + upX * 5, by = cyh + upY * 5;
            int filled = (int) Math.ceil(9f * s.hp / Stick.MAX_HP - 0.001f);
            for (int i = 0; i < 9; i++) {
                float o = i - 4;
                put(Math.round(bx + tx * o), Math.round(by + ty * o), withAlpha(i < filled ? BAR_FULL : BAR_EMPTY, ba));
            }
            if (levelsOn) {
                int col = s.levelFlash > 0 && (clock / 3) % 2 == 0 ? 0xFFFFFFFF : LEVEL_GOLD;
                drawNumber(s.level, bx + tx * 6, by + ty * 6, tx, ty, -upX, -upY, withAlpha(col, ba));
            }
        }
    }

    // ================= levels =================
    static final int LEVEL_GOLD = 0xFFFFD84A;
    static final int ENEMIES_PER_LEVEL = 5;
    static final int LEVEL_RAYS = 75;               // 1.5 s of light on a level up
    static final float LEVEL_STEP = 1.10f, LEVEL_RARE = 0.10f;

    void setLevels(boolean on) {
        if (on == levelsOn) return;
        levelsOn = on;
        if (!on) for (Stick s : men) s.resetLevel();
    }

    /** How much harder `a`'s current attack hits, from his levels. */
    float dmgMul(Stick a) {
        if (a == null || !levelsOn) return 1;
        if (a.cls == Stick.CLASS_NONE) return srcMelee ? a.mMeleeDmg : a.mRangedDmg;
        return a.mBendDmg;
    }

    /** Integer damage scaled by the attacker's level, rounding by chance so +10% still counts. */
    int scaleDmg(int d) {
        float m = dmgMul(src);
        if (m == 1) return d;
        float f = d * m;
        int i = (int) f;
        if (rnd.nextFloat() < f - i) i++;
        return i;
    }

    /** Spread for the k-th of several projectiles fired at once: 0, then alternating sides. */
    static float fan(int k) {
        if (k == 0) return 0;
        int side = (k % 2 == 1) ? 1 : -1;
        return side * 0.14f * ((k + 1) / 2);
    }

    /** Attack speed: extra cooldown ticks, a fraction at a time. */
    void levelTick(Stick s) {
        if (s.levelFlash > 0) s.levelFlash--;
        s.accMelee += s.mMeleeRate - 1;
        while (s.accMelee >= 1) { s.accMelee -= 1; if (s.swingCd > 0) s.swingCd--; }
        s.accRanged += s.mRangedRate - 1;
        while (s.accRanged >= 1) { s.accRanged -= 1; if (s.rangedCd > 0) s.rangedCd--; }
        s.accHeal += s.mHealRate - 1;
        while (s.accHeal >= 1) { s.accHeal -= 1; if (s.healCd > 0) s.healCd--; }
        if (s.cls != Stick.CLASS_NONE) {
            s.accBend += s.mBendRate - 1;
            while (s.accBend >= 1) {
                s.accBend -= 1;
                if (s.cdA > 0) s.cdA--;
                if (s.cdB > 0) s.cdB--;
                if (s.cdC > 0) s.cdC--;
                if (s.cdD > 0) s.cdD--;
                if (s.cdE > 0) s.cdE--;
                if (s.cdF > 0) s.cdF--;
                if (s.cdG > 0) s.cdG--;
                if (s.cdWall > 0) s.cdWall--;
                if (s.cdShield > 0) s.cdShield--;
            }
        }
    }

    /** Monster kills count double-slow: every second one is a level. */
    void creditMonster(Stick k) {
        if (k == null || !men.contains(k)) return;
        k.monstersKilled++;
        if (!levelsOn) return;
        if (++k.monsterKills % ENEMIES_PER_LEVEL == 0) levelUp(k);
    }

    /**
     * One level: a random stat of what he fights with goes up by 10%. One time
     * in ten it's a rarer, stronger upgrade (an extra projectile per shot, or a
     * big boost for weapons that don't shoot).
     */
    void levelUp(Stick s) {
        s.level = Math.min(99, s.level + 1);
        boolean rare = rnd.nextFloat() < LEVEL_RARE;
        // stats: 0 melee dmg, 1 melee rate, 2 sword length, 3 heal, 4 heal rate,
        //        5 ranged dmg, 6 ranged rate, 7 projectile speed, 8 bend dmg, 9 bend rate
        int[] pool;
        if (s.cls != Stick.CLASS_NONE) pool = new int[]{8, 9, 7};
        else if (!s.hasMelee() && !s.hasRanged()) pool = null;             // a dummy: just the level number
        else if (s.hasMelee() && (!s.hasRanged() || rnd.nextBoolean()))
            pool = s.melee == Stick.MELEE_STAFF ? new int[]{0, 3, 4} : s.melee == Stick.MELEE_SWORD ? new int[]{0, 1, 2} : new int[]{0, 1};
        else {
            pool = new int[]{5, 6, 7};
            if (rare && s.extraProj < 4) {          // one more arrow, star, bullet or flame per shot
                s.extraProj++;
                rare = false;
                pool = null;
                addBoon(s, "+1 " + rangedName(s.ranged).toLowerCase() + " per shot");
            }
        }
        if (pool != null) {
            // a rare melee or bender upgrade is a bigger jump in one stat
            float step = rare ? 1.25f : LEVEL_STEP;
            int start = rnd.nextInt(pool.length);
            for (int k = 0; k < pool.length; k++) {
                int stat = pool[(start + k) % pool.length];
                if (bump(s, stat, step)) {                                 // (stats already at their cap are skipped)
                    addBoon(s, (rare ? "+25% " : "+10% ") + statName(s, stat));
                    break;
                }
            }
        }
        s.barTimer = Stick.BAR_TICKS;
        s.levelFlash = 40;
        round.event(Round.EV_LEVEL, s, null);
        if (!s.dead) {
            // god rays shine down on him, as when he comes back to life
            s.rayEdge = s.attached ? s.edge : BOTTOM;
            s.rayX = s.body.feetX();
            s.rayY = s.body.feetY();
            s.raysAfter = LEVEL_RAYS;
            s.raysFollow = true;
            for (int k = 0; k < 14; k++) {   // a little shower of gold
                Particle p = new Particle();
                p.x = s.neckX() + (rnd.nextFloat() - 0.5f) * 8;
                p.y = s.neckY() + (rnd.nextFloat() - 0.5f) * 8;
                float up = 0.5f + rnd.nextFloat();
                p.vx = -D[s.edge][0] * up + (rnd.nextFloat() - 0.5f) * 0.8f;
                p.vy = -D[s.edge][1] * up + (rnd.nextFloat() - 0.5f) * 0.8f;
                p.gx = D[s.edge][0] * 0.04f; p.gy = D[s.edge][1] * 0.04f;
                p.color = k % 3 == 0 ? 0xFFFFFFFF : LEVEL_GOLD;
                p.life = 18 + rnd.nextInt(14);
                parts.add(p);
            }
        }
    }

    void addBoon(Stick s, String b) {
        Integer n = s.boons.get(b);
        s.boons.put(b, n == null ? 1 : n + 1);
    }

    static String rangedName(int r) {
        switch (r) {
            case Stick.RANGED_BOW: return "Arrow";
            case Stick.RANGED_SHURIKEN: return "Shuriken";
            case Stick.RANGED_BOMBSTAR: return "Exploding shuriken";
            case Stick.RANGED_FLAME: return "Flame";
            case Stick.RANGED_GUN: return "Bullet";
            default: return "Shot";
        }
    }

    static String statName(Stick s, int stat) {
        String melee = s.melee == Stick.MELEE_STAFF ? "Staff" : s.melee == Stick.MELEE_FISTS ? "Punch"
                : s.melee == Stick.MELEE_KICKS ? "Combo" : "Sword";
        switch (stat) {
            case 0: return melee.toLowerCase() + " damage";
            case 1: return melee.toLowerCase() + " speed";
            case 2: return "sword length";
            case 3: return "healing power";
            case 4: return "healing speed";
            case 5: return rangedName(s.ranged).toLowerCase() + " damage";
            case 6: return rangedName(s.ranged).toLowerCase() + " rate";
            case 7: return "projectile speed";
            case 8: return "bending damage";
            default: return "bending speed";
        }
    }

    /** One stats sample a second, for the desktop's graphs. */
    void sampleStats(Stick s) {
        int i = s.histN % Stick.HIST;
        s.histDealt[i] = s.dmgDealt;
        s.histTaken[i] = s.dmgTaken;
        s.histLevel[i] = s.level;
        s.histN++;
    }

    void resetStats() { for (Stick s : men) s.resetStats(); }

    /**
     * A fresh round: every stickman back on his feet at full health, levels and
     * stats wiped, and the screen cleared of enemies, shots, sand, water and fire.
     */
    void resetRound() {
        slimes.clear(); bats.clear();
        arrows.clear(); stars.clear(); shards.clear(); bullets.clear(); puffs.clear(); orbs.clear(); parts.clear();
        bend.clearAll();
        sand.clearAll();
        fluid.clearAll();
        if (terrainMode >= Level.FIRST) terrainSeed = rnd.nextInt(100000000);
        regenerateTerrain();
        for (Stick s : men) {
            s.resetLevel();
            s.resetStats();
            s.dead = false;
            s.thrown = false;
            int e = spawnEdge();
            float[] pt = pointOnEdge(e, 0.2f + 0.6f * ((s.slot * 0.37f + rnd.nextFloat() * 0.2f) % 1f));
            spawnMan(s, pt[0], pt[1], e);
            s.homeEdge = -1;
            s.raysAfter = 0;
        }
        slimeTimer = batTimer = armTimer = 50 * 20;
        round.start();
    }

    static final float CAP_DMG = 3, CAP_RATE = 3, CAP_LEN = 2, CAP_HEAL = 3, CAP_PROJ = 2;

    /** Raise one stat by `step`, up to its cap. False if it was already capped. */
    static boolean bump(Stick s, int stat, float step) {
        switch (stat) {
            case 0: if (s.mMeleeDmg >= CAP_DMG) return false; s.mMeleeDmg = Math.min(CAP_DMG, s.mMeleeDmg * step); return true;
            case 1: if (s.mMeleeRate >= CAP_RATE) return false; s.mMeleeRate = Math.min(CAP_RATE, s.mMeleeRate * step); return true;
            case 2: if (s.mLen >= CAP_LEN) return false; s.mLen = Math.min(CAP_LEN, s.mLen * step); return true;
            case 3: if (s.mHeal >= CAP_HEAL) return false; s.mHeal = Math.min(CAP_HEAL, s.mHeal * step); return true;
            case 4: if (s.mHealRate >= CAP_RATE) return false; s.mHealRate = Math.min(CAP_RATE, s.mHealRate * step); return true;
            case 5: if (s.mRangedDmg >= CAP_DMG) return false; s.mRangedDmg = Math.min(CAP_DMG, s.mRangedDmg * step); return true;
            case 6: if (s.mRangedRate >= CAP_RATE) return false; s.mRangedRate = Math.min(CAP_RATE, s.mRangedRate * step); return true;
            case 7: if (s.mProjSpeed >= CAP_PROJ) return false; s.mProjSpeed = Math.min(CAP_PROJ, s.mProjSpeed * step); return true;
            case 8: if (s.mBendDmg >= CAP_DMG) return false; s.mBendDmg = Math.min(CAP_DMG, s.mBendDmg * step); return true;
            default: if (s.mBendRate >= CAP_RATE) return false; s.mBendRate = Math.min(CAP_RATE, s.mBendRate * step); return true;
        }
    }

    // 3x5 pixel digits, rows top to bottom, 3 bits each (left = 4)
    static final int[][] DIGITS = {
            {7, 5, 5, 5, 7}, {2, 6, 2, 2, 7}, {7, 1, 7, 4, 7}, {7, 1, 3, 1, 7}, {5, 5, 7, 1, 1},
            {7, 4, 7, 1, 7}, {7, 4, 7, 5, 7}, {7, 1, 2, 2, 2}, {7, 5, 7, 5, 7}, {7, 5, 7, 1, 7}};

    /**
     * A number in the pixel font, left edge at (x, y) and vertically centred
     * there; (tx, ty) is "right" and (dx, dy) "down", so it stays upright on any edge.
     */
    void drawNumber(int n, float x, float y, float tx, float ty, float dx, float dy, int color) {
        String str = String.valueOf(n);
        for (int c = 0; c < str.length(); c++) {
            int[] g = DIGITS[str.charAt(c) - '0'];
            for (int r = 0; r < 5; r++)
                for (int b = 0; b < 3; b++) {
                    if ((g[r] & (4 >> b)) == 0) continue;
                    float u = c * 4 + b, v = r - 2;
                    put(Math.round(x + tx * u + dx * v), Math.round(y + ty * u + dy * v), color);
                }
        }
    }

    void drawSword(Stick s, float hx, float hy) {
        float bx, by;
        if (s.swingTick >= 0) {
            bx = (float) Math.cos(s.swingAngle);
            by = (float) Math.sin(s.swingAngle);
        } else {
            float ux = hx - s.neckX(), uy = hy - s.neckY();
            float ul = (float) Math.hypot(ux, uy);
            if (ul < 0.01f) { ux = 1; uy = 0; ul = 1; }
            ux /= ul; uy /= ul;
            float upX = s.attached ? -D[s.edge][0] : 0, upY = s.attached ? -D[s.edge][1] : -1;
            bx = ux + upX * 1.6f;
            by = uy + upY * 1.6f;
            float bl = (float) Math.hypot(bx, by);
            if (bl < 0.01f) { bx = ux; by = uy; bl = 1; }
            bx /= bl; by /= bl;
        }
        float bl = BLADE_LEN * s.mLen;
        line(hx + bx, hy + by, hx + bx * bl, hy + by * bl, WOOD);
        put(Math.round(hx + bx * bl), Math.round(hy + by * bl), WOOD_HI);
        float gxp = hx + bx * 1.5f, gyp = hy + by * 1.5f;
        line(gxp - by * 1.6f, gyp + bx * 1.6f, gxp + by * 1.6f, gyp - bx * 1.6f, WOOD_DARK);
    }

    void drawBow(Stick s, float hx, float hy) {
        float ax = (float) Math.cos(s.aimAngle), ay = (float) Math.sin(s.aimAngle);
        float px = -ay, py = ax;                     // across the bow
        int prevX = Integer.MIN_VALUE, prevY = 0;
        for (int k = -3; k <= 3; k++) {
            float bend = 1.6f * (1 - (k * k) / 9f);
            int qx = Math.round(hx + px * k + ax * bend), qy = Math.round(hy + py * k + ay * bend);
            if (prevX != Integer.MIN_VALUE) line(prevX, prevY, qx, qy, WOOD);
            prevX = qx; prevY = qy;
        }
        float pull = s.rangedTick >= 0 ? Math.min(1f, s.rangedTick / (float) BOW_DRAW) : 0;
        float nockX = hx - ax * pull * 3.5f, nockY = hy - ay * pull * 3.5f;
        line(hx + px * 3, hy + py * 3, nockX, nockY, STRING);
        line(hx - px * 3, hy - py * 3, nockX, nockY, STRING);
        if (s.rangedTick >= 0) {
            line(nockX, nockY, nockX + ax * 6, nockY + ay * 6, WOOD_HI);
            put(Math.round(nockX + ax * 7), Math.round(nockY + ay * 7), STEEL);
        }
    }

    // ---- shuriken sprite (Breakout's ShurikenRenderer) ----
    static final int S_OUTLINE = 0xFF56636F, S_SHADE = 0xFF7F8D9C, S_LIT = 0xFFCFDBE6,
            S_TIP = 0xFFF4F8FB, S_HOLE = 0xFF0B0F14;
    static final int STAR_ROT_STEPS = 32;
    final java.util.HashMap<Integer, int[]> starCache = new java.util.HashMap<>();

    static float starEdge(double a, int points, float radius) {
        double k = (a * points) / (Math.PI * 2);
        double f = k - Math.floor(k);
        double toTip = Math.abs(f - 0.5) * 2;      // 1 at a tip, 0 midway between tips
        double inner = points <= 4 ? 0.38 : points <= 6 ? 0.5 : 0.6;
        return (float) (radius * (inner + (1 - inner) * toTip * Math.sqrt(toTip)));
    }

    static boolean insideStar(float lx, float ly, int points, float radius, double rot) {
        float r2 = lx * lx + ly * ly;
        float maxR = radius + 0.35f;
        if (r2 > maxR * maxR) return false;
        if (r2 < 0.5625f) return true;
        return Math.sqrt(r2) <= starEdge(Math.atan2(ly, lx) - rot, points, radius) + 0.35f;
    }

    /** Baked star: [size, then size*size colors], cached per (points, radius, rotation step, flash). */
    int[] starSprite(int points, float radius, int rotStep, boolean flash) {
        int rKey = Math.round(radius * 4);
        int key = ((points * 64 + rKey) * STAR_ROT_STEPS + rotStep) * 2 + (flash ? 1 : 0);
        int[] cached = starCache.get(key);
        if (cached != null) return cached;
        float r = rKey / 4f;
        double rot = rotStep / (double) STAR_ROT_STEPS * Math.PI * 2;
        int reach = (int) Math.ceil(r + 1), size = reach * 2 + 1;
        boolean[] mask = new boolean[size * size];
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                mask[y * size + x] = insideStar(x - reach, y - reach, points, r, rot);
        int[] out = new int[1 + size * size];
        out[0] = size;
        float tipThresh = r * 0.78f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int i = y * size + x;
                if (!mask[i]) continue;
                int lx = x - reach, ly = y - reach;
                float rr = (float) Math.sqrt(lx * lx + ly * ly);
                boolean edge = x == 0 || x == size - 1 || y == 0 || y == size - 1
                        || !mask[i - 1] || !mask[i + 1] || !mask[i - size] || !mask[i + size];
                int c;
                if (rr < 0.75f) c = S_HOLE;
                else if (flash) c = S_TIP;
                else if (rr > tipThresh) c = S_TIP;
                else if (edge) c = lx + ly < 0 ? S_TIP : S_OUTLINE;
                else c = lx + ly < 0 ? S_LIT : S_SHADE;
                out[1 + i] = c;
            }
        }
        if (starCache.size() > 512) starCache.clear();
        starCache.put(key, out);
        return out;
    }

    void drawStar(float cx, float cy, int points, float radius, float rot, boolean flash, int alpha) {
        int step = (int) Math.round(rot * STAR_ROT_STEPS / (Math.PI * 2));
        step = ((step % STAR_ROT_STEPS) + STAR_ROT_STEPS) % STAR_ROT_STEPS;
        int[] spr = starSprite(points, radius, step, flash);
        int size = spr[0], half = size / 2;
        int ox = Math.round(cx) - half, oy = Math.round(cy) - half;
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                int c = spr[1 + y * size + x];
                if (c != 0) put(ox + x, oy + y, withAlpha(c, alpha));
            }
    }

    float manCenterX(Stick s) { return s.waistX(); }
    float manCenterY(Stick s) { return s.waistY(); }

    // ================= types =================
    static final class Particle {
        float x, y, vx, vy, gx, gy;
        int color, life;
    }

    static final class Arrow {
        Stick owner = src;
        float x, y, vx, vy, gx, gy;
        boolean stuck;
        int life, team = NO_TEAM;
    }

    static final class Star {
        Stick owner = src;
        float x, y, vx, vy, rot, radius, offX, offY;
        int points, spinDir, life, fuse, damage, team = NO_TEAM;
        boolean stuck, explodes = true;
        Bat hostBat;
        Slime hostSlime;
        Stick hostMan;
    }

    static final class HealOrb {
        float x, y, amount = HEAL_AMOUNT;
        int life;
        Stick target;
    }

    static final class Bullet {
        Stick owner = src;
        float x, y, px, py, vx, vy;
        int life, team = NO_TEAM;
    }

    static final class Puff {
        Stick owner = src;
        float x, y, vx, vy, age, life, size, upX, upY;
        boolean ember, orange, jet;   // jet: harmless boot exhaust
        int team = NO_TEAM;
    }

    static final class Shard {
        Stick owner = src;
        float x, y, vx, vy;
        int life, team = NO_TEAM;
        Bat skipBat;
        Slime skipSlime;
        Stick skipMan;
    }

    /** Small pixel bat: flutters around the screen and now and then swoops at a stickman. */
    static final class Bat {
        static final int W = 9;
        private static final String[] UP = {
                "#.......#",
                "##.#.#.##",
                ".##e#e##.",
                "...###...",
                "....#...."};
        private static final String[] DOWN = {
                "...#.#...",
                "..#e#e#..",
                ".#######.",
                "##.###.##",
                "#...#...#"};
        private static final int FUR = 0xFF6B4A80, EYE = 0xFFFF4848;
        private static final int[] F_UP = build(UP), F_DOWN = build(DOWN);

        private static int[] build(String[] rows) {
            int[] o = new int[W * W];       // 9x9, art vertically centred (rows 2..6)
            for (int r = 0; r < 5; r++)
                for (int c = 0; c < W; c++) {
                    char ch = rows[r].charAt(c);
                    o[(r + 2) * W + c] = ch == '#' ? FUR : ch == 'e' ? EYE : 0;
                }
            return o;
        }

        static int[] frame(boolean flap) { return flap ? F_DOWN : F_UP; }

        float x, y, vx, vy, tx, ty;
        int hp = BAT_HP, t = 0, spawnT = 0, swoopIn, flash, burnCd;
        boolean flap, swooping;
        Stick prey;

        World w;
        Stick lastBy;

        void damage(int d) {
            if (w != null) { d = w.scaleDmg(d); if (src != null) { lastBy = src; src.dmgDealt += d; } }
            hp -= d;
            flash = 5;
        }

        void pickTarget(World w) {
            for (int k = 0; k < 10; k++) {                   // somewhere in the open
                tx = 8 + w.rnd.nextFloat() * (w.gw - 16);
                ty = 8 + w.rnd.nextFloat() * (w.gh - 16);
                if (!w.sand.terrainAt(tx, ty)) break;
            }
            swooping = false;
            if (swoopIn <= 0) swoopIn = 50 * (5 + w.rnd.nextInt(5));
        }

        void tick(World w) {
            t++;
            spawnT++;
            if (flash > 0) flash--;
            if (burnCd > 0) burnCd--;
            flap = (t / 5) % 2 == 0;
            if (--swoopIn <= 0 && !swooping) {
                ArrayList<Stick> live = new ArrayList<>();
                for (Stick s : w.men) if (!s.dead) live.add(s);
                if (!live.isEmpty()) {
                    prey = live.get(w.rnd.nextInt(live.size()));
                    swooping = true;
                }
                swoopIn = 50 * (5 + w.rnd.nextInt(5));
            }
            if (swooping && (prey == null || prey.dead)) pickTarget(w);
            if (swooping) { tx = prey.body.x[StickBody.HEAD]; ty = prey.body.y[StickBody.HEAD]; }
            float rx = tx - x, ry = ty - y;
            float d = (float) Math.hypot(rx, ry);
            float accel = swooping ? 0.14f : 0.08f, max = swooping ? 2.4f : 1.5f;
            if (d > 0.01f) { vx += rx / d * accel; vy += ry / d * accel; }
            vy += (float) Math.sin(t * 0.25f) * 0.06f;           // fluttery bob
            float s = (float) Math.hypot(vx, vy);
            if (s > max) { vx *= max / s; vy *= max / s; }
            if (w.sand.terrainCount > 0 && !w.sand.terrainAt(x, y) && w.sand.terrainAt(x + vx, y + vy)) {
                // terrain ahead: bounce off it and fly somewhere else
                if (w.sand.terrainAt(x + vx, y)) vx = -vx * 0.5f;
                if (w.sand.terrainAt(x, y + vy)) vy = -vy * 0.5f;
                if (w.sand.terrainAt(x + vx, y + vy)) { vx = -vx; vy = -vy; }
                if (w.sand.terrainAt(x + vx, y + vy)) { vx = vy = 0; }
                pickTarget(w);
            }
            x += vx; y += vy;
            if (x < 4) { x = 4; vx = Math.abs(vx); }
            if (x > w.gw - 5) { x = w.gw - 5; vx = -Math.abs(vx); }
            if (y < 4) { y = 4; vy = Math.abs(vy); }
            if (y > w.gh - 5) { y = w.gh - 5; vy = -Math.abs(vy); }
            if (!swooping && d < 4) pickTarget(w);
            if (swooping && prey != null && prey.body.dragJoint < 0) {
                for (int i = 0; i < StickBody.N; i++) {
                    if (Math.abs(prey.body.x[i] - x) < 3 && Math.abs(prey.body.y[i] - y) < 3) {
                        w.hurtMan(prey, vx * 0.4f, vy * 0.4f, DMG_BAT_BUMP, true, false);
                        vx = -vx; vy = -vy;
                        pickTarget(w);
                        break;
                    }
                }
                if (d < 2) pickTarget(w);
            }
        }

        void render(World w) {
            int[] f = frame(flap);
            int ox = Math.round(x) - W / 2, oy = Math.round(y) - W / 2;
            boolean faceLeft = vx < 0;
            int alpha = Math.min(255, spawnT * 13);
            for (int r = 0; r < W; r++)
                for (int c = 0; c < W; c++) {
                    int col = f[r * W + (faceLeft ? W - 1 - c : c)];
                    if (col == 0) continue;
                    if (flash > 0) col = 0xFFFFFFFF;
                    w.put(ox + c, oy + r, (alpha << 24) | (col & 0xFFFFFF));
                }
        }
    }

    /**
     * StickBladeRPG green slime at half size: parabolic hops toward the nearest
     * stickman, pause scales with HP. Its gravity points into the surface it lives on.
     */
    /**
     * An armadillo: it trundles along the screen edge, then curls into an
     * armoured ball and rolls fast along the edge, smoothly round the corners,
     * bowling over any stickman in its way. Curled up it can't be hurt.
     * (A Slime underneath, so every attack that hits slimes hits it too.)
     */
    static final class Armadillo extends Slime {
        static final int HP = 9;
        static final float R0 = 3.5f, RC = 7;               // body centre off the wall; corner radius of its path
        static final int WALK = 0, CURL = 1, ROLL = 2, UNCURL = 3;
        static final int SHELL = 0xFF8C7660, SHELL_DK = 0xFF5C4A3A, SHELL_HI = 0xFFB89E82, SKIN = 0xFFD9B796,
                OUT = 0xFF2A1F17;
        float p, speed, roll, nx, ny;
        int dir = 1, state = WALK, stT, stateLen = 150;

        @Override float cx() { return x - D[floor][0] * R0; }
        @Override float cy() { return y - D[floor][1] * R0; }
        float bx, by;                                      // body centre on the rounded path
        float lbx, lby, lx, ly;                            // ...and where it was last tick

        /** Between ticks: k ticks back along its last step (k <= 0), or forward again. */
        void shift(float k) {
            float dbx = (bx - lbx) * k, dby = (by - lby) * k, dx = (x - lx) * k, dy = (y - ly) * k;
            if (Math.abs(dbx) > 6 || Math.abs(dby) > 6) return;    // (it wrapped round the path)
            bx += dbx; by += dby; x += dx; y += dy;
            lbx += dbx; lby += dby; lx += dx; ly += dy;
        }

        float lift;                                        // how far it's up on terrain, off its path

        /** Raise it off its path onto any terrain there; it climbs at once and settles back down. */
        void rest(World w, boolean snap) {
            float need = 0;
            if (w.sand.terrainCount > 0) {
                int k = 0;
                while (k < 60 && !clearAt(w, k)) k++;
                need = k;
            }
            float l = snap ? need : Math.max(need, lift - 1.2f);
            if (l > need && !clearAt(w, l)) l = need;            // settling would put it in an overhang
            lift = l;
            bx -= nx * lift; by -= ny * lift; x -= nx * lift; y -= ny * lift;
        }

        /** Is it out of terrain when raised k px off its path? */
        private boolean clearAt(World w, float k) {
            float tx = -ny, ty = nx, r = R0 * 0.75f, ox = -nx * k, oy = -ny * k;
            return !w.sand.terrainAt(x + ox, y + oy)
                    && !w.sand.terrainAt(bx + nx * r + tx * r + ox, by + ny * r + ty * r + oy)
                    && !w.sand.terrainAt(bx + nx * r - tx * r + ox, by + ny * r - ty * r + oy)
                    && !w.sand.terrainAt(bx + ox, by + oy);
        }

        @Override boolean shielded() { return state != WALK; }

        @Override void deflect(World w, float px, float py) {
            for (int k = 0; k < 3; k++) {
                Particle q = new Particle();
                q.x = px; q.y = py;
                q.vx = (w.rnd.nextFloat() - 0.5f) * 2; q.vy = (w.rnd.nextFloat() - 0.5f) * 2;
                q.color = k == 0 ? 0xFFFFFFFF : 0xFFFFE6A0;
                q.life = 4 + w.rnd.nextInt(4);
                w.parts.add(q);
            }
        }

        @Override void hit(int dmg, float hx, float hy) {
            if (hurtCd > 0) return;
            hurtCd = 6;
            if (shielded()) { deflect(w, bx, by); return; }    // tink: it bounces off the shell
            if (w != null) { dmg = w.scaleDmg(dmg); if (src != null) { lastBy = src; src.dmgDealt += dmg; } }
            hp -= dmg;
            flash = 5;
            if (state == WALK && w != null && w.rnd.nextFloat() < 0.6f) { state = CURL; stT = 0; }   // hurt: it curls up
        }

        /** Length of its path: the screen's inside, inset R0, corners rounded. */
        float pathLen(World w) {
            float X0 = w.minC + R0, X1 = w.maxX - R0, Y0 = w.minC + R0, Y1 = w.maxY - R0;
            float rc = Math.max(0.5f, Math.min(RC, Math.min((X1 - X0) / 2, (Y1 - Y0) / 2)));
            return 2 * (X1 - X0 - 2 * rc) + 2 * (Y1 - Y0 - 2 * rc) + (float) (2 * Math.PI * rc);
        }

        /** Body centre, outward normal and which wall it's nearest for path position p. */
        void place(World w) {
            float X0 = w.minC + R0, X1 = w.maxX - R0, Y0 = w.minC + R0, Y1 = w.maxY - R0;
            float rc = Math.max(0.5f, Math.min(RC, Math.min((X1 - X0) / 2, (Y1 - Y0) / 2)));
            float lb = X1 - X0 - 2 * rc, lr = Y1 - Y0 - 2 * rc, arc = (float) (Math.PI / 2 * rc);
            float L = 2 * lb + 2 * lr + 4 * arc;
            float q = ((p % L) + L) % L;
            float cxp, cyp, a;
            if (q < lb) { bx = X0 + rc + q; by = Y1; nx = 0; ny = 1; floor = BOTTOM; }
            else if ((q -= lb) < arc) { a = (float) (Math.PI / 2 - q / rc); cxp = X1 - rc; cyp = Y1 - rc; bx = cxp + rc * (float) Math.cos(a); by = cyp + rc * (float) Math.sin(a); nx = (float) Math.cos(a); ny = (float) Math.sin(a); floor = q < arc / 2 ? BOTTOM : RIGHT; }
            else if ((q -= arc) < lr) { bx = X1; by = Y1 - rc - q; nx = 1; ny = 0; floor = RIGHT; }
            else if ((q -= lr) < arc) { a = -q / rc; cxp = X1 - rc; cyp = Y0 + rc; bx = cxp + rc * (float) Math.cos(a); by = cyp + rc * (float) Math.sin(a); nx = (float) Math.cos(a); ny = (float) Math.sin(a); floor = q < arc / 2 ? RIGHT : TOP; }
            else if ((q -= arc) < lb) { bx = X1 - rc - q; by = Y0; nx = 0; ny = -1; floor = TOP; }
            else if ((q -= lb) < arc) { a = (float) (-Math.PI / 2 - q / rc); cxp = X0 + rc; cyp = Y0 + rc; bx = cxp + rc * (float) Math.cos(a); by = cyp + rc * (float) Math.sin(a); nx = (float) Math.cos(a); ny = (float) Math.sin(a); floor = q < arc / 2 ? TOP : LEFT; }
            else if ((q -= arc) < lr) { bx = X0; by = Y0 + rc + q; nx = -1; ny = 0; floor = LEFT; }
            else { q -= lr; a = (float) (Math.PI - q / rc); cxp = X0 + rc; cyp = Y1 - rc; bx = cxp + rc * (float) Math.cos(a); by = cyp + rc * (float) Math.sin(a); nx = (float) Math.cos(a); ny = (float) Math.sin(a); floor = q < arc / 2 ? LEFT : BOTTOM; }
            // its foothold on the wall (slime code and the stickmen's AI use x, y, floor)
            x = bx + D[floor][0] * R0;
            y = by + D[floor][1] * R0;
        }

        @Override void tick(World w) {
            if (spawnT < SPAWN_TICKS) spawnT++;
            if (flash > 0) flash--;
            if (hurtCd > 0) hurtCd--;
            if (burnCd > 0) burnCd--;
            stT++;
            Stick prey = w.nearestMan(bx, by);
            float L = pathLen(w);
            switch (state) {
                case WALK: {
                    speed += (0.3f - speed) * 0.2f;
                    if (prey != null && stT % 40 == 0) {          // trundle toward the nearest stickman
                        float best = Float.MAX_VALUE;
                        for (int sgn = -1; sgn <= 1; sgn += 2) {
                            float save = p; p += sgn * 8; place(w);
                            float d = (float) Math.hypot(prey.waistX() - bx, prey.waistY() - by);
                            if (d < best) { best = d; dir = sgn; }
                            p = save;
                        }
                    }
                    boolean close = prey != null && Math.hypot(prey.waistX() - bx, prey.waistY() - by) < 70;
                    if (spawnT >= SPAWN_TICKS && (stT > stateLen || (close && stT > 50 && w.rnd.nextInt(30) == 0))) { state = CURL; stT = 0; }
                    break;
                }
                case CURL:
                    speed *= 0.8f;
                    if (stT >= 12) { state = ROLL; stT = 0; stateLen = 110 + w.rnd.nextInt(110); }
                    break;
                case ROLL:
                    speed += (2.7f - speed) * 0.06f;
                    if (stT > stateLen) { state = UNCURL; stT = 0; }
                    break;
                default:
                    speed *= 0.85f;
                    if (stT >= 14) { state = WALK; stT = 0; stateLen = 120 + w.rnd.nextInt(160); }
            }
            lbx = bx; lby = by; lx = x; ly = y;
            float was = p;
            p = (p + dir * speed) % L;
            if (p < 0) p += L;
            place(w);
            if (!w.edgeOn[floor]) { p = was; dir = -dir; place(w); }     // a side that's switched off: turn back
            rest(w, false);
            facing = dir;
            roll += dir * speed / R0;
            if (state == ROLL && speed > 1.2f) {
                // bowling: anything in the way gets knocked flying
                for (Stick s : w.men) {
                    if (s.dead || s.bumpCd > 0 || s.body.dragJoint >= 0) continue;
                    boolean touch = false;
                    for (int i = 0; i < StickBody.N && !touch; i++)
                        touch = Math.hypot(s.body.x[i] - bx, s.body.y[i] - by) < R0 + 1.6f;
                    if (touch) {
                        float tx = -ny * dir, ty = nx * dir;      // along the path, the way it rolls
                        if (floor == RIGHT || floor == LEFT) { tx = T[floor][0] * dir; ty = T[floor][1] * dir; }
                        else { tx = T[floor][0] * dir; ty = T[floor][1] * dir; }
                        s.attached = false;
                        s.body.airborne = StickBody.AIRBORNE_GRACE;
                        w.hurtMan(s, tx * 2.6f - nx * 1.8f, ty * 2.6f - ny * 1.8f, DMG_ARMADILLO, true, false);
                    }
                }
                if (w.rnd.nextInt(4) == 0) {                     // dust kicked up as it rolls
                    Particle q = new Particle();
                    q.x = x; q.y = y;
                    q.vx = -T[floor][0] * dir * 0.6f - D[floor][0] * 0.4f; q.vy = -T[floor][1] * dir * 0.6f - D[floor][1] * 0.4f;
                    q.gx = D[floor][0] * 0.04f; q.gy = D[floor][1] * 0.04f;
                    q.color = 0xFFB8BCC4;
                    q.life = 10;
                    w.parts.add(q);
                }
            }
        }

        @Override void render(World w) {
            float grow = Math.min(1f, spawnT / (float) SPAWN_TICKS);
            if (grow < 0.2f) return;
            int fl = flash > 0 && (flash & 1) == 1 ? 0xFFFFFFFF : 0;
            boolean ball = state == ROLL || (state == CURL && stT > 5) || (state == UNCURL && stT < 8);
            if (ball) {
                // an armoured ball: bands that turn as it rolls, dark rim, a glint
                int ri = (int) Math.ceil(R0 + 0.6f);
                for (int oy = -ri; oy <= ri; oy++)
                    for (int ox = -ri; ox <= ri; ox++) {
                        float d = (float) Math.hypot(ox, oy);
                        if (d > R0 + 0.5f) continue;
                        int px = Math.round(bx) + ox, py = Math.round(by) + oy;
                        if (d > R0 - 0.5f) { w.put(px, py, OUT); continue; }
                        float ang = (float) Math.atan2(oy, ox) - roll;
                        int band = ((int) Math.floor(ang / (Math.PI / 3)) % 2 + 2) % 2;
                        int c = band == 0 ? SHELL : SHELL_DK;
                        if (ox < 0 && oy < 0 && d < R0 - 1.5f) c = SHELL_HI;
                        w.put(px, py, fl != 0 ? fl : c);
                    }
                return;
            }
            // walking: a banded shell dome on little legs, head out front, tail behind
            float ux = T[floor][0] * facing, uy = T[floor][1] * facing;     // forward along the wall
            float vx = -D[floor][0], vy = -D[floor][1];                    // up from the wall
            float ox0 = x, oy0 = y;
            int legs = (stT / 6) % 2;
            for (int u = -5; u <= 5; u++) {
                int h = Math.round(4.4f * (float) Math.sqrt(Math.max(0, 1 - (u / 5.6f) * (u / 5.6f))));
                for (int v = 1; v <= h + 1; v++) {
                    int c = v == h + 1 ? OUT : (u + 6) % 3 == 0 ? SHELL_DK : v >= h ? SHELL_HI : SHELL;
                    w.put(Math.round(ox0 + ux * u + vx * v), Math.round(oy0 + uy * u + vy * v), fl != 0 && c != OUT ? fl : c);
                }
            }
            // head, snout, eye and ear; tail; legs
            int[][] head = {{6, 1}, {6, 2}, {7, 1}, {7, 2}, {8, 1}};
            for (int[] hp2 : head) w.put(Math.round(ox0 + ux * hp2[0] + vx * hp2[1]), Math.round(oy0 + uy * hp2[0] + vy * hp2[1]), SKIN);
            w.put(Math.round(ox0 + ux * 7 + vx * 2), Math.round(oy0 + uy * 7 + vy * 2), OUT);
            w.put(Math.round(ox0 + ux * 6 + vx * 3), Math.round(oy0 + uy * 6 + vy * 3), SKIN);
            w.put(Math.round(ox0 - ux * 6 + vx * 1), Math.round(oy0 - uy * 6 + vy * 1), SKIN);
            w.put(Math.round(ox0 - ux * 7 + vx * 1), Math.round(oy0 - uy * 7 + vy * 1), SKIN);
            int[] legU = legs == 0 ? new int[]{-3, 3} : new int[]{-2, 4};
            for (int lu : legU) w.put(Math.round(ox0 + ux * lu), Math.round(oy0 + uy * lu), SKIN);
        }

        void burst(World w) {
            for (int k = 0; k < 14; k++) {
                Particle q = new Particle();
                q.x = bx; q.y = by;
                float a = w.rnd.nextFloat() * 6.28f, v = 0.6f + w.rnd.nextFloat() * 1.6f;
                q.vx = (float) Math.cos(a) * v - D[floor][0] * 0.8f; q.vy = (float) Math.sin(a) * v - D[floor][1] * 0.8f;
                q.gx = D[floor][0] * 0.1f; q.gy = D[floor][1] * 0.1f;
                q.color = k % 3 == 0 ? SHELL_DK : k % 3 == 1 ? SHELL : SKIN;
                q.life = 25 + w.rnd.nextInt(20);
                w.parts.add(q);
            }
        }
    }

    static class Slime {
        static final int SPAWN_TICKS = 20;
        static final int S = 8;                   // sprite size (half of 16)
        static final float GRAV = 0.3f;
        static final float MAX_HOP_X = 3.2f;
        static final int BASE_PAUSE = 150;        // 3.0 s
        float x, y, vx, vy;                       // anchor: bottom-centre on its floor
        int floor = BOTTOM;
        boolean grounded;
        int hp = SLIME_HP, maxHp = SLIME_HP;
        int pause, hopWind, facing = 1, flash, spawnT, hurtCd, burnCd;
        float sq, sqv;                            // squash (-) / stretch (+) spring

        float cx() { return x - D[floor][0] * 2.5f; }
        float cy() { return y - D[floor][1] * 2.5f; }

        void placeOnFloor(World w, float along) {
            float lo = w.minC, hiX = w.maxX + 1, hiY = w.maxY + 1;
            switch (floor) {
                case BOTTOM: x = lo + along; y = hiY; break;
                case TOP: x = hiX - along; y = lo - 1; break;
                case RIGHT: x = hiX; y = hiY - along; break;
                default: x = lo - 1; y = lo + along;
            }
        }

        void tick(World w) {
            if (spawnT < SPAWN_TICKS) spawnT++;
            if (flash > 0) flash--;
            if (hurtCd > 0) hurtCd--;
            if (burnCd > 0) burnCd--;
            float hpRatio = Math.max(0, Math.min(1, hp / (float) maxHp));
            int maxPause = Math.max(10, Math.round(BASE_PAUSE * hpRatio));

            if (grounded) {
                vx = vy = 0;
                if (pause > maxPause) pause = maxPause;
                if (hopWind > 0) {
                    sqv -= 0.05f;                          // crouch before the hop
                    if (--hopWind == 0) launch(w);
                } else if (spawnT >= SPAWN_TICKS && --pause <= 0) {
                    hopWind = 7;
                }
            }
            if (!grounded) {
                vx += D[floor][0] * GRAV;
                vy += D[floor][1] * GRAV;
                float sp = (float) Math.hypot(vx, vy);
                if (sp > 7) { vx *= 7 / sp; vy *= 7 / sp; }
                boolean landed = false;
                if (w.sand.terrainCount > 0) landed = moveThroughTerrain(w);
                else { x += vx; y += vy; }
                float lo = w.minC - 1, hiX = w.maxX + 1, hiY = w.maxY + 1;
                if (x < lo) { x = lo; if (floor == LEFT) landed = true; else vx = -vx * 0.3f; }
                if (x > hiX) { x = hiX; if (floor == RIGHT) landed = true; else vx = -vx * 0.3f; }
                if (y < lo) { y = lo; if (floor == TOP) landed = true; else vy = -vy * 0.3f; }
                if (y > hiY) { y = hiY; if (floor == BOTTOM) landed = true; else vy = -vy * 0.3f; }
                if (landed) {
                    grounded = true;
                    sqv = 0;
                    sq = -0.45f;                           // splat
                    vx = vy = 0;
                    pause = maxPause;
                } else {
                    sq += (0.18f - sq) * 0.15f;            // stretch while flying
                }
                float cx = cx(), cy = cy();
                for (Stick s : w.men) {
                    if (s.dead || s.bumpCd > 0 || s.body.dragJoint >= 0) continue;
                    boolean touch = false;
                    for (int i = 0; i < StickBody.N && !touch; i++)
                        touch = Math.abs(s.body.x[i] - cx) < 3.5f && Math.abs(s.body.y[i] - cy) < 3.5f;
                    if (touch) {
                        w.hurtMan(s, vx * 0.4f, vy * 0.4f, DMG_SLIME_BUMP, true, false);
                        vx = -vx * 0.3f; vy = -vy * 0.3f;
                        break;
                    }
                }
            }
            if (grounded && w.sand.terrainCount > 0) {
                if (w.sand.terrainAt(x, y)) liftOut(w);            // terrain grew under it
                if (w.sand.terrainAt(cx(), cy())) {                // squeezed under an overhang: knocked loose
                    grounded = false;
                    hopWind = 0;
                    float s = w.rnd.nextBoolean() ? 1 : -1;
                    vx = T[floor][0] * s * 1.2f - D[floor][0] * 0.8f;
                    vy = T[floor][1] * s * 1.2f - D[floor][1] * 0.8f;
                }
                else if (!onEdge(w) && !w.sand.terrainAt(x + D[floor][0], y + D[floor][1])) {
                    grounded = false;                              // the ground gave way
                    hopWind = 0;
                    vx = vy = 0;
                }
            }
            if (grounded) {
                if (floor == BOTTOM || floor == TOP) x = Math.max(w.minC + 4, Math.min(w.maxX - 4, x));
                else y = Math.max(w.minC + 4, Math.min(w.maxY - 4, y));
            }
            // soft-body wobble
            sqv += -sq * 0.22f;
            sqv *= 0.82f;
            sq += sqv;
            if (sq < -0.5f) sq = -0.5f;
            if (sq > 0.4f) sq = 0.4f;
        }

        /** Standing on its screen edge (not on terrain)? */
        boolean onEdge(World w) {
            switch (floor) {
                case BOTTOM: return y >= w.maxY + 0.5f;
                case TOP: return y <= w.minC - 0.5f;
                case RIGHT: return x >= w.maxX + 0.5f;
                default: return x <= w.minC - 0.5f;
            }
        }

        /** Step up out of solid terrain, away from its floor. */
        void liftOut(World w) {
            for (int k = 0; k < 60 && w.sand.terrainAt(x, y); k++) { x -= D[floor][0]; y -= D[floor][1]; }
        }

        /**
         * One flight step in pixel-sized bits so it can't tunnel: falling onto
         * terrain lands it, hitting terrain any other way bounces it off.
         */
        private boolean moveThroughTerrain(World w) {
            int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(vx), Math.abs(vy))));
            for (int k = 0; k < n; k++) {
                float sx = vx / n, sy = vy / n;
                boolean wasIn = w.sand.terrainAt(x, y);
                if (wasIn || !w.sand.terrainAt(x + sx, y + sy)) {         // free (or already stuck: let it out)
                    x += sx; y += sy;
                    continue;
                }
                float down = vx * D[floor][0] + vy * D[floor][1];
                if (down > 0) {
                    // falling onto it: land on top (if there's room for its body there)
                    float ox = x, oy = y;
                    x += sx; y += sy;
                    liftOut(w);
                    if (!w.sand.terrainAt(cx(), cy())) return true;
                    x = ox; y = oy;                                // a wedge under an overhang: no room, bounce off
                }
                // a hillside or an overhang: knock it back off the way it hit
                if (w.sand.terrainAt(x + sx, y)) vx = -vx * 0.3f;
                if (w.sand.terrainAt(x, y + sy)) vy = -vy * 0.3f;
                if (!w.sand.terrainAt(x + sx, y) && !w.sand.terrainAt(x, y + sy)) { vx = -vx * 0.3f; vy = -vy * 0.3f; }
                return false;
            }
            return false;
        }

        private void launch(World w) {
            float tx = T[floor][0], ty = T[floor][1], dx = D[floor][0], dy = D[floor][1];
            Stick prey = w.nearestMan(x, y);
            float lt, ld;
            if (prey == null) { lt = 1e9f; ld = 0; }
            else {
                float rx = prey.body.feetX() - x, ry = prey.body.feetY() - y;
                lt = rx * tx + ry * ty;          // along the floor
                ld = rx * dx + ry * dy;          // + is "below"
            }
            if (Math.abs(lt) > 100 || Math.abs(ld) > 30) {      // too far: wander
                lt = (w.rnd.nextBoolean() ? 1 : -1) * (10 + w.rnd.nextInt(16));
                ld = 0;
            }
            // computeSlimeHopVelocity, scaled down with the slime
            float hApex = Math.max(10, ld < 0 ? -ld + 8 : 16) * 0.5f;
            float vUp = (float) -Math.sqrt(2 * GRAV * hApex);
            vUp = Math.max(-5f, Math.min(-1.6f, vUp));
            float apex = vUp * vUp / (2 * GRAV);
            float hFall = Math.max(2, apex + ld);
            float total = -vUp / GRAV + (float) Math.sqrt(2 * hFall / GRAV);
            float vT = total > 0.001f ? lt / total : 0;
            vT = Math.max(-MAX_HOP_X, Math.min(MAX_HOP_X, vT));
            if (Math.abs(lt) < 2) vT = 0;
            vx = tx * vT + dx * vUp;
            vy = ty * vT + dy * vUp;
            if (vT != 0) facing = vT > 0 ? 1 : -1;
            grounded = false;
            sq = 0.3f; sqv = 0;
            x -= dx; y -= dy;
            pause = BASE_PAUSE;
        }

        World w;
        Stick lastBy;

        /** Armadillos curled into a ball shrug off hits. */
        boolean shielded() { return false; }

        void deflect(World w, float x, float y) { }

        void hit(int dmg, float nx, float ny) {
            if (hurtCd > 0) return;
            hurtCd = 8;
            if (w != null) { dmg = w.scaleDmg(dmg); if (src != null) { lastBy = src; src.dmgDealt += dmg; } }
            hp -= dmg;
            flash = 5;
            sq = -0.4f;
            vx = nx * 2.2f - D[floor][0] * 1.8f;
            vy = ny * 2.2f - D[floor][1] * 1.8f;
            x -= D[floor][0] * 2; y -= D[floor][1] * 2;
            grounded = false;
            hopWind = 0;
        }

        void render(World w) {
            int[] spr = w.slimeSprite;
            if (spr == null) return;
            float grow = Math.min(1f, spawnT / (float) SPAWN_TICKS);
            float sxs = (1 - sq * 0.8f) * (0.3f + 0.7f * grow);
            float sys = (1 + sq) * grow;
            if (sys < 0.05f) return;
            float tx = T[floor][0], ty = T[floor][1], dx = D[floor][0], dy = D[floor][1];
            int ax = Math.round(x), ay = Math.round(y);
            int half = S / 2;
            int halfW = (int) Math.ceil(half * sxs) + 1, height = (int) Math.ceil(S * sys) + 1;
            for (int ly = -height; ly <= -1; ly++) {
                int sy = (int) Math.floor(S + (ly + 0.5f) / sys);
                if (sy < 0 || sy >= S) continue;
                for (int lx = -halfW; lx < halfW; lx++) {
                    int sx = (int) Math.floor((lx + 0.5f) / sxs + half);
                    if (sx < 0 || sx >= S) continue;
                    if (facing < 0) sx = S - 1 - sx;
                    int c = spr[sy * S + sx];
                    if ((c >>> 24) < 128) continue;
                    if (flash > 0) c = 0xFFFFFFFF;
                    int wx = ax + Math.round(tx * lx + dx * (ly + 1));
                    int wy = ay + Math.round(ty * lx + dy * (ly + 1));
                    w.put(wx, wy, c | 0xFF000000);
                }
            }
        }
    }
}
