package com.custom.game120hz;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Floating "Liquid Glass" pill navigation bar.
 *
 * Android 12+: the content behind the bar is re-drawn into a RenderNode with a blur RenderEffect
 * (real backdrop blur, on the RenderThread), then tinted, with a 1px specular rim and a soft shadow.
 * Android 8–11: a dense frosted tint with the same rim, so it still looks deliberate.
 * The active-tab pill slides on a spring and stretches toward where it is going ("liquid").
 */
final class GlassNavBar extends FrameLayout {
    interface OnSelect { void select(int index); }

    private final LinearLayout row;
    private final ImageView[] icons;
    private final TextView[] labels;
    private final RectF pill = new RectF();
    private final RectF bounds = new RectF();
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final float density;
    private View backdrop;
    private Object blurNode;   // RenderNode on API 31+
    private int selected = 0;
    private float left, right;   // pill edges, animated independently
    private ValueAnimator leftAnim, rightAnim;
    private OnSelect listener;
    // drag-to-switch
    private boolean dragging;
    private float downX, dragCenter;
    private int hoverTab = -1;
    private final int slop;

    GlassNavBar(Context c, int[] iconRes, String[] names) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        setWillNotDraw(false);
        setClipToOutline(false);
        setElevation(dp(14));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getHeight() / 2f);
                o.setAlpha(UiHelper.LIGHT ? 0.18f : 0.5f);
            }
        });
        if (Build.VERSION.SDK_INT >= 28) {
            setOutlineAmbientShadowColor(0xFF000000);
            setOutlineSpotShadowColor(0xFF000000);
        }

        row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        icons = new ImageView[iconRes.length];
        labels = new TextView[iconRes.length];
        for (int i = 0; i < iconRes.length; i++) {
            final int idx = i;
            LinearLayout tab = new LinearLayout(c);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            tab.setContentDescription(names[i]);
            ImageView iv = new ImageView(c);
            iv.setImageResource(iconRes[i]);
            tab.addView(iv, new LinearLayout.LayoutParams(dp(21), dp(21)));
            TextView t = new TextView(c);
            t.setText(names[i]);
            t.setTextSize(10.5f);
            t.setTypeface(UiHelper.TF_MEDIUM);
            t.setSingleLine(true);
            t.setIncludeFontPadding(false);
            t.setPadding(0, dp(4), 0, 0);
            t.setGravity(Gravity.CENTER);
            tab.addView(t, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            tab.setOnClickListener(v -> {
                if (idx != selected) Motion.tick(v);
                setSelected(idx, true);
                if (listener != null) listener.select(idx);
            });
            Motion.pressable(tab, 0.9f);
            row.addView(tab, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
            icons[i] = iv;
            labels[i] = t;
        }

        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, density));
        pillRim.setStyle(Paint.Style.STROKE);
        pillRim.setStrokeWidth(Math.max(1f, density));
        if (Build.VERSION.SDK_INT >= 31) blurNode = makeBlurNode();
        applyColors();
    }

    void setOnSelect(OnSelect l) { listener = l; }

    /** The view whose pixels sit behind the bar (the page container). */
    void setBackdrop(View v) {
        backdrop = v;
    }

    int selectedIndex() { return selected; }

    private int dp(float v) { return Math.round(v * density); }

    private void applyColors() {
        boolean light = UiHelper.LIGHT;
        boolean blur = Build.VERSION.SDK_INT >= 31;
        // Tint over the blurred content: lighter on blur devices so the frosted backdrop shows through.
        tint.setColor(light ? UiHelper.alpha(0xFFFFFFFF, Build.VERSION.SDK_INT >= 33 ? 0.40f : blur ? 0.55f : 0.94f)
            : UiHelper.alpha(UiHelper.COL_SURFACE, Build.VERSION.SDK_INT >= 33 ? 0.30f : blur ? 0.46f : 0.95f));
        pillPaint.setColor(UiHelper.alpha(UiHelper.COL_PRIMARY, Build.VERSION.SDK_INT >= 33 ? (light ? 0.10f : 0.12f) : (light ? 0.14f : 0.20f)));
        pillRim.setColor(UiHelper.alpha(UiHelper.COL_PRIMARY, Build.VERSION.SDK_INT >= 33 ? 0.22f : (light ? 0.35f : 0.45f)));
        for (int i = 0; i < icons.length; i++) styleTab(i, i == selected ? 1f : 0f);
    }

    private void styleTab(int i, float on) {
        int off = UiHelper.COL_MUTED;
        int c = blend(off, UiHelper.COL_PRIMARY, on);
        icons[i].setImageTintList(ColorStateList.valueOf(c));
        labels[i].setTextColor(blend(off, UiHelper.LIGHT ? UiHelper.COL_TEXT : 0xFFFFFFFF, on));
        icons[i].setScaleX(1f + 0.08f * on);
        icons[i].setScaleY(1f + 0.08f * on);
    }

    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
            | Math.round(ab + (bb - ab) * t);
    }

    private float slotLeft(int i) {
        float w = (getWidth() - dp(12)) / (float) icons.length;
        return dp(6) + w * i + dp(3);
    }

    private float slotRight(int i) {
        float w = (getWidth() - dp(12)) / (float) icons.length;
        return dp(6) + w * (i + 1) - dp(3);
    }

    void setSelected(int index, boolean animate) {
        int prev = selected;
        selected = index;
        for (int i = 0; i < icons.length; i++) {
            final int k = i;
            float from = i == prev ? 1f : 0f, to = i == index ? 1f : 0f;
            if (!animate || from == to) { styleTab(i, to); continue; }
            ValueAnimator a = ValueAnimator.ofFloat(from, to);
            a.setDuration(260);
            a.setInterpolator(Motion.EASE_OUT);
            a.addUpdateListener(an -> styleTab(k, (Float) an.getAnimatedValue()));
            a.start();
        }
        if (getWidth() == 0 || !animate) {
            left = -1;   // placed on the next layout
            invalidate();
            return;
        }
        // The leading edge moves first and faster, the trailing edge follows: the pill stretches, then settles.
        boolean toRight = index > prev;
        float tl = slotLeft(index), tr = slotRight(index);
        if (leftAnim != null) leftAnim.cancel();
        if (rightAnim != null) rightAnim.cancel();
        leftAnim = ValueAnimator.ofFloat(left, tl);
        rightAnim = ValueAnimator.ofFloat(right, tr);
        leftAnim.setInterpolator(toRight ? Motion.SPRING_SOFT : Motion.SPRING_BOUNCY);
        rightAnim.setInterpolator(toRight ? Motion.SPRING_BOUNCY : Motion.SPRING_SOFT);
        leftAnim.setDuration(toRight ? 560 : 440);
        rightAnim.setDuration(toRight ? 440 : 560);
        leftAnim.addUpdateListener(a -> { left = (Float) a.getAnimatedValue(); invalidate(); });
        rightAnim.addUpdateListener(a -> { right = (Float) a.getAnimatedValue(); invalidate(); });
        leftAnim.start();
        rightAnim.start();
    }

    // ---------------------------------------------------------------- drag the pill between tabs

    private float slotWidth() { return (getWidth() - dp(12)) / (float) icons.length; }

    private int tabAt(float x) {
        int i = (int) Math.floor((x - dp(6)) / slotWidth());
        return Math.max(0, Math.min(icons.length - 1, i));
    }

    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                downX = e.getX();
                dragging = false;
                return false;
            case android.view.MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop) {
                    startDrag(e.getX());
                    return true;   // children get ACTION_CANCEL, so their press-scale springs back
                }
                return false;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent e) {
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                downX = e.getX();
                return true;   // touches on the bar's own padding can start a drag too
            case android.view.MotionEvent.ACTION_MOVE:
                if (!dragging) {
                    if (Math.abs(e.getX() - downX) <= slop) return true;
                    startDrag(e.getX());
                }
                moveDrag(e.getX());
                return true;
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL:
                if (dragging) endDrag(e.getActionMasked() == android.view.MotionEvent.ACTION_UP);
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void startDrag(float x) {
        dragging = true;
        hoverTab = selected;
        if (leftAnim != null) leftAnim.cancel();
        if (rightAnim != null) rightAnim.cancel();
        getParent().requestDisallowInterceptTouchEvent(true);
        moveDrag(x);
    }

    private void moveDrag(float x) {
        float w = slotWidth();
        float min = dp(6) + w / 2f, max = getWidth() - dp(6) - w / 2f;
        // rubber-band past the ends instead of a hard stop
        if (x < min) x = min - (float) Math.sqrt(min - x) * dp(2);
        if (x > max) x = max + (float) Math.sqrt(x - max) * dp(2);
        dragCenter = x;
        float half = w / 2f - dp(3) + dp(4);   // a little wider while held: the "liquid" blob
        left = x - half;
        right = x + half;
        for (int i = 0; i < icons.length; i++) {
            float c = dp(6) + w * (i + 0.5f);
            styleTab(i, Math.max(0f, 1f - Math.abs(x - c) / w));
        }
        int t = tabAt(x);
        if (t != hoverTab) {
            hoverTab = t;
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        }
        invalidate();
    }

    private void endDrag(boolean commit) {
        dragging = false;
        int target = commit ? tabAt(dragCenter) : selected;
        int prev = selected;
        selected = target;
        float tl = slotLeft(target), tr = slotRight(target);
        leftAnim = ValueAnimator.ofFloat(left, tl);
        rightAnim = ValueAnimator.ofFloat(right, tr);
        leftAnim.setInterpolator(Motion.SPRING_BOUNCY);
        rightAnim.setInterpolator(Motion.SPRING_BOUNCY);
        leftAnim.setDuration(480);
        rightAnim.setDuration(520);
        leftAnim.addUpdateListener(a -> { left = (Float) a.getAnimatedValue(); invalidate(); });
        rightAnim.addUpdateListener(a -> { right = (Float) a.getAnimatedValue(); invalidate(); });
        leftAnim.start();
        rightAnim.start();
        for (int i = 0; i < icons.length; i++) {
            final int k = i;
            float from = Math.max(0f, 1f - Math.abs(dragCenter - (dp(6) + slotWidth() * (i + 0.5f))) / slotWidth());
            ValueAnimator a = ValueAnimator.ofFloat(from, i == target ? 1f : 0f);
            a.setDuration(240);
            a.setInterpolator(Motion.EASE_OUT);
            a.addUpdateListener(an -> styleTab(k, (Float) an.getAnimatedValue()));
            a.start();
        }
        if (target != prev && listener != null) {
            performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
            listener.select(target);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        left = slotLeft(selected);
        right = slotRight(selected);
        float r = h / 2f;
        bounds.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(bounds, r, r, Path.Direction.CW);
        int hi = UiHelper.LIGHT ? 0xFFFFFFFF : 0x66FFFFFF;
        rim.setShader(new LinearGradient(0, 0, 0, h, new int[]{hi, UiHelper.alpha(0xFFFFFFFF, UiHelper.LIGHT ? 0.5f : 0.08f),
            UiHelper.alpha(0xFFFFFFFF, UiHelper.LIGHT ? 0.6f : 0.14f)}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, 0, 0, h * 0.55f, UiHelper.alpha(0xFFFFFFFF, UiHelper.LIGHT ? 0.35f : 0.07f),
            0x00FFFFFF, Shader.TileMode.CLAMP));
    }

    /** Called when what is behind the bar moved (scroll, page change). */
    void backdropChanged() {
        if (Build.VERSION.SDK_INT >= 31) invalidate();
    }

    private final Glass.Ambient ambient = new Glass.Ambient();
    private Object lensShader;   // RuntimeShader on API 33+
    private final Runnable onLight = this::invalidate;
    private boolean lightHooked;

    @Override
    protected void onDraw(Canvas c) {
        if (!lightHooked) { lightHooked = true; Glass.Light.I.addListener(onLight); }
        float w = getWidth(), h = getHeight(), r = h / 2f;
        if (left < 0) { left = slotLeft(selected); right = slotRight(selected); }
        pill.set(left, dp(6), right, h - dp(6));
        float pr = pill.height() / 2f;
        boolean hw = c.isHardwareAccelerated() && backdrop != null;
        boolean lens = hw && Build.VERSION.SDK_INT >= 33;
        c.save();
        c.clipPath(clip);
        if (hw && Build.VERSION.SDK_INT >= 31) drawBackdrop(c, w, h, lens);
        c.drawRoundRect(bounds, r, r, tint);
        if (!lens) c.drawRoundRect(bounds, r, r, sheen);
        c.restore();
        if (!lens) {   // the lens shader draws a live rim itself
            float inset = rim.getStrokeWidth() / 2f;
            c.drawRoundRect(inset, inset, w - inset, h - inset, r - inset, r - inset, rim);
        }
        c.drawRoundRect(pill, pr, pr, pillPaint);
        c.drawRoundRect(pill, pr, pr, pillRim);
    }

    @android.annotation.TargetApi(31)
    private Object makeBlurNode() {
        return new RenderNode("glass");
    }

    /**
     * Records what is behind the bar into a RenderNode and runs it through RenderEffects on the
     * RenderThread. Android 12: blur. Android 13+: lighter blur, then an AGSL lens that refracts
     * and magnifies content toward the curved rim, magnifies it under the selection pill (the
     * "droplet"), adds a hint of chromatic fringing and a specular rim lit by the live tilt light.
     */
    @android.annotation.TargetApi(31)
    private void drawBackdrop(Canvas c, float w, float h, boolean lens) {
        RenderNode node = (RenderNode) blurNode;
        int[] me = new int[2], bd = new int[2];
        getLocationInWindow(me);
        backdrop.getLocationInWindow(bd);
        node.setPosition(0, 0, (int) w, (int) h);
        Canvas rc = node.beginRecording();
        View rootView = getRootView();
        Glass.BACKDROP.setBounds(0, 0, rootView.getWidth(), rootView.getHeight());
        rc.save();
        rc.translate(-me[0], -me[1]);
        Glass.BACKDROP.draw(rc);
        rc.restore();
        rc.translate(bd[0] - me[0], bd[1] - me[1]);
        backdrop.draw(rc);   // children reuse their display lists: only a few ops are re-recorded
        node.endRecording();
        RenderEffect blur = RenderEffect.createBlurEffect(dp(lens ? 7 : 22), dp(lens ? 7 : 22), Shader.TileMode.CLAMP);
        if (lens) node.setRenderEffect(lensEffect(w, h, blur));
        else node.setRenderEffect(blur);
        c.drawRenderNode(node);
    }

    @android.annotation.TargetApi(33)
    private RenderEffect lensEffect(float w, float h, RenderEffect blur) {
        android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) lensShader;
        if (sh == null) {
            sh = new android.graphics.RuntimeShader(Glass.LENS_AGSL);
            lensShader = sh;
        }
        sh.setFloatUniform("size", w, h);
        sh.setFloatUniform("radius", h / 2f);
        sh.setFloatUniform("pill", pill.left, pill.top, pill.right, pill.bottom);
        sh.setFloatUniform("hasPill", 1f);
        sh.setFloatUniform("strength", 1f);
        sh.setFloatUniform("light", Glass.Light.I.x, Glass.Light.I.y);
        sh.setFloatUniform("px", density);
        sh.setFloatUniform("bright", UiHelper.LIGHT ? 0.75f : 1f);
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(sh, "content"), blur);
    }
}
