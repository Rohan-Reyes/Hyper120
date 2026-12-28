package com.custom.game120hz;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Choreographer;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Liquid Glass, the app's design language from v5.
 *
 * Nothing here is a baked texture: every surface is lit live by {@link Light}, a virtual light
 * that follows how the phone is tilted (game rotation sensor, smoothed on the vsync). The rim
 * highlight slides around the edge toward the light, the sheen moves across the face, and a soft
 * glow follows the finger while a surface is pressed. {@link Ambient} is the coloured backdrop
 * the glass catches light from.
 */
final class Glass {
    private Glass() {}

    /** Look knobs a build may set before surfaces are made; 1 is the stock glass. */
    static float refraction = 1f, paneAlpha = 1f;

    private static final String SHAPE =
        "float sdRound(float2 p, float2 b, float r) {\n"
      + "  float2 q = abs(p) - b + r;\n"
      + "  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n"
      + "}\n"
      + "float2 normal(float2 p, float2 b, float r) {\n"
      + "  float2 q = max(abs(p) - b + r, float2(0.0));\n"
      + "  return (step(0.0, p) * 2.0 - 1.0) * q / max(length(q), 0.001);\n"
      + "}\n";

    /**
     * AGSL edge of the glass tiles and pills (API 33+): the bar's rounded bezel, drawn straight from
     * {@link Still} with no layer of its own. Only the bezel is painted; it fades out toward the flat
     * middle, which needs no lens because clear glass shows what is behind it anyway.
     */
    static String LENS_AGSL = SHAPE
      + "uniform shader content;\n"
      + "uniform float4 box;\n"      // left, top, width, height in canvas pixels
      + "uniform float2 win;\n"      // canvas to content
      + "uniform float radius;\n"
      + "uniform float bezel;\n"
      + "uniform float2 light;\n"
      + "uniform float px;\n"
      + "uniform float bright;\n"
      + "uniform float strength;\n"
      + "uniform float4 veil;\n"
      + "uniform float4 edge;\n"
      + "half4 main(float2 xy) {\n"
      + "  float2 ext = box.zw * 0.5;\n"
      + "  float2 p = xy - box.xy - ext;\n"
      + "  float d = sdRound(p, ext, radius);\n"
      + "  float x = clamp(1.0 + min(d, 0.0) / bezel, 0.0, 1.0);\n"
      + "  float cover = clamp(0.5 - d, 0.0, 1.0) * smoothstep(0.0, 0.35, x);\n"
      + "  if (cover <= 0.0) return half4(0.0);\n"
      + "  float2 n = normal(p, ext, radius);\n"
      + "  float x3 = x * x * x;\n"
      + "  float2 s = xy + win - n * (1.0 - sqrt(max(1.0 - x * x, 0.0))) * bezel * 2.6 * strength;\n"
      + "  float2 ca = n * x3 * 4.0 * px * strength;\n"
      + "  float3 rgb = float3(content.eval(s - ca).r, content.eval(s).g, content.eval(s + ca).b);\n"
      + "  rgb = mix(rgb, veil.rgb, veil.a * (1.0 - 0.6 * x));\n"
      + "  rgb *= 1.0 - 0.28 * bright * bright * x * (1.0 - x);\n"
      + "  float f = dot(n, light);\n"
      + "  float g = pow(clamp(f, 0.0, 1.0), 3.0) + 0.45 * pow(clamp(-f, 0.0, 1.0), 3.0);\n"
      + "  float line = smoothstep(-1.7 * px, -0.3 * px, d);\n"
      + "  rgb = mix(rgb, edge.rgb, line * edge.a);\n"
      + "  rgb += float3((line * (0.10 + 0.66 * g) + x3 * (0.03 + 0.15 * g)) * bright);\n"
      + "  return half4(half3(clamp(rgb, 0.0, 1.0) * cover), half(cover));\n"
      + "}\n";

    /**
     * AGSL lens of the nav bar (API 33+): two pieces of clear glass, the bar and the droplet on it.
     * Each is flat in the middle with a rounded bezel, which bends what is behind it inward so far
     * that it mirrors at the rim, and splits its colours. Only the flat part is softened and pulled
     * toward {@code veilColor} (by {@code veil}: min, max; the more a pixel stands out, the harder),
     * so labels stay readable without reading pixels back.
     */
    static String BAR_AGSL = SHAPE
      + "uniform shader content;\n"
      + "uniform float4 bar;\n"
      + "uniform float4 pill;\n"
      + "uniform float lift;\n"
      + "uniform float2 light;\n"
      + "uniform float px;\n"
      + "uniform float bright;\n"
      + "uniform float3 veilColor;\n"
      + "uniform float2 veil;\n"
      + "uniform float taps;\n"
      + "float bezel(float d, float width) { return clamp(1.0 + min(d, 0.0) / width, 0.0, 1.0); }\n"
      + "float bulge(float x) { return 1.0 - sqrt(max(1.0 - x * x, 0.0)); }\n"
      + "float glint(float2 n) {\n"
      + "  float f = dot(n, light);\n"
      + "  return pow(clamp(f, 0.0, 1.0), 3.0) + 0.45 * pow(clamp(-f, 0.0, 1.0), 3.0);\n"
      + "}\n"
      + "half4 main(float2 xy) {\n"
      + "  float2 c = (bar.xy + bar.zw) * 0.5;\n"
      + "  float2 ext = max((bar.zw - bar.xy) * 0.5, float2(1.0, 1.0));\n"
      + "  float2 pc = (pill.xy + pill.zw) * 0.5;\n"
      + "  float2 ph = max((pill.zw - pill.xy) * 0.5, float2(1.0, 1.0));\n"
      + "  float r = min(ext.x, ext.y);\n"
      + "  float pr = min(ph.x, ph.y);\n"
      + "  float d = sdRound(xy - c, ext, r);\n"
      + "  float pd = sdRound(xy - pc, ph, pr);\n"
      + "  float shade = lift * 0.30 * (1.0 - smoothstep(-2.0 * px, 10.0 * px, sdRound(xy - pc - float2(0.0, 3.0 * px), ph, pr)));\n"
      + "  float cover = clamp(0.5 - min(d, pd), 0.0, 1.0);\n"
      + "  if (cover <= 0.0) return half4(0.0, 0.0, 0.0, half(shade));\n"
      + "  float drop = clamp(0.5 - pd, 0.0, 1.0);\n"
      + "  float held = lift * drop;\n"
      + "  float2 s = xy;\n"
      + "  float2 ca = float2(0.0);\n"
      + "  float px1 = 0.0;\n"
      + "  float2 pn = float2(0.0);\n"
      + "  if (drop > 0.0) {\n"
      + "    px1 = bezel(pd, mix(11.0, 16.0, lift) * px);\n"
      + "    pn = normal(xy - pc, ph, pr);\n"
      + "    s = pc + (xy - pc) * mix(0.92, 0.80, lift) - pn * bulge(px1) * mix(17.0, 28.0, lift) * px;\n"
      + "    ca = pn * px1 * px1 * px1 * mix(2.2, 3.6, lift) * px;\n"
      + "  }\n"
      + "  float2 bn = normal(s - c, ext, r);\n"
      + "  float bx = bezel(sdRound(s - c, ext, r), 15.0 * px) * (1.0 - held);\n"
      + "  s -= bn * bulge(bx) * 24.0 * px;\n"
      + "  ca += bn * bx * bx * bx * 3.0 * px;\n"
      + "  float3 rgb = float3(content.eval(s - ca).r, content.eval(s).g, content.eval(s + ca).b);\n"
      + "  float clear = max(bx, px1);\n"
      + "  float soft = (1.0 - smoothstep(0.0, 0.55, clear)) * (1.0 - 0.6 * held);\n"
      + "  if (soft * taps > 0.01) {\n"
      + "    float a = 2.2 * px;\n"
      + "    float b = 4.6 * px;\n"
      + "    float3 sum = content.eval(s + float2(0.92, 0.38) * a).rgb + content.eval(s - float2(0.92, 0.38) * a).rgb\n"
      + "      + content.eval(s + float2(-0.38, 0.92) * a).rgb + content.eval(s - float2(-0.38, 0.92) * a).rgb\n"
      + "      + content.eval(s + float2(0.38, 0.92) * b).rgb + content.eval(s - float2(0.38, 0.92) * b).rgb\n"
      + "      + content.eval(s + float2(0.92, -0.38) * b).rgb + content.eval(s - float2(0.92, -0.38) * b).rgb;\n"
      + "    rgb = mix(rgb, (rgb + sum) / 9.0, soft);\n"
      + "  }\n"
      + "  float3 weights = float3(0.299, 0.587, 0.114);\n"
      + "  float busy = abs(dot(rgb, weights) - dot(veilColor, weights));\n"
      + "  float k = mix(veil.x, veil.y, smoothstep(0.03, 0.45, busy));\n"
      + "  k *= (1.0 - 0.72 * smoothstep(0.15, 0.85, clear)) * (1.0 - 0.25 * drop);\n"
      + "  rgb = mix(rgb, veilColor, k);\n"
      + "  float inBar = clamp(0.5 - d, 0.0, 1.0) * (1.0 - held);\n"
      + "  float2 on = normal(xy - c, ext, r);\n"
      + "  float ox = bezel(d, 15.0 * px);\n"
      + "  float g = glint(on);\n"
      + "  float depth = mix(0.025, 0.10, step(0.9, bright));\n"
      + "  rgb *= 1.0 - depth * ox * (1.0 - ox) * 4.0 * inBar;\n"
      + "  rgb += float3((smoothstep(-1.7 * px, -0.3 * px, d) * (0.16 + 0.80 * g) + ox * ox * ox * 0.16 * g) * inBar * bright);\n"
      + "  if (drop > 0.0) {\n"
      + "    float pg = glint(pn);\n"
      + "    float lineIn = smoothstep(-1.7 * px, -0.3 * px, pd);\n"
      + "    rgb *= 1.0 - 1.4 * depth * px1 * (1.0 - px1) * 4.0 * drop;\n"
      + "    rgb += float3((lineIn * (0.20 + 0.62 * pg + 0.12 * lift) + px1 * px1 * px1 * 0.20 * (0.3 + pg) + 0.035) * drop * bright);\n"
      + "  }\n"
      + "  return half4(half3(clamp(rgb, 0.0, 1.0) * cover), half(cover + shade * (1.0 - cover)));\n"
      + "}\n";

    private static final List<WeakReference<Runnable>> BACKDROPS = new ArrayList<>();

    /** Redraws every page background: the picture behind the glass changed. */
    static void redrawBackdrops() { redrawBackdrops(false); }

    /** {@code moving}: it will change again in a moment, so a coarser copy is enough for the lenses. */
    static void redrawBackdrops(boolean moving) {
        Still.drop(moving);
        for (Iterator<WeakReference<Runnable>> it = BACKDROPS.iterator(); it.hasNext(); ) {
            Runnable r = it.next().get();
            if (r == null) it.remove(); else r.run();
        }
    }

    // ---------------------------------------------------------------- how much this phone can take

    static final int BASIC = 0, LITE = 1, FULL = 2;
    /** FULL: everything. LITE: fixed light, single-pass bar. BASIC: flat panes, no shaders or gradients. */
    static int quality = FULL, X;

    /** Starts from the phone's memory, then trusts what {@link Watch} measured. */
    static void init(Context c) {
        android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo m = new android.app.ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(m);
        X = prefs(c).getInt("x", 0);
        quality = Math.min(startQuality(m.totalMem, am != null && am.isLowRamDevice()),
            prefs(c).getInt(QUALITY, FULL));
        chosen = prefs(c).contains(CHOSEN);
        if (chosen) quality = Math.max(BASIC, Math.min(FULL, prefs(c).getInt(CHOSEN, FULL)));
    }

    private static final String CHOSEN = "chosen";
    private static boolean chosen;   // set by hand: the app never changes it again

    static void choose(android.app.Activity a, int level) {
        chosen = true;
        prefs(a).edit().putInt(CHOSEN, level).apply();
        apply(a, level);
    }

    /** Switches every pane, the bar and the backdrop over without rebuilding a page. */
    private static void apply(android.app.Activity a, int level) {
        quality = level;
        if (level < FULL) Light.I.stop(); else Light.I.start(a);
        redrawBackdrops();
        Plus.glassChanged(a);
        Light.I.poke();
        a.getWindow().getDecorView().invalidate();
    }

    private static final String QUALITY = "quality_1";   // raise the number when drawing gets cheaper: phones are measured again

    static int startQuality(long totalMem, boolean lowRam) {
        if (lowRam) return BASIC;
        return totalMem > 0 && totalMem < 4_300_000_000L ? LITE : FULL;   // "4 GB" phones report about 3.7
    }

    private static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("hyper120_glass", Context.MODE_PRIVATE);
    }

    /** Watches the first frames people really see and steps the glass down when too many are late; then stops. */
    static final class Watch implements android.view.Window.OnFrameMetricsAvailableListener {
        private static final int BATCH = 90, BATCHES = 12, WARM_UP = 2;
        private final android.app.Activity a;
        private final long limit;
        private int seen, late, batches, bad;
        private boolean on;

        Watch(android.app.Activity a) {
            this.a = a;
            float hz = a.getWindowManager().getDefaultDisplay().getRefreshRate();
            limit = limitNanos(hz);
        }

        static long limitNanos(float hz) { return (long) Math.min(24e6, 2e9 / Math.max(30f, hz)); }

        /** The level to use after a batch with this many late frames. */
        static int next(int level, int late, int frames) { return late * 4 > frames && level > BASIC ? level - 1 : level; }

        void start() {
            if (on || chosen || batches >= BATCHES || quality == BASIC || UiHelper.MATERIAL) return;
            on = true;
            a.getWindow().addOnFrameMetricsAvailableListener(this, new android.os.Handler(android.os.Looper.getMainLooper()));
        }

        void stop() {
            if (!on) return;
            on = false;
            a.getWindow().removeOnFrameMetricsAvailableListener(this);
        }

        @Override public void onFrameMetricsAvailable(android.view.Window w, android.view.FrameMetrics f, int dropped) {
            if (chosen) stop();
            if (!on || f.getMetric(android.view.FrameMetrics.FIRST_DRAW_FRAME) == 1) return;
            seen++;
            if (f.getMetric(android.view.FrameMetrics.TOTAL_DURATION) > limit) late++;
            if (seen < BATCH) return;
            // starting up is slow on any phone, and one rough patch says little: two in a row do
            bad = ++batches > WARM_UP && next(FULL, late, seen) != FULL ? bad + 1 : 0;
            int level = bad >= 2 ? quality - 1 : quality;
            seen = late = 0;
            if (level != quality) {
                bad = 0;
                prefs(a).edit().putInt(QUALITY, level).apply();
                Glass.apply(a, level);
            }
            if (batches >= BATCHES || quality == BASIC) stop();
        }
    }

    // ---------------------------------------------------------------- the picture behind the glass

    /** A small copy of the page background that every lens samples, made once and kept until it changes. */
    static final class Still {
        private static final Bitmap[] RING = new Bitmap[3];   // a frame may still be reading the last one
        private static int next;
        private static boolean valid, coarse;
        private static android.graphics.BitmapShader shader;
        static int made;

        static void drop(boolean moving) { valid = false; coarse = moving; }

        static android.graphics.BitmapShader shader(android.view.View root) {
            if (BACKDROP.getBounds().isEmpty()) BACKDROP.setBounds(0, 0, root.getWidth(), root.getHeight());
            make();
            return shader;
        }

        /** Whether the page itself shows this copy: a quarter of the pixels to read each frame, and of the memory. */
        static boolean pages() { return !coarse && (quality < FULL || android.os.Build.VERSION.SDK_INT < 29); }

        static void drawPage(Canvas c, Rect b) {
            make();
            c.drawBitmap(bitmap, null, b, SMOOTH);
        }

        private static final Paint SMOOTH = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private static Bitmap bitmap;

        private static void make() {
            if (valid) return;
            Rect b = BACKDROP.getBounds();
            int scale = coarse ? 8 : pages() ? 2 : 3, w = Math.max(1, b.width() / scale), h = Math.max(1, b.height() / scale);
            Bitmap m = RING[next];
            if (m == null || m.getWidth() != w || m.getHeight() != h) m = RING[next] = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            next = (next + 1) % RING.length;
            Canvas c = new Canvas(m);
            c.scale(w / (float) b.width(), h / (float) b.height());
            BACKDROP.paint(c);
            shader = new android.graphics.BitmapShader(m, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            if (android.os.Build.VERSION.SDK_INT >= 33) shader.setFilterMode(android.graphics.BitmapShader.FILTER_MODE_LINEAR);
            android.graphics.Matrix up = new android.graphics.Matrix();
            up.setScale(b.width() / (float) w, b.height() / (float) h);
            shader.setLocalMatrix(up);
            bitmap = m;
            valid = true;
            made++;
        }
    }

    /** One page background everyone refracts: the root's Ambient, in window coordinates. */
    static final Ambient BACKDROP = new Ambient();

    static boolean lensSupported() { return android.os.Build.VERSION.SDK_INT >= 33 && !lensBroken && quality > BASIC && !UiHelper.MATERIAL; }

    private static boolean lensBroken;

    /** A ROM's GPU stack refused the shader: frosted glass for the rest of this process. */
    static void lensFailed(RuntimeException e) {
        lensBroken = true;
        android.util.Log.w("Hyper120", "glass lens off: " + e);
    }

    static Surface surface(float density, float radiusDp) { return new Surface(density, radiusDp, 0, false, 0, 0); }
    static Surface tinted(float density, float radiusDp, int tint) { return new Surface(density, radiusDp, tint, false, 0, 0); }
    static Surface sheet(float density, float radiusDp) { return new Surface(density, radiusDp, 0, true, 0, 0); }
    /** A pill, chip or tile with its own see-through fill and edge colour. */
    static Surface pill(float density, float radiusDp, int fill, int stroke) { return new Surface(density, radiusDp, 0, false, fill, stroke); }

    static float bezel(float radius, float density) { return Math.max(density, Math.min(14f * density, radius * 0.72f)); }

    /** Everything of {@link #LENS_AGSL} except where its content sits. */
    @android.annotation.TargetApi(33)
    static void uniforms(android.graphics.RuntimeShader sh, float l, float t, float w, float h, float radius, float bezel,
                         float density, float strength, int veil, int edge) {
        sh.setFloatUniform("box", l, t, w, h);
        sh.setFloatUniform("radius", radius);
        sh.setFloatUniform("bezel", bezel);
        sh.setFloatUniform("light", Light.I.x, Light.I.y);
        sh.setFloatUniform("px", density);
        sh.setFloatUniform("bright", UiHelper.LIGHT ? 0.6f : 0.9f);
        sh.setFloatUniform("strength", strength);
        sh.setFloatUniform("veil", ((veil >> 16) & 0xFF) / 255f, ((veil >> 8) & 0xFF) / 255f, (veil & 0xFF) / 255f, (veil >>> 24) / 255f);
        sh.setFloatUniform("edge", ((edge >> 16) & 0xFF) / 255f, ((edge >> 8) & 0xFF) / 255f, (edge & 0xFF) / 255f, (edge >>> 24) / 255f);
    }

    // ---------------------------------------------------------------- live light

    /** Virtual light direction (unit-ish vector in screen space, y down). Driven by device tilt. */
    static final class Light implements SensorEventListener, Choreographer.FrameCallback {
        static final Light I = new Light();
        /** current, smoothed light direction; (0,-1) = from the top */
        float x = -0.35f, y = -0.94f;
        private float tx = x, ty = y;
        private boolean running, frameQueued;
        private long last, poked;
        private SensorManager sm;
        private final List<WeakReference<Runnable>> listeners = new ArrayList<>();
        private final float[] rot = new float[9], orient = new float[3];

        void start(Context c) {
            if (running || quality < FULL || UiHelper.MATERIAL) return;
            sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
            if (sm == null) return;
            Sensor s = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (s == null) s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (s == null) return;
            running = sm.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
        }

        void stop() {
            if (sm != null && running) sm.unregisterListener(this);
            running = false;
        }

        void addListener(Runnable r) { listeners.add(new WeakReference<>(r)); }

        void removeListener(Runnable r) {
            for (Iterator<WeakReference<Runnable>> it = listeners.iterator(); it.hasNext(); ) {
                Runnable x = it.next().get();
                if (x == null || x == r) it.remove();
            }
        }

        /** Something moved under the glass (scroll, page change): redraw every lens. */
        void poke() {
            poked = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
            for (Iterator<WeakReference<Runnable>> it = listeners.iterator(); it.hasNext(); ) {
                Runnable r = it.next().get();
                if (r == null) it.remove(); else r.run();
            }
        }

        /** The same, for pages without a scroll listener of their own: skipped when this frame was handled. */
        void settle() { if (poked != android.view.animation.AnimationUtils.currentAnimationTimeMillis()) poke(); }

        @Override public void onSensorChanged(SensorEvent e) {
            float pitch, roll;
            if (e.sensor.getType() == Sensor.TYPE_GAME_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rot, e.values);
                SensorManager.getOrientation(rot, orient);
                pitch = orient[1];   // tilt toward/away (radians)
                roll = orient[2];    // tilt left/right
            } else {
                float g = 9.81f;
                roll = (float) Math.asin(Math.max(-1, Math.min(1, -e.values[0] / g)));
                pitch = (float) Math.asin(Math.max(-1, Math.min(1, e.values[1] / g))) - 0.9f;
            }
            // Light sits above the user: tilting the phone right moves the highlight left, like a real pane.
            float lx = (float) Math.sin(Math.max(-0.9f, Math.min(0.9f, -roll * 1.4f)));
            float ly = -0.75f - 0.25f * (float) Math.sin(Math.max(-1f, Math.min(1f, pitch + 0.9f)));
            float len = (float) Math.hypot(lx, ly);
            tx = lx / len;
            ty = ly / len;
            // a phone lying still or in a steady hand: nothing to redraw
            if (!frameQueued && Math.abs(tx - x) + Math.abs(ty - y) > 0.03f) { frameQueued = true; Choreographer.getInstance().postFrameCallback(this); }
        }

        @Override public void onAccuracyChanged(Sensor s, int a) {}

        @Override public void doFrame(long t) {
            if (t - last < 12_000_000L) {   // 60 steps a second are plenty for a highlight
                Choreographer.getInstance().postFrameCallback(this);
                return;
            }
            last = t;
            frameQueued = false;
            float nx = x + (tx - x) * 0.26f, ny = y + (ty - y) * 0.26f;   // critically damped follow
            boolean moving = Math.abs(nx - x) + Math.abs(ny - y) > 0.003f;
            x = nx;
            y = ny;
            if (!moving) return;
            for (Iterator<WeakReference<Runnable>> it = listeners.iterator(); it.hasNext(); ) {
                Runnable r = it.next().get();
                if (r == null) it.remove(); else r.run();
            }
            frameQueued = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    // ---------------------------------------------------------------- surface

    static final class Surface extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint plain = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimBase = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint touch = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float radius, stroke, density;
        private final int tint;
        private final boolean dense;
        private final android.graphics.Matrix gm = new android.graphics.Matrix();
        private boolean litLight, touchLight;
        private float lastLx = 9, lastLy = 9;
        private float hx = -1, hy = -1;
        private boolean pressed;
        private float pressAmt;
        private final Runnable onLight = this::check;
        private final int own, ownEdge;   // a pill's fill and edge; 0 = the theme's pane
        private int veil, rimColor;

        Surface(float density, float radiusDp, int tint, boolean dense, int own, int ownEdge) {
            this.own = own;
            this.ownEdge = ownEdge;
            this.density = density;
            this.radius = radiusDp * density;
            this.stroke = Math.max(1f, density * 0.9f);
            this.tint = tint;
            this.dense = dense;
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(stroke * 1.2f);
            rimBase.setStyle(Paint.Style.STROKE);
            rimBase.setStrokeWidth(stroke);
            Light.I.addListener(onLight);
        }

        @Override protected void onBoundsChange(Rect b) {
            lastLx = 9;   // rebuild light shaders on next draw
            if (own != 0 || ownEdge != 0) {
                fill.setColor(own);
                veil = own;
                rimColor = ownEdge;
                rimBase.setColor(ownEdge);
                return;
            }
            boolean light = UiHelper.LIGHT;
            int base = tint != 0 ? Theme.mix(UiHelper.COL_SURFACE, tint, light ? 0.10f : 0.16f) : UiHelper.COL_SURFACE;
            float aTop, aBottom;
            if (light) { aTop = dense ? 0.96f : 0.74f; aBottom = dense ? 0.92f : 0.58f; }
            else { aTop = dense ? 0.94f : 0.56f; aBottom = dense ? 0.90f : 0.38f; }
            if (!dense) { aTop = Math.min(1f, aTop * paneAlpha); aBottom = Math.min(1f, aBottom * paneAlpha); }
            int top = UiHelper.alpha(light ? 0xFFFFFFFF : Theme.mix(base, 0xFFFFFFFF, 0.06f), aTop);
            fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, UiHelper.alpha(base, aBottom), Shader.TileMode.CLAMP));
            int baseRim = tint != 0 ? UiHelper.alpha(tint, 0.22f) : UiHelper.alpha(light ? 0xFF94A3B8 : 0xFFFFFFFF, light ? 0.30f : 0.07f);
            rimBase.setColor(baseRim);
            rimColor = baseRim;
            plain.setColor(UiHelper.alpha(light ? 0xFFFFFFFF : Theme.mix(base, 0xFFFFFFFF, 0.05f), (aTop + aBottom) / 2f));
            veil = UiHelper.alpha(light ? 0xFFFFFFFF : base, (aTop + aBottom) / 2f * thin() / 255f);
        }

        /** How much of the pane's tint stays over a lens. */
        private static int thin() { return UiHelper.LIGHT ? 150 : 120; }

        /** Rebuilds the light-dependent shaders when the light moved. */
        private void relight(Rect b) {
            float lx = Light.I.x, ly = Light.I.y;
            if (Math.abs(lx - lastLx) + Math.abs(ly - lastLy) < 0.004f) return;
            lastLx = lx;
            lastLy = ly;
            boolean light = UiHelper.LIGHT;
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float w = b.width(), h = b.height();
            float reach = (float) Math.hypot(w, h) / 2f;
            // specular rim: brightest on the edge facing the light, fading round to nothing
            float sx = cx + lx * reach, sy = cy + ly * reach;
            int hot = tint != 0 ? UiHelper.alpha(Theme.mix(tint, 0xFFFFFFFF, 0.45f), 0.9f)
                : UiHelper.alpha(0xFFFFFFFF, light ? 1f : 0.55f);
            // built once as unit gradients at the origin, then only moved and scaled
            if (rim.getShader() == null || sheen.getShader() == null || litLight != light) {
                litLight = light;
                rim.setShader(new RadialGradient(0, 0, 1f, new int[]{hot, UiHelper.alpha(hot, 0.25f), 0x00FFFFFF},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
                sheen.setShader(new RadialGradient(0, 0, 1f,
                    new int[]{UiHelper.alpha(0xFFFFFFFF, light ? 0.45f : 0.075f), 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            }
            place(rim.getShader(), sx, sy, reach * 1.25f);
            // sheen: a broad soft reflection across the face, offset toward the light
            place(sheen.getShader(), cx + lx * w * 0.35f, cy + ly * h * 0.55f, Math.max(w, h) * 0.75f);
        }

        /** Puts a unit gradient at (x, y) with the given radius. */
        private void place(Shader s, float x, float y, float radius) {
            gm.setScale(radius, radius);
            gm.postTranslate(x, y);
            s.setLocalMatrix(gm);
        }

        private static Object lensShader;   // RuntimeShader; one for all, each draw keeps its own uniforms
        private static final Paint LENS = new Paint();
        private static Object fed;
        private static final java.util.WeakHashMap<android.view.View, Boolean> ROOTS = new java.util.WeakHashMap<>();
        private final int[] loc = new int[2], at = new int[2];
        private float drawnLx, drawnLy;
        private int drawnMade;
        private boolean lensed;

        /** The view this is drawn on, also through ripples and insets. */
        private android.view.View host() {
            Callback cb = getCallback();
            while (cb instanceof Drawable) cb = ((Drawable) cb).getCallback();
            return cb instanceof android.view.View ? (android.view.View) cb : null;
        }

        /** The light, the page or the backdrop moved: redraw only if this pane is on screen and looks different now. */
        private int drawnQuality = -1;

        private void check() {
            if (dense || UiHelper.MATERIAL) return;
            android.view.View v = host();
            if (v == null || !v.isShown()) return;   // checked again when its page is shown
            if (drawnQuality != quality) { invalidateSelf(); return; }
            if (!lensed) {
                if (Math.abs(Light.I.x - lastLx) + Math.abs(Light.I.y - lastLy) >= 0.004f || lensSupported()) invalidateSelf();
                return;
            }
            v.getLocationInWindow(at);
            android.view.View root = v.getRootView();
            if (at[1] + v.getHeight() < 0 || at[1] > root.getHeight()) return;
            if (at[0] == loc[0] && at[1] == loc[1] && drawnLx == Light.I.x && drawnLy == Light.I.y
                && Still.valid && drawnMade == Still.made && lensSupported()) return;
            invalidateSelf();
        }

        /** Paints the bent, lit edge; false when the lens isn't available. */
        private boolean drawLens(Canvas c, Rect b, float rr) {
            if (dense || !lensSupported() || !c.isHardwareAccelerated()) return false;
            android.view.View v = host();
            android.view.View root = v == null ? null : v.getRootView();
            if (root == null || root.getWidth() == 0) return false;
            try {
                drawLensApi33(c, b, rr, v, root);
            } catch (RuntimeException e) {
                lensFailed(e);
                return false;
            }
            return true;
        }

        @android.annotation.TargetApi(33)
        private void drawLensApi33(Canvas c, Rect b, float rr, android.view.View v, android.view.View root) {
            android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) lensShader;
            if (sh == null) lensShader = sh = new android.graphics.RuntimeShader(LENS_AGSL);
            android.graphics.BitmapShader still = Still.shader(root);
            if (fed != still) {
                sh.setInputShader("content", still);
                fed = still;
            }
            if (ROOTS.put(root, true) == null) {   // pages that don't report their own scrolling
                root.getViewTreeObserver().addOnScrollChangedListener(Light.I::settle);
                root.getViewTreeObserver().addOnGlobalLayoutListener(Light.I::poke);
            }
            v.getLocationInWindow(loc);
            drawnLx = Light.I.x;
            drawnLy = Light.I.y;
            drawnMade = Still.made;
            float bezel = bezel(rr, density);
            sh.setFloatUniform("win", loc[0], loc[1]);
            uniforms(sh, b.left, b.top, b.width(), b.height(), rr, bezel, density, refraction, veil, rimColor);
            LENS.setShader(sh);
            // only the frame around the flat middle
            float in = Math.min(b.height() / 2f, (float) Math.ceil(rr)), side = Math.min(b.width() / 2f, (float) Math.ceil(bezel));
            c.drawRect(b.left, b.top, b.right, b.top + in, LENS);
            c.drawRect(b.left, b.bottom - in, b.right, b.bottom, LENS);
            if (b.height() > in * 2) {
                c.drawRect(b.left, b.top + in, b.left + side, b.bottom - in, LENS);
                c.drawRect(b.right - side, b.top + in, b.right, b.bottom - in, LENS);
            }
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty() || (X & 16) != 0) return;
            drawnQuality = quality;
            float rr = Math.min(radius, Math.min(b.width(), b.height()) / 2f);
            r.set(b);
            if (UiHelper.MATERIAL) { drawMaterial(c, rr); return; }
            boolean pill = own != 0 || ownEdge != 0;
            boolean lens = !dense && lensSupported() && c.isHardwareAccelerated();
            if (lens && !pill) fill.setAlpha(thin());
            if (quality == BASIC && !dense && !pill) c.drawRoundRect(r, rr, rr, plain);
            else c.drawRoundRect(r, rr, rr, fill);
            if (!pill) fill.setAlpha(255);
            if (lens) lens = drawLens(c, b, rr);
            lensed = lens;
            boolean flat = !lens && !dense && quality == BASIC;
            if (!lens && !flat) {
                relight(b);
                if (b.height() <= 2 * b.width()) c.drawRoundRect(r, rr, rr, sheen);   // it would wash over a long list
            }
            if (pressAmt > 0.01f && hx >= 0) {   // light follows the finger while pressed
                if (touch.getShader() == null || touchLight != UiHelper.LIGHT) {   // unit gradient at the origin, placed by matrix
                    touchLight = UiHelper.LIGHT;
                    touch.setShader(new RadialGradient(0, 0, 1f,
                        UiHelper.alpha(0xFFFFFFFF, touchLight ? 0.35f : 0.12f), 0x00FFFFFF, Shader.TileMode.CLAMP));
                }
                place(touch.getShader(), hx, hy, Math.max(b.width(), b.height()) * 0.6f);
                touch.setAlpha(Math.round(255 * pressAmt));
                c.drawRoundRect(r, rr, rr, touch);
            }
            float i = stroke / 2f;
            r.inset(i, i);
            if (!lens) {
                c.drawRoundRect(r, rr - i, rr - i, rimBase);
                if (!flat) c.drawRoundRect(r, rr - i, rr - i, rim);
            }
            if (pressed && pressAmt < 1f) { pressAmt = Math.min(1f, pressAmt + 0.2f); invalidateSelf(); }
            else if (!pressed && pressAmt > 0f) { pressAmt = Math.max(0f, pressAmt - 0.12f); invalidateSelf(); }
        }

        /** Material: one flat tone, and an edge only where there is no fill. */
        private void drawMaterial(Canvas c, float rr) {
            int color = own != 0 ? own : tint != 0 ? Theme.mix(UiHelper.COL_SURFACE, tint, 0.12f)
                : dense ? Theme.mix(UiHelper.COL_BG, UiHelper.COL_SURFACE, 0.5f) : UiHelper.COL_SURFACE;
            if (own == 0 && ownEdge != 0) {
                r.inset(stroke / 2f, stroke / 2f);
                rimBase.setColor(UiHelper.COL_OUTLINE);
                c.drawRoundRect(r, rr, rr, rimBase);
                return;
            }
            plain.setColor(color);
            c.drawRoundRect(r, rr, rr, plain);
        }

        @Override public boolean isStateful() { return true; }

        @Override protected boolean onStateChange(int[] state) {
            boolean p = false;
            for (int s : state) if (s == android.R.attr.state_pressed) p = true;
            if (p != pressed) { pressed = p; invalidateSelf(); return true; }
            return false;
        }

        @Override public void setHotspot(float x, float y) { hx = x; hy = y; if (pressed) invalidateSelf(); }

        @Override public void setAlpha(int a) {
            fill.setAlpha(a); sheen.setAlpha(a); rim.setAlpha(a); rimBase.setAlpha(a);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        @Override public void getOutline(android.graphics.Outline o) {
            Rect b = getBounds();
            o.setRoundRect(b, Math.min(radius, b.height() / 2f));
            o.setAlpha(0f);
        }
    }

    // ---------------------------------------------------------------- ambient backdrop

    /** Page background: base colour plus large soft glows in the accent colours (drift with the light). */
    static final class Ambient extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint g1 = new Paint(Paint.ANTI_ALIAS_FLAG), g2 = new Paint(Paint.ANTI_ALIAS_FLAG), g3 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float s;

        private final Runnable redraw = () -> { stale = true; invalidateSelf(); };
        private boolean stale = true;
        private Object layer;   // RenderNode kept as a texture (API 29+)

        Ambient() {
            p.setColor(UiHelper.COL_BG);
            BACKDROPS.add(new WeakReference<>(redraw));
        }

        /** Re-reads the theme colours (theme/accent changes recreate the activity). */
        void refresh() {
            p.setColor(UiHelper.COL_BG);
            layer = null;
            Still.drop(false);
            if (!getBounds().isEmpty()) onBoundsChange(getBounds());
        }

        @Override protected void onBoundsChange(Rect b) {
            stale = true;
            if (this == BACKDROP) Still.drop(false);
            float w = b.width();
            boolean light = UiHelper.LIGHT;
            s = light ? 0.22f : (UiHelper.COL_BG == 0xFF000000 ? 0.11f : 0.20f);
            g1.setShader(new RadialGradient(0, 0, w * 0.85f,
                UiHelper.alpha(UiHelper.COL_PRIMARY, s), UiHelper.alpha(UiHelper.COL_PRIMARY, 0f), Shader.TileMode.CLAMP));
            g2.setShader(new RadialGradient(0, 0, w * 0.80f,
                UiHelper.alpha(UiHelper.COL_ACCENT_2, s * 0.9f), UiHelper.alpha(UiHelper.COL_ACCENT_2, 0f), Shader.TileMode.CLAMP));
            g3.setShader(new RadialGradient(0, 0, w * 0.75f,
                UiHelper.alpha(UiHelper.COL_TEAL, s * 0.6f), UiHelper.alpha(UiHelper.COL_TEAL, 0f), Shader.TileMode.CLAMP));
        }

        private void glow(Canvas c, Paint paint, float x, float y, Rect b) {
            c.save();
            c.translate(x, y);
            c.drawRect(b.left - x, b.top - y, b.right - x, b.bottom - y, paint);
            c.restore();
        }

        /** Three glows and maybe a photo over the whole screen are the dearest pixels here: paint them once, then copy. */
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            if ((X & 1) != 0 || UiHelper.MATERIAL) { c.drawRect(b, p); return; }
            if (this != BACKDROP && b.equals(BACKDROP.getBounds())) BACKDROP.draw(c);   // same picture, one texture
            else if (this == BACKDROP && c.isHardwareAccelerated() && Still.pages()) {
                layer = null;
                Still.drawPage(c, b);
            }
            else if (android.os.Build.VERSION.SDK_INT >= 29 && c.isHardwareAccelerated()) drawLayer(c, b);
            else paint(c);
        }

        @android.annotation.TargetApi(29)
        private void drawLayer(Canvas c, Rect b) {
            android.graphics.RenderNode n = (android.graphics.RenderNode) layer;
            if (n == null) {
                layer = n = new android.graphics.RenderNode("backdrop");
                n.setUseCompositingLayer(true, null);
            }
            if (stale || !n.hasDisplayList()) {
                n.setPosition(b);
                Canvas rc = n.beginRecording();
                try {
                    rc.translate(-b.left, -b.top);
                    paint(rc);
                } finally {
                    n.endRecording();
                }
                stale = false;
            }
            c.drawRenderNode(n);
        }

        private void paint(Canvas c) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            c.drawRect(b, p);
            glow(c, g1, w * 0.12f, h * 0.10f, b);
            glow(c, g2, w * 0.95f, h * 0.42f, b);
            glow(c, g3, w * 0.25f, h * 0.88f, b);
            Plus.drawBackdrop(c, b);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
