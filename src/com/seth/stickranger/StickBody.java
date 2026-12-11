package com.seth.stickranger;

/**
 * Stick Ranger style soft body, ported from StickSimulation's stickman.ts.
 *
 * 11 Verlet points joined by distance constraints. Nothing is animated by hand:
 * the figure stays upright because the head and hips feel negative gravity while
 * the feet feel extra gravity, and walking is a periodic kick of the rear knee.
 * Here "down" is a vector, so the same trick lets him stand on any screen edge.
 * Units: game pixels, fixed ticks of 1/50 s.
 */
final class StickBody {
    static final int HEAD = 0, NECK = 1, WAIST = 2, ELBOW_L = 3, ELBOW_R = 4,
            HAND_L = 5, HAND_R = 6, KNEE_L = 7, KNEE_R = 8, FOOT_L = 9, FOOT_R = 10, N = 11;

    static final int[][] BONES = {
            {0, 1}, {1, 2}, {1, 3}, {3, 5}, {1, 4}, {4, 6}, {2, 7}, {7, 9}, {2, 8}, {8, 10}};

    /** Standing pose relative to the point between the feet (x right, y up negative). */
    private static final float[][] REST = {
            {0, -16.8f}, {0, -13.2f}, {0, -9.6f}, {-2.5f, -9.5f}, {2.5f, -9.5f},
            {-3, -5.2f}, {3, -5.2f}, {-2.8f, -5}, {2.8f, -5}, {-3, 0}, {3, 0}};

    static final float DAMPING = 0.99f;
    static final int AIRBORNE_GRACE = 10;
    static final float TANGENT_FRICTION = 0.5f;
    static final float BOUNCE = 0.25f;
    static final float DRAG_FOLLOW = 0.45f;

    float damping = DAMPING;
    final float[] x = new float[N], y = new float[N], px = new float[N], py = new float[N];
    int airborne = 0;
    int stepCooldown = 0;
    int dragJoint = -1;
    float dragX, dragY;
    /** Contacts per screen edge during the last tick (see World edge ids). */
    final int[] contacts = new int[4];
    int contactAny = 0;

    // Weapon hand bias, set by World each tick (StickBladeRPG's carry/swing bias).
    float handTX, handTY, handBias = 0, handDamp = 0;
    float handLTX, handLTY, handLBias = 0, handLDamp = 0;   // benders use both hands
    /** Gentle per-joint pose targets (head look, stance, sitting...), set fresh by World each tick. */
    final float[] poseX = new float[N], poseY = new float[N], poseK = new float[N];
    boolean limp = false;
    int lastKnee = KNEE_L;

    // Stuns (set by World). A pinned joint is frozen in place: nothing moves it but
    // the user's finger. A slack joint has been zapped: no muscle, so no stance,
    // pose or hand forces; it just falls and flops on its bones.
    final boolean[] pinned = new boolean[N], slack = new boolean[N];
    final float[] pinX = new float[N], pinY = new float[N];
    boolean anyPinned, anySlack;

    void pin(int i) {
        if (pinned[i]) return;
        pinned[i] = true;
        pinX[i] = x[i];
        pinY[i] = y[i];
        anyPinned = true;
    }

    void unpinAll() {
        for (int i = 0; i < N; i++) pinned[i] = false;
        anyPinned = false;
    }

    /** Frozen joints back where they were frozen, with no speed. */
    void applyPins() {
        if (!anyPinned) return;
        for (int i = 0; i < N; i++) {
            if (!pinned[i] || i == dragJoint) continue;
            x[i] = px[i] = pinX[i];
            y[i] = py[i] = pinY[i];
        }
    }

    private boolean held(int i) { return pinned[i] && i != dragJoint; }

    void reset(float fx, float fy, float dx, float dy) {
        float rx = dy, ry = -dx;   // "right" for this down vector
        for (int i = 0; i < N; i++) {
            float ox = REST[i][0], oy = REST[i][1];
            x[i] = px[i] = fx + rx * ox + dx * (oy - 0.01f);
            y[i] = py[i] = fy + ry * ox + dy * (oy - 0.01f);
        }
        airborne = 0;
        stepCooldown = 0;
    }

    /** Joint positions of the standing pose with feet at (fx,fy) on a surface whose down is (dx,dy). */
    static void restPose(float fx, float fy, float dx, float dy, float[] ox, float[] oy) {
        float rx = dy, ry = -dx;
        for (int i = 0; i < N; i++) {
            ox[i] = fx + rx * REST[i][0] + dx * REST[i][1];
            oy[i] = fy + ry * REST[i][0] + dy * REST[i][1];
        }
    }

    float feetX() { return (x[FOOT_L] + x[FOOT_R]) * 0.5f; }
    float feetY() { return (y[FOOT_L] + y[FOOT_R]) * 0.5f; }

    private void integrate(int i, float gx, float gy) {
        float vx = (x[i] - px[i] + gx) * damping;
        float vy = (y[i] - py[i] + gy) * damping;
        px[i] = x[i];
        py[i] = y[i];
        x[i] += vx;
        y[i] += vy;
    }

    private void constrain(int i, int j, float len, float wa, float wb) {
        float dx = x[i] - x[j], dy = y[i] - y[j];
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d == 0) return;
        dx /= d;
        dy /= d;
        float delta = len - d;
        if (i == dragJoint || held(i)) wa = 0;
        if (j == dragJoint || held(j)) wb = 0;
        if (wa == 0 && wb == 0) return;
        if (wa == 0) wb = Math.min(1, wb * 2);          // the free end takes the whole correction
        else if (wb == 0) wa = Math.min(1, wa * 2);
        x[i] += dx * delta * wa;
        y[i] += dy * delta * wa;
        x[j] -= dx * delta * wb;
        y[j] -= dy * delta * wb;
    }

    private void applyConstraints() {
        constrain(0, 1, 3.6f, .5f, .5f);
        constrain(1, 2, 3.6f, .5f, .5f);
        constrain(1, 3, 4.8f, .5f, .5f);
        constrain(1, 4, 4.8f, .5f, .5f);
        constrain(3, 5, 4.8f, .5f, .5f);
        constrain(4, 6, 4.8f, .5f, .5f);
        constrain(2, 7, 4.8f, .5f, .5f);
        constrain(2, 8, 4.8f, .5f, .5f);
        constrain(7, 9, 4.8f, .5f, .5f);
        constrain(8, 10, 4.8f, .5f, .5f);
        // Soft knee spacing keeps the legs from scissoring through each other.
        constrain(7, 8, 6, .1f, .1f);
    }

    /**
     * One tick.
     * @param upright  use the Stick Ranger standing trick toward (dx,dy)
     * @param gx,gy    ragdoll gravity (px/tick^2) when not upright
     * @param fwdX,fwdY walking direction (0,0 to stand still)
     */
    void tick(boolean upright, float dx, float dy, float gx, float gy,
              float fwdX, float fwdY, int stepEvery, float kick,
              float minX, float minY, float maxX, float maxY) {
        airborne++;
        for (int i = 0; i < N; i++) {
            if (held(i)) continue;
            if (slack[i]) { integrate(i, gx != 0 || gy != 0 ? gx : dx * 0.1f, gx != 0 || gy != 0 ? gy : dy * 0.1f); continue; }
            if (upright) {
                float k = i == HEAD ? -0.2f : i == WAIST ? -0.1f : i >= FOOT_L ? 0.3f : 0f;
                integrate(i, dx * k, dy * k);
            } else {
                integrate(i, gx, gy);
            }
        }

        if (dragJoint >= 0) {
            x[dragJoint] += (dragX - x[dragJoint]) * DRAG_FOLLOW;
            y[dragJoint] += (dragY - y[dragJoint]) * DRAG_FOLLOW;
        }

        if (upright && contactAny > 0 && dragJoint < 0 && (fwdX != 0 || fwdY != 0)) {
            walk(dx, dy, fwdX, fwdY, stepEvery, kick);
        }

        if (handBias > 0 && dragJoint < 0 && !pinned[HAND_R] && !slack[HAND_R]) biasHand(HAND_R, handTX, handTY, handBias, handDamp);
        if (handLBias > 0 && dragJoint < 0 && !pinned[HAND_L] && !slack[HAND_L]) biasHand(HAND_L, handLTX, handLTY, handLBias, handLDamp);
        if (dragJoint < 0) {
            for (int i = 0; i < N; i++) {
                float k = poseK[i];
                if (k <= 0 || pinned[i] || slack[i]) continue;
                // move the joint and its previous position together: it shifts without gaining speed
                float sx = (poseX[i] - x[i]) * k, sy = (poseY[i] - y[i]) * k;
                x[i] += sx; y[i] += sy; px[i] += sx; py[i] += sy;
            }
        }

        applyConstraints();
        applyPins();

        contactAny = 0;
        contacts[0] = contacts[1] = contacts[2] = contacts[3] = 0;
        for (int i = 0; i < N; i++) {
            if (held(i)) { contactAny++; continue; }     // stuck fast counts as holding on
            collide(i, minX, minY, maxX, maxY);
        }
        if (contactAny > 0) airborne = 0;
    }

    /** Kick the rear knee forward and "up" (against the down vector). */
    private void walk(float dx, float dy, float fx, float fy, int stepEvery, float kick) {
        if (stepCooldown > 0) { stepCooldown--; return; }
        stepCooldown = stepEvery;
        for (int j = KNEE_L; j <= FOOT_R; j++) if (pinned[j] || slack[j]) return;   // no walking on stunned legs
        float aL = x[FOOT_L] * fx + y[FOOT_L] * fy;
        float aR = x[FOOT_R] * fx + y[FOOT_R] * fy;
        int knee = aL < aR ? KNEE_L : KNEE_R;
        lastKnee = knee;
        if (limp && knee == KNEE_R) { kick *= 0.55f; stepCooldown += stepEvery / 3; }   // favouring one leg
        float lift = 0.6f * 3;
        x[knee] += fx * 4 * kick - dx * lift;
        y[knee] += fy * 4 * kick - dy * lift;
    }

    /**
     * StickBladeRPG's weapon hand bias: shift position and previous position
     * together toward the target, then bleed velocity so the arm settles.
     * The shift is cancelled across the body so the hand can't tow the figure.
     */
    private void biasHand(int h, float tx, float ty, float bias, float damp) {
        float sx = (tx - x[h]) * bias, sy = (ty - y[h]) * bias;
        x[h] += sx; y[h] += sy; px[h] += sx; py[h] += sy;
        px[h] += (x[h] - px[h]) * damp;
        py[h] += (y[h] - py[h]) * damp;
        float cx = sx / N, cy = sy / N;
        for (int i = 0; i < N; i++) { x[i] -= cx; y[i] -= cy; px[i] -= cx; py[i] -= cy; }
    }

    private void collide(int i, float minX, float minY, float maxX, float maxY) {
        float vx = x[i] - px[i], vy = y[i] - py[i];
        boolean hit = false;
        if (x[i] < minX) { x[i] = minX; vx = -vx * BOUNCE; vy *= TANGENT_FRICTION; contacts[3]++; hit = true; }
        else if (x[i] > maxX) { x[i] = maxX; vx = -vx * BOUNCE; vy *= TANGENT_FRICTION; contacts[1]++; hit = true; }
        if (y[i] < minY) { y[i] = minY; vy = -vy * BOUNCE; vx *= TANGENT_FRICTION; contacts[2]++; hit = true; }
        else if (y[i] > maxY) { y[i] = maxY; vy = -vy * BOUNCE; vx *= TANGENT_FRICTION; contacts[0]++; hit = true; }
        if (hit) {
            contactAny++;
            px[i] = x[i] - vx;
            py[i] = y[i] - vy;
        }
    }

    /** Push every point (velocity change in px/tick). */
    void impulse(float vx, float vy) {
        for (int i = 0; i < N; i++) { if (!held(i)) { px[i] -= vx; py[i] -= vy; } }
    }

    void clampSpeed(float max) {
        for (int i = 0; i < N; i++) {
            float vx = x[i] - px[i], vy = y[i] - py[i];
            float s = (float) Math.hypot(vx, vy);
            if (s > max) { px[i] = x[i] - vx * max / s; py[i] = y[i] - vy * max / s; }
        }
    }

    boolean grab(float gx, float gy) {
        float best = Float.MAX_VALUE;
        int bi = -1;
        for (int i = 0; i < N; i++) {
            float d = (x[i] - gx) * (x[i] - gx) + (y[i] - gy) * (y[i] - gy);
            if (d < best) { best = d; bi = i; }
        }
        dragJoint = bi;
        dragX = gx;
        dragY = gy;
        return bi >= 0;
    }

    boolean isFinite() {
        for (int i = 0; i < N; i++) if (!Float.isFinite(x[i]) || !Float.isFinite(y[i])) return false;
        return true;
    }
}
