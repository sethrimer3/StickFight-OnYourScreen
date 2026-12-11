package com.seth.stickranger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Random;

import com.seth.stickranger.World.Slime;

/**
 * Falling sand, Powder Toy style: earth made of single pixel grains.
 *
 * A grain is either in the grid or flying free:
 *  - LOOSE grid grains fall toward their own surface one cell at a time and
 *    slide off slopes into piles. Piles slowly sink back into the ground.
 *  - HELD grid grains are packed in place by an earthbender (walls, spikes)
 *    and crumble back to LOOSE when his hold runs out.
 *  - Free grains move with real velocity: flung debris (FREE), grains being
 *    pulled toward a spot by bending (BOUND), or part of a thrown boulder (FLY).
 * Anything that hits the sand (bullets, blades, blasts, fast-moving limbs)
 * knocks grains out of the grid and sends them flying.
 */
final class Sand {
    static final byte EMPTY = 0, LOOSE = 1, HELD = 2, TERRAIN = 3;
    /** A pixel of a falling piece of terrain (Topple), stamped in for this tick; isle[] holds the body's id. */
    static final byte BODY = 4;

    // ---- terrain materials (mat[] of a TERRAIN cell; LOOSE debris keeps its material too) ----
    static final byte M_SAND = 0, M_DIRT = 1, M_GRASS = 2, M_ROCK = 3, M_WOOD = 4, M_LEAF = 5, M_BLADE = 6,
            M_STEM = 7, M_FLOWER = 8, M_ICE = 9, M_STEEL = 10, M_ASH = 11, M_CONCRETE = 12, M_GLASS = 13, M_CRYSTAL = 14;
    /** Hits each takes before breaking (0: never). */
    static final int[] DURABILITY = {1, 2, 2, 6, 4, 1, 1, 1, 1, 3, 0, 1, 5, 1, 8};
    static final boolean[] BURNS = {false, false, true, false, true, true, true, true, true, false, false, false, false, false, false};
    /** Soft: grass blades and flowers. Nothing collides with them; they're trampled, burnt or crushed. */
    static final boolean[] SOFT = {false, false, false, false, false, false, true, true, true, false, false, false, false, false, false};
    /**
     * Anchors: holds up everything connected to it, wherever it is (steel girders,
     * the gravity crystals inside floating islands). Other terrain only stays up
     * while it's connected to an anchor or to a screen side that's on (see Topple).
     */
    static final boolean[] ANCHOR = {false, false, false, false, false, false, false, false, false, false, true, false, false, false, true};
    /** How long it burns (ticks) before it's burnt out. */
    static final int[] BURN_TIME = {0, 0, 40, 0, 220, 50, 18, 25, 20, 0, 0, 0, 0, 0, 0};
    /** Chance a burning neighbour catches it, each tick. */
    static final float[] CATCH = {0, 0, 0.035f, 0, 0.012f, 0.05f, 0.12f, 0.08f, 0.1f, 0, 0, 0, 0, 0, 0};
    static final byte FROST = 0x20;          // tone flag: frozen plant, brittle
    static final int FREE = 0, BOUND = 1, FLY = 2;
    static final int MAX_FREE = 1800;
    static final byte ROCKY = 0x10;          // tone flag: grain came from packed earth (gravel colors)
    static final int[] DX = {0, 1, 0, -1}, DY = {1, 0, -1, 0};      // World.D as ints
    static final int[] TX = {1, 0, -1, 0}, TY = {0, -1, 0, 1};      // World.T as ints

    final World w;
    final Random rnd;
    int gw, gh;
    byte[] cell, home, tone, team, still, mat, dur;
    short[] burnT;
    int[] burnList = new int[256], thawList = new int[256];
    short[] thawT;
    short[] isle;                              // which floating island a terrain cell belongs to (0: none)
    final ArrayList<Isle> isles = new ArrayList<>();
    Isle curIsle;                              // the island being laid down (Terrain.island)
    Hand hand;                                 // terrain picked up by the mouse or a finger
    int burnN, thawN, terrainCount;
    short[] hold;
    boolean[] inActive;
    int[] active = new int[4096], next = new int[4096];
    int activeN;
    int[] heldList = new int[2048];
    int heldN;
    int looseCount, heldCount;
    final ArrayList<Grain> free = new ArrayList<>();
    final ArrayList<Ctl> ctls = new ArrayList<>();
    final Topple topple = new Topple(this);

    Sand(World w) {
        this.w = w;
        this.rnd = w.rnd;
    }

    void resize(int W, int H) {
        if (W == gw && H == gh) return;
        gw = W;
        gh = H;
        int n = W * H;
        cell = new byte[n]; home = new byte[n]; tone = new byte[n]; team = new byte[n]; still = new byte[n];
        hold = new short[n];
        mat = new byte[n]; dur = new byte[n]; burnT = new short[n]; thawT = new short[n];
        isle = new short[n];
        isles.clear();
        topple.resize(n);
        hand = null;
        burnN = thawN = terrainCount = 0;
        inActive = new boolean[n];
        activeN = 0;
        heldN = 0;
        looseCount = heldCount = 0;
        free.clear();
        ctls.clear();
    }

    /** Every grain gone (a new round). */
    void clearAll() {
        int w0 = gw, h0 = gh;
        gw = gh = -1;
        resize(w0, h0);
    }
    // (World.resetRound lays the terrain down again afterwards)

    boolean in(int x, int y) { return x >= 0 && y >= 0 && x < gw && y < gh; }

    int idx(float x, float y) {
        int cx = Math.round(x), cy = Math.round(y);
        return in(cx, cy) ? cy * gw + cx : -1;
    }

    // ============================================================ grid basics
    void place(int i, byte state, int e, byte tn, int tm, int holdT) {
        if (cell[i] != EMPTY) return;
        cell[i] = state;
        home[i] = (byte) e;
        tone[i] = tn;
        team[i] = (byte) tm;
        still[i] = 0;
        mat[i] = M_SAND;
        isle[i] = 0;
        if (state == LOOSE) { looseCount++; activate(i); }
        else {
            heldCount++;
            hold[i] = (short) Math.min(Short.MAX_VALUE, holdT);
            if (heldN == heldList.length) heldList = java.util.Arrays.copyOf(heldList, heldN * 2);
            heldList[heldN++] = i;
        }
    }

    void remove(int i) {
        if (cell[i] == LOOSE) looseCount--;
        else if (cell[i] == HELD) heldCount--;
        else if (cell[i] == TERRAIN) { terrainCount--; topple.dirty = true; }
        if (cell[i] == HELD) topple.dirty = true;
        cell[i] = EMPTY;
        burnT[i] = 0;
        isle[i] = 0;
        wakeAround(i);
    }

    void activate(int i) {
        if (inActive[i] || cell[i] != LOOSE) return;
        if (activeN == active.length) active = java.util.Arrays.copyOf(active, activeN * 2);
        active[activeN++] = i;
        inActive[i] = true;
    }

    /** Something changed next to these grains: give them a fresh look at whether they can fall. */
    void wakeAround(int i) {
        int x = i % gw, y = i / gw;
        for (int oy = -1; oy <= 1; oy++)
            for (int ox = -1; ox <= 1; ox++) {
                int nx = x + ox, ny = y + oy;
                if (!in(nx, ny)) continue;
                int j = ny * gw + nx;
                if (cell[j] == LOOSE) { still[j] = 0; activate(j); }
            }
    }

    /** Solid to something on `tm`'s team? (A team's own packed walls let its shots through.) */
    boolean solidFor(float x, float y, int tm) {
        int i = idx(x, y);
        if (i < 0 || !isSolid(i)) return false;
        return !(cell[i] == HELD && tm != World.NO_TEAM && team[i] == tm);
    }

    /** Anything there that things bump into (soft grass and flowers aren't). */
    boolean isSolid(int i) { return cell[i] != EMPTY && !(cell[i] == TERRAIN && SOFT[mat[i]]); }

    boolean isSoft(int i) { return cell[i] == TERRAIN && SOFT[mat[i]]; }

    /** Solid terrain (not grass or flowers, not loose sand): what enemies stand on and bump into. */
    boolean terrainAt(float x, float y) {
        if (terrainCount == 0) return false;
        int i = idx(x, y);
        return i >= 0 && cell[i] == TERRAIN && !SOFT[mat[i]];
    }

    boolean solidAt(float x, float y) {
        int i = idx(x, y);
        return i >= 0 && isSolid(i);
    }

    /** Can a falling grain go here? Empty, or a flower it crushes. */
    private boolean open(int j) {
        if (cell[j] == EMPTY) return true;
        if (isSoft(j) && !w.terrainTough) { remove(j); return true; }
        return false;
    }

    // ============================================================ simulation
    void tick() {
        if (gw == 0) return;
        stepLoose();
        stepHeld();
        if (burnN > 0) stepBurning();
        if (thawN > 0) stepThaw();
        for (int k = 0; k < isles.size(); k++) isles.get(k).tick(this);
        topple.tick();
        erode();
        for (int i = ctls.size() - 1; i >= 0; i--) {
            Ctl c = ctls.get(i);
            World.src = c.owner;
            c.tick(this);
            if (c.done) ctls.remove(i);
        }
        World.src = null;
        stepFree();
    }

    /** Loose grains fall toward their surface, or slide diagonally off a slope; up to two cells a tick. */
    private void stepLoose() {
        int n = activeN;
        if (next.length < active.length) next = new int[active.length];
        int[] cur = active;
        active = next;
        next = cur;
        activeN = 0;
        for (int k = 0; k < n; k++) {
            int i = cur[k];
            inActive[i] = false;
            if (cell[i] != LOOSE) continue;
            int at = i;
            for (int step = 0; step < 2; step++) {
                int moved = fall(at);
                if (moved == at) break;
                wakeAround(at);
                at = moved;
            }
            if (at != i) { still[at] = 0; activate(at); }
            else if (++still[i] < 4) activate(i);
        }
    }

    private int fall(int i) {
        int x = i % gw, y = i / gw, e = home[i];
        int dx = DX[e], dy = DY[e], tx = TX[e], ty = TY[e];
        int nx = x + dx, ny = y + dy;
        if (in(nx, ny) && open(ny * gw + nx)) return move(i, ny * gw + nx);
        int s = rnd.nextBoolean() ? 1 : -1;
        for (int k = 0; k < 2; k++, s = -s) {
            int sx = x + tx * s, sy = y + ty * s;
            int ddx = nx + tx * s, ddy = ny + ty * s;
            if (in(ddx, ddy) && in(sx, sy) && !isSolid(sy * gw + sx) && open(ddy * gw + ddx))
                return move(i, ddy * gw + ddx);
        }
        return i;
    }

    private int move(int from, int to) {
        cell[to] = cell[from]; home[to] = home[from]; tone[to] = tone[from]; team[to] = team[from]; mat[to] = mat[from];
        cell[from] = EMPTY;
        return to;
    }

    private void stepHeld() {
        int k = 0;
        for (int j = 0; j < heldN; j++) {
            int i = heldList[j];
            if (cell[i] != HELD) continue;
            if (--hold[i] <= 0) {
                cell[i] = LOOSE;                  // the bender's grip is gone: it crumbles
                heldCount--;
                looseCount++;
                activate(i);
                continue;
            }
            heldList[k++] = i;
        }
        heldN = k;
    }

    /** Resting grains touching the screen edge slowly sink back into the ground (faster when there's lots of sand). */
    private void erode() {
        if (looseCount == 0) return;
        float p = 0.03f + Math.min(0.5f, looseCount / 2500f);
        int L = 2 * (gw + gh);
        for (int k = 0; k < 28; k++) {
            int a = rnd.nextInt(L), x, y, e;
            if (a < gw) { x = a; y = gh - 1; e = World.BOTTOM; }
            else if (a < gw + gh) { x = gw - 1; y = a - gw; e = World.RIGHT; }
            else if (a < 2 * gw + gh) { x = a - gw - gh; y = 0; e = World.TOP; }
            else { x = 0; y = a - 2 * gw - gh; e = World.LEFT; }
            int i = y * gw + x;
            if (cell[i] == LOOSE && home[i] == e && !inActive[i] && rnd.nextFloat() < p) remove(i);
        }
    }

    private void stepFree() {
        for (int k = free.size() - 1; k >= 0; k--) {
            Grain g = free.get(k);
            g.age++;
            if (g.mode == BOUND) {
                if (g.ctl == null || g.ctl.done) g.mode = FREE;
                else {
                    g.vx = g.vx * 0.7f + (g.tx - g.x) * 0.3f;
                    g.vy = g.vy * 0.7f + (g.ty - g.y) * 0.3f;
                    float sp = (float) Math.hypot(g.vx, g.vy);
                    float cap = g.ctl instanceof Hand ? 9 : 4.5f;
                    if (sp > cap) { g.vx *= cap / sp; g.vy *= cap / sp; }
                    g.x += g.vx; g.y += g.vy;
                    if (Math.abs(g.tx - g.x) < 0.9f && Math.abs(g.ty - g.y) < 0.9f) {
                        g.ctl.arrive(this, g);
                        if (g.gone) { free.remove(k); continue; }
                    }
                    continue;
                }
            }
            if (g.mode == FLY) {
                if (g.ctl == null || g.ctl.done) g.mode = FREE;
                else { g.x += g.vx; g.y += g.vy; continue; }    // the boulder moves its grains
            }
            // FREE: real gravity toward its surface, bouncing off sand and screen edges
            g.vx += DX[g.home] * 0.15f;
            g.vy += DY[g.home] * 0.15f;
            g.vx *= 0.995f; g.vy *= 0.995f;
            float sp = (float) Math.hypot(g.vx, g.vy);
            int n = Math.max(1, (int) Math.ceil(sp));
            boolean dead = false;
            for (int s = 0; s < n; s++) {
                float nx = g.x + g.vx / n, ny = g.y + g.vy / n;
                int cx = Math.round(nx), cy = Math.round(ny);
                if (!in(cx, cy)) {
                    if (g.sink) { dead = true; break; }
                    if (cx < 0 || cx >= gw) g.vx = -g.vx * 0.3f;
                    if (cy < 0 || cy >= gh) g.vy = -g.vy * 0.3f;
                    g.vx *= 0.7f; g.vy *= 0.7f;
                    break;
                }
                if (isSolid(cy * gw + cx)) {
                    // landed on sand: lose most of the speed, skitter a little
                    g.vx = -g.vx * 0.15f + (rnd.nextFloat() - 0.5f) * 0.4f;
                    g.vy = -g.vy * 0.15f + (rnd.nextFloat() - 0.5f) * 0.4f;
                    break;
                }
                g.x = nx; g.y = ny;
            }
            if (dead) { g.landed = true; free.remove(k); continue; }
            int cx = Math.round(g.x), cy = Math.round(g.y);
            if (!in(cx, cy)) { cx = Math.max(0, Math.min(gw - 1, cx)); cy = Math.max(0, Math.min(gh - 1, cy)); g.x = cx; g.y = cy; }
            int i = cy * gw + cx;
            int bx = cx + DX[g.home], by = cy + DY[g.home];
            boolean supported = !in(bx, by) || isSolid(by * gw + bx);
            if ((supported && Math.hypot(g.vx, g.vy) < 1.1f) || g.age > 400) {
                if (open(i) && !(g.sink && rnd.nextFloat() < 0.75f)) {
                    place(i, LOOSE, g.home, (byte) (g.tone & ~0), World.NO_TEAM, 0);
                    mat[i] = g.mat;
                }
                g.landed = true;
                free.remove(k);
            }
        }
    }

    // ============================================================ hitting sand
    /** Turn a grid grain into a flying one. */
    void toGrain(int i, float vx, float vy) {
        if (cell[i] == TERRAIN) { hitTerrain(i, vx, vy); return; }
        if (cell[i] == BODY) { topple.hit(i, vx, vy); return; }
        byte m = mat[i];
        byte t = tone[i];
        if (cell[i] == HELD) t |= ROCKY;
        int e = home[i];
        remove(i);
        if (free.size() >= MAX_FREE) return;
        Grain g = new Grain();
        g.x = i % gw; g.y = i / gw;
        g.vx = vx; g.vy = vy;
        g.home = (byte) e;
        g.tone = t;
        g.mat = m;
        free.add(g);
    }

    /**
     * Something flying hit (x, y): if that's sand it isn't allowed through,
     * knock a few grains loose (more for heavier hits) and report the hit.
     * Very light things (a flame puff) are stopped without digging.
     */
    boolean hit(float x, float y, int tm, float power) {
        if (!w.fluid.springs.isEmpty() && power >= 0.1f) w.fluid.hitSpring(x, y, 1.5f);
        if (!solidFor(x, y, tm)) return false;
        if (power < 0.1f) return true;
        int r = power >= 3 ? 2 : power >= 1 ? 1 : 0;
        knock(Math.round(x), Math.round(y), r, 0, 0, 1.6f, tm);
        return true;
    }

    void knock(int cx, int cy, int r, float vx, float vy, float spread, int tm) {
        if (w.map != null) w.map.gust(cx,cy,r+4);
        for (int oy = -r; oy <= r; oy++)
            for (int ox = -r; ox <= r; ox++) {
                if (ox * ox + oy * oy > r * r + 1) continue;
                int x = cx + ox, y = cy + oy;
                if (!in(x, y)) continue;
                int i = y * gw + x;
                if (cell[i] == EMPTY || (cell[i] == HELD && tm != World.NO_TEAM && team[i] == tm)) continue;
                toGrain(i, vx + (rnd.nextFloat() - 0.5f) * spread * 2, vy + (rnd.nextFloat() - 0.5f) * spread * 2);
            }
    }

    /** An explosion: every grain within r flies outward, faster nearer the middle. */
    void blast(float x, float y, float r, float power) {
        if (w.map != null) w.map.gust(x,y,r+6);
        if (!w.fluid.springs.isEmpty()) w.fluid.hitSpring(x, y, r);
        int ri = (int) Math.ceil(r);
        int cx = Math.round(x), cy = Math.round(y);
        for (int oy = -ri; oy <= ri; oy++)
            for (int ox = -ri; ox <= ri; ox++) {
                float d = (float) Math.hypot(ox, oy);
                if (d > r) continue;
                int gx = cx + ox, gy = cy + oy;
                if (!in(gx, gy) || cell[gy * gw + gx] == EMPTY) continue;
                float k = power * (1 - d / (r + 1)) + 0.4f;
                float ux = d < 0.1f ? 0 : ox / d, uy = d < 0.1f ? -1 : oy / d;
                toGrain(gy * gw + gx, ux * k + (rnd.nextFloat() - 0.5f), uy * k + (rnd.nextFloat() - 0.5f));
            }
    }

    /** A blade or limb sweeping through: bat away every grain on the line, along its motion. */
    void swipe(float x0, float y0, float x1, float y1, float vx, float vy, int tm) {
        if (w.map != null) w.map.gust(x1,y1,8);
        if (looseCount + heldCount + terrainCount + topple.stamped == 0) return;
        int n = Math.max(1, (int) Math.ceil(Math.hypot(x1 - x0, y1 - y0)));
        for (int k = 0; k <= n; k++) {
            float t = k / (float) n;
            if (!w.fluid.springs.isEmpty()) w.fluid.hitSpring(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 1.5f);
            int i = idx(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
            if (i < 0 || cell[i] == EMPTY || (cell[i] == HELD && team[i] == tm)) continue;
            toGrain(i, vx * (0.6f + t * 0.6f) + (rnd.nextFloat() - 0.5f), vy * (0.6f + t * 0.6f) + (rnd.nextFloat() - 0.5f));
        }
    }

    /**
     * Stickmen against sand: a limb moving fast through loose sand kicks it
     * away; otherwise sand is solid and he's pushed up out of it (so he can
     * stand on piles and walls, and a spike growing under him lifts him).
     */
    void collideMan(Stick s) {
        if (looseCount + heldCount + terrainCount + topple.stamped == 0 || s.dead) return;
        StickBody b = s.body;
        for (int j = 0; j < StickBody.N; j++) {
            if (j == b.dragJoint || b.pinned[j]) continue;
            int i = idx(b.x[j], b.y[j]);
            if (i < 0 || cell[i] == EMPTY) continue;
            float vx = b.x[j] - b.px[j], vy = b.y[j] - b.py[j];
            float sp = (float) Math.hypot(vx, vy);
            if (burnT[i] > 0 && s.burnCd <= 0) {              // walking into burning grass or wood
                s.burnCd = 20;
                w.hurtMan(s, -World.D[s.edge][0] * 0.4f, -World.D[s.edge][1] * 0.4f, 1, false, false);
            }
            if (isSoft(i)) {                                    // grass and flowers: he walks through, trampling some
                if (!w.terrainTough && sp > 0.5f && rnd.nextFloat() < 0.2f) breakCell(i, vx * 0.5f, vy * 0.5f);
                continue;
            }
            if (cell[i] == LOOSE && sp > 1.1f) {
                int e = home[i];
                toGrain(i, vx * 0.9f - DX[e] * 0.8f + (rnd.nextFloat() - 0.5f) * 0.6f,
                        vy * 0.9f - DY[e] * 0.8f + (rnd.nextFloat() - 0.5f) * 0.6f);
                b.px[j] += vx * 0.12f; b.py[j] += vy * 0.12f;      // the sand drags a little
                continue;
            }
            int e = home[i], ux = -DX[e], uy = -DY[e];
            int cx = Math.round(b.x[j]), cy = Math.round(b.y[j]);
            boolean out = false;
            for (int k = 1; k <= 5 && !out; k++) {
                int nx = cx + ux * k, ny = cy + uy * k;
                if (!in(nx, ny) || !isSolid(ny * gw + nx)) {
                    float vu = vx * ux + vy * uy;
                    float nvx = vx - (vu < 0 ? vu * ux : 0), nvy = vy - (vu < 0 ? vu * uy : 0);
                    b.x[j] = nx; b.y[j] = ny;
                    // grip like the bare ground: sand underfoot mustn't turn into ice
                    float f = StickBody.TANGENT_FRICTION;
                    b.px[j] = b.x[j] - nvx * f; b.py[j] = b.y[j] - nvy * f;
                    out = true;
                }
            }
            if (!out) { b.x[j] = b.px[j]; b.y[j] = b.py[j]; }
            b.contactAny++;
            b.contacts[s.edge]++;
            b.airborne = 0;
        }
    }

    // ============================================================ terrain
    /** Lay down a terrain cell (hills, islands, plants...) of material m, belonging to surface e. */
    void placeTerrain(int x, int y, byte m, int e, int tn) {
        if (!in(x, y)) return;
        int i = y * gw + x;
        if (cell[i] != EMPTY) return;
        cell[i] = TERRAIN;
        mat[i] = m;
        home[i] = (byte) e;
        tone[i] = (byte) tn;
        team[i] = (byte) World.NO_TEAM;
        dur[i] = (byte) DURABILITY[m];
        burnT[i] = 0;
        isle[i] = curIsle != null ? curIsle.id : 0;
        terrainCount++;
        if (curIsle != null) curIsle.add(i);
    }

    /** Wipe all terrain (and its fires and thawing ice), keeping sand. */
    void clearTerrain() {
        if (cell == null) return;
        for (int i = 0; i < cell.length; i++) {
            if (cell[i] == BODY) { cell[i] = EMPTY; isle[i] = 0; }
            else if (cell[i] == TERRAIN || (cell[i] == LOOSE && mat[i] != M_SAND)) remove(i);
        }
        topple.clear();
        burnN = thawN = 0;
        isles.clear();
        curIsle = null;
        if (w.fluid != null) w.fluid.springs.clear();
    }

    /** Something hit a terrain cell: it takes damage, and breaks when it's had enough (steel never does). */
    void hitTerrain(int i, float vx, float vy) {
        if (!w.fluid.springs.isEmpty()) w.fluid.hitSpring(i % gw, i / gw, 1.5f);
        byte m = mat[i];
        if (w.terrainTough || m == M_STEEL) return;
        if (SOFT[m]) { breakCell(i, vx, vy); return; }
        if ((tone[i] & FROST) != 0 || --dur[i] <= 0) breakCell(i, vx, vy);
    }

    /** A terrain cell breaks: into falling debris of its own stuff, petals, or (ice) water. */
    void breakCell(int i, float vx, float vy) {
        byte m = mat[i], tn = tone[i];
        int e = home[i], x = i % gw, y = i / gw;
        remove(i);
        debris(x, y, m, tn, e, vx, vy);
    }

    /** A pixel of material m broken off at (x, y): falling debris of its own stuff, petals, or (ice) water. */
    void debris(int x, int y, byte m, byte tn, int e, float vx, float vy) {
        if (m == M_ICE) {
            w.fluid.drop(x, y, vx * 0.3f, vy * 0.3f, Fluid.WATER, e, World.NO_TEAM);
            sparkle(x, y, Bend.ICE[4]);
            return;
        }
        if (SOFT[m] || m == M_LEAF) {
            sparkle(x, y, m == M_FLOWER ? flowerColor(tn) : m == M_LEAF ? LEAF_PAL[0] : GRASS_PAL[1]);
            return;
        }
        if (free.size() >= MAX_FREE) return;
        Grain g = new Grain();
        g.x = x; g.y = y;
        g.vx = vx + (rnd.nextFloat() - 0.5f) * 0.6f; g.vy = vy + (rnd.nextFloat() - 0.5f) * 0.6f;
        g.home = (byte) e;
        g.mat = m == M_GRASS ? M_DIRT : m == M_CRYSTAL ? M_ROCK : m;
        g.tone = (byte) (tn & 3);
        free.add(g);
        if (m == M_CRYSTAL) sparkle(x, y, CRYSTAL_PAL[3]);
    }

    /** Ticks till frozen water at i thaws (0: it's not thawing, e.g. a natural icicle). */
    int thawLeft(int i) {
        if (cell[i] != TERRAIN || mat[i] != M_ICE) return 0;
        for (int j = 0; j < thawN; j++) if (thawList[j] == i) return Math.max(1, thawT[i]);
        return 0;
    }

    /** Frozen water at i thaws in t ticks. */
    void thawIn(int i, int t) {
        if (cell[i] != TERRAIN || mat[i] != M_ICE || t <= 0) return;
        thawT[i] = (short) Math.min(Short.MAX_VALUE, t);
        if (thawN == thawList.length) thawList = java.util.Arrays.copyOf(thawList, thawN * 2);
        thawList[thawN++] = i;
    }

    /** Lift a terrain cell out of the grid into a falling body (no debris, and no new check). */
    void lift(int i) {
        if (cell[i] != TERRAIN) return;
        terrainCount--;
        cell[i] = EMPTY;
        burnT[i] = 0;
        isle[i] = 0;
        wakeAround(i);
    }

    private void sparkle(float x, float y, int color) {
        World.Particle p = new World.Particle();
        p.x = x; p.y = y;
        p.vx = (rnd.nextFloat() - 0.5f) * 1.2f; p.vy = (rnd.nextFloat() - 0.5f) * 1.2f;
        p.gx = 0; p.gy = 0.05f;
        p.color = color;
        p.life = 14 + rnd.nextInt(10);
        w.parts.add(p);
    }

    /** Heat at (x, y): burnable terrain may catch fire, ice may melt. (Fire, flames, fireballs, lightning.) */
    void heat(float x, float y, float r) {
        if (terrainCount == 0 || w.terrainTough) return;
        int ri = (int) Math.ceil(r), cx = Math.round(x), cy = Math.round(y);
        for (int oy = -ri; oy <= ri; oy++)
            for (int ox = -ri; ox <= ri; ox++) {
                int px = cx + ox, py = cy + oy;
                if (!in(px, py)) continue;
                int i = py * gw + px;
                if (cell[i] != TERRAIN) continue;
                byte m = mat[i];
                if (BURNS[m] && burnT[i] == 0 && rnd.nextFloat() < 0.3f) ignite(i);
                else if (m == M_ICE && rnd.nextFloat() < 0.25f) melt(i);
            }
    }

    void ignite(int i) {
        if (w.terrainTough || cell[i] != TERRAIN || !BURNS[mat[i]] || burnT[i] > 0) return;
        tone[i] &= ~FROST;
        burnT[i] = (short) (BURN_TIME[mat[i]] * (0.7f + rnd.nextFloat() * 0.6f));
        if (burnN == burnList.length) burnList = java.util.Arrays.copyOf(burnList, burnN * 2);
        burnList[burnN++] = i;
    }

    /** Ice turning back into water. */
    void melt(int i) {
        if (cell[i] != TERRAIN || mat[i] != M_ICE) return;
        int e = home[i], x = i % gw, y = i / gw;
        remove(i);
        w.fluid.place(x, y, Fluid.WATER, e, 180 + rnd.nextInt(160), World.NO_TEAM, null);
    }

    /**
     * Cold at (x, y): water there freezes into ice (which thaws again after a
     * while), and plants frost over and turn brittle.
     */
    void freeze(float x, float y, float r) {
        if (cell == null) return;
        int ri = (int) Math.ceil(r), cx = Math.round(x), cy = Math.round(y);
        for (int oy = -ri; oy <= ri; oy++)
            for (int ox = -ri; ox <= ri; ox++) {
                if (ox * ox + oy * oy > r * r + 0.5f) continue;
                int px = cx + ox, py = cy + oy;
                if (!in(px, py)) continue;
                int i = py * gw + px;
                Fluid f = w.fluid;
                if (f.type != null && f.type[i] == Fluid.WATER && cell[i] == EMPTY) {
                    int e = f.home[i];
                    f.type[i] = Fluid.NONE;
                    placeTerrain(px, py, M_ICE, e, rnd.nextInt(3));
                    thawT[i] = (short) (450 + rnd.nextInt(400));
                    if (thawN == thawList.length) thawList = java.util.Arrays.copyOf(thawList, thawN * 2);
                    thawList[thawN++] = i;
                } else if (cell[i] == TERRAIN && BURNS[mat[i]]) {
                    burnT[i] = 0;                                // a fire there goes out
                    if (!w.terrainTough) tone[i] |= FROST;
                }
            }
    }

    private void stepThaw() {
        int k = 0;
        for (int j = 0; j < thawN; j++) {
            int i = thawList[j];
            if (cell[i] != TERRAIN || mat[i] != M_ICE) continue;
            if (--thawT[i] <= 0) { melt(i); continue; }
            thawList[k++] = i;
        }
        thawN = k;
    }

    /** Burning terrain: flames lick off it, fire spreads to what's next to it, water puts it out. */
    private void stepBurning() {
        int k = 0;
        Fluid f = w.fluid;
        for (int j = 0; j < burnN; j++) {
            int i = burnList[j];
            if (cell[i] != TERRAIN || burnT[i] <= 0) continue;
            int x = i % gw, y = i / gw;
            boolean wet = false;
            for (int d = 0; d < 4 && !wet; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                wet = in(nx, ny) && f.type != null && f.type[ny * gw + nx] == Fluid.WATER;
            }
            if (wet) {                                           // doused: steam, and the fire's out
                burnT[i] = 0;
                f.steam(x, y, 1, home[i]);
                continue;
            }
            if (rnd.nextInt(5) == 0) f.flames(x, y, 1, 0, 0, 0.2f, home[i]);
            for (int oy = -1; oy <= 1; oy++)
                for (int ox = -1; ox <= 1; ox++) {
                    int nx = x + ox, ny = y + oy;
                    if ((ox == 0 && oy == 0) || !in(nx, ny)) continue;
                    int n = ny * gw + nx;
                    if (cell[n] == TERRAIN) {
                        byte m = mat[n];
                        if (BURNS[m] && burnT[n] == 0 && rnd.nextFloat() < CATCH[m]) ignite(n);
                        else if (m == M_ICE && rnd.nextFloat() < 0.02f) melt(n);
                    }
                }
            if (--burnT[i] <= 0) { burnOut(i); continue; }
            burnList[k++] = i;
        }
        burnN = k;
    }

    /** It's burnt: grass leaves scorched dirt, wood falls as ash, plants are gone. */
    private void burnOut(int i) {
        byte m = mat[i];
        if (m == M_GRASS) { mat[i] = M_DIRT; dur[i] = (byte) DURABILITY[M_DIRT]; tone[i] = (byte) 3; return; }
        int e = home[i];
        remove(i);
        if ((m == M_WOOD && rnd.nextFloat() < 0.6f) || rnd.nextFloat() < 0.15f) {
            place(i, LOOSE, e, (byte) rnd.nextInt(2), World.NO_TEAM, 0);
            mat[i] = M_ASH;
        }
    }

    // ---- colours ----
    static final int[] DIRT_PAL = {0xFF6B4A2B, 0xFF7E5834, 0xFF5C3F25, 0xFF4A3A2C, 0xFF94693F};
    static final int[] GRASS_PAL = {0xFF2BA45A, 0xFF3BB868, 0xFF5EE885, 0xFF238A4A};
    static final int[] STONE_PAL = {0xFF6E6E78, 0xFF84848F, 0xFF5A5A64, 0xFF9A9AA6};
    static final int[] WOOD_PAL = {0xFF9A7040, 0xFFB8894F, 0xFF7E5A33, 0xFFCAA16A};
    static final int[] LEAF_PAL = {0xFF2E8B45, 0xFF3FA055, 0xFF25703A, 0xFF52B868};
    static final int[] ICE_PAL = {0xFF8FD0F6, 0xFFADE0FF, 0xFF7CC0EC, 0xFFD4F2FF};
    static final int[] STEEL_PAL = {0xFF9AA8B6, 0xFF7C8A98, 0xFF8A98A6, 0xFFB8C4D0};
    static final int[] ASH_PAL = {0xFF3C3632, 0xFF524A44, 0xFF2E2A27, 0xFF605852};
    static final int[] CRYSTAL_PAL = {0xFF9B6BFF, 0xFFB98CFF, 0xFF7A4FE0, 0xFFE4D2FF, 0xFF7FF4FF};
    static final int[] PETALS = {0xFFFF6FA8, 0xFFFFE066, 0xFF8FB8FF, 0xFFFF8A4A, 0xFFF4F4F8, 0xFFC08AFF};

    static int flowerColor(int tn) { return (tn & 7) == 7 ? 0xFFFFD84A : PETALS[(tn & 7) % PETALS.length]; }

    /** A terrain (or terrain-debris) cell's colour; `top` when nothing's above it. */
    int terrainColor(int i, boolean top) {
        if (burnT[i] > 0) {
            int f = (i * 7 + w.clock / 2) % 5;
            return Bend.FIRE_PAL[f < 2 ? 2 : f < 4 ? 3 : 4];
        }
        return colorOf(mat[i], tone[i], top, i);
    }

    /** The colour of a pixel of material m (tone tn), lit if `top`; `i` varies the patterns (steel rivets, crystal glints). */
    int colorOf(byte m, byte tn, boolean top, int i) {
        int v = tn & 3;
        int c;
        switch (m) {
            case M_CONCRETE: c = STEEL_PAL[top ? 3 : v % 2]; break;
            case M_GLASS: c = ICE_PAL[1]; break;
            case M_DIRT: c = (tn & 3) == 3 ? DIRT_PAL[3] : DIRT_PAL[top ? 4 : v % 3]; break;
            case M_GRASS: c = GRASS_PAL[top ? 2 : v % 2 == 0 ? 0 : 3]; break;
            case M_ROCK: c = STONE_PAL[top ? 3 : v % 3]; break;
            case M_WOOD: c = WOOD_PAL[top ? 3 : v % 3]; break;
            case M_LEAF: c = LEAF_PAL[top ? 3 : v % 3]; break;
            case M_BLADE: c = GRASS_PAL[v % 2 == 0 ? 1 : 2]; break;
            case M_STEM: c = GRASS_PAL[3]; break;
            case M_FLOWER: c = flowerColor(tn); break;
            case M_ICE: c = ICE_PAL[top ? 3 : v % 3]; break;
            case M_STEEL: c = (i % 5 == 0 && (i / Math.max(1, gw)) % 3 == 0) ? STEEL_PAL[3] : STEEL_PAL[top ? 3 : v % 3]; break;
            case M_ASH: c = ASH_PAL[top ? 3 : v % 3]; break;
            case M_CRYSTAL: {                                  // it glows, and glints now and then
                int g = ((i * 13) + w.clock / 5) % 23;
                c = g == 0 ? CRYSTAL_PAL[4] : g < 3 ? CRYSTAL_PAL[3] : CRYSTAL_PAL[top ? 1 : v % 3 == 2 ? 2 : v % 2];
                break;
            }
            default: c = color(false, tn, top);
        }
        if ((tn & FROST) != 0) c = mix(c, 0xFFD4F2FF, 0.55f);   // frosted over
        return c;
    }

    static int grainColor(Grain g) {
        int v = g.tone & 3;
        switch (g.mat) {
            case M_CONCRETE: return STEEL_PAL[v%3];
            case M_GLASS: case M_CRYSTAL: return ICE_PAL[1];
            case M_DIRT: return DIRT_PAL[v % 3];
            case M_ROCK: return STONE_PAL[v % 3];
            case M_WOOD: return WOOD_PAL[v % 3];
            case M_ASH: return ASH_PAL[v % 3];
            case M_GRASS: return GRASS_PAL[v % 2 == 0 ? 0 : 3];
            case M_LEAF: return LEAF_PAL[v % 3];
            default: return DIRT_PAL[0];
        }
    }

    static int mix(int a, int b, float k) {
        int r = Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // ============================================================ bending
    /** A boundary cell `a` cells along edge e (in the direction of World.T). */
    int[] boundary(int e, int a) {
        switch (e) {
            case World.BOTTOM: return new int[]{a, gh - 1};
            case World.RIGHT: return new int[]{gw - 1, gh - 1 - a};
            case World.TOP: return new int[]{gw - 1 - a, 0};
            default: return new int[]{0, a};
        }
    }

    int along(int e, float x, float y) {
        switch (e) {
            case World.BOTTOM: return Math.round(x);
            case World.RIGHT: return Math.round(gh - 1 - y);
            case World.TOP: return Math.round(gw - 1 - x);
            default: return Math.round(y);
        }
    }

    int edgeLen(int e) { return e == World.BOTTOM || e == World.TOP ? gw : gh; }

    /** A grain bent up from loose sand near (x, y) if there's any within reach, else torn out of the ground at (gx, gy). */
    Grain recruit(Ctl c, float x, float y, int reach, int e, float gx, float gy) {
        if (free.size() >= MAX_FREE) return null;
        int cx = Math.round(x), cy = Math.round(y), best = -1;
        float bd = Float.MAX_VALUE;
        if (looseCount > 0) {
            for (int k = 0; k < 40; k++) {                      // sample the neighbourhood rather than scan it all
                int sx = cx + rnd.nextInt(reach * 2 + 1) - reach, sy = cy + rnd.nextInt(reach * 2 + 1) - reach;
                if (!in(sx, sy)) continue;
                int i = sy * gw + sx;
                if (cell[i] != LOOSE) continue;
                float d = (sx - cx) * (sx - cx) + (sy - cy) * (sy - cy);
                if (d < bd) { bd = d; best = i; }
            }
        }
        Grain g = new Grain();
        if (best >= 0) {
            g.tone = tone[best];
            g.home = home[best];
            g.x = best % gw; g.y = best / gw;
            remove(best);
        } else {
            g.tone = (byte) rnd.nextInt(3);
            g.home = (byte) e;
            g.x = gx; g.y = gy;
        }
        g.mode = BOUND;
        g.ctl = c;
        free.add(g);
        return g;
    }

    Column column(Stick s, float px, float py, boolean attack) {
        Column c = new Column();
        c.edge = s.edge;
        c.team = s.team;
        c.attack = attack;
        c.H = attack ? 13 : 15;
        c.halfW = attack ? 2.8f : 3.4f;
        c.life = attack ? 140 : 230;
        int len = edgeLen(c.edge);
        int a = Math.max(4, Math.min(len - 5, along(c.edge, px, py)));
        int[] base = boundary(c.edge, a);
        c.bx = base[0]; c.by = base[1];
        int ux = -DX[c.edge], uy = -DY[c.edge], tx = TX[c.edge], ty = TY[c.edge];
        ArrayList<Integer> order = new ArrayList<>();
        for (int v = 0; v < c.H; v++) {
            float hw = c.halfW * (1 - 0.78f * v / c.H) + 0.3f;
            for (int u = 0; u <= 4; u++) {
                for (int sgn = 1; sgn >= -1; sgn -= 2) {
                    if (u == 0 && sgn < 0) continue;
                    if (u > hw) continue;
                    int x = c.bx + tx * u * sgn + ux * v, y = c.by + ty * u * sgn + uy * v;
                    if (in(x, y)) order.add(y * gw + x);
                }
            }
        }
        c.tgt = new int[order.size()];
        for (int i = 0; i < c.tgt.length; i++) c.tgt[i] = order.get(i);
        ctls.add(c);
        return c;
    }

    Clump clump(Stick s, float x, float y) {
        Clump c = new Clump();
        c.owner = s;
        c.team = s.team;
        c.edge = s.edge;
        c.cx = c.sx = x; c.cy = c.sy = y;
        ArrayList<int[]> slots = new ArrayList<>();
        for (int oy = -4; oy <= 4; oy++)
            for (int ox = -4; ox <= 4; ox++) if (ox * ox + oy * oy * 1.1f <= 13.5f) slots.add(new int[]{ox, oy});
        // fill from the middle outward so a half-made boulder is still round
        slots.sort((p, q) -> Integer.compare(p[0] * p[0] + p[1] * p[1], q[0] * q[0] + q[1] * q[1]));
        c.offX = new int[slots.size()]; c.offY = new int[slots.size()];
        for (int i = 0; i < slots.size(); i++) { c.offX[i] = slots.get(i)[0]; c.offY[i] = slots.get(i)[1]; }
        c.grains = new Grain[slots.size()];
        ctls.add(c);
        return c;
    }

    /** Pull a few more grains into the boulder: from piles nearby, else torn up out of the ground beneath. */
    void gather(Clump c, int n) {
        for (int k = 0; k < n && c.filled < c.grains.length; k++) {
            int a = along(c.edge, c.cx, c.cy) + rnd.nextInt(9) - 4;
            a = Math.max(0, Math.min(edgeLen(c.edge) - 1, a));
            int[] bnd = boundary(c.edge, a);
            Grain g = recruit(c, c.cx, c.cy, 16, c.edge, bnd[0], bnd[1]);
            if (g == null) return;
            g.slot = c.filled;
            c.grains[c.filled++] = g;
        }
    }

    /** Hurl the boulder on a ballistic arc at a target, leading it. */
    void hurl(Clump c, float tx, float ty, float tvx, float tvy) {
        float[] m = c.centroid();
        float g = 0.12f;
        c.gx = DX[c.edge] * g; c.gy = DY[c.edge] * g;
        float dist = (float) Math.hypot(tx - m[0], ty - m[1]);
        float t = Math.max(10, Math.min(40, dist / 4.6f));
        tx += tvx * t; ty += tvy * t;
        c.vx = (tx - m[0]) / t - 0.5f * c.gx * t;
        c.vy = (ty - m[1]) / t - 0.5f * c.gy * t;
        c.flying = true;
        for (int i = 0; i < c.filled; i++) {
            Grain gr = c.grains[i];
            if (gr == null || gr.ctl != c) continue;
            gr.mode = FLY;
            gr.vx = c.vx; gr.vy = c.vy;
        }
    }

    /** Let a boulder go: its grains scatter and fall as loose sand. */
    void drop(Clump c, float vx, float vy, float scatter) {
        for (int i = 0; i < c.filled; i++) {
            Grain g = c.grains[i];
            if (g == null || g.ctl != c) continue;
            g.mode = FREE;
            g.ctl = null;
            g.vx = vx * (0.5f + rnd.nextFloat() * 0.4f) + (rnd.nextFloat() - 0.5f) * scatter;
            g.vy = vy * (0.5f + rnd.nextFloat() * 0.4f) + (rnd.nextFloat() - 0.5f) * scatter;
        }
        c.done = true;
    }

    SandWave wave(Stick s, int dir) {
        SandWave v = new SandWave();
        v.edge = s.edge;
        v.dir = dir;
        v.team = s.team;
        v.front = along(s.edge, s.body.feetX(), s.body.feetY()) + dir * 4;
        ctls.add(v);
        return v;
    }

    // ============================================================ drawing
    /** Every grain is one pixel: packed earth in rock tones, loose sand in sand tones, lit where it faces up. */
    void render() {
        if (gw == 0) return;
        if (looseCount + heldCount + terrainCount > 0) {
            for (int y = 0; y < gh; y++) {
                int row = y * gw;
                for (int x = 0; x < gw; x++) {
                    byte c = cell[row + x];
                    if (c == EMPTY || c == BODY) continue;
                    int i = row + x, e = home[i];
                    int ux = x - DX[e], uy = y - DY[e];
                    boolean top = !in(ux, uy) || !isSolid(uy * gw + ux);
                    if (c == TERRAIN || mat[i] != M_SAND) w.put(x, y, terrainColor(i, top));
                    else w.put(x, y, color(c == HELD, tone[i], top));
                }
            }
        }
        topple.render();
        for (Grain g : free) {
            if (g.mat != M_SAND) { w.put(Math.round(g.x), Math.round(g.y), grainColor(g)); continue; }
            boolean rocky = (g.tone & ROCKY) != 0 || g.mode != FREE;
            w.put(Math.round(g.x), Math.round(g.y), color(rocky, g.tone, g.mode == FLY));
        }
    }

    static int color(boolean packed, byte tn, boolean lit) {
        int v = tn & 3;
        if (packed || (tn & ROCKY) != 0) return Bend.ROCK[Math.min(5, 2 + v % 3 + (lit ? 1 : 0))];
        return Bend.SAND[Math.min(4, 1 + v % 3 + (lit ? 1 : 0))];
    }

    // ============================================================ types
    static final class Grain {
        float x, y, vx, vy, tx, ty;
        byte home, tone, mat;
        int mode = FREE, age, slot;
        boolean sink, gone, landed;
        Ctl ctl;
    }

    abstract static class Ctl {
        Stick owner = World.src;                 // the earthbender, for kill credit and level damage
        boolean done;
        int team, edge;
        abstract void tick(Sand s);
        void arrive(Sand s, Grain g) { }
    }

    /**
     * A stalagmite: a tapered spike of packed grains on a surface. A shield is
     * built from grains pulled out of nearby piles or the ground; an attack
     * spike grows straight up out of the earth, row by row, fast, carrying
     * whoever's standing over it up with it.
     */
    static final class Column extends Ctl {
        int bx, by, H, life, t, nextT, inFlight, top;
        float halfW;
        boolean attack;
        int[] tgt;
        final HashSet<Object> hit = new HashSet<>();

        @Override
        void tick(Sand s) {
            t++;
            int rate = attack ? 9 : 5;
            int ux = -DX[edge], uy = -DY[edge], tx = TX[edge], ty = TY[edge];
            for (int r = 0; r < rate && nextT < tgt.length; r++) {
                int i = tgt[nextT++];
                int x = i % s.gw, y = i / s.gw;
                int v = (x - bx) * ux + (y - by) * uy;
                if (s.cell[i] == HELD) continue;
                if (s.cell[i] == LOOSE) { s.remove(i); }            // packs the sand already there
                if (attack) {
                    s.place(i, HELD, edge, (byte) s.rnd.nextInt(3), team, life - t);
                    top = Math.max(top, v);
                } else {
                    int u = (x - bx) * tx + (y - by) * ty;
                    int a = s.along(edge, bx, by) + u + s.rnd.nextInt(7) - 3;
                    a = Math.max(0, Math.min(s.edgeLen(edge) - 1, a));
                    int[] g0 = s.boundary(edge, a);
                    Grain g = s.recruit(this, x, y, 14, edge, g0[0], g0[1]);
                    if (g == null) { s.place(i, HELD, edge, (byte) s.rnd.nextInt(3), team, life - t); continue; }
                    g.tx = x; g.ty = y; g.slot = i;
                    inFlight++;
                }
            }
            if (attack && t <= 16) launch(s);
            if (nextT >= tgt.length && inFlight <= 0) done = true;
            if (t > 70) done = true;
        }

        @Override
        void arrive(Sand s, Grain g) {
            inFlight--;
            g.gone = true;
            int i = g.slot;
            if (s.cell[i] == EMPTY) s.place(i, HELD, edge, g.tone, team, Math.max(20, life - t));
            else { g.gone = false; g.mode = FREE; g.ctl = null; }
        }

        /** Whoever stands over a rising spike gets thrown off its tip. */
        private void launch(Sand s) {
            float ux = -DX[edge], uy = -DY[edge], tx = TX[edge], ty = TY[edge];
            for (Stick o : s.w.men) {
                if (o.dead || o.team == team || hit.contains(o)) continue;
                for (int j = 0; j < StickBody.N; j++) {
                    float rx = o.body.x[j] - bx, ry = o.body.y[j] - by;
                    float u = rx * tx + ry * ty, v = rx * ux + ry * uy;
                    if (Math.abs(u) <= halfW + 1.5f && v >= -1 && v <= top + 2) {
                        hit.add(o);
                        o.attached = false;
                        o.body.airborne = StickBody.AIRBORNE_GRACE;
                        s.w.hurtMan(o, ux * 2.9f + tx * (u >= 0 ? 0.6f : -0.6f), uy * 2.9f + ty * (u >= 0 ? 0.6f : -0.6f),
                                Bend.DMG_SPIKE, false, true);
                        break;
                    }
                }
            }
            for (Slime sl : s.w.slimes) {
                if (hit.contains(sl) || sl.floor != edge) continue;
                float u = (sl.x - bx) * tx + (sl.y - by) * ty;
                if (Math.abs(u) <= halfW + 2) { hit.add(sl); sl.hit(Bend.DMG_SPIKE, ux, uy); }
            }
        }
    }

    /**
     * A boulder of bent grains. While lifted, each grain is pulled to its own
     * slot around a centre the bender moves with his hands. Once thrown it's
     * one ballistic body held together by cohesion, until it hits something
     * and bursts back into loose grains.
     */
    static final class Clump extends Ctl {
        float cx, cy, sx, sy, vx, vy, gx, gy;
        int[] offX, offY;
        Grain[] grains;
        int filled, t;
        boolean flying;
        Stick owner;

        float[] centroid() {
            float x = 0, y = 0;
            int n = 0;
            for (int i = 0; i < filled; i++) {
                Grain g = grains[i];
                if (g == null || g.ctl != this) continue;
                x += g.x; y += g.y; n++;
            }
            return n == 0 ? new float[]{cx, cy} : new float[]{x / n, y / n};
        }

        @Override
        void tick(Sand s) {
            t++;
            if (!flying) {
                for (int i = 0; i < filled; i++) {
                    Grain g = grains[i];
                    if (g == null || g.ctl != this) continue;
                    g.tx = cx + offX[i]; g.ty = cy + offY[i];
                }
                if (owner == null || owner.dead || owner.held != this) s.drop(this, 0, 0, 1.5f);
                return;
            }
            // flight: gravity on the whole, cohesion holding each grain to its slot round the centre
            vx += gx; vy += gy;
            float[] m = centroid();
            for (int i = 0; i < filled; i++) {
                Grain g = grains[i];
                if (g == null || g.ctl != this) continue;
                g.vx = vx + (m[0] + offX[i] - g.x) * 0.25f;
                g.vy = vy + (m[1] + offY[i] - g.y) * 0.25f;
            }
            // look ahead along this tick's path for anything to smash into
            int n = Math.max(1, (int) Math.ceil(Math.hypot(vx, vy)));
            for (int k = 1; k <= n; k++) {
                float px = m[0] + vx * k / n, py = m[1] + vy * k / n;
                if (impactAt(s, px, py)) return;
            }
            if (t > 160) s.drop(this, vx, vy, 1.5f);
        }

        private boolean impactAt(Sand s, float px, float py) {
            World w = s.w;
            float mass = filled / (float) grains.length;
            int dmg = Math.max(2, Math.round(Bend.DMG_ROCK * mass));
            boolean hit = false;
            Stick o = w.manHitAt(px, py, team, 4f, null);
            if (o != null) { w.hurtMan(o, vx * 0.35f, vy * 0.35f, dmg, false, true); hit = true; }
            if (!hit) for (Slime sl : w.slimes) {
                if (Math.hypot(sl.cx() - px, sl.cy() - py) < 5) {
                    float l = Math.max(0.1f, (float) Math.hypot(vx, vy));
                    sl.hit(dmg, vx / l, vy / l);
                    hit = true;
                    break;
                }
            }
            if (!hit) for (World.Bat b : w.bats) if (b.hp > 0 && Math.hypot(b.x - px, b.y - py) < 5) { b.damage(dmg); hit = true; break; }
            if (!hit && (w.bend.blockerAt(px, py, team) != null || w.bend.shieldAt(px, py, team) != null)) {
                w.bend.blocks(px, py, team, 4);
                hit = true;
            }
            if (!hit) {
                for (int oy = -3; oy <= 3 && !hit; oy++)
                    for (int ox = -3; ox <= 3 && !hit; ox++)
                        if (ox * ox + oy * oy <= 10 && s.solidFor(px + ox, py + oy, team) && !ownGrain(s, px + ox, py + oy)) hit = true;
            }
            if (!hit && (px < 1 || py < 1 || px > s.gw - 2 || py > s.gh - 2)) hit = true;
            if (!hit) return false;
            s.blast(px, py, 3.5f, 1.6f);                           // the sand it hits sprays too
            s.drop(this, vx * 0.6f, vy * 0.6f, 2.4f);
            return true;
        }

        private boolean ownGrain(Sand s, float x, float y) { return false; }
    }

    /**
     * A sand wave: the ground itself rises and falls as the crest travels.
     * Grains in each column are lifted to the wave's height as it arrives
     * (taking any loose sand already lying there, so it pushes piles along),
     * nudged forward, and let fall as it passes, mostly sinking back in.
     */
    static final class SandWave extends Ctl {
        int dir, t, life = 60;
        float front, speed = 2.1f;
        final HashMap<Integer, Grain[]> cols = new HashMap<>();
        final HashSet<Object> hit = new HashSet<>();

        float amp() { return 8f * Math.min(1, t / 8f) * Math.min(1, (life - t) / 10f); }

        float profile(float rel) {                 // rel > 0 ahead of the crest: steep front, long back
            float sig = rel > 0 ? 2.6f : 5f;
            return (float) Math.exp(-(rel * rel) / (2 * sig * sig));
        }

        @Override
        void tick(Sand s) {
            t++;
            front += speed * dir;
            int len = s.edgeLen(edge);
            boolean end = t >= life || front < 1 || front > len - 2;
            int ux = -DX[edge], uy = -DY[edge], tx = TX[edge], ty = TY[edge];
            float amp = amp();
            // a wall of foreign packed earth (or ice) in the way breaks the wave on it
            int[] fb = s.boundary(edge, Math.max(0, Math.min(len - 1, Math.round(front + dir * 2))));
            for (int k = 0; k < 6 && !end; k++) {
                float x = fb[0] + ux * k, y = fb[1] + uy * k;
                int i = s.idx(x, y);
                if ((i >= 0 && s.cell[i] == HELD && s.team[i] != team) || s.w.bend.blockerAt(x, y, team) != null) {
                    s.blast(x, y, 3, 2.2f);
                    end = true;
                }
            }
            if (!end) {
                int lo = Math.round(front) - 14 * dir, hi = Math.round(front) + 8 * dir;
                for (int a = Math.min(lo, hi); a <= Math.max(lo, hi); a++) {
                    if (a < 0 || a >= len) continue;
                    float rel = (a - front) * dir;
                    int h = Math.round(amp * profile(rel));
                    Grain[] col = cols.get(a);
                    if (col == null) { col = new Grain[10]; cols.put(a, col); }
                    int[] b = s.boundary(edge, a);
                    float push = profile(rel) * 1.5f * dir;
                    for (int k = 0; k < col.length; k++) {
                        if (k < h) {
                            if (col[k] == null) {
                                Grain g = s.recruit(this, b[0] + ux * k, b[1] + uy * k, 2, edge, b[0], b[1]);
                                if (g == null) break;
                                col[k] = g;
                            }
                            col[k].tx = b[0] + ux * k + tx * push;
                            col[k].ty = b[1] + uy * k + ty * push;
                        } else if (col[k] != null) {
                            release(col[k], tx * dir, ty * dir, ux, uy);
                            col[k] = null;
                        }
                    }
                }
                // anything caught by the crest is thrown up and forward
                for (Stick o : s.w.men) {
                    if (o.dead || o.team == team || hit.contains(o) || (o.attached && o.edge != edge)) continue;
                    float oa = s.along(edge, o.body.feetX(), o.body.feetY());
                    float rel = (oa - front) * dir;
                    int[] b = s.boundary(edge, Math.max(0, Math.min(len - 1, Math.round(oa))));
                    float hgt = (o.body.feetX() - b[0]) * ux + (o.body.feetY() - b[1]) * uy;
                    if (rel > -3 && rel < 4 && hgt < amp + 3) {
                        hit.add(o);
                        o.attached = false;
                        o.body.airborne = StickBody.AIRBORNE_GRACE;
                        s.w.hurtMan(o, ux * 2.6f + tx * dir * 1.2f, uy * 2.6f + ty * dir * 1.2f, Bend.DMG_WAVE, false, true);
                    }
                }
                for (Slime sl : s.w.slimes) {
                    if (hit.contains(sl) || sl.floor != edge) continue;
                    float rel = (s.along(edge, sl.x, sl.y) - front) * dir;
                    if (rel > -3 && rel < 4) { hit.add(sl); sl.hit(Bend.DMG_WAVE, tx * dir * 0.5f + ux, ty * dir * 0.5f + uy); }
                }
                // columns the wave has left behind drop what they hold
                java.util.Iterator<java.util.Map.Entry<Integer, Grain[]>> it = cols.entrySet().iterator();
                while (it.hasNext()) {
                    java.util.Map.Entry<Integer, Grain[]> en = it.next();
                    if ((en.getKey() - front) * dir < -14) {
                        for (Grain g : en.getValue()) if (g != null) release(g, tx * dir, ty * dir, ux, uy);
                        it.remove();
                    }
                }
            }
            if (end) {
                for (Grain[] col : cols.values()) for (Grain g : col) if (g != null) release(g, tx * dir * 2, ty * dir * 2, ux, uy);
                cols.clear();
                done = true;
            }
        }

        private void release(Grain g, float fx, float fy, float ux, float uy) {
            g.mode = FREE;
            g.ctl = null;
            g.sink = true;                                   // most of it goes back into the ground
            g.vx = fx * 1.2f + ux * 0.4f;
            g.vy = fy * 1.2f + uy * 0.4f;
        }
    }

    // ============================================================ floating islands
    /** Start laying down a floating island (every terrain cell placed until endIsle belongs to it). */
    Isle beginIsle(Random r) {
        Isle a = new Isle();
        a.id = (short) (isles.size() + 1);
        // a slow, gentle loop: a few percent of the screen each way, a minute or so round
        a.ax = gw * (0.03f + r.nextFloat() * 0.035f);
        a.ay = gh * (0.012f + r.nextFloat() * 0.02f);
        a.px = 2600 + r.nextInt(2400);
        a.py = 1900 + r.nextInt(2000);
        a.phx = r.nextFloat() * 6.28f;
        a.phy = r.nextFloat() * 6.28f;
        curIsle = a;
        isles.add(a);
        return a;
    }

    void endIsle() { curIsle = null; }

    /**
     * A floating island drifting on its own slow loop. It moves whole, one
     * pixel at a time, carrying whoever's standing on it, and waits when
     * something solid is in the way.
     */
    static final class Isle {
        short id;
        float ax, ay, phx, phy;
        int px, py, t, ox, oy;                 // loop periods (ticks), age, how far it's moved
        int[] cells = new int[256];
        int n;

        void add(int i) {
            if (n == cells.length) cells = java.util.Arrays.copyOf(cells, n * 2);
            cells[n++] = i;
            // (s.isle is set by the caller below)
        }

        void tick(Sand s) {
            t++;
            if (s.w.terrainDrift == 0) return;
            float sp = s.w.terrainDrift;
            int tx = Math.round(ax * (float) Math.sin(t * sp * 6.2832f / px + phx));
            int ty = Math.round(ay * (float) Math.sin(t * sp * 6.2832f / py + phy));
            if (tx != ox) { int d = tx > ox ? 1 : -1; if (s.shiftIsle(this, d, 0)) ox += d; }
            else if (ty != oy) { int d = ty > oy ? 1 : -1; if (s.shiftIsle(this, 0, d)) oy += d; }
        }
    }

    /** Move a whole island one pixel. False (and nothing moves) if it's blocked. */
    boolean shiftIsle(Isle a, int dx, int dy) {
        int k = 0;
        for (int j = 0; j < a.n; j++) {
            int i = a.cells[j];
            if (cell[i] == TERRAIN && isle[i] == a.id) a.cells[k++] = i;
        }
        a.n = k;
        if (k == 0) return false;
        int d = dx + dy * gw;
        for (int j = 0; j < k; j++) {
            int i = a.cells[j], x = i % gw + dx, y = i / gw + dy;
            if (!in(x, y)) return false;
            int t = i + d;
            if (cell[t] == EMPTY || isle[t] == a.id || cell[t] == LOOSE || isSoft(t)) continue;
            return false;                                       // a hill, another island, a bender's wall
        }
        w.carry(a.id, dx, dy);                                  // riders first, while they can still see it under them
        // lift it out...
        byte[] cm = new byte[k], ct = new byte[k], ch = new byte[k], cd = new byte[k];
        short[] cb = new short[k];
        int burning = 0;
        for (int j = 0; j < k; j++) {
            int i = a.cells[j];
            cm[j] = mat[i]; ct[j] = tone[i]; ch[j] = home[i]; cd[j] = dur[i]; cb[j] = burnT[i];
            if (cb[j] > 0) burning++;
            cell[i] = EMPTY; isle[i] = 0; burnT[i] = 0;
        }
        if (burning > 0) {                                      // its fires move with it
            int q = 0;
            for (int j = 0; j < burnN; j++) { int i = burnList[j]; if (cell[i] == TERRAIN) burnList[q++] = i; }
            burnN = q;
        }
        // ...and set it down one pixel over, nudging aside loose sand and crushing flowers in the way
        for (int j = 0; j < k; j++) {
            int t = a.cells[j] + d;
            if (cell[t] == LOOSE) {
                int x2 = t % gw + dx, y2 = t / gw + dy;
                if (in(x2, y2) && cell[y2 * gw + x2] == EMPTY) {
                    int u = y2 * gw + x2;
                    cell[u] = LOOSE; home[u] = home[t]; tone[u] = tone[t]; team[u] = team[t]; mat[u] = mat[t]; isle[u] = 0;
                    still[u] = 0; activate(u);
                    cell[t] = EMPTY;
                } else { toGrain(t, dx * 0.8f, dy * 0.8f); }
            } else if (cell[t] != EMPTY) remove(t);              // a flower (its own cells were lifted already)
            cell[t] = TERRAIN; mat[t] = cm[j]; tone[t] = ct[j]; home[t] = ch[j]; dur[t] = cd[j]; burnT[t] = cb[j];
            team[t] = (byte) World.NO_TEAM; isle[t] = a.id;
            a.cells[j] = t;
            if (cb[j] > 0) {
                if (burnN == burnList.length) burnList = java.util.Arrays.copyOf(burnList, burnN * 2);
                burnList[burnN++] = t;
            }
        }
        w.fluid.shiftSprings(a.id, dx, dy);
        for (int j = 0; j < k; j++) wakeAround(a.cells[j] - d);
        return true;
    }

    // ============================================================ picking up terrain
    /**
     * Pick up everything in a circle of radius r round (x, y): loose sand and
     * terrain (not steel or ice; nothing but sand when terrain is tough), and
     * any grains flying there. Plants in it are torn to bits. Returns null if
     * there was nothing to take.
     */
    Hand grab(float x, float y, int r) {
        if (cell == null || r <= 0) return null;
        Hand h = new Hand();
        h.owner = null;
        h.team = World.NO_TEAM;
        h.hx = h.lx = x; h.hy = h.ly = y;
        int cx = Math.round(x), cy = Math.round(y);
        boolean tough = w.terrainTough;
        for (int oy = -r; oy <= r; oy++)
            for (int ox = -r; ox <= r; ox++) {
                if (ox * ox + oy * oy > r * r + r * 0.6f) continue;
                int px = cx + ox, py = cy + oy;
                if (!in(px, py)) continue;
                int i = py * gw + px;
                byte c = cell[i];
                if (c == EMPTY || c == BODY) continue;
                byte m = mat[i];
                if (c == TERRAIN) {
                    if (tough || m == M_STEEL || m == M_ICE) continue;
                    if (SOFT[m]) { breakCell(i, 0, 0); continue; }
                }
                if (free.size() >= MAX_FREE) break;
                byte tn = tone[i];
                if (c == HELD) tn |= ROCKY;
                int e = home[i];
                remove(i);
                Grain g = new Grain();
                g.x = px; g.y = py;
                g.home = (byte) e;
                g.tone = (byte) (tn & ~FROST);
                g.mat = m;
                h.take(g, ox, oy);
                free.add(g);
            }
        for (Grain g : free) {                                  // and catch what's flying past
            if (g.ctl != null || g.mode != FREE) continue;
            float ox = g.x - x, oy = g.y - y;
            if (ox * ox + oy * oy > r * r) continue;
            h.take(g, Math.round(ox), Math.round(oy));
        }
        if (h.n == 0) return null;
        ctls.add(h);
        hand = h;
        return h;
    }

    /** Is there anything to pick up within r of (x, y)? */
    boolean grabbable(float x, float y, int r) {
        if (cell == null || looseCount + heldCount + terrainCount == 0) return false;
        int cx = Math.round(x), cy = Math.round(y);
        for (int oy = -r; oy <= r; oy++)
            for (int ox = -r; ox <= r; ox++) {
                int px = cx + ox, py = cy + oy;
                if (!in(px, py)) continue;
                int i = py * gw + px;
                if (grabCell(i)) return true;
            }
        return false;
    }

    /** Could a hand pick this cell up? (Sand, a bender's earth, or terrain that isn't tough, steel, ice or a plant.) */
    boolean grabCell(int i) {
        byte c = cell[i];
        if (c == LOOSE || c == HELD) return true;
        return c == TERRAIN && !w.terrainTough && mat[i] != M_STEEL && mat[i] != M_ICE && !SOFT[mat[i]];
    }

    /**
     * Earth in your hand: each grain is pulled to its place round the pointer.
     * Let go and it's thrown with the pointer's speed, knocking over whatever
     * it hits on the way.
     */
    static final class Hand extends Ctl {
        float hx, hy, lx, ly, vx, vy;
        Grain[] gs = new Grain[64];
        int[] offX = new int[64], offY = new int[64];
        int n, flyT = -1;
        final HashSet<Object> hit = new HashSet<>();

        void take(Grain g, int ox, int oy) {
            if (n == gs.length) {
                gs = java.util.Arrays.copyOf(gs, n * 2);
                offX = java.util.Arrays.copyOf(offX, n * 2);
                offY = java.util.Arrays.copyOf(offY, n * 2);
            }
            g.mode = BOUND;
            g.ctl = this;
            g.vx = g.vy = 0;
            gs[n] = g; offX[n] = ox; offY[n] = oy;
            n++;
        }

        boolean holding() { return flyT < 0 && !done; }

        void moveTo(float x, float y) { hx = x; hy = y; }

        /** Let go: everything flies off with the pointer's speed. */
        void release(Sand s) {
            if (flyT >= 0) return;
            flyT = 0;
            float sp = (float) Math.hypot(vx, vy), cap = 9;
            float k = sp > cap ? cap / sp : 1;
            for (int i = 0; i < n; i++) {
                Grain g = gs[i];
                if (g.ctl != this) continue;
                g.mode = FREE;
                g.age = 0;
                g.vx = vx * k * (0.85f + s.rnd.nextFloat() * 0.3f) + (s.rnd.nextFloat() - 0.5f) * 0.5f;
                g.vy = vy * k * (0.85f + s.rnd.nextFloat() * 0.3f) + (s.rnd.nextFloat() - 0.5f) * 0.5f;
            }
            if (s.hand == this) s.hand = null;
        }

        @Override
        void tick(Sand s) {
            if (flyT < 0) {
                vx = vx * 0.5f + (hx - lx) * 0.5f;
                vy = vy * 0.5f + (hy - ly) * 0.5f;
                lx = hx; ly = hy;
                for (int i = 0; i < n; i++) {
                    Grain g = gs[i];
                    if (g.ctl != this) continue;
                    g.tx = hx + offX[i]; g.ty = hy + offY[i];
                }
                return;
            }
            // thrown: anything the clump flies into gets knocked about
            if (++flyT > 70) { finish(); return; }
            float mx = 0, my = 0, mvx = 0, mvy = 0;
            int m = 0;
            for (int i = 0; i < n; i++) {
                Grain g = gs[i];
                if (g.ctl != this || g.landed) continue;
                mx += g.x; my += g.y; mvx += g.vx; mvy += g.vy; m++;
            }
            if (m == 0) { finish(); return; }
            mx /= m; my /= m; mvx /= m; mvy /= m;
            float sp = (float) Math.hypot(mvx, mvy);
            if (sp < 2.2f) return;
            float rad = 2.5f + (float) Math.sqrt(m) * 0.45f;
            int dmg = Math.max(1, Math.min(8, m / 25));
            World w = s.w;
            World.src = null;
            for (Stick o : w.men) {
                if (o.dead || hit.contains(o) || o.body.dragJoint >= 0) continue;
                for (int j = 0; j < StickBody.N; j++) {
                    if (Math.abs(o.body.x[j] - mx) < rad && Math.abs(o.body.y[j] - my) < rad) {
                        hit.add(o);
                        w.hurtMan(o, mvx * 0.35f, mvy * 0.35f, dmg, false, true);
                        break;
                    }
                }
            }
            for (Slime sl : w.slimes) {
                if (hit.contains(sl) || Math.hypot(sl.cx() - mx, sl.cy() - my) > rad + 2) continue;
                hit.add(sl);
                sl.hit(dmg, mvx / sp, mvy / sp);
            }
            for (World.Bat b : w.bats) {
                if (hit.contains(b) || b.hp <= 0 || Math.hypot(b.x - mx, b.y - my) > rad + 2) continue;
                hit.add(b);
                b.damage(dmg);
            }
        }

        private void finish() {
            for (int i = 0; i < n; i++) if (gs[i].ctl == this) gs[i].ctl = null;
            done = true;
        }
    }
}
