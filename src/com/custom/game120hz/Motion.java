package com.custom.game120hz;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.TextView;
import java.util.Locale;

/**
 * Motion system: spring curves, press feedback, counters and screen transitions. Everything runs
 * on the RenderThread-friendly ViewPropertyAnimator / ValueAnimator so it stays at the panel's
 * full rate (120/144 Hz) without allocations per frame.
 */
final class Motion {
    /** Material "emphasized decelerate"-like curve for entrances. */
    static final TimeInterpolator EASE_OUT = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    static final TimeInterpolator EASE_IN_OUT = new PathInterpolator(0.4f, 0f, 0.2f, 1f);

    private Motion() {}

    /**
     * Critically damped / under-damped spring as an interpolator (unit step response).
     * damping < 1 overshoots a little, which gives the tab pill its "liquid" settle.
     */
    static final class Spring implements TimeInterpolator {
        private final float z, w, wd;

        /** @param damping 0..1 (1 = no overshoot). The spring settles (within 1%) by the end of the animation. */
        Spring(float damping) {
            z = Math.min(0.999f, damping);
            w = 4.6f / z;
            wd = (float) (w * Math.sqrt(1 - z * z));
        }

        @Override public float getInterpolation(float t) {
            if (t >= 1f) return 1f;
            double env = Math.exp(-z * w * t);
            return (float) (1 - env * (Math.cos(wd * t) + (z * w / wd) * Math.sin(wd * t)));
        }
    }

    static final Spring SPRING_SOFT = new Spring(0.74f);
    static final Spring SPRING_SNAPPY = new Spring(0.86f);
    static final Spring SPRING_BOUNCY = new Spring(0.55f);

    /** Scales a view down while pressed and springs it back on release. Click handling is untouched. */
    @SuppressLint("ClickableViewAccessibility")
    static void pressable(View v) {
        pressable(v, 0.96f);
    }

    @SuppressLint("ClickableViewAccessibility")
    static void pressable(View v, float scale) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(scale).scaleY(scale).setDuration(110).setInterpolator(EASE_OUT).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(SPRING_BOUNCY).start();
                    break;
            }
            return false;
        });
    }

    static void tick(View v) { v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); }

    /** Animated integer counter; keeps prefix/suffix. Cancels a running count on the same view. */
    static void countTo(TextView tv, int from, int to, String suffix, long ms) {
        Object old = tv.getTag(R.id.motion_counter);
        if (old instanceof ValueAnimator) ((ValueAnimator) old).cancel();
        if (from == to) { tv.setText(to + suffix); return; }
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(ms);
        a.setInterpolator(EASE_OUT);
        a.addUpdateListener(an -> tv.setText(an.getAnimatedValue() + suffix));
        tv.setTag(R.id.motion_counter, a);
        a.start();
    }

    /** Animated decimal counter ("36.4°C"). */
    static void countTo(TextView tv, float from, float to, String fmt, long ms) {
        Object old = tv.getTag(R.id.motion_counter);
        if (old instanceof ValueAnimator) ((ValueAnimator) old).cancel();
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(ms);
        a.setInterpolator(EASE_OUT);
        a.addUpdateListener(an -> tv.setText(String.format(Locale.US, fmt, (Float) an.getAnimatedValue())));
        tv.setTag(R.id.motion_counter, a);
        a.start();
    }

    /** Fades + lifts a view in (used for page entrances and expanding cards). */
    static void enter(View v, long delay) {
        v.setAlpha(0f);
        v.setTranslationY(v.getResources().getDisplayMetrics().density * 14);
        v.animate().alpha(1f).translationY(0).setStartDelay(delay).setDuration(420).setInterpolator(EASE_OUT).start();
    }

    /** Staggered entrance for the direct children of a page. */
    static void stagger(android.view.ViewGroup g, int max) {
        int n = Math.min(g.getChildCount(), max);
        for (int i = 0; i < n; i++) enter(g.getChildAt(i), 28L * i);
    }

    /** Smooth expand/collapse of a section (height animates, content fades). */
    static void expand(View v, boolean show) {
        v.animate().cancel();
        if (show) {
            v.setVisibility(View.VISIBLE);
            v.setAlpha(0f);
            v.setTranslationY(-v.getResources().getDisplayMetrics().density * 6);
            v.animate().alpha(1f).translationY(0).setDuration(260).setInterpolator(EASE_OUT).start();
        } else {
            v.animate().alpha(0f).setDuration(140).withEndAction(() -> {
                v.setVisibility(View.GONE);
                v.setAlpha(1f);
            }).start();
        }
    }
}
