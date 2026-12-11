package com.seth.stickranger;

/** One stickman: his soft body plus everything World tracks about him. */
final class Stick {
    // Weapon pools. Add new ids here and handle them in World.
    static final int MELEE_SWORD = 0, MELEE_STAFF = 1, MELEE_FISTS = 2, MELEE_KICKS = 3, MELEE_NONE = 4;
    static final int[] MELEE_POOL = {MELEE_SWORD, MELEE_STAFF, MELEE_FISTS, MELEE_KICKS};   // (none: a training dummy)
    static final int RANGED_BOW = 0, RANGED_SHURIKEN = 1, RANGED_FLAME = 2, RANGED_GUN = 3, RANGED_BOMBSTAR = 4,
            RANGED_NONE = 5;
    static final int[] RANGED_POOL = {RANGED_BOW, RANGED_SHURIKEN, RANGED_FLAME, RANGED_GUN, RANGED_BOMBSTAR};

    boolean hasRanged() { return ranged != RANGED_NONE; }
    boolean hasMelee() { return melee != MELEE_NONE; }
    /** Bare hands (fists, or fists and kicks): no blade, burning trails. */
    boolean unarmed() { return cls == CLASS_NONE && (melee == MELEE_FISTS || melee == MELEE_KICKS); }

    // fists-and-kicks combos: which strike of the chain he's on, and when the last one ended
    int comboStep, comboLast = -1000;
    // tech rocket boots: fuel for the player's held thrust
    float fuel = 60;
    int rocketT;                 // ticks of hard boot thrust left in a rocket jump
    static final float FUEL_MAX = 60;

    /** Either kind of shuriken (plain, or the exploding one). */
    boolean throwsStars() { return ranged == RANGED_SHURIKEN || ranged == RANGED_BOMBSTAR; }

    // Teams: pale head colors. Different teams fight each other.
    static final int TEAM_YELLOW = 0, TEAM_RED = 1, TEAM_BLUE = 2, TEAM_GREEN = 3;
    static final int[] TEAM_HEAD = {0xFFFFF0A0, 0xFFFFA8A0, 0xFFA8C8FF, 0xFFA8F0A8};

    static final int MAX_HP = 20;
    static final int BAR_TICKS = 160;        // health bar shows for ~3 s after a hit
    static final int RAYS_LEAD = 30;         // god rays shine this long before the pieces lift
    static final int GATHER_TICKS = 14;      // pieces snapping back together
    static final int RAYS_AFTER = 45;        // rays fade out after he stands up

    final StickBody body = new StickBody();
    int slot;
    int team = TEAM_YELLOW;
    int edge = World.BOTTOM;
    int dir = 1;
    boolean attached = true;
    boolean thrown = false;      // picked up and let go: real gravity until he lands
    int homeEdge = -1;           // the side he was put on (World.stayPut): his home; off it, he heads back
    int homeBeforeGrab = -1;

    boolean onHome() { return homeEdge >= 0 && edge == homeEdge; }
    int turnTimer = 400;
    int bumpCd = 0, hitCd = 0, burnCd = 0, invuln = 0;

    // loadout
    int melee = MELEE_SWORD, ranged = RANGED_BOW;
    int starPoints = 4;          // shuriken points (3..5)
    boolean usingRanged = false;

    // sword
    int swingTick = -1, swingCd = 0;
    float swingA0, swingA1, swingAngle;
    boolean swingHit;
    final float[] trailX = new float[6], trailY = new float[6];
    int trailN = 0;

    // ranged
    int rangedTick = -1, rangedCd = 0;
    float aimAngle = 0;
    int shotsLeft = 0, muzzle = 0;   // machine gun

    // acrobatics
    boolean leaping = false;
    int leapT = 0, leapEdge = -1, leapCd = 50, dodgeCd = 0, rollT = 0, rollDir = 1;
    float leapDur = 20, leapGX, leapGY;
    final float[][] ghX = new float[3][StickBody.N], ghY = new float[3][StickBody.N];
    final int[] ghAge = {99, 99, 99};
    int ghHead = 0;

    // stuns: frozen joints (pinned in StickBody, held by an ice/rock spike or column)
    // and zapped joints (slack, counting down)
    final Object[] holder = new Object[StickBody.N];
    final int[] zapT = new int[StickBody.N];

    boolean stunned(int j) { return body.pinned[j] || body.slack[j]; }
    boolean armROut() { return stunned(StickBody.HAND_R) || stunned(StickBody.ELBOW_R); }
    boolean armLOut() { return stunned(StickBody.HAND_L) || stunned(StickBody.ELBOW_L); }
    boolean legsOut() {
        for (int j = StickBody.KNEE_L; j <= StickBody.FOOT_R; j++) if (stunned(j)) return true;
        return false;
    }
    boolean torsoOut() { return stunned(StickBody.NECK) || stunned(StickBody.WAIST); }
    boolean anyStun() { return body.anyPinned || body.anySlack; }

    void clearStuns() {
        body.unpinAll();
        for (int j = 0; j < StickBody.N; j++) { holder[j] = null; zapT[j] = 0; body.slack[j] = false; }
        body.anySlack = false;
    }

    // the player's stickman (desktop): keys held this tick, and what they did last tick
    boolean controlled;
    boolean inLeft, inRight, inUp, inDown, inAttack, inSpecial, inJump;
    boolean prevAway, prevAttack, prevSpecial, prevJump, usedDoubleJump;
    boolean aimSet;              // aiming at a point (the mouse, or the second stick) rather than the way he's held
    boolean aimLine;             // ...and show a faint line that way
    float aimX, aimY;
    int playerCdJ, playerCdK;
    float playerTX, playerTY;

    // stats (shown on the desktop's Stats tab)
    float dmgDealt, dmgTaken;
    int kills, deaths, monstersKilled;
    final java.util.LinkedHashMap<String, Integer> boons = new java.util.LinkedHashMap<>();
    static final int HIST = 600;                   // one sample a second: the last 10 minutes
    final float[] histDealt = new float[HIST], histTaken = new float[HIST], histLevel = new float[HIST];
    int histN;

    void resetStats() {
        dmgDealt = dmgTaken = 0;
        kills = deaths = monstersKilled = 0;
        boons.clear();
        histN = 0;
    }

    // levels (World.levelsOn): kills make his weapons better. Multipliers start at 1.
    int level = 1, monsterKills = 0, levelFlash = 0;
    float mMeleeDmg = 1, mMeleeRate = 1, mLen = 1, mHeal = 1, mHealRate = 1;
    float mRangedDmg = 1, mRangedRate = 1, mProjSpeed = 1, mBendDmg = 1, mBendRate = 1;
    int extraProj = 0;
    float accMelee, accRanged, accHeal, accBend;   // fractional extra cooldown ticks from attack speed
    Stick lastBy;                                  // who hit him last (for kill credit)
    int lastByClock;

    void resetLevel() {
        boons.clear();
        level = 1; monsterKills = 0; levelFlash = 0;
        mMeleeDmg = mMeleeRate = mLen = mHeal = mHealRate = 1;
        mRangedDmg = mRangedRate = mProjSpeed = mBendDmg = mBendRate = 1;
        extraProj = 0;
        accMelee = accRanged = accHeal = accBend = 0;
    }

    // bending class (overrides both weapons)
    static final int CLASS_NONE = 0, CLASS_WATER = 1, CLASS_EARTH = 2, CLASS_FIRE = 3, CLASS_TECH = 4;
    int cls = CLASS_NONE;
    int move = -1, moveT = 0, moveDur = 0;
    float mTX, mTY, mVX, mVY;          // move target point and its velocity
    int cdA, cdB, cdC, cdD, cdWall;    // per-move cooldowns
    Object held;                        // a rock being lifted, etc.
    Object mRef;                        // what the current move is aimed at

    // tech
    int cdE, cdF, cdG, cdShield;     // cdG: the rare stunning moves
    int zapsLeft;                    // bolts left in a lightning flurry
    int hoverT = 0, hoverEdge = 0;      // jetpack hover
    float hoverTX;                      // where along the surface he hovers toward
    int shieldT = 0;                    // energy shield
    float shieldHp = 0;
    int rippleT = 0;
    float rippleAng = 0;
    boolean beamOn = false;             // laser
    float beamA, beamEX, beamEY;

    // personality (rolled at each spawn)
    float aggro = 0.6f, caution = 0.5f, agility = 1f;

    // behaviour and body language
    static final int ACT_NONE = 0, ACT_LOOK = 1, ACT_STRETCH = 2, ACT_WAVE = 3, ACT_SIT = 4, ACT_SLEEP = 5, ACT_CELEBRATE = 6;
    static final int GAIT_STROLL = 0, GAIT_WALK = 1, GAIT_RUN = 2, GAIT_LIMP = 3;
    int act = ACT_NONE, actT = 0, actDur = 0;
    int idleT = 0;
    int gait = GAIT_WALK;
    boolean running = false;
    int flinchT = 0, staggerT = 0, retreatT = 0;
    float flinchX, flinchY;
    Stick foeLock, waveAt;

    // staff healing
    int healCd = 0, castTick = -1, healFlash = 0;
    Stick healTarget;

    // health
    float hp = MAX_HP;
    int barTimer = 0, hurtFlash = 0;
    boolean dead = false;
    int deadTimer = 0;

    // death: the soft body breaks into one rigid piece per bone
    static final int PIECES = StickBody.BONES.length;
    final float[] ax = new float[PIECES], ay = new float[PIECES], apx = new float[PIECES], apy = new float[PIECES];
    final float[] bx = new float[PIECES], by = new float[PIECES], bpx = new float[PIECES], bpy = new float[PIECES];
    final float[] plen = new float[PIECES];
    final float[] sax = new float[PIECES], say = new float[PIECES], sbx = new float[PIECES], sby = new float[PIECES];
    final float[] tx = new float[StickBody.N], ty = new float[StickBody.N];   // reassembly target pose
    int rayStart = -1;           // deadTimer when the god rays began (-1: not yet)
    float rayX, rayY;            // where he comes back
    int rayEdge;
    int raysAfter = 0;           // fade-out ticks left after respawn (or a level up)
    boolean raysFollow;          // level-up rays: the light follows him while it fades

    boolean hidden() { return dead; }

    float neckX() { return body.x[StickBody.NECK]; }
    float neckY() { return body.y[StickBody.NECK]; }
    float waistX() { return body.x[StickBody.WAIST]; }
    float waistY() { return body.y[StickBody.WAIST]; }
}
