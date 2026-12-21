package com.custom.game120hz;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Floating FPS & telemetry overlay.
 *
 * LIVE · ADB: with Shizuku, real presented game FPS from SurfaceFlinger (see {@link FpsMonitor}).
 * DISPLAY HZ · STANDARD: without it, the display mode rate + vsync pacing, battery, RAM. The badge
 * always says which one is shown, so it never claims game FPS it can't see.
 *
 * Mini and Compact styles, drag, snap and touch lock are in every build; Plus can add styles and options.
 */
public class OverlayService extends Service {
    static final String PREFS = "hyper120_overlay";
    static final String K_ON = "on", K_STYLE = "style", K_X = "x", K_Y = "y";
    static final String K_SIZE = "size", K_OPACITY = "opacity", K_FIELDS = "fields", K_RATE_COLOR = "rate_color", K_LOCK = "lock";
    static final String K_SNAP = "snap", K_GLASS = "glass", K_AUTO = "auto_games", K_LIVE = "prefer_live", K_INTERVAL = "interval";
    private static final String K_FIELDS_V5 = "fields_v5";

    static final int F_TEMP = 1, F_BATT = 2, F_RAM = 4, F_CLOCK = 8, F_HZ = 16, F_POWER = 32, F_FPS = 64,
        F_GRAPH = 128, F_LOWS = 256, F_SOC = 512;
    static final int DEFAULT_FIELDS = F_FPS | F_HZ | F_TEMP | F_POWER | F_GRAPH | F_LOWS;
    static final int FREE_FIELDS = F_FPS | F_HZ | F_TEMP;
    static final float[] SCALES = {0.85f, 1f, 1.3f};
    static final int[] INTERVALS = {500, 1000, 2000};

    static List<OverlaySkin> skins() {
        List<OverlaySkin> out = new ArrayList<>();
        out.add(OverlaySkin.mini());
        out.add(OverlaySkin.compact());
        java.util.Collections.addAll(out, Plus.skins());
        return out;
    }

    /** The saved style, or Mini when this install can't use it. */
    static OverlaySkin skin(Context c) {
        int id = Plus.profileSkin(c, sp(c).getInt(K_STYLE, OverlaySkin.MINI));
        for (OverlaySkin s : skins()) if (s.id == id && s.allowed(c)) return s;
        return OverlaySkin.mini();
    }

    static final String ACTION_TOGGLE_LOCK = "com.custom.game120hz.OVERLAY_LOCK";
    static final String ACTION_STOP = "com.custom.game120hz.OVERLAY_STOP";
    private static final String CHANNEL_ID = "hyper120_overlay";
    private static final int NOTIF_ID = 121;

    private WindowManager wm;
    private View root;
    private LinearLayout box;
    private TextView main, badge, extra;
    private OverlaySkin.Chart chart;
    private WindowManager.LayoutParams lp;
    private FpsMonitor monitor;
    private OverlaySkin skin;
    private float scale = 1f;
    private int fieldMask;
    private boolean byRate, glass, snap, autoGames;
    private int accent;
    private Set<String> selected;
    private ValueAnimator snapAnim;

    // ---------------------------------------------------------------- prefs

    static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static boolean isOn(Context c) { return sp(c).getBoolean(K_ON, false); }

    static int style(Context c) { return skin(c).id; }

    static int size(Context c) { return Perks.hasGold(c) ? Math.max(0, Math.min(2, sp(c).getInt(K_SIZE, 1))) : 1; }
    static int opacity(Context c) { return Perks.hasGold(c) ? Math.max(20, Math.min(100, sp(c).getInt(K_OPACITY, 78))) : 78; }

    static int fields(Context c) {
        if (!Perks.hasGold(c)) return FREE_FIELDS;
        SharedPreferences p = sp(c);
        if (!p.getBoolean(K_FIELDS_V5, false)) {   // 4.7 stored temp/batt/ram/clock only: add the new FPS readings once
            int old = p.getInt(K_FIELDS, -1);
            p.edit().putInt(K_FIELDS, old < 0 ? DEFAULT_FIELDS : old | F_FPS | F_HZ | F_GRAPH).putBoolean(K_FIELDS_V5, true).apply();
        }
        return p.getInt(K_FIELDS, DEFAULT_FIELDS);
    }

    static boolean rateColor(Context c) { return !Perks.hasGold(c) || sp(c).getBoolean(K_RATE_COLOR, true); }
    static boolean glass(Context c) { return !Perks.hasGold(c) || sp(c).getBoolean(K_GLASS, true); }
    /** Do we know which app is in front? Through Shizuku, or usage access where the build offers it. */
    static boolean canSeeForeground(Context c) { return Shell.ready(c) || Plus.canSeeForeground(c); }
    static boolean locked(Context c) { return sp(c).getBoolean(K_LOCK, false); }
    static boolean snap(Context c) { return sp(c).getBoolean(K_SNAP, true); }
    static boolean autoGames(Context c) { return sp(c).getBoolean(K_AUTO, false); }
    static boolean preferLive(Context c) { return sp(c).getBoolean(K_LIVE, true); }
    static int interval(Context c) {
        int v = sp(c).getInt(K_INTERVAL, 1000);
        return v >= 250 && v <= 3000 ? v : 1000;
    }

    static void setInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); sync(c); }
    static void setBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); sync(c); }
    static void resetPosition(Context c) { sp(c).edit().remove(K_X).remove(K_Y).apply(); sync(c); }
    static boolean canDraw(Context c) { return Settings.canDrawOverlays(c); }

    static void setOn(Context c, boolean on) {
        sp(c).edit().putBoolean(K_ON, on).apply();
        sync(c);
    }

    static void setStyle(Context c, int s) {
        sp(c).edit().putInt(K_STYLE, s).apply();
        sync(c);
    }

    /** "LIVE GAME FPS · ADB" when Shizuku is ready and wanted, else "DISPLAY HZ · STANDARD". */
    static boolean liveAvailable(Context c) { return preferLive(c) && Shell.ready(c); }

    /** Starts, restarts (to pick up changes) or stops the overlay to match the saved state. */
    static void sync(Context c) {
        Intent i = new Intent(c, OverlayService.class);
        try {
            if (isOn(c) && canDraw(c)) c.startForegroundService(i);
            else c.stopService(i);
        } catch (Exception background) {
            // Android 12+ refuses foreground starts from the background. While the override service
            // runs the process is already foreground, so a plain start works and is just as safe.
            try { c.startService(i); } catch (Exception ignored) {   // the next app open syncs it
            }
        }
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        Shell.init(this);
        createChannel();
        try {
            startForeground(NOTIF_ID, notification());
        } catch (Exception background) {   // started as a plain service: Auto120Service keeps the process up
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            sp(this).edit().putBoolean(K_ON, false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_TOGGLE_LOCK.equals(action)) {
            sp(this).edit().putBoolean(K_LOCK, !locked(this)).apply();
        }
        if (!isOn(this) || !canDraw(this)) { stopSelf(); return START_NOT_STICKY; }
        if (action != null && !ACTION_TOGGLE_LOCK.equals(action)) {
            Plus.overlayAction(this, action);   // e.g. start/stop a recording: the overlay view stays as it is
            if (root != null) { refreshNotification(); return START_STICKY; }
        }
        // Rebuild on every start so style and customization changes apply at once; one window only.
        removeView();
        skin = skin(this);
        addView();
        refreshNotification();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Plus.overlayStopped(this);
        removeView();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (root != null) root.post(() -> { clampToSafeArea(); applyLayout(); });   // rotation / fold
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    // ---------------------------------------------------------------- view

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView label(float sp, int color, Typeface tf) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        return t;
    }

    private void addView() {
        scale = SCALES[size(this)];
        fieldMask = fields(this);
        byRate = rateColor(this);
        glass = glass(this);
        snap = snap(this);
        autoGames = autoGames(this);
        selected = FpsApplier.loadPackages(this);
        accent = Plus.accent(this)[0];
        int bgAlpha = Math.round(255 * opacity(this) / 100f);

        box = new LinearLayout(this);
        box.setOrientation(skin.horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        box.setGravity(skin.horizontal ? Gravity.CENTER_VERTICAL : Gravity.START);
        box.setBackground(skin.background(this, bgAlpha, accent, glass));
        box.setPadding(dp(skin.padX), dp(skin.padY), dp(skin.padX), dp(skin.padY));

        main = label(skin.mainSp, skin.mainColor, skin.mono ? Typeface.MONOSPACE : Typeface.create("sans-serif-black", Typeface.NORMAL));
        if (skin.glowColor != 0) main.setShadowLayer(dp(6), 0, 0, skin.glowColor);
        box.addView(main);

        if (!skin.numberOnly) {
            badge = label(8.5f, 0xFF94A3B8, Typeface.create("sans-serif-medium", Typeface.BOLD));
            badge.setLetterSpacing(0.08f);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
            if (skin.horizontal) bp.leftMargin = dp(8); else bp.topMargin = dp(3);
            box.addView(badge, bp);
            extra = label(10.5f, skin.extraColor, skin.mono ? Typeface.MONOSPACE : Typeface.DEFAULT);
            extra.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-2, -2);
            if (skin.horizontal) ep.leftMargin = dp(10); else ep.topMargin = dp(4);
            box.addView(extra, ep);
        } else {
            badge = null;
            extra = null;
        }
        View cv = (fieldMask & F_GRAPH) != 0 ? skin.chart(this, accent, scale) : null;
        chart = cv instanceof OverlaySkin.Chart ? (OverlaySkin.Chart) cv : null;
        if (cv != null) {
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(132 * scale), dp(34 * scale));
            gp.topMargin = dp(6);
            box.addView(cv, gp);
        }
        main.setText("…");

        boolean lock = locked(this);
        lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | (lock ? WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : 0),
            PixelFormat.TRANSLUCENT);
        // Android 12+ blocks touches that pass through an overlay drawn above 80% opacity.
        if (lock && Build.VERSION.SDK_INT >= 31) lp.alpha = 0.8f;
        lp.gravity = Gravity.TOP | Gravity.START;
        Rect safe = safeArea();
        lp.x = sp(this).getInt(K_X, safe.left + dp(12));
        lp.y = sp(this).getInt(K_Y, safe.top + (safe.height()) / 3);
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        box.setOnTouchListener(new Dragger());
        root = box;
        try {
            wm.addView(root, lp);
        } catch (Exception e) {   // permission revoked between the check and now
            root = null;
            stopSelf();
            return;
        }
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                int x = lp.x, y = lp.y;
                clampToSafeArea();
                if (x != lp.x || y != lp.y) applyLayout();
            }
        });
        monitor = new FpsMonitor(this, this::render);
        monitor.start(interval(this), preferLive(this));
    }

    private void removeView() {
        if (monitor != null) { monitor.stop(); monitor = null; }
        if (snapAnim != null) snapAnim.cancel();
        if (root != null) {
            try { wm.removeView(root); } catch (Exception ignored) {}
            root = null;
        }
    }

    // ---------------------------------------------------------------- render

    private void render(FpsMonitor.Sample s) {
        if (root == null) return;
        Plus.onSample(this, s);
        if (autoGames && !s.pkg.isEmpty()) {   // only over ticked games
            boolean show = selected.contains(s.pkg);
            root.setVisibility(show ? View.VISIBLE : View.GONE);
            if (!show) return;
        }
        int fps = Math.round(s.fps);
        String unit = s.live ? " FPS" : " Hz";
        boolean showFps = (fieldMask & F_FPS) != 0 || skin.numberOnly;
        String text = showFps ? fps + unit : s.displayHz + " Hz";
        main.setText(skin.bracket ? "[" + text + "]" : text);
        if (skin.glowColor == 0) main.setTextColor(byRate ? FpsMonitor.color(s.fps) : accent);
        if (badge != null) {
            badge.setText(getString(s.live ? R.string.ov_badge_live : R.string.ov_badge_std));
            badge.setTextColor(s.live ? 0xFF4ADE80 : 0xFF94A3B8);
        }
        if (extra != null) {
            List<String> parts = new ArrayList<>();
            if (s.live && (fieldMask & F_HZ) != 0) parts.add(s.displayHz + " Hz");
            if ((fieldMask & F_LOWS) != 0 && s.live) {
                parts.add(String.format(Locale.US, "%.1f ms", s.frameMs));
                parts.add("avg " + Math.round(s.avgFps) + (Float.isNaN(s.low1) ? "" : " · 1% " + Math.round(s.low1)));
            }
            if ((fieldMask & F_TEMP) != 0 && s.battery != null) parts.add(String.format(Locale.US, "%.1f°C", s.battery.tempC));
            if ((fieldMask & F_SOC) != 0 && !Float.isNaN(s.cpuC)) {
                parts.add(String.format(Locale.US, "CPU %.0f°", s.cpuC) + (Float.isNaN(s.gpuC) ? "" : String.format(Locale.US, " GPU %.0f°", s.gpuC)));
            }
            if ((fieldMask & F_POWER) != 0 && s.battery != null && s.battery.currentMa != 0) {
                parts.add(String.format(Locale.US, "%.1f W · %d mA", s.battery.watts, Math.abs(s.battery.currentMa)));
            }
            if ((fieldMask & F_BATT) != 0 && s.battery != null) parts.add(s.battery.level + "%");
            if ((fieldMask & F_RAM) != 0) parts.add("RAM " + s.ramPct + "%");
            String own = Plus.overlayText(this);
            if (!own.isEmpty()) parts.add(0, own);
            if ((fieldMask & F_CLOCK) != 0) parts.add(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            if (parts.isEmpty()) {
                extra.setVisibility(View.GONE);
            } else {
                extra.setVisibility(View.VISIBLE);
                String sep = skin.horizontal ? "  ·  " : null;
                if (sep != null) {
                    extra.setText(android.text.TextUtils.join(sep, parts));
                } else {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < parts.size(); i++) sb.append(i == 0 ? "" : i % 2 == 0 ? "\n" : "  ·  ").append(parts.get(i));
                    extra.setText(sb.toString());
                }
            }
        }
        if (chart != null) chart.set(s.history, s.historyCount, s.displayHz);
    }

    // ---------------------------------------------------------------- position

    /** Screen area clear of the status bar, notch / punch-hole and navigation bar. */
    private Rect safeArea() {
        Rect r = new Rect();
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowMetrics m = wm.getCurrentWindowMetrics();
            android.graphics.Insets in = m.getWindowInsets().getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            r.set(in.left, in.top, m.getBounds().width() - in.right, m.getBounds().height() - in.bottom);
        } else {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int sb = dp(28);
            r.set(0, sb, dm.widthPixels, dm.heightPixels - dp(24));
        }
        return r;
    }

    private void clampToSafeArea() {
        if (root == null) return;
        Rect s = safeArea();
        int w = root.getWidth(), h = root.getHeight();
        lp.x = Math.max(s.left, Math.min(lp.x, s.right - w));
        lp.y = Math.max(s.top, Math.min(lp.y, s.bottom - h));
    }

    private void applyLayout() {
        if (root == null) return;
        try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
    }

    private void savePosition() {
        sp(this).edit().putInt(K_X, lp.x).putInt(K_Y, lp.y).apply();
    }

    /** Glides to the nearest side edge (keeps a small margin) on release. */
    private void snapToEdge() {
        Rect s = safeArea();
        int w = root.getWidth();
        int margin = dp(6);
        int target = (lp.x + w / 2) < (s.left + s.right) / 2 ? s.left + margin : s.right - w - margin;
        if (snapAnim != null) snapAnim.cancel();
        snapAnim = ValueAnimator.ofInt(lp.x, target);
        snapAnim.setDuration(420);
        snapAnim.setInterpolator(Motion.SPRING_SOFT);
        snapAnim.addUpdateListener(a -> { lp.x = (Integer) a.getAnimatedValue(); applyLayout(); });
        snapAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { savePosition(); }
        });
        snapAnim.start();
    }

    /** Drag anywhere; snaps to the edge and remembers the spot. Locked overlays don't get touches at all. */
    private class Dragger implements View.OnTouchListener {
        private float sx, sy;
        private int ox, oy;
        private boolean dragging;
        private final int slop = ViewConfiguration.get(OverlayService.this).getScaledTouchSlop();

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (snapAnim != null) snapAnim.cancel();
                    sx = e.getRawX(); sy = e.getRawY(); ox = lp.x; oy = lp.y;
                    dragging = false;
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(100).start();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                    if (!dragging && Math.hypot(dx, dy) < slop) return true;
                    dragging = true;
                    lp.x = ox + Math.round(dx);
                    lp.y = oy + Math.round(dy);
                    clampToSafeArea();
                    applyLayout();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(Motion.SPRING_BOUNCY).start();
                    if (dragging && snap) snapToEdge();
                    else savePosition();
                    return true;
            }
            return false;
        }
    }

    // ---------------------------------------------------------------- notification

    private void createChannel() {
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
            getString(R.string.overlay_channel), NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(ch);
    }

    void refreshNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_ID, notification());
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 5, new Intent(this, HomeActivity.class),
            PendingIntent.FLAG_IMMUTABLE);
        PendingIntent lock = PendingIntent.getService(this, 6,
            new Intent(this, OverlayService.class).setAction(ACTION_TOGGLE_LOCK), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 7,
            new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        boolean locked = locked(this);
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.overlay_notif))
            .setContentText(getString(liveAvailable(this) ? R.string.ov_badge_live : R.string.ov_badge_std))
            .setSmallIcon(R.drawable.ic_tile)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(new Notification.Action.Builder(null,
                getString(locked ? R.string.ov_unlock_touch : R.string.ov_lock_touch), lock).build())
            .addAction(new Notification.Action.Builder(null, getString(R.string.ov_stop), stop).build());
        Plus.overlayActions(this, b);
        return b.build();
    }
}
