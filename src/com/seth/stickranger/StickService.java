package com.seth.stickranger;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Choreographer;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayList;

public class StickService extends Service implements SensorEventListener, Choreographer.FrameCallback {
    static final String ACTION_STOP = "com.seth.stickranger.STOP";
    static final String ACTION_SLIME = "com.seth.stickranger.SLIME";
    static final String ACTION_BAT = "com.seth.stickranger.BAT";
    static final String ACTION_RESET = "com.seth.stickranger.RESET";
    static final String ACTION_TERRAIN = "com.seth.stickranger.TERRAIN";
    static final String ACTION_ARMADILLO = "com.seth.stickranger.ARMADILLO";
    static final String PREFS = "stick", KEY_COUNT = "count", KEY_SPAWN = "spawnMult",
            KEY_RESPAWN = "respawnIdx", KEY_TEAM = "team", KEY_PVP = "pvpPct",
            KEY_MELEE = "melee", KEY_RANGED = "ranged", KEY_CLASS = "class", KEY_LEVELS = "levels", KEY_MAX_ENEMIES = "maxEnemies",
            KEY_ACTIVE = "active", KEY_SPEED = "speed", KEY_EDGE = "edgeOn", KEY_STAYPUT = "stayPut",
            KEY_TERRAIN = "terrain", KEY_TOUGH = "terrainTough", KEY_GRAB = "grabSize",
            KEY_RULE = "rule", KEY_KOS = "kosToWin", KEY_ROUND_MIN = "roundMinutes";
    static final int GRAB_DEFAULT = 6, GRAB_MAX = 16;
    static final int PVP_DEFAULT_PCT = 10;
    /** Respawn delay choices in seconds; 0 = never. */
    static final int[] RESPAWN_SECONDS = {0, 3, 5, 10, 20, 30, 60};
    static final int RESPAWN_DEFAULT = 2;
    static final long TICK_NS = 20_000_000L;          // 50 Hz, Stick Ranger's rate
    static final int TOUCH_CELLS = 24;                // touch target size in game pixels

    private WindowManager wm;
    private Context winCtx;
    private Display display;
    private PixelView pixelView;
    private WindowManager.LayoutParams pixelLp;
    private final ArrayList<View> touchViews = new ArrayList<>();
    private final ArrayList<WindowManager.LayoutParams> touchLps = new ArrayList<>();
    // invisible touch targets over the terrain, so a finger can pick it up
    private final ArrayList<View> landViews = new ArrayList<>();
    private final ArrayList<WindowManager.LayoutParams> landLps = new ArrayList<>();
    static final int LAND_MAX = 24;
    private boolean landDrag;
    private int landMan = -1, landTick;
    private View skipView;                            // full screen while the results show: a tap skips them
    private SensorManager sm;
    private SharedPreferences prefs;
    private SharedPreferences.OnSharedPreferenceChangeListener prefListener;

    private final World world = new World();
    /** The running overlay, for the settings screen's Stats tab (same process, same main thread). */
    static StickService running;

    World world() { return world; }
    private int P;                 // screen pixels per game pixel
    private int sw, sh, offX, offY;
    private Bitmap bitmap;
    private int[] buf;
    private long lastNanos = 0, acc = 0;

    private float lax, lay, laz;
    private boolean haveLp;

    // touch: one gesture at a time
    private int dragIdx = -1;
    private long downTime;
    private float downX, downY;

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(a)) { stopSelf(); return START_NOT_STICKY; }
        goForeground();
        if (pixelView == null) {
            if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
            createOverlay();
        }
        if (ACTION_SLIME.equals(a)) world.spawnSlime();
        if (ACTION_BAT.equals(a)) world.spawnBat();
        if (ACTION_ARMADILLO.equals(a)) world.spawnArmadillo();
        if (ACTION_RESET.equals(a)) world.resetRound();
        if (ACTION_TERRAIN.equals(a)) world.newTerrain();
        return START_STICKY;
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("stick", "Stick Ranger", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stopPi = PendingIntent.getService(this, 1,
                new Intent(this, StickService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent slimePi = PendingIntent.getService(this, 3,
                new Intent(this, StickService.class).setAction(ACTION_SLIME), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent batPi = PendingIntent.getService(this, 4,
                new Intent(this, StickService.class).setAction(ACTION_BAT), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent openPi = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Icon icon = Icon.createWithResource(this, R.drawable.ic_stat);
        Notification n = new Notification.Builder(this, "stick")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Stick Rangers are out")
                .setContentText("Tap to change settings")
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(icon, "Stop", stopPi).build())
                .addAction(new Notification.Action.Builder(icon, "Slime", slimePi).build())
                .addAction(new Notification.Action.Builder(icon, "Bat", batPi).build())
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    /** Is this stickman out? (Older settings kept a count: the first n were out.) */
    static boolean isActive(SharedPreferences p, int slot) {
        return p.getInt(KEY_ACTIVE + slot, slot < p.getInt(KEY_COUNT, 1) ? 1 : 0) != 0;
    }

    private void applyPrefs() {
        for (int i = 0; i < 4; i++) if (world.slotActive[i] != isActive(prefs, i)) world.setActive(i, isActive(prefs, i));
        world.spawnMult = Math.max(0, Math.min(50, prefs.getInt(KEY_SPAWN, 1)));
        world.maxEnemies = Math.max(1, Math.min(100, prefs.getInt(KEY_MAX_ENEMIES, 8)));
        world.timeScale = Math.max(0, Math.min(10, prefs.getInt(KEY_SPEED, 10))) / 10f;
        for (int e = 0; e < 4; e++) world.setEdge(e, prefs.getInt(KEY_EDGE + e, 1) != 0);
        world.stayPut = prefs.getInt(KEY_STAYPUT, 1) != 0;
        world.setTerrain(Math.max(0, Math.min(Level.FIRST+Level.ALL.length-1, prefs.getInt(KEY_TERRAIN, Terrain.SOME))), prefs.getInt(KEY_TOUGH, 0) != 0);
        world.grabSize = Math.max(0, Math.min(GRAB_MAX, prefs.getInt(KEY_GRAB, GRAB_DEFAULT)));
        world.round.skipHint = "TAP";
        world.round.setRules(prefs.getInt(KEY_RULE, Round.FREE), prefs.getInt(KEY_KOS, 3), prefs.getInt(KEY_ROUND_MIN, 3));
        int ri = Math.max(0, Math.min(RESPAWN_SECONDS.length - 1, prefs.getInt(KEY_RESPAWN, RESPAWN_DEFAULT)));
        world.respawnTicks = RESPAWN_SECONDS[ri] * 50;
        world.pvpMult = Math.max(5, Math.min(100, prefs.getInt(KEY_PVP, PVP_DEFAULT_PCT))) / 100f;
        world.setLevels(prefs.getInt(KEY_LEVELS, 0) == 1);
        for (int i = 0; i < 4; i++) {
            world.setTeam(i, prefs.getInt(KEY_TEAM + i, Stick.TEAM_YELLOW));
            world.setLoadout(i, prefs.getInt(KEY_MELEE + i, -1), prefs.getInt(KEY_RANGED + i, -1));
            world.setClass(i, prefs.getInt(KEY_CLASS + i, Stick.CLASS_NONE));
        }
    }

    private void createOverlay() {
        running = this;
        winCtx = this;
        DisplayManager dm = getSystemService(DisplayManager.class);
        display = dm.getDisplay(Display.DEFAULT_DISPLAY);
        if (Build.VERSION.SDK_INT >= 30) {
            winCtx = createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        wm = winCtx.getSystemService(WindowManager.class);
        float density = getResources().getDisplayMetrics().density;
        P = Math.max(2, Math.round(3 * density));   // one game pixel = 3 dp

        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPremultiplied = false;
        Bitmap spr = BitmapFactory.decodeResource(getResources(), R.drawable.green_slime, o);
        if (spr != null && spr.getWidth() == 16 && spr.getHeight() == 16) {
            int[] px = new int[256];
            spr.getPixels(px, 0, 16, 0, 0, 16, 16);
            world.setSlimeSprite16(px);
        }

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefListener = (p, k) -> applyPrefs();
        prefs.registerOnSharedPreferenceChangeListener(prefListener);

        // Full-screen pixel layer. It never takes touches, and its 0.8 alpha is
        // what Android 12+ requires before it lets touches pass through to apps below.
        pixelLp = new WindowManager.LayoutParams(1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        pixelLp.gravity = Gravity.TOP | Gravity.LEFT;
        pixelLp.alpha = 0.8f;
        cutout(pixelLp);

        updateScreen(true);
        applyPrefs();

        pixelView = new PixelView(winCtx, this);
        wm.addView(pixelView, pixelLp);
        syncTouchWindows();

        sm = getSystemService(SensorManager.class);
        Sensor accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accel != null) sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME);

        Choreographer.getInstance().postFrameCallback(this);
    }

    /** One small invisible touch target per stickman, following him around. */
    @SuppressLint("ClickableViewAccessibility")
    private void syncTouchWindows() {
        while (touchViews.size() > world.men.size()) {
            int i = touchViews.size() - 1;
            if (dragIdx == i) dragIdx = -1;
            try { wm.removeView(touchViews.get(i)); } catch (Exception ignored) { }
            touchViews.remove(i);
            touchLps.remove(i);
        }
        while (touchViews.size() < world.men.size()) {
            final int idx = touchViews.size();
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(TOUCH_CELLS * P, TOUCH_CELLS * P,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = -10000;
            cutout(lp);
            View v = new View(winCtx);
            v.setOnTouchListener((view, e) -> onTouch(idx, e));
            wm.addView(v, lp);
            touchViews.add(v);
            touchLps.add(lp);
        }
    }

    private static void cutout(WindowManager.LayoutParams lp) {
        if (Build.VERSION.SDK_INT >= 30) lp.layoutInDisplayCutoutMode = 3; // ALWAYS
        else if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        Choreographer.getInstance().removeFrameCallback(this);
        if (sm != null) sm.unregisterListener(this);
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        if (pixelView != null) {
            try { wm.removeView(pixelView); } catch (Exception ignored) { }
            for (View v : touchViews) try { wm.removeView(v); } catch (Exception ignored) { }
            for (View v : landViews) try { wm.removeView(v); } catch (Exception ignored) { }
            if (skipView != null) try { wm.removeView(skipView); } catch (Exception ignored) { }
            skipView = null;
            landViews.clear();
            landLps.clear();
            touchViews.clear();
            touchLps.clear();
            pixelView = null;
        }
        super.onDestroy();
    }

    /** Returns true if the screen size changed. */
    private boolean updateScreen(boolean force) {
        int w, h;
        if (Build.VERSION.SDK_INT >= 30) {
            Rect b = wm.getCurrentWindowMetrics().getBounds();
            w = b.width();
            h = b.height();
        } else {
            DisplayMetrics m = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(m);
            w = m.widthPixels;
            h = m.heightPixels;
        }
        if (!force && w == sw && h == sh) return false;
        sw = w;
        sh = h;
        int gw = sw / P, gh = sh / P;
        offX = (sw - gw * P) / 2;
        offY = (sh - gh * P) / 2;
        world.resize(gw, gh);
        bitmap = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888);
        buf = new int[gw * gh];
        pixelLp.x = 0;
        pixelLp.y = 0;
        pixelLp.width = sw;
        pixelLp.height = sh;
        return true;
    }

    // ---------- accelerometer (only used for a stickman you've thrown) ----------
    @Override
    public void onSensorChanged(SensorEvent e) {
        float ax = e.values[0], ay = e.values[1], az = e.values[2];
        if (!haveLp) { lax = ax; lay = ay; laz = az; haveLp = true; }
        lax += 0.1f * (ax - lax);
        lay += 0.1f * (ay - lay);
        laz += 0.1f * (az - laz);
        int rot = display != null ? display.getRotation() : 0;
        float sx, sy;
        switch (rot) {
            case 1: sx = -lay; sy = lax; break;
            case 2: sx = -lax; sy = -lay; break;
            case 3: sx = lay; sy = -lax; break;
            default: sx = lax; sy = lay;
        }
        world.gX = -sx / 9.81f;
        world.gY = sy / 9.81f;
    }

    @Override
    public void onAccuracyChanged(Sensor s, int a) { }

    // ---------- loop ----------
    @Override
    public void doFrame(long nanos) {
        if (pixelView == null) return;
        if (lastNanos != 0) acc += (long) (Math.min(100_000_000L, nanos - lastNanos) * world.timeScale);   // slow time
        lastNanos = nanos;
        if (updateScreen(false)) {
            try { wm.updateViewLayout(pixelView, pixelLp); } catch (Exception ignored) { }
        }
        int ticks = 0;
        while (acc >= TICK_NS && ticks < 5) {
            world.tick();
            acc -= TICK_NS;
            ticks++;
        }
        if (ticks == 0 && world.timeScale < 1) {
            // slow time: no tick this frame, but draw the in-between so motion stays smooth
            world.render(buf, Math.min(1f, acc / (float) TICK_NS));
            bitmap.setPixels(buf, 0, world.gw, 0, 0, world.gw, world.gh);
            pixelView.invalidate();
        }
        if (ticks > 0) {
            syncTouchWindows();
            if (++landTick >= 15 && !landDrag && landMan < 0) { landTick = 0; syncLandWindows(); }
            syncSkipWindow();
            world.render(buf, Math.min(1f, acc / (float) TICK_NS));
            bitmap.setPixels(buf, 0, world.gw, 0, 0, world.gw, world.gh);
            pixelView.invalidate();
            for (int i = 0; i < touchViews.size() && i < world.men.size(); i++) {
                if (i == dragIdx) continue;
                Stick s = world.men.get(i);
                WindowManager.LayoutParams lp = touchLps.get(i);
                int tx, ty;
                if (s.hidden()) { tx = -10000; ty = 0; }
                else {
                    tx = Math.round(offX + world.manCenterX(s) * P - lp.width / 2f);
                    ty = Math.round(offY + world.manCenterY(s) * P - lp.height / 2f);
                }
                if (Math.abs(tx - lp.x) > 2 || Math.abs(ty - lp.y) > 2) {
                    lp.x = tx;
                    lp.y = ty;
                    try { wm.updateViewLayout(touchViews.get(i), lp); } catch (Exception ignored) { }
                }
            }
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    /**
     * Cover the terrain a finger could pick up with a few invisible touch
     * windows (tiles with enough earth in them, merged into rectangles), so
     * touches everywhere else still reach the apps underneath.
     */
    @SuppressLint("ClickableViewAccessibility")
    private void syncLandWindows() {
        ArrayList<int[]> rects = new ArrayList<>();
        Sand sd = world.sand;
        if (world.grabSize > 0 && sd.cell != null && sd.looseCount + sd.heldCount + sd.terrainCount > 0) {
            for (int tile = 8; tile <= 64; tile *= 2) {
                rects.clear();
                int nx = (world.gw + tile - 1) / tile, ny = (world.gh + tile - 1) / tile;
                boolean[] on = new boolean[nx * ny];
                int[] cnt = new int[nx * ny];
                for (int y = 0; y < world.gh; y++)
                    for (int x = 0; x < world.gw; x++) if (sd.grabCell(y * world.gw + x)) cnt[(y / tile) * nx + x / tile]++;
                for (int k = 0; k < on.length; k++) on[k] = cnt[k] >= tile * tile / 6;
                ArrayList<int[]> growing = new ArrayList<>();
                for (int ty = 0; ty < ny; ty++) {
                    ArrayList<int[]> next = new ArrayList<>();
                    for (int tx = 0; tx < nx; ) {
                        if (!on[ty * nx + tx]) { tx++; continue; }
                        int x0 = tx;
                        while (tx < nx && on[ty * nx + tx]) tx++;
                        int[] r = null;
                        for (int[] g : growing) if (g[0] == x0 && g[2] == tx) { r = g; break; }
                        if (r != null) { r[3] = ty + 1; growing.remove(r); next.add(r); }
                        else { r = new int[]{x0, ty, tx, ty + 1}; next.add(r); rects.add(r); }
                    }
                    growing = next;
                }
                for (int[] r : rects) { r[0] *= tile; r[1] *= tile; r[2] *= tile; r[3] *= tile; }
                if (rects.size() <= LAND_MAX) break;
            }
            if (rects.size() > LAND_MAX) rects.subList(LAND_MAX, rects.size()).clear();
        }
        while (landViews.size() < rects.size()) {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(1, 1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = -10000;
            cutout(lp);
            View v = new View(winCtx);
            v.setOnTouchListener((view, e) -> onLandTouch(e));
            try { wm.addView(v, lp); } catch (Exception ex) { break; }
            landViews.add(v);
            landLps.add(lp);
        }
        for (int i = 0; i < landViews.size(); i++) {
            WindowManager.LayoutParams lp = landLps.get(i);
            int x, y, w, h;
            if (i < rects.size()) {
                int[] r = rects.get(i);
                x = offX + r[0] * P; y = offY + r[1] * P;
                w = (Math.min(world.gw, r[2]) - r[0]) * P; h = (Math.min(world.gh, r[3]) - r[1]) * P;
            } else { x = -10000; y = 0; w = 1; h = 1; }
            if (lp.x == x && lp.y == y && lp.width == w && lp.height == h) continue;
            lp.x = x; lp.y = y; lp.width = w; lp.height = h;
            try { wm.updateViewLayout(landViews.get(i), lp); } catch (Exception ignored) { }
        }
    }

    /** While the results show, a full-screen touch window: a tap starts the next round. */
    @SuppressLint("ClickableViewAccessibility")
    private void syncSkipWindow() {
        boolean want = world.round.state == Round.RESULTS;
        if (want == (skipView != null)) return;
        if (!want) {
            try { wm.removeView(skipView); } catch (Exception ignored) { }
            skipView = null;
            return;
        }
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(sw, sh,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        cutout(lp);
        View v = new View(winCtx);
        v.setOnTouchListener((view, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) world.round.skip();
            return true;
        });
        try { wm.addView(v, lp); skipView = v; } catch (Exception ignored) { }
    }

    /** A finger on the terrain: it picks up a clump (or the stickman standing there), drags it, and throws it. */
    private boolean onLandTouch(MotionEvent e) {
        float gx = (e.getRawX() - offX) / P, gy = (e.getRawY() - offY) / P;
        if (landMan >= 0) {                                 // this touch turned out to be on a stickman
            int idx = landMan;
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) landMan = -1;
            return onTouch(idx, e);
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (dragIdx >= 0) return false;
                float half = TOUCH_CELLS / 2f;
                for (int i = 0; i < world.men.size(); i++) {
                    Stick s = world.men.get(i);
                    if (s.hidden()) continue;
                    if (Math.abs(gx - world.manCenterX(s)) <= half && Math.abs(gy - world.manCenterY(s)) <= half) {
                        landMan = i;
                        return onTouch(i, e);
                    }
                }
                landDrag = world.grabTerrain(gx, gy);
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                if (landDrag) world.moveTerrainGrab(gx, gy);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (landDrag) {
                    world.moveTerrainGrab(gx, gy);
                    world.releaseTerrain();
                    landDrag = false;
                }
                return true;
        }
        return false;
    }

    // ---------- touch ----------
    private boolean onTouch(int idx, MotionEvent e) {
        if (idx >= world.men.size()) return false;
        Stick s = world.men.get(idx);
        float gx = (e.getRawX() - offX) / P, gy = (e.getRawY() - offY) / P;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (dragIdx >= 0 && dragIdx != idx) return false;
                dragIdx = idx;
                downTime = e.getEventTime();
                downX = gx;
                downY = gy;
                world.grab(s, gx, gy);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragIdx == idx) world.moveGrab(s, gx, gy);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragIdx != idx) return true;
                dragIdx = -1;
                world.release(s);
                if (e.getEventTime() - downTime < 250 && Math.hypot(gx - downX, gy - downY) < 3) world.tap(s);
                return true;
        }
        return false;
    }

    static final class PixelView extends View {
        private final Paint paint = new Paint();
        private final Rect dst = new Rect();
        private final StickService s;

        PixelView(Context c, StickService s) {
            super(c);
            this.s = s;
            paint.setFilterBitmap(false);
            paint.setAntiAlias(false);
            paint.setDither(false);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (s.bitmap == null) return;
            dst.set(s.offX, s.offY, s.offX + s.world.gw * s.P, s.offY + s.world.gh * s.P);
            c.drawBitmap(s.bitmap, null, dst, paint);
        }
    }
}
