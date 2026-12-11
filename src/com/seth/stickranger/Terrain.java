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

        // ---- hills, from every side that's switched on ----
        for (int e = 0; e < 4; e++) {
            if (!w.edgeOn[e]) continue;
            int len = (e == World.BOTTOM || e == World.TOP) ? W : H;
            int depth = (e == World.BOTTOM || e == World.TOP) ? H : W;
            float per = e == World.BOTTOM ? (lots ? 70 : 110) : (lots ? 120 : 200);
            int n = Math.max(e == World.BOTTOM ? 1 : 0, Math.round(len / per * (0.7f + r.nextFloat() * 0.6f)));
            for (int k = 0; k < n; k++) {
                float wid = Math.min(len * 0.45f, 26 + r.nextFloat() * (lots ? 50 : 36));
                float c = len * (0.08f + 0.84f * (k + 0.2f + r.nextFloat() * 0.6f) / n);
                float ht = Math.min(wid * 0.26f, depth * 0.16f) * (0.6f + r.nextFloat() * 0.5f);
                if (ht >= 3) hill(w, s, r, e, c, wid, ht);
            }
        }
        // ---- floating islands ----
        int ground = w.spawnEdge();
        float area = W * H;
        int islands = Math.round(area / (lots ? 16000f : 32000f) * (0.6f + r.nextFloat() * 0.6f));
        if (area > 8000 && islands == 0 && r.nextBoolean()) islands = 1;
        for (int k = 0; k < islands; k++) {
            float iw = 12 + r.nextFloat() * (lots ? 30 : 22);
            float cx = W * (0.15f + r.nextFloat() * 0.7f), cy = H * (0.25f + r.nextFloat() * 0.4f);
            island(w, s, r, ground, cx, cy, Math.min(iw, W * 0.4f), lots);
        }
        // ---- icicles from the top ----
        if (w.edgeOn[World.TOP] && (lots || r.nextFloat() < 0.5f)) {
            int n = 1 + r.nextInt(lots ? 5 : 3);
            for (int k = 0; k < n; k++) {
                int x = Math.round(W * (0.1f + 0.8f * r.nextFloat()));
                int len = 3 + r.nextInt(Math.max(1, Math.min(8, H / 10)));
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
                int y = Math.round(H * (0.3f + r.nextFloat() * 0.4f)), len = Math.min(W / 5, 8 + r.nextInt(10));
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
            int bu = Math.round(c + (r.nextFloat() - 0.5f) * wid * 0.5f), br = 2 + r.nextInt(2);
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
        float thick = Math.max(4, wid * (0.3f + r.nextFloat() * 0.15f));
        int a0 = -Math.round(wid / 2), a1 = Math.round(wid / 2);
        float phase = r.nextFloat() * 6.28f;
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
                int len = 1 + r.nextInt(3);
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
        // a tree on a big island
        if (wid > 20 && (lots || r.nextFloat() < 0.6f)) {
            int at = Math.round((r.nextFloat() - 0.5f) * wid * 0.4f), trunk = 5 + r.nextInt(4);
            for (int b = 1; b <= trunk; b++) {
                put(w, s, cx, cy, tx, ty, upX, upY, at, b, Sand.M_WOOD, g, r.nextInt(3));
                if (b <= 2) put(w, s, cx, cy, tx, ty, upX, upY, at + 1, b, Sand.M_WOOD, g, r.nextInt(3));
            }
            int rad = 3 + r.nextInt(2);
            for (int da = -rad - 1; da <= rad + 1; da++)
                for (int db = -rad; db <= rad; db++) {
                    float q = (da * da) / (float) ((rad + 1) * (rad + 1)) + (db * db) / (float) (rad * rad);
                    if (q <= 1 && r.nextFloat() < 0.92f) put(w, s, cx, cy, tx, ty, upX, upY, at + da, trunk + rad - 1 + db, Sand.M_LEAF, g, r.nextInt(3));
                }
        }
    }

    private static void put(World w, Sand s, float cx, float cy, float tx, float ty, float upX, float upY,
                            int a, int b, byte m, int g, int tone) {
        s.placeTerrain(Math.round(cx + tx * a + upX * b), Math.round(cy + ty * a + upY * b), m, g, tone);
    }
}
