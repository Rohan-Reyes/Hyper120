package com.custom.game120hz;

import android.content.Context;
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

    /** Shared AGSL lens used by the nav bar and every glass tile (API 33+). */
    static final String LENS_AGSL =
        "uniform shader content;\n"
      + "uniform float2 size;\n"
      + "uniform float radius;\n"
      + "uniform float4 pill;\n"
      + "uniform float hasPill;\n"
      + "uniform float2 light;\n"
      + "uniform float px;\n"
      + "uniform float bright;\n"
      + "uniform float strength;\n"
      + "float sdRound(float2 p, float2 b, float r) {\n"
      + "  float2 q = abs(p) - b + r;\n"
      + "  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n"
      + "}\n"
      + "half4 main(float2 xy) {\n"
      + "  float2 c = size * 0.5;\n"
      + "  float d = sdRound(xy - c, c, radius);\n"
      + "  float edge = clamp(1.0 + d / (radius * 0.85 + px), 0.0, 1.0);\n"
      + "  float2 dir = xy - c; dir.x *= size.y / size.x;\n"
      + "  float2 n = normalize(dir + float2(0.0001, 0.0001));\n"
      + "  float bend = pow(edge, 2.6) * radius * 0.55 * strength;\n"
      + "  float2 s = xy - n * bend;\n"
      + "  float pd = 1.0;\n"
      + "  if (hasPill > 0.5) {\n"
      + "    float2 pc = (pill.xy + pill.zw) * 0.5; float2 ph = (pill.zw - pill.xy) * 0.5;\n"
      + "    pd = sdRound(xy - pc, ph, ph.y);\n"
      + "    if (pd < 0.0) {\n"
      + "      float t = clamp(1.0 + pd / ph.y, 0.0, 1.0);\n"
      + "      s = pc + (s - pc) * (0.80 + 0.12 * (1.0 - t * t));\n"
      + "    }\n"
      + "  }\n"
      + "  float ca = pow(edge, 3.5) * 3.0 * px * strength;\n"
      + "  half4 col;\n"
      + "  col.r = content.eval(s - n * ca).r;\n"
      + "  col.g = content.eval(s).g;\n"
      + "  col.b = content.eval(s + n * ca).b;\n"
      + "  col.a = 1.0;\n"
      + "  float facing = clamp(dot(n, light) * 0.5 + 0.5, 0.0, 1.0);\n"
      + "  float rim = smoothstep(-2.2 * px, -0.2 * px, d);\n"
      + "  float rimGlow = smoothstep(-9.0 * px, 0.0, d) * 0.35;\n"
      + "  float spec = pow(facing, 4.0);\n"
      + "  col.rgb += half3(rim * (0.10 + 0.75 * spec) * bright);\n"
      + "  col.rgb += half3(rimGlow * spec * 0.6 * bright);\n"
      + "  col.rgb += half3(pow(facing, 2.0) * pow(1.0 - edge, 0.5) * 0.035 * bright);\n"
      + "  if (hasPill > 0.5) {\n"
      + "    float pr = smoothstep(-1.8 * px, -0.2 * px, pd) * step(pd, 0.5 * px);\n"
      + "    col.rgb += half3(pr * (0.08 + 0.45 * spec) * bright);\n"
      + "  }\n"
      + "  return col;\n"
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
            sh.setFloatUniform("pill", 0f, 0f, 0f, 0f);
            sh.setFloatUniform("hasPill", 0f);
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
                c.save();
                android.graphics.Path clip = new android.graphics.Path();
                clip.addRoundRect(r, rr, rr, android.graphics.Path.Direction.CW);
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
                c.drawRoundRect(r, rr, rr, fill);
                c.drawRoundRect(r, rr, rr, sheen);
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
