package com.seth.stickranger;

import java.util.ArrayList;
import java.util.Random;

/**
 * Falling-sand liquids and fire, on a grid of their own laid over the sand.
 *
 *  - WATER falls toward its own surface, slides off slopes and flows sideways
 *    into puddles, then soaks away after a few seconds.
 *  - STEAM rises away from its surface, drifting, and thins out.
 *  - FIRE (burning embers) settles like powder and burns for a while. It
 *    hurts stickmen and slimes of other teams standing in it.
 *  - FLAME is fire as pixels: each one rises and flickers on its own short,
 *    random lifespan, cooling from white-yellow to orange, red and smoke.
 *    Fire attacks break into it when they hit or burn out.
 *
 * Fire touching water turns both into steam. Sand and walls are solid to all
 * of it; sand landing in a puddle pushes the water up out of the way.
 *
 * Bits flying through the air (a burst water ball, falling embers) are free
 * Drops with real velocity; they join the grid where they land.
 */
final class Fluid {
    static final byte NONE = 0, WATER = 1, STEAM = 2, FIRE = 3, FLAME = 4, BLUE_FLAME = 5;
    static final int MAX_CELLS = 2600, MAX_DROPS = 900;
    static final int[] DX = Sand.DX, DY = Sand.DY, TX = Sand.TX, TY = Sand.TY;

    // colours
    static final int[] WATER_PAL = {0xFF1C4F96, 0xFF2F78C8, 0xFF3F9CE8, 0xFF8FD8FF};
    static final int STEAM_RGB = 0xE8F0F6;

    final World w;
    final Random rnd;
    int gw, gh;
    byte[] type, home;
    short[] life;
    byte[] team;
    Stick[] owner;
    int[] stamp;
    int[] occ = new int[1024], nextOcc = new int[1024];
    int occN, tickNo;
    final ArrayList<Drop> drops = new ArrayList<>();

    Fluid(World w) {
        this.w = w;
        this.rnd = w.rnd;
    }

    void resize(int W, int H) {
        if (W == gw && H == gh) return;
        gw = W;
        gh = H;
        int n = W * H;
        type = new byte[n]; home = new byte[n]; life = new short[n]; team = new byte[n];
        owner = new Stick[n];
        stamp = new int[n];
        occN = 0;
        drops.clear();
    }

    /** All water, steam and fire gone (a new round). */
    void clearAll() {
        int w0 = gw, h0 = gh;
        gw = gh = -1;
        resize(w0, h0);
    }

    boolean in(int x, int y) { return x >= 0 && y >= 0 && x < gw && y < gh; }

    int idx(float x, float y) {
        int cx = Math.round(x), cy = Math.round(y);
        return in(cx, cy) ? cy * gw + cx : -1;
    }

    byte at(float x, float y) {
        int i = idx(x, y);
        return i < 0 ? NONE : type[i];
    }

    int count() { return occN + drops.size(); }

    /** Sand or a wall in this cell? */
    boolean solid(int x, int y) {
        int i = y * gw + x;
        if (w.sand.cell != null && i < w.sand.cell.length && w.sand.isSolid(i)) return true;
        return !w.bend.barriers.isEmpty() && w.bend.blockerAt(x, y, World.NO_TEAM) != null;
    }

    boolean free(int x, int y) {
        return in(x, y) && type[y * gw + x] == NONE && !solid(x, y);
    }

    // ============================================================ adding
    /** Put a cell straight into the grid (if there's room). */
    boolean place(int x, int y, byte t, int e, int lifeTicks, int tm, Stick own) {
        if (!in(x, y) || occN >= MAX_CELLS) return false;
        int i = y * gw + x;
        if (type[i] != NONE || solid(x, y)) return false;
        type[i] = t;
        home[i] = (byte) e;
        life[i] = (short) Math.min(Short.MAX_VALUE, lifeTicks);
        team[i] = (byte) tm;
        owner[i] = own;
        stamp[i] = tickNo;
        push(i);
        return true;
    }

    private void push(int i) {
        if (occN == occ.length) occ = java.util.Arrays.copyOf(occ, occN * 2);
        occ[occN++] = i;
    }

    /** Throw a free drop of water, steam or fire into the air. */
    Drop drop(float x, float y, float vx, float vy, byte t, int e, int tm) {
        if (drops.size() >= MAX_DROPS) return null;
        Drop d = new Drop();
        d.x = x; d.y = y; d.vx = vx; d.vy = vy;
        d.type = t;
        d.home = (byte) e;
        d.team = tm;
        drops.add(d);
        return d;
    }

    /** A puff of steam boiling off at (x, y), rising from surface e. */
    void steam(float x, float y, int n, int e) {
        for (int k = 0; k < n; k++) {
            drop(x + (rnd.nextFloat() - 0.5f) * 3, y + (rnd.nextFloat() - 0.5f) * 3,
                    (rnd.nextFloat() - 0.5f) * 0.8f - DX[e] * (0.3f + rnd.nextFloat() * 0.5f),
                    (rnd.nextFloat() - 0.5f) * 0.8f - DY[e] * (0.3f + rnd.nextFloat() * 0.5f), STEAM, e, World.NO_TEAM);
        }
    }

    /**
     * Heat at (x, y), from a flame or a fireball: water there boils into steam.
     * Returns true if there was water to boil.
     */
    boolean heat(float x, float y, float r) { return heat(x, y, r, true); }

    boolean heat(float x, float y, float r, boolean drops) {
        w.sand.heat(x, y, r);                       // grass and wood catch fire, ice melts
        int cx = Math.round(x), cy = Math.round(y), ri = (int) Math.ceil(r);
        boolean any = false;
        for (int oy = -ri; oy <= ri; oy++)
            for (int ox = -ri; ox <= ri; ox++) {
                if (ox * ox + oy * oy > r * r + 0.5f) continue;
                int px = cx + ox, py = cy + oy;
                if (!in(px, py)) continue;
                int i = py * gw + px;
                if (type[i] == WATER) { toSteam(i); any = true; }
            }
        if (drops) for (Drop d : this.drops) {
            if (d.type == WATER && Math.abs(d.x - x) <= r && Math.abs(d.y - y) <= r) { d.type = STEAM; d.life = 0; any = true; }
        }
        return any;
    }

    /** Water at (x, y) puts out what's there (a fireball dies in a puddle). */
    boolean wet(float x, float y) {
        if (at(x, y) == WATER) return true;
        for (Drop d : drops) if (d.type == WATER && Math.abs(d.x - x) < 1.5f && Math.abs(d.y - y) < 1.5f) return true;
        return false;
    }

    private void toSteam(int i) {
        type[i] = STEAM;
        life[i] = (short) (40 + rnd.nextInt(40));
        team[i] = (byte) World.NO_TEAM;
        owner[i] = null;
    }

    // ============================================================ simulation
    void tick() {
        if (gw == 0) return;
        tickNo++;
        if (occN == 0) { tickDrops(); burnThings(); return; }
        int n = occN;
        int[] cur = occ;
        occ = nextOcc;
        nextOcc = cur;
        occN = 0;
        // alternate the sweep so water doesn't always flow the same way first
        boolean fwd = (tickNo & 1) == 0;
        for (int k = 0; k < n; k++) {
            int i = cur[fwd ? k : n - 1 - k];
            if (type[i] == NONE) continue;
            if (stamp[i] == tickNo) continue;          // moved here this tick: already in the new list
            int j = step(i);
            if (j >= 0) { stamp[j] = tickNo; push(j); }
        }
        tickDrops();                                       // landing drops join the new list
        burnThings();
    }

    /** One tick for one cell. Returns where it is now, or -1 if it's gone. */
    private int step(int i) {
        int x = i % gw, y = i / gw, e = home[i];
        byte t = type[i];
        if (--life[i] <= 0) { clear(i); return -1; }
        if (solid(x, y)) {
            // sand fell into it: squeeze out the other way, or vanish
            int ux = x - DX[e], uy = y - DY[e];
            if (free(ux, uy)) return move(i, uy * gw + ux);
            clear(i);
            return -1;
        }
        if (t == FIRE) {
            // embers meeting water: both go up in steam
            for (int d = 0; d < 4; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                if (in(nx, ny) && type[ny * gw + nx] == WATER) {
                    toSteam(ny * gw + nx);
                    toSteam(i);
                    return i;
                }
            }
            if (rnd.nextInt(6) == 0) flicker(x, y, e);
            if (rnd.nextInt(8) == 0) w.sand.heat(x + DX[e], y + DY[e], 1);   // embers set what they lie on alight
            return fall(i, x, y, e, false);
        }
        if (t == WATER) return fall(i, x, y, e, true);
        if (t == FLAME || t == BLUE_FLAME) return flame(i, x, y, e);
        return rise(i, x, y, e);
    }

    /** Down, then diagonally down, then (water only) sideways along the surface. */
    private int fall(int i, int x, int y, int e, boolean flows) {
        int dx = DX[e], dy = DY[e], tx = TX[e], ty = TY[e];
        if (free(x + dx, y + dy)) return move(i, (y + dy) * gw + x + dx);
        int s = rnd.nextBoolean() ? 1 : -1;
        for (int k = 0; k < 2; k++, s = -s) {
            int ax = x + dx + tx * s, ay = y + dy + ty * s;
            if (free(ax, ay) && free(x + tx * s, y + ty * s)) return move(i, ay * gw + ax);
        }
        if (!flows) return i;
        // water at rest on a flat spreads slowly, so it pools into puddles instead of a film
        boolean below = in(x + dx, y + dy) && type[(y + dy) * gw + x + dx] == WATER;
        if (rnd.nextInt(below ? 2 : 4) != 0) return i;
        for (int k = 0; k < 2; k++, s = -s) {
            int bestX = -1, bestY = -1;
            for (int r = 1; r <= 2; r++) {               // runs up to two cells at a time
                int ax = x + tx * s * r, ay = y + ty * s * r;
                if (!free(ax, ay)) break;
                bestX = ax; bestY = ay;
                if (free(ax + dx, ay + dy)) break;       // found a drop: stop and fall there next tick
            }
            if (bestX >= 0) return move(i, bestY * gw + bestX);
        }
        return i;
    }

    /** Steam: up, drifting, a little slower than water falls. */
    private int rise(int i, int x, int y, int e) {
        if (rnd.nextInt(3) == 0) return i;
        int ux = -DX[e], uy = -DY[e], tx = TX[e], ty = TY[e];
        int s = rnd.nextBoolean() ? 1 : -1;
        int[][] tries = {{ux + tx * s, uy + ty * s}, {ux, uy}, {ux - tx * s, uy - ty * s}, {tx * s, ty * s}};
        for (int[] d : tries) {
            if (free(x + d[0], y + d[1])) return move(i, (y + d[1]) * gw + x + d[0]);
        }
        if (!in(x + ux, y + uy)) { clear(i); return -1; }   // reached the far side of the screen
        return i;
    }

    /** A flame pixel: shoots up away from its surface, licking side to side; water puts it out. */
    private int flame(int i, int x, int y, int e) {
        for (int d = 0; d < 4; d++) {
            int nx = x + DX[d], ny = y + DY[d];
            if (in(nx, ny) && type[ny * gw + nx] == WATER) {
                if (rnd.nextBoolean()) toSteam(ny * gw + nx);
                clear(i);
                return -1;
            }
        }
        if (rnd.nextInt(12) == 0) w.sand.heat(x, y, 1);   // flames catch what they lick
        if (rnd.nextInt(5) == 0) return i;               // a flicker in place
        int ux = -DX[e], uy = -DY[e], tx = TX[e], ty = TY[e];
        int s = rnd.nextBoolean() ? 1 : -1;
        int[][] tries = rnd.nextInt(3) == 0
                ? new int[][]{{ux + tx * s, uy + ty * s}, {ux, uy}, {tx * s, ty * s}}
                : new int[][]{{ux, uy}, {ux + tx * s, uy + ty * s}, {ux - tx * s, uy - ty * s}, {tx * s, ty * s}};
        for (int[] d : tries) {
            if (free(x + d[0], y + d[1])) return move(i, (y + d[1]) * gw + x + d[0]);
        }
        if (!in(x + ux, y + uy)) { clear(i); return -1; }
        return i;
    }

    /**
     * Fire breaking up into n flame pixels at (x, y), flung at (vx, vy) give or
     * take `spread`, rising from surface e. Each gets its own short lifespan.
     */
    void flames(float x, float y, int n, float vx, float vy, float spread, int e) { flames(x, y, n, vx, vy, spread, e, false); }

    void flames(float x, float y, int n, float vx, float vy, float spread, int e, boolean blue) {
        for (int k = 0; k < n; k++) {
            Drop d = drop(x + (rnd.nextFloat() - 0.5f) * 2, y + (rnd.nextFloat() - 0.5f) * 2,
                    vx + (rnd.nextFloat() - 0.5f) * spread * 2, vy + (rnd.nextFloat() - 0.5f) * spread * 2,
                    blue ? BLUE_FLAME : FLAME, e, World.NO_TEAM);
            if (d != null) d.maxLife = 6 + rnd.nextInt(10) + (rnd.nextInt(3) == 0 ? rnd.nextInt(20) : 0);
        }
    }

    private int move(int from, int to) {
        type[to] = type[from]; home[to] = home[from]; life[to] = life[from]; team[to] = team[from]; owner[to] = owner[from];
        type[from] = NONE;
        owner[from] = null;
        return to;
    }

    private void clear(int i) {
        type[i] = NONE;
        owner[i] = null;
    }

    /** A spark leaping off a burning ember (looks only). */
    private void flicker(int x, int y, int e) {
        World.Particle p = new World.Particle();
        p.x = x; p.y = y;
        p.vx = -DX[e] * (0.3f + rnd.nextFloat() * 0.4f) + (rnd.nextFloat() - 0.5f) * 0.3f;
        p.vy = -DY[e] * (0.3f + rnd.nextFloat() * 0.4f) + (rnd.nextFloat() - 0.5f) * 0.3f;
        p.color = Bend.FIRE_PAL[2 + rnd.nextInt(3)];
        p.life = 5 + rnd.nextInt(6);
        w.parts.add(p);
    }

    /** Embers burn stickmen and slimes of other teams that stand in them. */
    private void burnThings() {
        for (Stick s : w.men) {
            if (s.dead || s.burnCd > 0) continue;
            StickBody b = s.body;
            for (int j = StickBody.KNEE_L; j <= StickBody.FOOT_R; j++) {
                int i = idx(b.x[j], b.y[j]);
                if (i < 0 || type[i] != FIRE || team[i] == s.team) continue;
                s.burnCd = 20;
                Stick was = World.src;
                World.src = owner[i];
                w.hurtMan(s, -World.D[s.edge][0] * 0.4f, -World.D[s.edge][1] * 0.4f, 1, false, true);
                World.src = was;
                break;
            }
        }
        for (World.Slime sl : w.slimes) {
            if (sl.burnCd > 0 || sl.shielded()) continue;
            int i = idx(sl.cx(), sl.cy() + World.D[sl.floor][1] * 3);
            if (i < 0 || type[i] != FIRE) continue;
            Stick was = World.src;
            World.src = owner[i];
            int d = w.scaleDmg(1);
            sl.hp -= d;
            sl.lastBy = owner[i];
            if (owner[i] != null) owner[i].dmgDealt += d;
            World.src = was;
            sl.flash = 3;
            sl.burnCd = 20;
        }
    }

    // ============================================================ drops
    private void tickDrops() {
        for (int k = drops.size() - 1; k >= 0; k--) {
            Drop d = drops.get(k);
            d.life++;
            if (d.type == FLAME || d.type == BLUE_FLAME) {
                // flung out, then the flame slows and starts to climb
                d.vx = d.vx * 0.86f - DX[d.home] * 0.07f;
                d.vy = d.vy * 0.86f - DY[d.home] * 0.07f;
                d.x += d.vx; d.y += d.vy;
                int cx = Math.round(d.x), cy = Math.round(d.y);
                if (!in(cx, cy) || solid(cx, cy)) { drops.remove(k); continue; }
                if (d.life > 3 + (d.maxLife & 3)) {
                    if (type[cy * gw + cx] == WATER) toSteam(cy * gw + cx);
                    else place(cx, cy, d.type, d.home, Math.max(3, d.maxLife), World.NO_TEAM, null);
                    drops.remove(k);
                }
                continue;
            }
            if (d.type == STEAM) {
                d.vx = d.vx * 0.93f - DX[d.home] * 0.03f;
                d.vy = d.vy * 0.93f - DY[d.home] * 0.03f;
                d.x += d.vx; d.y += d.vy;
                int cx = Math.round(d.x), cy = Math.round(d.y);
                if (!in(cx, cy)) { drops.remove(k); continue; }
                if (d.life > 8) {                      // slowed down: become a steam cell
                    if (free(cx, cy)) place(cx, cy, STEAM, d.home, 40 + rnd.nextInt(50), World.NO_TEAM, null);
                    drops.remove(k);
                }
                continue;
            }
            d.vx += DX[d.home] * 0.15f;
            d.vy += DY[d.home] * 0.15f;
            float sp = (float) Math.hypot(d.vx, d.vy);
            int n = Math.max(1, (int) Math.ceil(sp));
            boolean landed = false;
            for (int s = 0; s < n; s++) {
                float nx = d.x + d.vx / n, ny = d.y + d.vy / n;
                int cx = Math.round(nx), cy = Math.round(ny);
                if (!in(cx, cy) || solid(cx, cy) || type[cy * gw + cx] != NONE) {
                    if (in(cx, cy)) {
                        int j = cy * gw + cx;
                        // fire into water (or water onto fire): steam
                        if ((d.type == FIRE && type[j] == WATER) || (d.type == WATER && type[j] == FIRE)) {
                            toSteam(j);
                            steam(d.x, d.y, 1, d.home);
                            drops.remove(k);
                            landed = true;
                            break;
                        }
                    }
                    settle(d);
                    drops.remove(k);
                    landed = true;
                    break;
                }
                d.x = nx; d.y = ny;
            }
            if (landed) continue;
            if (d.life > 240) { settle(d); drops.remove(k); }
        }
    }

    /** A drop comes to rest: into the grid where it is, or the nearest free cell above. */
    private void settle(Drop d) {
        int cx = Math.max(0, Math.min(gw - 1, Math.round(d.x))), cy = Math.max(0, Math.min(gh - 1, Math.round(d.y)));
        int ux = -DX[d.home], uy = -DY[d.home];
        int lifeT = d.type == FIRE ? 90 + rnd.nextInt(80) : 160 + rnd.nextInt(160);
        for (int k = 0; k < 4; k++) {
            if (place(cx + ux * k, cy + uy * k, d.type, d.home, lifeT, d.team, d.owner)) return;
        }
    }

    // ============================================================ drawing
    void render() {
        if (gw == 0) return;
        int clock = w.clock;
        for (int k = 0; k < occN; k++) {
            int i = occ[k];
            byte t = type[i];
            if (t == NONE) continue;
            int x = i % gw, y = i / gw, e = home[i];
            if (t == WATER) {
                int ux = x - DX[e], uy = y - DY[e];
                boolean top = !in(ux, uy) || type[uy * gw + ux] != WATER;
                int c;
                if (top) c = ((x * 7 + y * 3 + clock / 6) % 9 == 0) ? Bend.W_FOAM : WATER_PAL[3];
                else c = WATER_PAL[1 + ((x + y + clock / 10) % 3 == 0 ? 1 : 0)];
                if (life[i] < 30) c = ((60 + life[i] * 6) << 24) | (c & 0xFFFFFF);   // soaking away
                w.blend(x, y, c);
            } else if (t == STEAM) {
                int a = Math.min(150, 40 + life[i] * 2);
                w.blend(x, y, (a << 24) | STEAM_RGB);
            } else if (t == FLAME || t == BLUE_FLAME) {
                w.blend(x, y, flameColor(life[i], t == BLUE_FLAME));
            } else {
                int f = (x * 13 + y * 7 + clock / 2) % 5;
                w.put(x, y, Bend.FIRE_PAL[f < 2 ? 2 : f < 4 ? 3 : 4]);
            }
        }
        for (Drop d : drops) {
            int x = Math.round(d.x), y = Math.round(d.y);
            if (d.type == WATER) w.put(x, y, (d.life / 3) % 2 == 0 ? WATER_PAL[3] : WATER_PAL[2]);
            else if (d.type == FIRE) w.put(x, y, Bend.FIRE_PAL[3 + (d.life / 2) % 2]);
            else if (d.type == FLAME || d.type == BLUE_FLAME) w.blend(x, y, flameColor(d.maxLife + 4, d.type == BLUE_FLAME));
            else w.blend(x, y, (130 << 24) | STEAM_RGB);
        }
    }

    /** A flame pixel's colour by how much life it has left: it cools as it rises. */
    static int flameColor(int life, boolean blue) {
        int[] pal = blue ? World.BLUE_FLAME : Bend.FIRE_PAL;    // both run dark to white-hot
        int[] smoke = blue ? World.BLUE_SMOKE : Bend.FIRE_SMOKE;
        if (life > 22) return pal[4];
        if (life > 15) return pal[3];
        if (life > 9) return pal[2];
        if (life > 5) return pal[1];
        if (life > 2) return 0xC0000000 | (smoke[2] & 0xFFFFFF);
        return 0x70000000 | (smoke[1] & 0xFFFFFF);
    }

    static final class Drop {
        Stick owner = World.src;
        float x, y, vx, vy;
        byte type, home;
        int team, life, maxLife;
    }
}
