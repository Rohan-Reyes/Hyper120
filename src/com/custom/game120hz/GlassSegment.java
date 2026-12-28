package com.custom.game120hz;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A row of choices with the nav bar's glass droplet on the picked one. It slides on a spring, stretches
 * with speed, lifts while held and can be dragged; the text under it is magnified. The choices stay
 * ordinary clickable views, so taps, TalkBack and keyboards work as before. Idle, it does nothing.
 */
final class GlassSegment extends LinearLayout {
    private interface Value { void set(float v); }

    private final Glass.Surface drop;
    private final float d;
    private final int slop;
    private int selected = -1;
    private float left, right = 1f, lift, stretch;   // edges in slots from the left
    private ValueAnimator leftAnim, rightAnim, liftAnim;
    private boolean dragging, flowing, lifted;
    private float downX, flowCentre;
    private int hover;
    private long flowAt;
    private final Runnable flow = this::flowStep;

    GlassSegment(Activity a) {
        super(a);
        d = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(a).getScaledTouchSlop();
        setBackground(UiHelper.MATERIAL ? UiHelper.pillBg(a, UiHelper.COL_SURFACE_2, 0, 24)
            : UiHelper.pillBg(a, UiHelper.alpha(0xFF000000, UiHelper.LIGHT ? 0.05f : 0.28f), UiHelper.COL_OUTLINE, 24));
        int p = Math.round(4 * d);
        setPadding(p, p, p, p);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        drop = Glass.pill(d, 40,   // more than half its height: round ends, lifted or not
            UiHelper.MATERIAL ? UiHelper.COL_PRIMARY : UiHelper.alpha(UiHelper.COL_PRIMARY, UiHelper.LIGHT ? 0.20f : 0.28f),
            UiHelper.alpha(UiHelper.COL_PRIMARY, 0.55f));
        drop.setCallback(this);
    }

    void add(TextView t) {
        t.setGravity(Gravity.CENTER);
        addView(t, new LayoutParams(0, Math.round(40 * d), 1f));
    }

    int selectedIndex() { return selected; }

    /** Moves the droplet; picking what is already picked changes nothing. */
    void setSelected(int index, boolean animate) {
        boolean first = selected < 0;
        if (index == selected) return;
        selected = index;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setSelected(i == index);   // announced by TalkBack
        if (!dragging) glide(animate && !first);
    }

    private boolean rtl() { return getLayoutDirection() == LAYOUT_DIRECTION_RTL; }

    private int visual(int i) { return rtl() ? getChildCount() - 1 - i : i; }

    private float slot() { return (getWidth() - 8 * d) / Math.max(1, getChildCount()); }

    private int indexAt(float x) {
        int p = (int) Math.floor((x - 4 * d) / slot());
        return visual(Math.max(0, Math.min(getChildCount() - 1, p)));
    }

    // ---------------------------------------------------------------- motion

    private void glide(boolean animate) {
        if (leftAnim != null) leftAnim.cancel();
        if (rightAnim != null) rightAnim.cancel();
        if (selected < 0) return;
        float to = visual(selected);
        // the leading edge goes first, the trailing one follows: the droplet stretches, then settles
        boolean toRight = to > left;
        leftAnim = run(left, to, animate, toRight ? 560 : 440, toRight ? Motion.SPRING_SOFT : Motion.SPRING_BOUNCY, v -> left = v);
        rightAnim = run(right, to + 1f, animate, toRight ? 440 : 560, toRight ? Motion.SPRING_BOUNCY : Motion.SPRING_SOFT, v -> right = v);
        if (leftAnim != null) startFlow();
    }

    private ValueAnimator run(float from, float to, boolean animate, long ms, TimeInterpolator curve, Value out) {
        if (!animate || !ValueAnimator.areAnimatorsEnabled() || getWidth() == 0 || !isAttachedToWindow() || from == to) {
            out.set(to);
            frame();
            return null;
        }
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(ms);
        a.setInterpolator(curve);
        a.addUpdateListener(an -> { out.set((Float) an.getAnimatedValue()); frame(); });
        a.start();
        return a;
    }

    private void setLift(boolean up) {
        if (lifted == up || UiHelper.MATERIAL) return;   // Material slides the shape, nothing swells
        lifted = up;
        if (liftAnim != null) liftAnim.cancel();
        liftAnim = run(lift, up ? 1f : 0f, true, up ? 240 : 440, up ? Motion.SPRING_SNAPPY : Motion.SPRING_BOUNCY, v -> lift = v);
    }

    private boolean travelling() {
        return leftAnim != null && leftAnim.isRunning() || rightAnim != null && rightAnim.isRunning();
    }

    private void startFlow() {
        if (flowing || UiHelper.MATERIAL || !ValueAnimator.areAnimatorsEnabled() || !isAttachedToWindow()) return;
        flowing = true;
        flowAt = SystemClock.uptimeMillis();
        flowCentre = (left + right) / 2f;
        postOnAnimation(flow);
    }

    private void flowStep() {
        if (!flowing) return;
        long now = SystemClock.uptimeMillis();
        float dt = Math.max(1L, now - flowAt) / 1000f, centre = (left + right) / 2f;
        float target = Math.min(1f, Math.abs(centre - flowCentre) * slot() / dt / (d * 1400f));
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

    /** Places and colours the texts for where the droplet is now. */
    private void frame() {
        float centre = (left + right) / 2f, up = Math.max(0f, lift);
        for (int i = 0; i < getChildCount(); i++) {
            TextView t = (TextView) getChildAt(i);
            float dn = visual(i) + 0.5f - centre, dist = Math.abs(dn), near = selected < 0 ? 0f : Math.max(0f, 1f - dist);
            float m = UiHelper.MATERIAL ? 1f : 1f + 0.10f * near + 0.18f * up * near * near * (3f - 2f * near);
            t.setScaleX(m);
            t.setScaleY(m);
            // refraction: what sits at the droplet's edge is pushed outwards
            t.setTranslationX(dist < 1f ? Math.signum(dn) * 16 * d * up * dist * (1f - dist) : 0f);
            t.setTextColor(Theme.mix(UiHelper.COL_MUTED, UiHelper.MATERIAL ? UiHelper.COL_ON_PRIMARY : UiHelper.COL_TEXT, near));
        }
        invalidate();
    }

    // ---------------------------------------------------------------- touch: taps belong to the choices, drags to the droplet

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN && isEnabled() && indexAt(e.getX()) == selected) setLift(true);
        boolean handled = super.dispatchTouchEvent(e);
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) setLift(false);
        return handled;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            dragging = false;
        } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && Math.abs(e.getX() - downX) > slop) {
            startDrag(e.getX());
            return true;
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop) startDrag(e.getX());
                if (dragging) drag(e.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return true;
                dragging = false;
                int to = indexAt(e.getX());
                // the choice's own click decides; a refused one (locked rate) lets the droplet spring back
                if (e.getActionMasked() == MotionEvent.ACTION_UP && to != selected) getChildAt(to).performClick();
                glide(true);
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private void startDrag(float x) {
        if (dragging || selected < 0) return;
        dragging = true;
        hover = selected;
        if (leftAnim != null) leftAnim.cancel();
        if (rightAnim != null) rightAnim.cancel();
        getParent().requestDisallowInterceptTouchEvent(true);
        setLift(true);
        drag(x);
        flowCentre = (left + right) / 2f;   // the jump to the finger is not speed
    }

    private void drag(float x) {
        float u = Math.max(0.42f, Math.min(getChildCount() - 0.42f, (x - 4 * d) / slot()));
        left = u - 0.5f;
        right = u + 0.5f;
        int t = indexAt(x);
        if (t != hover) {
            hover = t;
            Motion.tick(this);
        }
        startFlow();
        frame();
    }

    // ---------------------------------------------------------------- drawing

    @Override protected boolean verifyDrawable(Drawable who) { return who == drop || super.verifyDrawable(who); }

    @Override protected void onDraw(Canvas c) {
        if (selected < 0 || getWidth() == 0) return;
        float s = slot(), cx = 4 * d + (left + right) / 2f * s;
        float half = (right - left) * s / 2f + lift * 4 * d + stretch * 6 * d;
        float inset = 4 * d - lift * 6 * d + stretch * 3 * d;
        drop.setBounds(Math.round(cx - half), Math.round(inset), Math.round(cx + half), Math.round(getHeight() - inset));
        drop.draw(c);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!dragging && !travelling() && selected >= 0) {   // also covers a layout direction change
            left = visual(selected);
            right = left + 1f;
        }
        frame();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).setClipChildren(false);   // the lifted droplet bulges out
    }

    @Override protected void onDetachedFromWindow() {
        if (liftAnim != null) liftAnim.cancel();
        removeCallbacks(flow);
        flowing = dragging = lifted = false;
        lift = stretch = 0f;
        glide(false);
        super.onDetachedFromWindow();
    }
}
