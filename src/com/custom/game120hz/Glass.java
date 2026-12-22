package com.custom.game120hz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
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

    private static final String SHAPE =
        "float sdRound(float2 p, float2 b, float r) {\n"
      + "  float2 q = abs(p) - b + r;\n"
      + "  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n"
      + "}\n"
      + "float2 normal(float2 p, float2 b, float r) {\n"
      + "  float2 q = max(abs(p) - b + r, float2(0.0));\n"
      + "  return (step(0.0, p) * 2.0 - 1.0) * q / max(length(q), 0.001);\n"
      + "}\n";

    /** AGSL lens of the glass tiles (API 33+), in content pixels. Every uniform must be set before use. */
    static final String LENS_AGSL = SHAPE
      + "uniform shader content;\n"
      + "uniform float2 size;\n"
      + "uniform float radius;\n"
      + "uniform float2 light;\n"
      + "uniform float px;\n"
      + "uniform float bright;\n"
      + "uniform float strength;\n"
      + "half4 main(float2 xy) {\n"
      + "  float2 ext = max(size * 0.5, float2(1.0, 1.0));\n"
      + "  float d = sdRound(xy - ext, ext, radius);\n"
      + "  float cover = clamp(0.5 - d, 0.0, 1.0);\n"
      + "  if (cover <= 0.0) return half4(0.0);\n"
      + "  float edge = clamp(1.0 + min(d, 0.0) / (radius * 0.85 + px), 0.0, 1.0);\n"
      + "  float2 dir = xy - ext;\n"
      + "  dir.x *= ext.y / ext.x;\n"
      + "  float2 n = normalize(dir + float2(0.0001, 0.0001));\n"
      + "  float2 s = xy - n * pow(edge, 2.4) * radius * 0.72 * strength;\n"
      + "  float2 ca = n * pow(edge, 3.5) * 3.0 * px * strength;\n"
      + "  float3 rgb = float3(content.eval(s - ca).r, content.eval(s).g, content.eval(s + ca).b);\n"
      + "  float facing = clamp(dot(n, light) * 0.5 + 0.5, 0.0, 1.0);\n"
      + "  float spec = pow(facing, 4.0);\n"
      + "  float rim = smoothstep(-2.0 * px, -0.2 * px, d);\n"
      + "  rgb += float3(rim * (0.16 + 0.78 * spec) * bright);\n"
      + "  rgb += float3(smoothstep(-9.0 * px, 0.0, d) * 0.21 * spec * bright);\n"
      + "  rgb += float3(pow(facing, 2.0) * pow(1.0 - edge, 0.5) * 0.035 * bright);\n"
      + "  return half4(half3(clamp(rgb, 0.0, 1.0) * cover), half(cover));\n"
      + "}\n";

    /**
     * AGSL lens of the nav bar (API 33+): two pieces of clear glass, the bar and the droplet on it.
     * Each is flat in the middle with a rounded bezel, which bends what is behind it inward so far
     * that it mirrors at the rim, and splits its colours. Only the flat part is softened and pulled
     * toward {@code veilColor} (by {@code veil}: min, max; the more a pixel stands out, the harder),
     * so labels stay readable without reading pixels back.
     */
    static final String BAR_AGSL = SHAPE
      + "uniform shader content;\n"
      + "uniform float4 bar;\n"
      + "uniform float4 pill;\n"
      + "uniform float lift;\n"
      + "uniform float2 light;\n"
      + "uniform float px;\n"
      + "uniform float bright;\n"
      + "uniform float3 veilColor;\n"
      + "uniform float2 veil;\n"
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
      + "  if (soft > 0.01) {\n"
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

    /** Redraws every page background, for builds whose backdrop moves. */
    static void redrawBackdrops() {
        for (Iterator<WeakReference<Runnable>> it = BACKDROPS.iterator(); it.hasNext(); ) {
            Runnable r = it.next().get();
            if (r == null) it.remove(); else r.run();
        }
    }

    /** One page background everyone refracts: the root's Ambient, in window coordinates. */
    static final Ambient BACKDROP = new Ambient();

    static boolean lensSupported() { return android.os.Build.VERSION.SDK_INT >= 33; }

    static Surface surface(float density, float radiusDp) { return new Surface(density, radiusDp, 0, false); }
    static Surface tinted(float density, float radiusDp, int tint) { return new Surface(density, radiusDp, tint, false); }
    static Surface sheet(float density, float radiusDp) { return new Surface(density, radiusDp, 0, true); }

    // ---------------------------------------------------------------- live light

    /** Virtual light direction (unit-ish vector in screen space, y down). Driven by device tilt. */
    static final class Light implements SensorEventListener, Choreographer.FrameCallback {
        static final Light I = new Light();
        /** current, smoothed light direction; (0,-1) = from the top */
        float x = -0.35f, y = -0.94f;
        private float tx = x, ty = y;
        private boolean running, frameQueued;
        private SensorManager sm;
        private final List<WeakReference<Runnable>> listeners = new ArrayList<>();
        private final float[] rot = new float[9], orient = new float[3];

        void start(Context c) {
            if (running) return;
            sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
            if (sm == null) return;
            Sensor s = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (s == null) s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (s == null) return;
            running = sm.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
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
            for (Iterator<WeakReference<Runnable>> it = listeners.iterator(); it.hasNext(); ) {
                Runnable r = it.next().get();
                if (r == null) it.remove(); else r.run();
            }
        }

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
            if (!frameQueued) { frameQueued = true; Choreographer.getInstance().postFrameCallback(this); }
        }

        @Override public void onAccuracyChanged(Sensor s, int a) {}

        @Override public void doFrame(long t) {
            frameQueued = false;
            float nx = x + (tx - x) * 0.18f, ny = y + (ty - y) * 0.18f;   // critically damped follow
            boolean moving = Math.abs(nx - x) + Math.abs(ny - y) > 0.0015f;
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
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimBase = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint touch = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path clip = new Path();
        private final RectF clipFor = new RectF();
        private float clipRadius = -1;
        private final float radius, stroke, density;
        private final int tint;
        private final boolean dense;
        private float lastLx = 9, lastLy = 9;
        private float hx = -1, hy = -1;
        private boolean pressed;
        private float pressAmt;
        private final Runnable onLight = this::invalidateSelf;

        Surface(float density, float radiusDp, int tint, boolean dense) {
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
            boolean light = UiHelper.LIGHT;
            int base = tint != 0 ? Theme.mix(UiHelper.COL_SURFACE, tint, light ? 0.10f : 0.16f) : UiHelper.COL_SURFACE;
            float aTop, aBottom;
            if (light) { aTop = dense ? 0.96f : 0.74f; aBottom = dense ? 0.92f : 0.58f; }
            else { aTop = dense ? 0.94f : 0.56f; aBottom = dense ? 0.90f : 0.38f; }
            int top = UiHelper.alpha(light ? 0xFFFFFFFF : Theme.mix(base, 0xFFFFFFFF, 0.06f), aTop);
            fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, UiHelper.alpha(base, aBottom), Shader.TileMode.CLAMP));
            int baseRim = tint != 0 ? UiHelper.alpha(tint, 0.22f) : UiHelper.alpha(light ? 0xFF94A3B8 : 0xFFFFFFFF, light ? 0.30f : 0.07f);
            rimBase.setColor(baseRim);
            lastLx = 9;   // rebuild light shaders on next draw
        }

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
            rim.setShader(new RadialGradient(sx, sy, reach * 1.25f, new int[]{hot, UiHelper.alpha(hot, 0.25f), 0x00FFFFFF},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            // sheen: a broad soft reflection across the face, offset toward the light
            float gx = cx + lx * w * 0.35f, gy = cy + ly * h * 0.55f;
            sheen.setShader(new RadialGradient(gx, gy, Math.max(w, h) * 0.75f,
                new int[]{UiHelper.alpha(0xFFFFFFFF, light ? 0.45f : 0.075f), 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        }

        private Object node, shader;   // RenderNode + RuntimeShader on API 33+
        private final int[] loc = new int[2];

        /** Draws the refracted, live-lit backdrop; returns false when the lens isn't available. */
        private boolean drawLens(Canvas c, Rect b, float rr) {
            if (dense || !lensSupported() || !c.isHardwareAccelerated()) return false;
            if (!(getCallback() instanceof android.view.View)) return false;
            android.view.View v = (android.view.View) getCallback();
            android.view.View root = v.getRootView();
            if (root == null || root.getWidth() == 0) return false;
            if (b.height() > root.getHeight()) return false;   // long lists: a layer that tall costs too much, or won't draw
            drawLensApi33(c, b, rr, v, root);
            return true;
        }

        @android.annotation.TargetApi(33)
        private void drawLensApi33(Canvas c, Rect b, float rr, android.view.View v, android.view.View root) {
            if (node == null) {
                node = new android.graphics.RenderNode("glass-tile");
                shader = new android.graphics.RuntimeShader(LENS_AGSL);
            }
            android.graphics.RenderNode n = (android.graphics.RenderNode) node;
            android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) shader;
            v.getLocationInWindow(loc);
            n.setPosition(0, 0, b.width(), b.height());
            Canvas rc = n.beginRecording();
            BACKDROP.setBounds(0, 0, root.getWidth(), root.getHeight());
            rc.translate(-loc[0] - b.left, -loc[1] - b.top);
            BACKDROP.draw(rc);
            n.endRecording();
            sh.setFloatUniform("size", b.width(), b.height());
            sh.setFloatUniform("radius", rr);
            sh.setFloatUniform("light", Light.I.x, Light.I.y);
            sh.setFloatUniform("px", density);
            sh.setFloatUniform("bright", UiHelper.LIGHT ? 0.55f : 0.8f);
            sh.setFloatUniform("strength", tint != 0 ? 1.1f : 1f);
            n.setRenderEffect(android.graphics.RenderEffect.createRuntimeShaderEffect(sh, "content"));
            c.save();
            c.translate(b.left, b.top);
            c.drawRenderNode(n);
            c.restore();
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            relight(b);
            float rr = Math.min(radius, b.height() / 2f);
            r.set(b);
            boolean lens = false;
            if (!dense) {
                if (rr != clipRadius || !clipFor.equals(r)) {
                    clipRadius = rr;
                    clipFor.set(r);
                    clip.reset();
                    clip.addRoundRect(r, rr, rr, Path.Direction.CW);
                }
                c.save();
                c.clipPath(clip);
                lens = drawLens(c, b, rr);
                c.restore();
            }
            if (lens) {
                // thin tint over the refracted backdrop; the shader already drew the lit rim and sheen
                fill.setAlpha(UiHelper.LIGHT ? 150 : 120);
                c.drawRoundRect(r, rr, rr, fill);
                fill.setAlpha(255);
            } else {
                boolean list = !dense && lensSupported() && b.height() > 2 * b.width();
                // a long list: the sheen would wash over all of it, so match the lens cards' thin tint
                if (list) fill.setAlpha(UiHelper.LIGHT ? 150 : 120);
                c.drawRoundRect(r, rr, rr, fill);
                if (list) fill.setAlpha(255);
                else c.drawRoundRect(r, rr, rr, sheen);
            }
            if (pressAmt > 0.01f && hx >= 0) {   // light follows the finger while pressed
                touch.setShader(new RadialGradient(hx, hy, Math.max(b.width(), b.height()) * 0.6f,
                    UiHelper.alpha(0xFFFFFFFF, (UiHelper.LIGHT ? 0.35f : 0.12f) * pressAmt), 0x00FFFFFF, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rr, rr, touch);
            }
            float i = stroke / 2f;
            r.inset(i, i);
            c.drawRoundRect(r, rr - i, rr - i, rimBase);
            if (!lens) c.drawRoundRect(r, rr - i, rr - i, rim);
            if (pressed && pressAmt < 1f) { pressAmt = Math.min(1f, pressAmt + 0.2f); invalidateSelf(); }
            else if (!pressed && pressAmt > 0f) { pressAmt = Math.max(0f, pressAmt - 0.12f); invalidateSelf(); }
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

        private final Runnable redraw = this::invalidateSelf;

        Ambient() {
            p.setColor(UiHelper.COL_BG);
            BACKDROPS.add(new WeakReference<>(redraw));
        }

        /** Re-reads the theme colours (theme/accent changes recreate the activity). */
        void refresh() {
            p.setColor(UiHelper.COL_BG);
            if (!getBounds().isEmpty()) onBoundsChange(getBounds());
        }

        @Override protected void onBoundsChange(Rect b) {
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

        @Override public void draw(Canvas c) {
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
