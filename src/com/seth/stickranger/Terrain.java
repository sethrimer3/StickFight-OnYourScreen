package com.seth.stickranger;

import java.util.Random;

/**
 * Terrain, laid into the sand grid (same game pixels as the sand, water and
 * fire): hills that grow from the edges of the screen (dirt under grass, with
 * rocks, grass blades and flowers), floating islands (grass, dirt and rock,
 * hanging roots, sometimes a tree), icicles hanging from the top, and the odd
 * steel ledge that nothing can break.
 *
 * Generated from a seed, so a given seed and screen size always gives the
 * same landscape. Modes: 0 none, 1 some, 2 lots.
 */
final class Terrain {
    static final int NONE = 0, SOME = 1, LOTS = 2;

    static void generate(World w, int mode, long seed) {
        Sand s = w.sand;
        if (s.cell == null) return;
        s.clearTerrain();
        if (mode == NONE || w.gw < 30 || w.gh < 24) return;
        Random r = new Random(seed * 31 + w.gw * 7919L + w.gh);
        int W = w.gw, H = w.gh;
        boolean lots = mode == LOTS;

        // Sizes are fractions of the screen, so a big desktop gets big hills and
        // islands, and a phone gets small ones (but never tinier than a few pixels).
        // ---- hills, from every side that's switched on ----
        for (int e = 0; e < 4; e++) {
            if (!w.edgeOn[e]) continue;
            boolean flat = e == World.BOTTOM || e == World.TOP;
            int len = flat ? W : H;
            int depth = flat ? H : W;
            int n;
            if (e == World.BOTTOM) n = (lots ? 3 : 2) + r.nextInt(2);
            else n = r.nextFloat() < (lots ? 0.85f : 0.45f) ? 1 + (lots && r.nextBoolean() ? 1 : 0) : 0;
            for (int k = 0; k < n; k++) {
                float wid = Math.max(24, len * (0.14f + r.nextFloat() * (lots ? 0.2f : 0.14f)));
                wid = Math.min(wid, len * 0.5f);
                float c = len * (0.08f + 0.84f * (k + 0.2f + r.nextFloat() * 0.6f) / n);
                float ht = Math.min(wid * 0.32f, Math.max(4, depth * (0.05f + r.nextFloat() * (lots ? 0.09f : 0.06f))));
                if (!flat) ht *= 0.8f;
                if (ht >= 3) hill(w, s, r, e, c, wid, ht);
            }
        }
        // ---- floating islands ----
        int ground = w.spawnEdge();
        float aspect = Math.max(0.6f, Math.min(3f, W / (float) H));
        int islands = Math.round((lots ? 2.2f : 1.3f) * aspect * (0.7f + r.nextFloat() * 0.6f));
        if (W * H < 6000) islands = Math.min(islands, 1);
        java.util.ArrayList<float[]> placed = new java.util.ArrayList<>();
        for (int k = 0; k < islands; k++) {
            float iw = Math.max(12, W * (0.12f + r.nextFloat() * (lots ? 0.11f : 0.09f)));
            iw = Math.min(iw, W * 0.4f);
            float th = iw * 0.55f;
            float cx = 0, cy = 0;
            boolean ok = false;
            for (int tries = 0; tries < 12 && !ok; tries++) {       // somewhere it doesn't overlap another
                // well clear of the sides, even at the far end of its drift
                float mx = Math.min(W * 0.5f - iw / 2, iw / 2 + W * 0.07f + 14);
                cx = mx + r.nextFloat() * Math.max(0, W - 2 * mx);
                cy = H * (0.22f + r.nextFloat() * 0.42f);
                ok = true;
                for (float[] q : placed)
                    if (Math.abs(q[0] - cx) < (q[2] + iw) / 2 + 10 && Math.abs(q[1] - cy) < (q[3] + th) / 2 + 14) ok = false;
            }
            if (!ok) continue;
            placed.add(new float[]{cx, cy, iw, th});
            s.beginIsle(r);
            island(w, s, r, ground, cx, cy, iw, lots);
            s.endIsle();
        }
        // ---- icicles from the top ----
        if (w.edgeOn[World.TOP] && (lots || r.nextFloat() < 0.5f)) {
            int n = 1 + r.nextInt(lots ? 5 : 3);
            for (int k = 0; k < n; k++) {
                int x = Math.round(W * (0.1f + 0.8f * r.nextFloat()));
                int len = 3 + r.nextInt(Math.max(1, Math.round(H * 0.07f)));
                for (int y = 0; y < len; y++) {
                    int half = (len - y) > len * 0.6f ? 1 : 0;
                    for (int dx = -half; dx <= half; dx++) s.placeTerrain(x + dx, y, Sand.M_ICE, World.TOP, r.nextInt(3));
                }
            }
        }
        // ---- a steel ledge from a side wall ----
        if (lots || r.nextFloat() < 0.35f) {
            int e = r.nextBoolean() ? World.LEFT : World.RIGHT;
            if (w.edgeOn[e]) {
                int y = Math.round(H * (0.3f + r.nextFloat() * 0.4f)), len = Math.min(W / 5, Math.max(8, Math.round(W * (0.04f + r.nextFloat() * 0.05f))));
                for (int k = 0; k < len; k++) {
                    int x = e == World.LEFT ? k : W - 1 - k;
                    s.placeTerrain(x, y, Sand.M_STEEL, e, 0);
                    s.placeTerrain(x, y + 1, Sand.M_STEEL, e, 1);
                }
            }
        }
    }

    /** Cell at (u along the edge, v in from it) for edge e. */
    static int ex(World w, int e, int u, int v) {
        switch (e) {
            case World.BOTTOM: return u;
            case World.TOP: return w.gw - 1 - u;
            case World.RIGHT: return w.gw - 1 - v;
            default: return v;
        }
    }

    static int ey(World w, int e, int u, int v) {
        switch (e) {
            case World.BOTTOM: return w.gh - 1 - v;
            case World.TOP: return v;
            case World.RIGHT: return w.gh - 1 - u;
            default: return u;
        }
    }

    /** A smooth hill growing in from edge e: dirt under a skin of grass, rocks near its foot, blades and flowers on top. */
    static void hill(World w, Sand s, Random r, int e, float c, float wid, float ht) {
        int u0 = Math.round(c - wid / 2), u1 = Math.round(c + wid / 2);
        float phase = r.nextFloat() * 6.28f;
        for (int u = u0; u <= u1; u++) {
            float t = (u - c) / (wid / 2);
            if (Math.abs(t) > 1) continue;
            float h = ht * (float) (Math.cos(Math.PI * t) + 1) / 2 * (1 + 0.08f * (float) Math.sin(u * 0.7f + phase));
            int hi = Math.round(h);
            for (int v = 0; v < hi; v++) {
                byte m = v >= hi - 1 ? Sand.M_GRASS : v >= hi - 2 && r.nextFloat() < 0.5f ? Sand.M_GRASS
                        : (v < 2 && r.nextFloat() < 0.25f) || r.nextFloat() < 0.05f ? Sand.M_ROCK : Sand.M_DIRT;
                s.placeTerrain(ex(w, e, u, v), ey(w, e, u, v), m, e, r.nextInt(3));
            }
            if (hi > 0) decorate(w, s, r, e, u, hi);
        }
        // a boulder half buried in it, now and then
        if (wid > 34 && r.nextFloat() < 0.5f) {
            int bu = Math.round(c + (r.nextFloat() - 0.5f) * wid * 0.5f), br = Math.max(2, Math.round(wid * (0.03f + r.nextFloat() * 0.025f)));
            float t = (bu - c) / (wid / 2);
            int bv = Math.round(ht * (float) (Math.cos(Math.PI * t) + 1) / 2) - 1;
            for (int du = -br; du <= br; du++)
                for (int dv = -br; dv <= br; dv++)
                    if (du * du + dv * dv <= br * br) s.placeTerrain(ex(w, e, bu + du, bv + dv), ey(w, e, bu + du, bv + dv), Sand.M_ROCK, e, r.nextInt(3));
        }
    }

    /** Grass blades, and now and then a flower, growing up from the top of column u (height hi) away from edge e. */
    static void decorate(World w, Sand s, Random r, int e, int u, int hi) {
        if (r.nextFloat() < 0.07f) {
            int stem = 2 + r.nextInt(3), color = r.nextInt(Sand.PETALS.length);
            for (int v = hi; v < hi + stem; v++) s.placeTerrain(ex(w, e, u, v), ey(w, e, u, v), Sand.M_STEM, e, 0);
            int top = hi + stem;
            s.placeTerrain(ex(w, e, u, top), ey(w, e, u, top), Sand.M_FLOWER, e, 7);           // the centre
            s.placeTerrain(ex(w, e, u - 1, top), ey(w, e, u - 1, top), Sand.M_FLOWER, e, color);
            s.placeTerrain(ex(w, e, u + 1, top), ey(w, e, u + 1, top), Sand.M_FLOWER, e, color);
            s.placeTerrain(ex(w, e, u, top + 1), ey(w, e, u, top + 1), Sand.M_FLOWER, e, color);
            if (r.nextBoolean()) s.placeTerrain(ex(w, e, u, top - 1), ey(w, e, u, top - 1), Sand.M_FLOWER, e, color);
        } else if (r.nextFloat() < 0.55f) {
            int bl = 1 + (r.nextFloat() < 0.35f ? 1 : 0);
            for (int v = hi; v < hi + bl; v++) s.placeTerrain(ex(w, e, u, v), ey(w, e, u, v), Sand.M_BLADE, e, r.nextInt(2));
        }
    }

    /**
     * A floating island: flat-ish grassy top, a rounded underside of dirt and
     * then rock, roots dangling below; big ones grow a tree. `g` is the side
     * that's "down" for it (its debris falls that way).
     */
    static void island(World w, Sand s, Random r, int g, float cx, float cy, float wid, boolean lots) {
        float tx = World.T[g][0], ty = World.T[g][1], upX = -World.D[g][0], upY = -World.D[g][1];
        float thick = Math.max(4, Math.min(w.gh * 0.24f, wid * (0.36f + r.nextFloat() * 0.18f)));
        int a0 = -Math.round(wid / 2), a1 = Math.round(wid / 2);
        float phase = r.nextFloat() * 6.28f;
        // the gravity crystal that keeps it up: in its heart, its point poking out underneath.
        // (An anchor: cut a piece off from it and that piece falls. See Topple.)
        int d0 = Math.max(1, Math.round(thick * (0.85f + 0.15f * (float) Math.sin(phase))));
        int cw = Math.max(1, Math.round(wid * 0.035f)), tip = 2 + cw;
        for (int b = -d0 / 2; b >= -d0 - tip; b--) {
            int half = b >= -d0 ? cw : Math.max(0, cw - (-d0 - b) * cw / tip);
            if (b < -d0 && -d0 - b >= tip - 1) half = 0;
            for (int a = -half; a <= half; a++) put(w, s, cx, cy, tx, ty, upX, upY, a, b, Sand.M_CRYSTAL, g, (a + b) & 3);
        }
        for (int a = a0; a <= a1; a++) {
            float t = a / (wid / 2);
            if (Math.abs(t) > 1) continue;
            float depth = thick * (float) Math.sqrt(1 - t * t) * (0.85f + 0.15f * (float) Math.sin(a * 1.3f + phase));
            int d = Math.max(1, Math.round(depth));
            int topBump = Math.abs(t) < 0.85f && r.nextFloat() < 0.15f ? 1 : 0;
            for (int b = topBump; b >= -d; b--) {
                byte m = b >= topBump ? Sand.M_GRASS : b > -d * 0.5f ? (r.nextFloat() < 0.06f ? Sand.M_ROCK : Sand.M_DIRT)
                        : (r.nextFloat() < 0.7f ? Sand.M_ROCK : Sand.M_DIRT);
                put(w, s, cx, cy, tx, ty, upX, upY, a, b, m, g, r.nextInt(3));
            }
            // roots hanging off the bottom
            if (r.nextFloat() < 0.12f) {
                int len = 1 + r.nextInt(3 + Math.round(wid * 0.04f));
                for (int k = 1; k <= len; k++) put(w, s, cx, cy, tx, ty, upX, upY, a, -d - k, Sand.M_STEM, g, 0);
            }
            // grass blades and flowers on top
            if (r.nextFloat() < 0.06f) {
                int stem = 2 + r.nextInt(2), color = r.nextInt(Sand.PETALS.length);
                for (int k = 1; k <= stem; k++) put(w, s, cx, cy, tx, ty, upX, upY, a, topBump + k, Sand.M_STEM, g, 0);
                int top = topBump + stem + 1;
                put(w, s, cx, cy, tx, ty, upX, upY, a, top, Sand.M_FLOWER, g, 7);
                put(w, s, cx, cy, tx, ty, upX, upY, a - 1, top, Sand.M_FLOWER, g, color);
                put(w, s, cx, cy, tx, ty, upX, upY, a + 1, top, Sand.M_FLOWER, g, color);
                put(w, s, cx, cy, tx, ty, upX, upY, a, top + 1, Sand.M_FLOWER, g, color);
            } else if (r.nextFloat() < 0.5f) {
                put(w, s, cx, cy, tx, ty, upX, upY, a, topBump + 1, Sand.M_BLADE, g, r.nextInt(2));
            }
        }
        // trees on a big island (more, and bigger, the bigger it is)
        if (wid > 20 && (lots || r.nextFloat() < 0.6f)) {
            int trees = 1 + (wid > 70 ? 1 : 0) + (wid > 110 && r.nextBoolean() ? 1 : 0);
            for (int q = 0; q < trees; q++) {
                float slot = trees == 1 ? 0 : (q / (float) (trees - 1) - 0.5f) * 0.6f;
                int at = Math.round((slot + (r.nextFloat() - 0.5f) * 0.3f / trees) * wid);
                int trunk = Math.max(5, Math.round(wid * (0.1f + r.nextFloat() * 0.06f)));
                int tw = Math.max(1, Math.round(wid * 0.025f));
                for (int b = 1; b <= trunk; b++)
                    for (int dw = 0; dw <= tw; dw++) {
                        if (dw == tw && b > 2 + trunk / 5) continue;       // flared at the foot
                        put(w, s, cx, cy, tx, ty, upX, upY, at + dw, b, Sand.M_WOOD, g, r.nextInt(3));
                    }
                int rad = Math.max(3, Math.round(wid * (0.06f + r.nextFloat() * 0.03f)));
                for (int da = -rad - 1; da <= rad + 1; da++)
                    for (int db = -rad; db <= rad; db++) {
                        float qq = (da * da) / (float) ((rad + 1) * (rad + 1)) + (db * db) / (float) (rad * rad);
                        if (qq <= 1 && r.nextFloat() < 0.92f) put(w, s, cx, cy, tx, ty, upX, upY, at + tw / 2 + da, trunk + rad - 1 + db, Sand.M_LEAF, g, r.nextInt(3));
                    }
            }
        }
    }

    private static void put(World w, Sand s, float cx, float cy, float tx, float ty, float upX, float upY,
                            int a, int b, byte m, int g, int tone) {
        s.placeTerrain(Math.round(cx + tx * a + upX * b), Math.round(cy + ty * a + upY * b), m, g, tone);
    }
}
