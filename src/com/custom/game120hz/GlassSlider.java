package com.custom.game120hz;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Lite, Simple, Max: how much liquid glass the app draws. The droplet can be dragged or tapped into place. */
final class GlassSlider extends View {
    private static final int[] NAMES = {R.string.glass_lite, R.string.glass_simple, R.string.glass_max};

    private final Activity a;
    private final String[] names = new String[NAMES.length];
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Glass.Surface drop;
    private final int slop;
    private final float d;
    private float at, downX, downAt;
    private boolean dragging;
    private ValueAnimator settle;

    /** A titled card with the slider, for a settings page. */
    static View card(Activity a) {
        if (UiHelper.MATERIAL) return new View(a);   // no glass, nothing to set
        LinearLayout c = UiHelper.card(a);
        c.setPadding(UiHelper.dp(a, 16), UiHelper.dp(a, 14), UiHelper.dp(a, 16), UiHelper.dp(a, 16));
        TextView t = UiHelper.text(a, a.getString(R.string.glass_level), 15, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        c.addView(t);
        TextView s = UiHelper.text(a, a.getString(R.string.glass_level_sub), 12, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        s.setPadding(0, UiHelper.dp(a, 4), 0, UiHelper.dp(a, 12));
        c.addView(s);
        c.addView(new GlassSlider(a), new LinearLayout.LayoutParams(-1, UiHelper.dp(a, 50)));
        return c;
    }

    GlassSlider(Activity a) {
        super(a);
        this.a = a;
        d = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(a).getScaledTouchSlop();
        for (int i = 0; i < names.length; i++) names[i] = a.getString(NAMES[i]);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity);
        text.setTypeface(UiHelper.TF_MEDIUM);
        setBackground(UiHelper.pillBg(a, UiHelper.alpha(0xFF000000, UiHelper.LIGHT ? 0.05f : 0.28f), UiHelper.COL_OUTLINE, 25));
        drop = Glass.pill(d, 21, UiHelper.alpha(UiHelper.COL_PRIMARY, UiHelper.LIGHT ? 0.20f : 0.30f), UiHelper.alpha(UiHelper.COL_PRIMARY, 0.55f));
        drop.setCallback(this);
        at = Glass.quality;
        setFocusable(true);
        setClickable(true);
        setContentDescription(a.getString(R.string.glass_level));
        describe();
    }

    private void describe() {
        if (Build.VERSION.SDK_INT >= 30) setStateDescription(names[Glass.quality]);
        else setContentDescription(getResources().getString(R.string.glass_level) + ", " + names[Glass.quality]);
    }

    private float slot() { return (getWidth() - 8 * d) / names.length; }

    private boolean rtl() { return getLayoutDirection() == LAYOUT_DIRECTION_RTL; }

    /** Left edge of the droplet when it sits on level {@code v}. */
    private float left(float v) { return 4 * d + slot() * (rtl() ? names.length - 1 - v : v); }

    private float levelAt(float x) {
        float v = (x - 4 * d) / slot() - 0.5f;
        return Math.max(0, Math.min(names.length - 1, rtl() ? names.length - 1 - v : v));
    }

    @Override protected boolean verifyDrawable(android.graphics.drawable.Drawable who) { return who == drop || super.verifyDrawable(who); }

    @Override protected void onDraw(Canvas c) {
        float s = slot(), h = getHeight(), l = left(at);
        drop.setBounds(Math.round(l), Math.round(4 * d), Math.round(l + s), Math.round(h - 4 * d));
        drop.draw(c);
        float base = h / 2f - (text.ascent() + text.descent()) / 2f;
        for (int i = 0; i < names.length; i++) {
            float near = Math.max(0f, 1f - Math.abs(at - i));
            text.setColor(Theme.mix(UiHelper.COL_MUTED, UiHelper.COL_TEXT, near));
            c.drawText(names[i], left(i) + s / 2f, base, text);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downAt = at;
                dragging = false;
                setPressed(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop) {
                    dragging = true;
                    if (settle != null) settle.cancel();
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    float moved = (e.getX() - downX) / slot();
                    at = Math.max(0, Math.min(names.length - 1, downAt + (rtl() ? -moved : moved)));
                    pick(Math.round(at));
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                setPressed(false);
                if (!dragging) {
                    pick(Math.round(levelAt(e.getX())));
                    performClick();
                }
                glide();
                return true;
            case MotionEvent.ACTION_CANCEL:
                setPressed(false);
                glide();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override public boolean performClick() { return super.performClick(); }

    private void pick(int level) {
        if (level == Glass.quality) return;
        Glass.choose(a, level);
        Motion.tick(this);
        describe();
    }

    private void glide() {
        if (settle != null) settle.cancel();
        settle = ValueAnimator.ofFloat(at, Glass.quality);
        settle.setDuration(420);
        settle.setInterpolator(Motion.SPRING_SOFT);
        settle.addUpdateListener(v -> { at = (Float) v.getAnimatedValue(); invalidate(); });
        settle.start();
    }

    // ---------------------------------------------------------------- TalkBack and keyboards: a normal slider

    @Override public CharSequence getAccessibilityClassName() { return SeekBar.class.getName(); }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
        super.onInitializeAccessibilityNodeInfo(n);
        n.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, names.length - 1, Glass.quality));
        if (Glass.quality < names.length - 1) n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        if (Glass.quality > 0) n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return step(1);
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return step(-1);
        return super.performAccessibilityAction(action, args);
    }

    @Override public boolean onKeyDown(int key, android.view.KeyEvent e) {
        int by = key == android.view.KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : key == android.view.KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
        return by != 0 && step(rtl() ? -by : by) || super.onKeyDown(key, e);
    }

    private boolean step(int by) {
        int to = Glass.quality + by;
        if (to < 0 || to >= names.length) return false;
        pick(to);
        glide();
        return true;
    }
}
