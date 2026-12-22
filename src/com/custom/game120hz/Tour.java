package com.custom.game120hz;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The guided first look at Home: dims the screen, leaves one real control bright and says what it does.
 * Shown once after the setup guide on a new install, and again whenever the guide is replayed.
 */
final class Tour {
    private static final String K_PENDING = "tour_pending";
    private static Tour open;

    /** One stop: the control to light up (at most {@code maxDp} of it) and its two texts. */
    static final class Stop {
        final View target;
        final int title, body, maxDp;
        Stop(View target, int title, int body, int maxDp) {
            this.target = target; this.title = title; this.body = body; this.maxDp = maxDp;
        }
    }

    private final HomeActivity h;
    private final ScrollView scroll;
    private final Stop[] stops;
    private final Stage stage;
    private final LinearLayout bubble;
    private Object back;
    private int at = -1;

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("hyper120_tips", Context.MODE_PRIVATE); }

    /** Asks for the tour the next time Home is in front. */
    static void request(Context c) { sp(c).edit().putBoolean(K_PENDING, true).apply(); }
    static boolean pending(Context c) { return sp(c).getBoolean(K_PENDING, false); }
    static boolean showing() { return open != null; }

    static void show(HomeActivity h, ScrollView scroll, Stop... stops) {
        if (open != null && open.h == h) return;
        open = new Tour(h, scroll, stops);
        open.go(0);
    }

    /** Back closes the tour; true when there was one. */
    static boolean back() {
        if (open == null) return false;
        open.close();
        return true;
    }

    /** The activity is going away: a tour cut short comes back with the next one. */
    static void drop(HomeActivity h) { if (open != null && open.h == h) open = null; }

    private Tour(HomeActivity h, ScrollView scroll, Stop[] stops) {
        this.h = h;
        this.scroll = scroll;
        this.stops = stops;
        stage = new Stage(h);
        bubble = UiHelper.card(h);
        bubble.setBackground(UiHelper.pillBg(h, UiHelper.COL_SURFACE, UiHelper.COL_OUTLINE, 22));
        bubble.setPadding(h.dp(18), h.dp(16), h.dp(12), h.dp(10));
        bubble.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
        lp.leftMargin = lp.rightMargin = h.dp(20);
        stage.addView(bubble, lp);
        ViewGroup root = h.findViewById(android.R.id.content);
        for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        stage.setAlpha(0f);
        stage.animate().alpha(1f).setDuration(220).start();
        if (Build.VERSION.SDK_INT >= 33) {
            android.window.OnBackInvokedCallback cb = this::close;
            h.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, cb);
            back = cb;
        }
    }

    private void go(int i) {
        if (i >= stops.length) { close(); return; }
        at = i;
        Stop s = stops[i];
        bubble.removeAllViews();
        bubble.addView(UiHelper.text(h, h.getString(s.title), 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView b = UiHelper.text(h, h.getString(s.body), 14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        b.setLineSpacing(h.dp(3), 1f);
        b.setPadding(0, h.dp(6), h.dp(6), 0);
        bubble.addView(b);
        LinearLayout row = new LinearLayout(h);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, h.dp(10), 0, 0);
        TextView n = UiHelper.text(h, (i + 1) + " / " + stops.length, 12, UiHelper.COL_DIM, UiHelper.TF_MEDIUM);
        row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        boolean last = i == stops.length - 1;
        if (!last) row.addView(Tabs.smallButton(h, h.getString(R.string.ob_skip), UiHelper.COL_MUTED, false, v -> close()));
        row.addView(Tabs.smallButton(h, h.getString(last ? R.string.ob3_done : R.string.ob_next), UiHelper.COL_PRIMARY, true, v -> go(at + 1)));
        bubble.addView(row);
        reveal(s);
    }

    /** Brings the control into view, then moves the light to it. */
    private void reveal(Stop s) {
        if (inside(s.target, scroll)) {
            int[] t = new int[2], p = new int[2];
            s.target.getLocationInWindow(t);
            scroll.getLocationInWindow(p);
            int top = t[1] - p[1], shown = Math.min(s.target.getHeight(), h.dp(s.maxDp));
            if (top < h.dp(90) || top + shown > scroll.getHeight() * 0.55f) scroll.scrollBy(0, top - h.dp(130));
        }
        stage.post(() -> { if (open == this) stage.aim(s); });
    }

    private static boolean inside(View v, View parent) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == parent) return true;
        return false;
    }

    private void close() {
        if (open != this) return;
        open = null;
        sp(h).edit().remove(K_PENDING).apply();
        if (Build.VERSION.SDK_INT >= 33) h.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) back);
        ViewGroup root = h.findViewById(android.R.id.content);
        for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        stage.animate().alpha(0f).setDuration(180).withEndAction(() -> root.removeView(stage)).start();
        scroll.smoothScrollTo(0, 0);
    }

    /** The dimmed layer with its hole. It takes every touch, so nothing behind it is pressed by accident. */
    private final class Stage extends FrameLayout {
        private final Path dim = new Path();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF hole = new RectF(), from = new RectF(), to = new RectF();
        private ValueAnimator move;

        Stage(Context c) {
            super(c);
            setWillNotDraw(false);
            fill.setColor(0xD1060910);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(h.dp(2));
            ring.setColor(UiHelper.COL_PRIMARY);
        }

        void aim(Stop s) {
            int[] t = new int[2], me = new int[2];
            s.target.getLocationInWindow(t);
            getLocationInWindow(me);
            int pad = h.dp(6);
            float x = t[0] - me[0], y = t[1] - me[1];
            from.set(hole.isEmpty() ? new RectF(x, y, x, y) : hole);
            to.set(Math.max(h.dp(4), x - pad), y - pad, Math.min(getWidth() - h.dp(4), x + s.target.getWidth() + pad),
                y + Math.min(s.target.getHeight(), h.dp(s.maxDp)) + pad);
            bubble.measure(MeasureSpec.makeMeasureSpec(getWidth() - h.dp(40), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            boolean below = to.bottom + bubble.getMeasuredHeight() + h.dp(40) < getHeight();
            bubble.setTranslationY(below ? to.bottom + h.dp(14) : Math.max(h.dp(40), to.top - h.dp(14) - bubble.getMeasuredHeight()));
            if (move != null) move.cancel();
            move = ValueAnimator.ofFloat(0f, 1f);
            move.setDuration(260);
            move.setInterpolator(new android.view.animation.DecelerateInterpolator());
            move.addUpdateListener(a -> {
                float k = (float) a.getAnimatedValue();
                hole.set(from.left + (to.left - from.left) * k, from.top + (to.top - from.top) * k,
                    from.right + (to.right - from.right) * k, from.bottom + (to.bottom - from.bottom) * k);
                invalidate();
            });
            move.start();
        }

        @Override protected void onSizeChanged(int w, int hh, int ow, int oh) {
            super.onSizeChanged(w, hh, ow, oh);
            if (at >= 0 && ow > 0) post(() -> { if (open == Tour.this) aim(stops[at]); });
        }

        @Override protected void onDraw(Canvas c) {
            float r = Math.min(h.dp(24), hole.height() / 2);
            dim.reset();
            dim.setFillType(Path.FillType.EVEN_ODD);
            dim.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
            dim.addRoundRect(hole, r, r, Path.Direction.CW);
            c.drawPath(dim, fill);
            c.drawRoundRect(hole, r, r, ring);
        }

        @android.annotation.SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) { return true; }

        @Override protected boolean fitSystemWindows(Rect insets) { return false; }
    }
}
