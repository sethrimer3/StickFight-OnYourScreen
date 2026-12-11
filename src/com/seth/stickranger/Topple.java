package com.seth.stickranger;

import java.util.ArrayList;

/**
 * "Falling everything": terrain that loses its hold falls, tumbles and rolls.
 *
 * What holds terrain up (the contract level generators build against):
 *  - anchors: terrain touching a screen side that's switched on, and any cell
 *    of an anchor material (Sand.ANCHOR: steel, gravity crystals);
 *  - anything connected to an anchor (8-way) through terrain, an
 *    earthbender's packed walls, or loose sand.
 * Everything else is detachable. When terrain breaks, Topple looks again, and
 * every piece that's no longer connected is lifted out of the grid into a
 * rigid Body: it falls toward its own surface, bounces, tips over its edges
 * and rolls, and when it has come to rest it's laid back into the grid as
 * ordinary terrain. So cut a floating island off from its crystal, or a tower
 * in half, and the loose part comes down.
 *
 * Pixel art stays crisp: a body keeps its pixels in its own unrotated sprite
 * and never resamples it. Each tick every screen pixel under the body is
 * mapped back into the sprite and takes the nearest sprite pixel (no
 * blending, no smearing; every pixel shown is one of its own), and the light
 * edge (grass tops and so on) is worked out in the sprite, so it turns with
 * the piece. A body that settles within a few degrees of square is snapped
 * square, so buildings and blocks land with clean straight edges.
 *
 * While it moves, a body is stamped into the grid as Sand.BODY cells, so
 * stickmen, sand, water and shots bump into it like any terrain; hits chip
 * pixels off it and shove it. A fast one hurts whoever it lands on.
 */
final class Topple {
    static final float GRAVITY = 0.12f;
    static final float FRICTION = 0.65f;
    static final int MIN_CELLS = 4;          // smaller pieces just crumble to falling debris
    static final int MAX_BODIES = 48;
    static final int CHECK_EVERY = 3;        // ticks between connectivity checks (only when something broke)
    static final int REST_TICKS = 30;        // still this long and it settles
    static final int MAX_LIFE = 50 * 25;     // settles regardless after this

    final Sand s;
    boolean dirty;
    int checkCd;
    final ArrayList<Body> bodies = new ArrayList<>();
    int stamped;                             // BODY cells in the grid right now
    private int[] mark = new int[0], queue = new int[0];
    private int gen;
    private short nextId = 1;
    // stats, for tests
    int made, settled;

    Topple(Sand s) { this.s = s; }

    void resize(int n) {
        mark = new int[n];
        queue = new int[n];
        gen = 0;
        bodies.clear();
        stamped = 0;
        dirty = false;
        checkCd = 0;
    }

    /** Every body gone (new terrain is being laid). Their grid cells must be wiped by the caller. */
    void clear() {
        bodies.clear();
        stamped = 0;
        dirty = true;
        checkCd = 0;
    }

    void tick() {
        if (s.cell == null) return;
        if (checkCd > 0) checkCd--;
        if (dirty && checkCd == 0 && !s.w.terrainTough) {
            dirty = false;
            checkCd = CHECK_EVERY;
            check();
        }
        for (int k = bodies.size() - 1; k >= 0; k--) {
            Body b = bodies.get(k);
            b.unstamp(this);
            b.step(this);
            if (b.done) { bodies.remove(k); continue; }
            b.stamp(this);
            b.hurtMen(this);
        }
    }

    // ============================================================ what's still held up
    private boolean conducts(int i) {
        byte c = s.cell[i];
        return c == Sand.TERRAIN || c == Sand.HELD || c == Sand.LOOSE;
    }

    /** Flood out from every anchor; whatever terrain isn't reached comes loose. */
    void check() {
        Sand s = this.s;
        int gw = s.gw, gh = s.gh, n = gw * gh;
        if (++gen == Integer.MAX_VALUE) { java.util.Arrays.fill(mark, 0); gen = 1; }
        int head = 0, tail = 0;
        boolean[] on = s.w.edgeOn;
        for (int i = 0; i < n; i++) {
            if (!conducts(i)) continue;
            int x = i % gw, y = i / gw;
            boolean anchor = (s.cell[i] == Sand.TERRAIN && Sand.ANCHOR[s.mat[i]])
                    || (y == gh - 1 && on[World.BOTTOM]) || (y == 0 && on[World.TOP])
                    || (x == 0 && on[World.LEFT]) || (x == gw - 1 && on[World.RIGHT]);
            if (anchor) { mark[i] = gen; queue[tail++] = i; }
        }
        while (head < tail) {
            int i = queue[head++], x = i % gw, y = i / gw;
            for (int oy = -1; oy <= 1; oy++)
                for (int ox = -1; ox <= 1; ox++) {
                    int nx = x + ox, ny = y + oy;
                    if (nx < 0 || ny < 0 || nx >= gw || ny >= gh) continue;
                    int j = ny * gw + nx;
                    if (mark[j] == gen || !conducts(j)) continue;
                    mark[j] = gen;
                    queue[tail++] = j;
                }
        }
        // every unreached piece of terrain: gather it and let it go
        for (int i = 0; i < n; i++) {
            if (s.cell[i] != Sand.TERRAIN || mark[i] == gen) continue;
            head = tail = 0;
            mark[i] = gen;
            queue[tail++] = i;
            while (head < tail) {
                int c = queue[head++], x = c % gw, y = c / gw;
                for (int oy = -1; oy <= 1; oy++)
                    for (int ox = -1; ox <= 1; ox++) {
                        int nx = x + ox, ny = y + oy;
                        if (nx < 0 || ny < 0 || nx >= gw || ny >= gh) continue;
                        int j = ny * gw + nx;
                        if (mark[j] == gen || s.cell[j] != Sand.TERRAIN) continue;
                        mark[j] = gen;
                        queue[tail++] = j;
                    }
            }
            release(queue, tail);
        }
    }

    /** These cells (one connected piece) have lost their hold. */
    private void release(int[] cells, int n) {
        Sand s = this.s;
        int solid = 0;
        for (int k = 0; k < n; k++) if (!Sand.SOFT[s.mat[cells[k]]]) solid++;
        if (solid < MIN_CELLS || bodies.size() >= MAX_BODIES) {
            // crumbs (and a dangling flower) just break off and fall as debris
            int[] copy = java.util.Arrays.copyOf(cells, n);
            for (int k = 0; k < n; k++) if (s.cell[copy[k]] == Sand.TERRAIN) s.breakCell(copy[k], 0, 0);
            return;
        }
        Body b = new Body();
        b.id = nextId;
        nextId = (short) (nextId >= 30000 ? 1 : nextId + 1);
        b.cut(s, cells, n);
        bodies.add(b);
        made++;
    }

    /** A shot, blade or blast hit body cell i: chip it, and shove the body. */
    void hit(int i, float vx, float vy) {
        Body b = owner(i);
        if (b == null) { s.cell[i] = Sand.EMPTY; s.isle[i] = 0; stamped--; return; }
        b.hit(this, i, vx, vy);
    }

    Body owner(int i) {
        short id = s.isle[i];
        for (int k = 0; k < bodies.size(); k++) if (bodies.get(k).id == id) return bodies.get(k);
        return null;
    }

    void render() {
        for (int k = 0; k < bodies.size(); k++) {
            Body b = bodies.get(k);
            for (int j = 0; j < b.sn; j++) s.w.put(b.sIdx[j] % s.gw, b.sIdx[j] / s.gw, b.sCol[j]);
        }
    }

    // ============================================================ a falling piece
    static final class Body {
        short id;
        // the sprite: lw x lh local pixels, mat -1 where empty
        int lw, lh;
        byte[] lm, lt, ld;
        short[] thaw;                        // frozen water keeps thawing while it falls (ticks left, 0: never)
        byte home;                           // which way is down for it
        int count;
        float cmx, cmy;                      // centre of mass in sprite coordinates
        float mass, inertia, radius;
        int[] edge = new int[0];             // sprite pixels on its outline (probed for collisions)
        int edgeN;
        boolean shapeChanged, done;
        // pose and motion: centre of mass in game pixels, angle in radians
        float x, y, a, vx, vy, w;
        int age, restT;
        float restX, restY, restA;
        // last stamp: grid cells, their sprite pixel, colour
        int[] sIdx = new int[64], sLoc = new int[64], sCol = new int[64];
        int sn;
        // scratch
        private float[] cpx = new float[32], cpy = new float[32], cnx = new float[32], cny = new float[32];
        private int cn;

        /** Lift these grid cells out into this body's sprite. */
        void cut(Sand s, int[] cells, int n) {
            int gw = s.gw;
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
            int[] homes = new int[4];
            for (int k = 0; k < n; k++) {
                int i = cells[k], cx = i % gw, cy = i / gw;
                x0 = Math.min(x0, cx); y0 = Math.min(y0, cy); x1 = Math.max(x1, cx); y1 = Math.max(y1, cy);
                homes[s.home[i] & 3]++;
            }
            int best = 0;
            for (int e = 1; e < 4; e++) if (homes[e] > homes[best]) best = e;
            home = (byte) best;
            lw = x1 - x0 + 3; lh = y1 - y0 + 3;            // a pixel of margin all round
            lm = new byte[lw * lh]; lt = new byte[lw * lh]; ld = new byte[lw * lh];
            java.util.Arrays.fill(lm, (byte) -1);
            for (int k = 0; k < n; k++) {
                int i = cells[k], l = (i / gw - y0 + 1) * lw + (i % gw - x0 + 1);
                lm[l] = s.mat[i];
                lt[l] = (byte) (s.tone[i] & ~Sand.FROST);
                ld[l] = (byte) Math.max(1, s.dur[i]);
                int th = s.thawLeft(i);
                if (th > 0) {
                    if (thaw == null) thaw = new short[lw * lh];
                    thaw[l] = (short) Math.min(Short.MAX_VALUE, th);
                }
                s.lift(i);
            }
            shape();
            x = x0 - 1 + cmx;
            y = y0 - 1 + cmy;
            a = 0;
            restX = x; restY = y;
        }

        /** Mass, centre, spin inertia and outline, from the sprite as it is now. */
        void shape() {
            float sx = 0, sy = 0, m = 0;
            count = 0;
            for (int ly = 0; ly < lh; ly++)
                for (int lx = 0; lx < lw; lx++) {
                    byte mt = lm[ly * lw + lx];
                    if (mt < 0) continue;
                    float wt = Sand.SOFT[mt] ? 0.15f : 1;
                    sx += lx * wt; sy += ly * wt; m += wt;
                    count++;
                }
            if (count == 0 || m <= 0) { done = true; return; }
            float ncx = sx / m, ncy = sy / m;
            // keep the sprite where it is on screen while its centre moves
            if (mass > 0) {
                float dx = ncx - cmx, dy = ncy - cmy, c = (float) Math.cos(a), sn = (float) Math.sin(a);
                x += c * dx - sn * dy;
                y += sn * dx + c * dy;
            }
            cmx = ncx; cmy = ncy;
            mass = m;
            float in = 0, r = 0;
            edgeN = 0;
            if (edge.length < count) edge = new int[count];
            for (int ly = 0; ly < lh; ly++)
                for (int lx = 0; lx < lw; lx++) {
                    int l = ly * lw + lx;
                    byte mt = lm[l];
                    if (mt < 0) continue;
                    float dx = lx - cmx, dy = ly - cmy, d2 = dx * dx + dy * dy;
                    in += (Sand.SOFT[mt] ? 0.15f : 1) * (d2 + 1 / 6f);
                    r = Math.max(r, d2);
                    if (Sand.SOFT[mt]) continue;               // grass doesn't hold it up
                    if (lm[l - 1] < 0 || lm[l + 1] < 0 || lm[l - lw] < 0 || lm[l + lw] < 0 || count < 64) edge[edgeN++] = l;
                }
            inertia = Math.max(in, 1);
            radius = (float) Math.sqrt(r) + 1;
            if (edgeN == 0) done = true;                       // nothing but grass left
            shapeChanged = false;
        }

        // ---- the grid ----
        /** Draw it into the grid as BODY cells, pixel-exact: every screen cell takes its nearest sprite pixel. */
        void stamp(Topple tp) {
            Sand s = tp.s;
            sn = 0;
            float c = (float) Math.cos(a), sn0 = (float) Math.sin(a);
            float hx = lw / 2f + 1, hy = lh / 2f + 1;
            float ex = Math.abs(c) * hx + Math.abs(sn0) * hy, ey = Math.abs(sn0) * hx + Math.abs(c) * hy;
            float ox = lw / 2f - cmx, oy = lh / 2f - cmy;      // sprite middle, relative to its centre of mass
            float mx = x + c * ox - sn0 * oy, my = y + sn0 * ox + c * oy;
            int gx0 = Math.max(0, (int) Math.floor(mx - ex)), gx1 = Math.min(s.gw - 1, (int) Math.ceil(mx + ex));
            int gy0 = Math.max(0, (int) Math.floor(my - ey)), gy1 = Math.min(s.gh - 1, (int) Math.ceil(my + ey));
            int up = home, ux = -Sand.DX[up], uy = -Sand.DY[up];
            boolean tough = s.w.terrainTough;
            for (int gy = gy0; gy <= gy1; gy++)
                for (int gx = gx0; gx <= gx1; gx++) {
                    float dx = gx - x, dy = gy - y;
                    int lx = Math.round(c * dx + sn0 * dy + cmx), ly = Math.round(-sn0 * dx + c * dy + cmy);
                    if (lx < 0 || ly < 0 || lx >= lw || ly >= lh) continue;
                    int l = ly * lw + lx;
                    byte mt = lm[l];
                    if (mt < 0) continue;
                    int i = gy * s.gw + gx;
                    if (s.cell[i] != Sand.EMPTY) {
                        if (s.isSoft(i) && !tough) s.remove(i);     // it flattens grass and flowers
                        else continue;
                    }
                    s.cell[i] = Sand.BODY;
                    s.mat[i] = mt; s.tone[i] = lt[l]; s.home[i] = home; s.isle[i] = id;
                    s.team[i] = (byte) World.NO_TEAM; s.burnT[i] = 0;
                    int al = (ly + uy) * lw + lx + ux;
                    boolean top = lm[al] < 0;
                    if (sn == sIdx.length) {
                        sIdx = java.util.Arrays.copyOf(sIdx, sn * 2); sLoc = java.util.Arrays.copyOf(sLoc, sn * 2);
                        sCol = java.util.Arrays.copyOf(sCol, sn * 2);
                    }
                    sIdx[sn] = i; sLoc[sn] = l; sCol[sn] = s.colorOf(mt, lt[l], top, l * 31 + id);
                    sn++;
                }
            tp.stamped += sn;
        }

        /** Take it back out of the grid (anything knocked out of it since is gone from the sprite too). */
        void unstamp(Topple tp) {
            Sand s = tp.s;
            for (int j = 0; j < sn; j++) {
                int i = sIdx[j];
                if (s.cell[i] == Sand.BODY && s.isle[i] == id) {
                    s.cell[i] = Sand.EMPTY;
                    s.isle[i] = 0;
                    s.wakeAround(i);                         // sand lying on it gets to fall
                } else if (lm[sLoc[j]] >= 0) { lm[sLoc[j]] = -1; shapeChanged = true; }
            }
            tp.stamped -= sn;
            sn = 0;
        }

        void hit(Topple tp, int i, float hvx, float hvy) {
            Sand s = tp.s;
            int l = -1;
            for (int j = 0; j < sn; j++) if (sIdx[j] == i) { l = sLoc[j]; break; }
            // the knock: a little momentum, at that point
            float rx = i % s.gw - x, ry = i / s.gw - y;
            float px = hvx * 0.35f, py = hvy * 0.35f;
            vx += px / mass; vy += py / mass;
            w += (rx * py - ry * px) / inertia;
            restT = 0;
            if (l < 0 || lm[l] < 0) return;
            byte mt = lm[l];
            if (s.w.terrainTough || mt == Sand.M_STEEL) return;
            if (Sand.SOFT[mt] || --ld[l] <= 0) {
                byte tn = lt[l];
                lm[l] = -1;
                shapeChanged = true;
                s.cell[i] = Sand.EMPTY; s.isle[i] = 0;
                tp.stamped--;
                s.debris(i % s.gw, i / s.gw, mt, tn, home, hvx + vx, hvy + vy);
            }
        }

        // ---- motion ----
        void step(Topple tp) {
            Sand s = tp.s;
            age++;
            if (thaw != null)
                for (int l = 0; l < thaw.length; l++)
                    if (thaw[l] > 1 && lm[l] == Sand.M_ICE) thaw[l]--;
            if (shapeChanged) shape();
            if (done) return;
            if (count - countSoft() < MIN_CELLS) { crumble(tp); return; }
            vx += Sand.DX[home] * GRAVITY;
            vy += Sand.DY[home] * GRAVITY;
            vx *= 0.998f; vy *= 0.998f; w *= 0.992f;
            float sp = (float) Math.hypot(vx, vy);
            if (sp > 7) { vx *= 7 / sp; vy *= 7 / sp; }
            float wmax = 0.35f;
            if (Math.abs(w) > wmax) w = Math.signum(w) * wmax;
            // if it's ended up overlapping something, ease it out first
            if (probe(s, x, y, a)) {
                float nx = 0, ny = 0;
                for (int k = 0; k < cn; k++) { nx += cnx[k]; ny += cny[k]; }
                float l = (float) Math.hypot(nx, ny);
                if (l > 0.01f) { x += nx / l * 0.5f; y += ny / l * 0.5f; }
            }
            float reach = sp + Math.abs(w) * radius;
            int n = Math.max(1, Math.min(16, (int) Math.ceil(reach / 0.7f)));
            for (int k = 0; k < n; k++) {
                float nx = x + vx / n, ny = y + vy / n, na = a + w / n;
                if (!probe(s, nx, ny, na)) { x = nx; y = ny; a = na; continue; }
                resolve(nx, ny, k == 0);
                nx = x + vx / n; ny = y + vy / n; na = a + w / n;
                if (!probe(s, nx, ny, na)) { x = nx; y = ny; a = na; }
                else if (!probe(s, x, y, na)) a = na;                 // turn on the spot (tipping over)
                else if (!probe(s, nx, ny, a)) { x = nx; y = ny; }    // or slide
            }
            // gone off a side that's switched off
            if (x < -radius - 2 || y < -radius - 2 || x > s.gw + radius + 2 || y > s.gh + radius + 2) { done = true; return; }
            // come to rest? (it can sit on a pixel edge jiggling a fraction, so look at how far it's got lately)
            if (Math.abs(x - restX) < 0.75f && Math.abs(y - restY) < 0.75f && Math.abs(a - restA) < 0.05f) {
                if (++restT >= REST_TICKS) { settle(tp); return; }
            } else { restT = 0; restX = x; restY = y; restA = a; }
            if (age > MAX_LIFE) settle(tp);
        }

        private int countSoft() {
            int k = 0;
            for (byte m : lm) if (m >= 0 && Sand.SOFT[m]) k++;
            return k;
        }

        /** Something solid at grid cell (cx, cy)? Screen sides that are on are solid; the others it falls out of. */
        private static boolean solid(Sand s, int cx, int cy) {
            if (cx < 0) return s.w.edgeOn[World.LEFT];
            if (cx >= s.gw) return s.w.edgeOn[World.RIGHT];
            if (cy < 0) return s.w.edgeOn[World.TOP];
            if (cy >= s.gh) return s.w.edgeOn[World.BOTTOM];
            return s.isSolid(cy * s.gw + cx);
        }

        /** Would it overlap anything at this pose? Collects the contact points and their normals. */
        private boolean probe(Sand s, float px, float py, float pa) {
            float c = (float) Math.cos(pa), sn0 = (float) Math.sin(pa);
            cn = 0;
            int hits = 0;
            int stride = Math.max(1, edgeN / 96);
            for (int k = 0; k < edgeN; k += stride) {
                int l = edge[k];
                float dx = l % lw - cmx, dy = l / lw - cmy;
                float wx = px + c * dx - sn0 * dy, wy = py + sn0 * dx + c * dy;
                int gx = Math.round(wx), gy = Math.round(wy);
                if (!solid(s, gx, gy)) continue;
                hits++;
                if (cn < cpx.length && (hits - 1) % Math.max(1, edgeN / (cpx.length * stride)) == 0) {
                    // normal: away from the solid stuff round the contact
                    float nx = 0, ny = 0;
                    for (int oy = -2; oy <= 2; oy++)
                        for (int ox = -2; ox <= 2; ox++) {
                            if (ox == 0 && oy == 0) continue;
                            if (!solid(s, gx + ox, gy + oy)) { nx += ox; ny += oy; }
                        }
                    float len = (float) Math.hypot(nx, ny);
                    if (len < 0.5f) { nx = px - wx; ny = py - wy; len = (float) Math.hypot(nx, ny); }
                    if (len < 0.01f) { nx = -Sand.DX[home]; ny = -Sand.DY[home]; len = 1; }
                    cpx[cn] = wx; cpy[cn] = wy; cnx[cn] = nx / len; cny[cn] = ny / len;
                    cn++;
                }
            }
            if (hits > 0 && cn == 0) {                        // (never happens, but be safe)
                cpx[0] = px; cpy[0] = py + radius; cnx[0] = -Sand.DX[home]; cny[0] = -Sand.DY[home]; cn = 1;
            }
            return hits > 0;
        }

        /** Contact impulses: stop it going into what it hit, with friction (that's what makes it roll), a small bounce if it hit hard. */
        private void resolve(float px, float py, boolean bounce) {
            float invM = 1 / mass, invI = 1 / inertia;
            for (int it = 0; it < 4; it++)
                for (int k = 0; k < cn; k++) {
                    float rx = cpx[k] - px, ry = cpy[k] - py, nx = cnx[k], ny = cny[k];
                    float vpx = vx - w * ry, vpy = vy + w * rx;
                    float vn = vpx * nx + vpy * ny;
                    if (vn >= 0) continue;
                    float rn = rx * ny - ry * nx;
                    float e = bounce && it == 0 && vn < -1.5f ? 0.2f : 0;
                    float jn = -(1 + e) * vn / (invM + rn * rn * invI) / Math.max(1, cn * 0.5f);
                    float tx = -ny, ty = nx;
                    float vt = vpx * tx + vpy * ty, rt = rx * ty - ry * tx;
                    float jt = -vt / (invM + rt * rt * invI) / Math.max(1, cn * 0.5f);
                    float lim = FRICTION * jn;
                    if (jt > lim) jt = lim; else if (jt < -lim) jt = -lim;
                    float ix = jn * nx + jt * tx, iy = jn * ny + jt * ty;
                    vx += ix * invM; vy += iy * invM;
                    w += (rx * iy - ry * ix) * invI;
                }
        }

        /** Too little left to be a body: what's left falls as debris. */
        private void crumble(Topple tp) {
            Sand s = tp.s;
            float c = (float) Math.cos(a), sn0 = (float) Math.sin(a);
            for (int l = 0; l < lm.length; l++) {
                byte mt = lm[l];
                if (mt < 0) continue;
                float dx = l % lw - cmx, dy = l / lw - cmy;
                int gx = Math.round(x + c * dx - sn0 * dy), gy = Math.round(y + sn0 * dx + c * dy);
                if (s.in(gx, gy)) s.debris(gx, gy, mt, lt[l], home, vx, vy);
            }
            done = true;
        }

        /** It's stopped: square it up if it's nearly square, and lay it back into the grid as terrain. */
        void settle(Topple tp) {
            Sand s = tp.s;
            float q = (float) (Math.PI / 2);
            float sq = Math.round(a / q) * q;
            if (Math.abs(a - sq) < 0.12f) a = sq;
            stamp(tp);
            short isleId = 0;
            int placed = sn;
            int[] cells = java.util.Arrays.copyOf(sIdx, sn), locs = java.util.Arrays.copyOf(sLoc, sn);
            // out of BODY and into terrain
            for (int j = 0; j < sn; j++) { s.cell[sIdx[j]] = Sand.EMPTY; s.isle[sIdx[j]] = 0; }
            tp.stamped -= sn;
            sn = 0;
            for (int j = 0; j < placed; j++) {
                int i = cells[j], l = locs[j];
                s.placeTerrain(i % s.gw, i / s.gw, lm[l], home, lt[l]);
                if (s.cell[i] == Sand.TERRAIN) {
                    s.dur[i] = ld[l];
                    if (thaw != null && thaw[l] > 0) s.thawIn(i, thaw[l]);
                }
            }
            // landed on a floating island: it rides along with it from now on
            for (int j = 0; j < placed && isleId == 0; j++) {
                int i = cells[j], gx = i % s.gw, gy = i / s.gw;
                for (int d = 0; d < 4 && isleId == 0; d++) {
                    int nx = gx + Sand.DX[d], ny = gy + Sand.DY[d];
                    if (!s.in(nx, ny)) continue;
                    int o = ny * s.gw + nx;
                    if (s.cell[o] == Sand.TERRAIN && s.isle[o] > 0) isleId = s.isle[o];
                }
            }
            if (isleId > 0) {
                Sand.Isle isle = null;
                for (Sand.Isle it : s.isles) if (it.id == isleId) isle = it;
                if (isle != null)
                    for (int j = 0; j < placed; j++) {
                        int i = cells[j];
                        if (s.cell[i] == Sand.TERRAIN && s.isle[i] == 0) { s.isle[i] = isleId; isle.add(i); }
                    }
            }
            for (int j = 0; j < placed; j++) s.wakeAround(cells[j]);
            tp.dirty = true;                                       // make sure it really is resting on something
            tp.settled++;
            done = true;
        }

        /** Landing on a stickman hurts, by how big and how fast it is. */
        void hurtMen(Topple tp) {
            float sp = (float) Math.hypot(vx, vy);
            if (sp < 1.6f || sn == 0) return;
            World wd = tp.s.w;
            for (int m = 0; m < wd.men.size(); m++) {
                Stick st = wd.men.get(m);
                if (st.dead) continue;
                StickBody b = st.body;
                for (int j = 0; j < StickBody.N; j++) {
                    int i = tp.s.idx(b.x[j], b.y[j]);
                    if (i < 0 || tp.s.cell[i] != Sand.BODY || tp.s.isle[i] != id) continue;
                    float dmg = Math.min(9, (float) Math.sqrt(mass) * sp * 0.35f);
                    if (dmg >= 1) {
                        World.src = null;
                        wd.hurtMan(st, vx * 0.6f, vy * 0.6f, Math.round(dmg), false, false);
                    }
                    break;
                }
            }
        }
    }
}
