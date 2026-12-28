package com.custom.game120hz;

import android.animation.TimeInterpolator;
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
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Floating "Liquid Glass" pill navigation bar.
 *
 * Android 13+: clear glass. An AGSL lens bends what is behind the bar at its rounded edges and again
 * at the edges of the selection droplet, and softens only the flat middle so the labels stay
 * readable. Android 12: blur and tint. Android 8-11: a dense frosted tint with the same rim.
 *
 * The droplet slides on a spring, stretches with speed and lifts off the bar while held; icons and
 * labels under it are magnified by scaling the real views, so text stays sharp. Scrolling down
 * compacts the bar. All of this is drawing and view transforms: nothing requests a layout, and
 * nothing runs while the bar is at rest.
 */
final class GlassNavBar extends FrameLayout {
    interface OnSelect { void select(int index); }

    private interface Value { void set(float v); }

    private final LinearLayout row;
    private final LinearLayout[] tabs;
    private final ImageView[] icons;
    private final TextView[] labels;
    private final int[] iconColor, labelColor;
    private final int count;
    private final RectF bar = new RectF();
    private final RectF pill = new RectF();
    private final RectF clipFor = new RectF();
    private final RectF shade = new RectF();
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final float density;
    private final int slop;
    private View backdrop;
    private OnSelect listener;
    private int selected = 0;
    private int tintBlur, tintDense, pillAlpha;

    // pill edges in slot units (a tab at visual position p spans p..p+1), so they survive any resize
    private float left = 0f, right = 1f;
    private ValueAnimator leftAnim, rightAnim;
    private float lift, stretch, compact;   // 0 = at rest
    private boolean liftTarget, compactTarget;
    private ValueAnimator liftAnim, compactAnim;
    private int scrollSum;

    // drag-to-switch
    private boolean dragging;
    private float downX, dragX;
    private int hoverTab = -1;

    // velocity stretch: a per-frame follower that only runs while the pill is moving
    private boolean flowing;
    private long flowAt;
    private float flowCentre;
    private final Runnable flow = this::flowStep;

    GlassNavBar(Context c, int[] iconRes, String[] names) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        count = iconRes.length;
        setWillNotDraw(false);
        setClipToOutline(false);
        setClipChildren(false);
        if (!UiHelper.MATERIAL) setElevation(dp(14));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                int w = v.getWidth(), h = v.getHeight();
                if (w == 0) return;
                int l = Math.round(barLeft()), t = Math.round(barTop());
                o.setRoundRect(l, t, w - l, h, (h - t) / 2f);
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
        row.setClipChildren(false);
        row.setClipToPadding(false);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        tabs = new LinearLayout[count];
        icons = new ImageView[count];
        labels = new TextView[count];
        iconColor = new int[count];
        labelColor = new int[count];
        for (int i = 0; i < count; i++) {
            final int idx = i;
            LinearLayout tab = new LinearLayout(c);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            tab.setClipChildren(false);
            tab.setContentDescription(names[i]);
            ImageView iv = new ImageView(c);
            iv.setImageResource(iconRes[i]);
            tab.addView(iv, new LinearLayout.LayoutParams(dp(21), dp(21)));
            TextView t = new TextView(c);
            t.setText(names[i]);
            t.setTextSize(UiHelper.MATERIAL ? 12 : 10.5f);
            t.setTypeface(UiHelper.TF_MEDIUM);
            t.setSingleLine(true);
            t.setIncludeFontPadding(false);
            t.setPadding(0, dp(UiHelper.MATERIAL ? 10 : 4), 0, 0);   // Material: room for the shape round the icon
            t.setGravity(Gravity.CENTER);
            tab.addView(t, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            tab.setOnClickListener(v -> {
                if (idx != selected) Motion.tick(v);
                setSelected(idx, true);
                expand();
                if (listener != null) listener.select(idx);
            });
            row.addView(tab, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
            tabs[i] = tab;
            icons[i] = iv;
            labels[i] = t;
        }

        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, density));
        pillRim.setStyle(Paint.Style.STROKE);
        pillRim.setStrokeWidth(Math.max(1f, density));
        if (Build.VERSION.SDK_INT >= 31) initBlur();
        applyColors();
        tabs[0].setSelected(true);
    }

    void setOnSelect(OnSelect l) { listener = l; }

    /** The view whose pixels sit behind the bar (the page container). */
    void setBackdrop(View v) {
        backdrop = v;
    }

    int selectedIndex() { return selected; }

    /** Material's bar reaches the bottom edge; its tabs stay above the system's own buttons. */
    void setBottomInset(int px) { row.setPadding(dp(6), dp(6), dp(6), dp(6) + px); }

    private int dp(float v) { return Math.round(v * density); }

    private static float clamp01(float v) { return v < 0f ? 0f : v > 1f ? 1f : v; }

    private void applyColors() {
        boolean light = UiHelper.LIGHT;
        // Android 12 blur gets a tint over it; Android 13+ tints inside the lens shader instead.
        tintBlur = light ? UiHelper.alpha(0xFFFFFFFF, 0.66f) : UiHelper.alpha(UiHelper.COL_SURFACE, 0.60f);
        tintDense = UiHelper.alpha(light ? 0xFFFFFFFF : UiHelper.COL_SURFACE, light ? 0.94f : 0.95f);
        pillColors();
        applyTabs();
    }

    private boolean lensColors;

    private void pillColors() {
        boolean light = UiHelper.LIGHT;
        lensColors = Glass.lensSupported();
        pillPaint.setColor(UiHelper.alpha(UiHelper.COL_PRIMARY, lensColors ? (light ? 0.08f : 0.06f) : (light ? 0.14f : 0.20f)));
        pillAlpha = pillPaint.getAlpha();
        pillRim.setColor(UiHelper.alpha(UiHelper.COL_PRIMARY, lensColors ? 0.22f : (light ? 0.35f : 0.45f)));
    }

    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
            | Math.round(ab + (bb - ab) * t);
    }

    private void styleTab(int i, float on) {
        int off = UiHelper.COL_MUTED;
        int ic = blend(off, UiHelper.MATERIAL ? UiHelper.COL_ON_CONTAINER : UiHelper.COL_PRIMARY, on);
        int lc = blend(off, UiHelper.LIGHT || UiHelper.MATERIAL ? UiHelper.COL_TEXT : 0xFFFFFFFF, on);
        if (ic != iconColor[i]) { iconColor[i] = ic; icons[i].setImageTintList(ColorStateList.valueOf(ic)); }
        if (lc != labelColor[i]) { labelColor[i] = lc; labels[i].setTextColor(lc); }
    }

    // ---------------------------------------------------------------- geometry (current, not laid out)

    private boolean rtl() { return row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL; }

    /** Tab index to its position from the left edge, and back (the mapping is its own inverse). */
    private int visual(int i) { return rtl() ? count - 1 - i : i; }

    private float fullSlot() { return (getWidth() - dp(12)) / (float) count; }

    private float slot() {
        float full = fullSlot();
        float small = Math.min(full, Math.max(dp(56), full * 0.74f));   // never under a comfortable touch target
        return full + (small - full) * clamp01(compact);
    }

    private float barLeft() { return (getWidth() - slot() * count - dp(12)) / 2f; }

    private float barTop() { return clamp01(compact) * dp(12); }

    private float originX() { return barLeft() + dp(6); }

    private int tabAt(float x) {
        int p = (int) Math.floor((x - originX()) / slot());
        return visual(Math.max(0, Math.min(count - 1, p)));
    }

    /** The droplet as drawn now: resting slot, plus lift (grows) and speed (longer and flatter). */
    private void pillRect(RectF out) {
        float s = slot(), o = originX();
        float l = o + left * s + dp(3), r = o + right * s - dp(3);
        float cx = (l + r) / 2f;
        if (UiHelper.MATERIAL) {   // round the icon only, longer while it travels
            float y = row.getTop() + tabs[0].getTop() + icons[0].getTop() + icons[0].getHeight() / 2f;
            float wide = Math.max(dp(16), dp(32) + (right - left - 1f) * s / 2f);
            out.set(cx - wide, y - dp(16), cx + wide, y + dp(16));
            return;
        }
        float half = Math.max(0f, (r - l) / 2f) + lift * dp(6) + stretch * dp(9);
        float inset = dp(6) - lift * dp(10) + stretch * dp(4);
        out.set(cx - half, barTop() + inset, cx + half, getHeight() - inset);
    }

    /** Places the real tab views to match the drawn bar, and magnifies what is under the droplet. */
    private void applyTabs() {
        if (getWidth() == 0 || tabs[0].getWidth() == 0) {
            for (int i = 0; i < count; i++) styleTab(i, i == selected ? 1f : 0f);
            return;
        }
        float s = slot(), o = originX(), sx = s / fullSlot();
        float centre = o + (left + right) / 2f * s;
        float up = Math.max(0f, lift), c = clamp01(compact);
        for (int i = 0; i < count; i++) {
            LinearLayout tab = tabs[i];
            float cx = o + s * (visual(i) + 0.5f);
            // hit testing follows these transforms, so touches land where the tab is drawn
            tab.setScaleX(sx);
            tab.setTranslationX(cx - (row.getLeft() + tab.getLeft() + tab.getWidth() / 2f));
            tab.setTranslationY(c * dp(6));
            float dn = (cx - centre) / s, dist = Math.abs(dn);
            float close = Math.max(0f, 1f - dist);
            float on = clamp01(close / 0.92f);
            float m = UiHelper.MATERIAL ? 1f : 1f + 0.08f * on + 0.18f * up * close * close * (3f - 2f * close);
            // refraction: what sits at the droplet's edge is pushed outwards
            float push = dist < 1f ? Math.signum(dn) * dp(4) * up * 4f * dist * (1f - dist) : 0f;
            place(icons[i], tab, m, sx, push, c);
            place(labels[i], tab, m, sx, push, 0f);
            labels[i].setAlpha(clamp01(1f - c * 1.7f));
            styleTab(i, on);
        }
    }

    /** Scales a child about the tab's centre; {@code centring} slides it to the middle (compact icons). */
    private static void place(View v, View tab, float m, float parentScaleX, float push, float centring) {
        float off = v.getTop() + v.getHeight() / 2f - tab.getHeight() / 2f;
        v.setScaleX(m / parentScaleX);
        v.setScaleY(m);
        v.setTranslationX(push / parentScaleX);
        v.setTranslationY(off * (m - 1f) - off * centring);
    }

    private void frame() {
        applyTabs();
        invalidate();
    }

    // ---------------------------------------------------------------- motion

    private ValueAnimator run(float from, float to, long ms, TimeInterpolator curve, Value out) {
        if (!ValueAnimator.areAnimatorsEnabled() || getWidth() == 0 || from == to) {
            out.set(to);
            frame();
            return null;
        }
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(ms);
        a.setInterpolator(curve);
        a.addUpdateListener(an -> {
            out.set((Float) an.getAnimatedValue());
            frame();
        });
        a.start();
        return a;
    }

    private static void stop(ValueAnimator a) {
        if (a != null) a.cancel();
    }

    void setSelected(int index, boolean animate) {
        int prev = selected;
        selected = index;
        for (int i = 0; i < count; i++) tabs[i].setSelected(i == index);   // announced by TalkBack
        if (dragging) return;
        stop(leftAnim);
        stop(rightAnim);
        if (!animate || getWidth() == 0 || !ValueAnimator.areAnimatorsEnabled()) {
            left = visual(index);
            right = left + 1f;
            frame();
            return;
        }
        // The leading edge moves first and faster, the trailing edge follows: the pill stretches, then settles.
        boolean toRight = visual(index) > visual(prev);
        float to = visual(index);
        leftAnim = run(left, to, toRight ? 560 : 440, toRight ? Motion.SPRING_SOFT : Motion.SPRING_BOUNCY, v -> left = v);
        rightAnim = run(right, to + 1f, toRight ? 440 : 560, toRight ? Motion.SPRING_BOUNCY : Motion.SPRING_SOFT, v -> right = v);
        startFlow();
    }

    private void setLift(boolean up) {
        if (liftTarget == up || UiHelper.MATERIAL) return;
        liftTarget = up;
        stop(liftAnim);
        liftAnim = run(lift, up ? 1f : 0f, up ? 240 : 440, up ? Motion.SPRING_SNAPPY : Motion.SPRING_BOUNCY, v -> lift = v);
    }

    /** Scroll delta of the page under the bar ({@code dy > 0}: scrolling down). */
    void onScroll(int dy) {
        if (dy == 0 || UiHelper.MATERIAL) return;   // Material keeps its labels
        if ((dy > 0) != (scrollSum > 0)) scrollSum = 0;   // turned round: start counting again
        scrollSum = Math.max(-dp(200), Math.min(dp(200), scrollSum + Math.max(-dp(200), Math.min(dp(200), dy))));
        if (scrollSum > dp(48)) setCompact(true);
        else if (scrollSum < -dp(24)) setCompact(false);
    }

    /** Back to full size (page change, or anything else that wants the labels). */
    void expand() {
        scrollSum = 0;
        setCompact(false);
    }

    boolean isCompact() { return compactTarget; }

    float compactAmount() { return compact; }

    private void setCompact(boolean on) {
        if (compactTarget == on) return;
        compactTarget = on;
        stop(compactAnim);
        compactAnim = run(compact, on ? 1f : 0f, 320, Motion.EASE_IN_OUT, v -> {
            compact = v;
            invalidateOutline();
        });
    }

    private void startFlow() {
        if (flowing || !ValueAnimator.areAnimatorsEnabled() || !isAttachedToWindow()) return;
        flowing = true;
        flowAt = SystemClock.uptimeMillis();
        flowCentre = (left + right) / 2f;
        postOnAnimation(flow);
    }

    private void flowStep() {
        if (!flowing) return;
        long now = SystemClock.uptimeMillis();
        float dt = Math.max(1L, now - flowAt) / 1000f;
        float centre = (left + right) / 2f;
        float target = Math.min(1f, Math.abs(centre - flowCentre) * slot() / dt / (density * 1400f));
        stretch += (target - stretch) * (float) (1 - Math.exp(-dt * 14f));
        flowAt = now;
        flowCentre = centre;
        if (!travelling() && target == 0f && stretch < 0.01f) {
            stretch = 0f;
            flowing = false;
            frame();
            return;
        }
        frame();
        postOnAnimation(flow);
    }

    private boolean travelling() {
        return (leftAnim != null && leftAnim.isRunning()) || (rightAnim != null && rightAnim.isRunning());
    }

    /** Jumps every motion to its end state: used when the bar can't be seen. */
    private void settle() {
        stop(leftAnim);
        stop(rightAnim);
        stop(liftAnim);
        stop(compactAnim);
        removeCallbacks(flow);
        flowing = false;
        dragging = false;
        liftTarget = false;
        lift = 0f;
        stretch = 0f;
        compact = compactTarget ? 1f : 0f;
        left = visual(selected);
        right = left + 1f;
        invalidateOutline();
        frame();
    }

    // ---------------------------------------------------------------- touch

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            // the strip freed by compacting belongs to the page behind
            float l = barLeft();
            if (e.getX() < l || e.getX() > getWidth() - l || e.getY() < barTop()) return false;
            if (tabAt(e.getX()) == selected) setLift(true);
        }
        boolean handled = super.dispatchTouchEvent(e);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) setLift(false);
        return handled;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                dragging = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop) {
                    startDrag(e.getX());
                    return true;   // children get ACTION_CANCEL
                }
                return false;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                return true;   // touches on the bar's own padding can start a drag too
            case MotionEvent.ACTION_MOVE:
                if (!dragging) {
                    if (Math.abs(e.getX() - downX) <= slop) return true;
                    startDrag(e.getX());
                }
                moveDrag(e.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) endDrag(e.getActionMasked() == MotionEvent.ACTION_UP);
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void startDrag(float x) {
        dragging = true;
        hoverTab = selected;
        stop(leftAnim);
        stop(rightAnim);
        getParent().requestDisallowInterceptTouchEvent(true);
        setLift(true);
        moveDrag(x);
        flowCentre = (left + right) / 2f;   // the jump to the finger is not speed
    }

    private void moveDrag(float x) {
        float s = slot(), o = originX();
        float min = o + s / 2f, max = o + s * count - s / 2f;
        // rubber-band past the ends instead of a hard stop
        if (x < min) x = min - Math.min(min - x, (float) Math.sqrt(min - x) * dp(2));
        if (x > max) x = max + Math.min(x - max, (float) Math.sqrt(x - max) * dp(2));
        dragX = x;
        float u = (x - o) / s;
        left = u - 0.5f;
        right = u + 0.5f;
        int t = tabAt(x);
        if (t != hoverTab) {
            hoverTab = t;
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        startFlow();
        frame();
    }

    private void endDrag(boolean commit) {
        dragging = false;
        int target = commit ? tabAt(dragX) : selected;
        int prev = selected;
        selected = target;
        for (int i = 0; i < count; i++) tabs[i].setSelected(i == target);
        float to = visual(target);
        leftAnim = run(left, to, 480, Motion.SPRING_BOUNCY, v -> left = v);
        rightAnim = run(right, to + 1f, 520, Motion.SPRING_BOUNCY, v -> right = v);
        startFlow();
        if (target != prev) {
            performHapticFeedback(Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM
                : HapticFeedbackConstants.CLOCK_TICK);
            expand();
            if (listener != null) listener.select(target);
        }
    }

    // ---------------------------------------------------------------- lifecycle

    private final Runnable onLight = this::invalidate;

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // the lifted droplet bulges a few dp past the bar
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).setClipChildren(false);
        Glass.Light.I.addListener(onLight);
    }

    @Override
    protected void onDetachedFromWindow() {
        Glass.Light.I.removeListener(onLight);
        settle();
        super.onDetachedFromWindow();
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (!visible) settle();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        boolean moving = dragging || travelling();
        if (!moving) {   // also covers a layout direction change
            left = visual(selected);
            right = left + 1f;
        }
        applyTabs();
        invalidateOutline();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        int hi = UiHelper.LIGHT ? 0xFFFFFFFF : 0x66FFFFFF;
        rim.setShader(new LinearGradient(0, 0, 0, h, new int[]{hi, UiHelper.alpha(0xFFFFFFFF, UiHelper.LIGHT ? 0.5f : 0.08f),
            UiHelper.alpha(0xFFFFFFFF, UiHelper.LIGHT ? 0.6f : 0.14f)}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, 0, 0, h * 0.55f, UiHelper.alpha(0xFFFFFFFF, UiHelper.LIGHT ? 0.35f : 0.07f),
            0x00FFFFFF, Shader.TileMode.CLAMP));
        clipFor.setEmpty();
    }

    /** Called when what is behind the bar moved (scroll, page change). */
    void backdropChanged() {
        if (Build.VERSION.SDK_INT >= 31 && Glass.quality > Glass.BASIC && !UiHelper.MATERIAL) invalidate();
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w == 0) return;
        float l = barLeft();
        bar.set(l, barTop(), w - l, h);
        float r = bar.height() / 2f;
        pillRect(pill);
        float pr = Math.min(pill.width(), pill.height()) / 2f;
        if (UiHelper.MATERIAL) {
            tint.setColor(UiHelper.COL_SURFACE);
            c.drawRect(0, 0, w, h, tint);   // not drawColor: the bar is not clipped, it would cover the page
            pillPaint.setColor(UiHelper.COL_CONTAINER);
            c.drawRoundRect(pill, pr, pr, pillPaint);
            return;
        }
        boolean hw = c.isHardwareAccelerated() && backdrop != null;
        boolean lens = hw && Glass.lensSupported();
        boolean blur = hw && Build.VERSION.SDK_INT >= 31 && Glass.quality > Glass.BASIC;
        float up = clamp01(lift);
        if (lens) lens = drawBackdrop(c, true);   // the shader draws the shape, tint, live rim and droplet shadow
        if (lensColors != Glass.lensSupported()) pillColors();
        if (!lens) {
            if (!clipFor.equals(bar)) {
                clipFor.set(bar);
                clip.reset();
                clip.addRoundRect(bar, r, r, Path.Direction.CW);
            }
            c.save();
            c.clipPath(clip);
            if (blur) drawBackdrop(c, false);
            tint.setColor(blur ? tintBlur : tintDense);
            c.drawRoundRect(bar, r, r, tint);
            c.drawRoundRect(bar, r, r, sheen);
            c.restore();
            float in = rim.getStrokeWidth() / 2f;
            c.drawRoundRect(bar.left + in, bar.top + in, bar.right - in, bar.bottom - in, r - in, r - in, rim);
            if (up > 0.01f) {   // soft shadow under the lifted droplet
                shadow.setColor(UiHelper.alpha(0xFF000000, up * (UiHelper.LIGHT ? 0.035f : 0.08f)));
                for (int i = 1; i <= 3; i++) {
                    shade.set(pill);
                    shade.inset(-dp(1.5f) * i, -dp(1.5f) * i);
                    shade.offset(0, dp(2));
                    c.drawRoundRect(shade, pr + dp(1.5f) * i, pr + dp(1.5f) * i, shadow);
                }
            }
        }
        pillPaint.setAlpha(lens ? Math.round(pillAlpha * (1f - 0.45f * up)) : pillAlpha);
        c.drawRoundRect(pill, pr, pr, pillPaint);
        if (!lens) c.drawRoundRect(pill, pr, pr, pillRim);
    }

    private Object blurNode;          // RenderNode on API 31+
    private Object softBlur, hardBlur;   // cached RenderEffects
    private Object lensShader;        // RuntimeShader on API 33+
    private final int[] me = new int[2], behind = new int[2];
    private final float[] uniforms = new float[11], applied = new float[11];
    private boolean lensApplied;
    private int appliedQuality;

    @android.annotation.TargetApi(31)
    private void initBlur() {
        blurNode = new RenderNode("glass");
    }

    /**
     * Records what is behind the bar into a RenderNode and runs it through RenderEffects on the
     * RenderThread. The node is larger than the bar so the lifted droplet has pixels to refract.
     */
    @android.annotation.TargetApi(31)
    private boolean drawBackdrop(Canvas c, boolean lens) {
        RenderNode node = (RenderNode) blurNode;
        int pad = dp(16);
        getLocationInWindow(me);
        backdrop.getLocationInWindow(behind);
        node.setPosition(-pad, -pad, getWidth() + pad, getHeight() + pad);
        Canvas rc = node.beginRecording();
        View rootView = getRootView();
        if (Glass.BACKDROP.getBounds().isEmpty()) Glass.BACKDROP.setBounds(0, 0, rootView.getWidth(), rootView.getHeight());
        rc.save();
        rc.translate(pad - me[0], pad - me[1]);
        Glass.BACKDROP.draw(rc);
        rc.restore();
        rc.translate(pad + behind[0] - me[0], pad + behind[1] - me[1]);
        backdrop.draw(rc);   // children reuse their display lists: only a few ops are re-recorded
        node.endRecording();
        if (lens) {
            try {
                applyLens(node, pad);
            } catch (RuntimeException e) {
                Glass.lensFailed(e);
                return false;
            }
        } else {
            if (hardBlur == null) {
                hardBlur = RenderEffect.createBlurEffect(dp(22), dp(22), Shader.TileMode.CLAMP);
                node.setRenderEffect((RenderEffect) hardBlur);
            }
        }
        c.drawRenderNode(node);
        return true;
    }

    @android.annotation.TargetApi(33)
    private void applyLens(RenderNode node, int pad) {
        float[] u = uniforms;
        u[0] = bar.left + pad;
        u[1] = bar.top + pad;
        u[2] = bar.right + pad;
        u[3] = bar.bottom + pad;
        u[4] = pill.left + pad;
        u[5] = pill.top + pad;
        u[6] = pill.right + pad;
        u[7] = pill.bottom + pad;
        u[8] = clamp01(lift);
        u[9] = Glass.Light.I.x;
        u[10] = Glass.Light.I.y;
        boolean same = lensApplied;
        if (appliedQuality != Glass.quality) same = false;
        appliedQuality = Glass.quality;
        for (int i = 0; same && i < u.length; i++) same = u[i] == applied[i];
        if (same) return;   // the effect captures its uniforms, so it is only rebuilt when they change
        System.arraycopy(u, 0, applied, 0, u.length);
        lensApplied = true;
        android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) lensShader;
        if (sh == null) {
            sh = new android.graphics.RuntimeShader(Glass.BAR_AGSL);
            lensShader = sh;
            softBlur = RenderEffect.createBlurEffect(2f * density, 2f * density, Shader.TileMode.CLAMP);
        }
        boolean light = UiHelper.LIGHT;
        int veil = light ? 0xFFFFFFFF : UiHelper.COL_SURFACE;
        sh.setFloatUniform("bar", u[0], u[1], u[2], u[3]);
        sh.setFloatUniform("pill", u[4], u[5], u[6], u[7]);
        sh.setFloatUniform("lift", u[8]);
        sh.setFloatUniform("light", u[9], u[10]);
        sh.setFloatUniform("px", density);
        sh.setFloatUniform("taps", 1f);
        sh.setFloatUniform("bright", light ? 0.75f : 1f);
        sh.setFloatUniform("veilColor", ((veil >> 16) & 0xFF) / 255f, ((veil >> 8) & 0xFF) / 255f, (veil & 0xFF) / 255f);
        sh.setFloatUniform("veil", light ? 0.42f : 0.36f, 0.80f);
        // the shader softens the middle by itself; a real blur first is nicer but costs two more passes
        RenderEffect bent = RenderEffect.createRuntimeShaderEffect(sh, "content");
        node.setRenderEffect(Glass.quality == Glass.FULL ? RenderEffect.createChainEffect(bent, (RenderEffect) softBlur) : bent);
    }
}
