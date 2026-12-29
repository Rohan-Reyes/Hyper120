package com.custom.game120hz;

import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** #1038: a scroll that starts on a button must move the page, on every control of every tab. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w360dp-h640dp-xhdpi")
public class ScrollStartTest {
    /** Finger paths in eighths of the touch slop (8 dp on a real phone, 16 here): straight up, then a thumb's arc to either side. */
    private static final float[][][] PATHS = {
        {{0, -6}, {0, -14}, {0, -40}, {1, -90}, {1, -140}},
        {{5, -3}, {10, -7}, {15, -20}, {22, -60}, {28, -140}},
        {{-5, -3}, {-10, -7}, {-15, -20}, {-22, -60}, {-28, -140}},
    };

    private static final float[][] SIDEWAYS = {{6, -3}, {12, -7}, {30, -14}, {50, -20}, {70, -30}};

    @Test public void everyControlLetsThePageScroll() {
        FpsApplier.setOnboarded(RuntimeEnvironment.getApplication());
        org.robolectric.android.controller.ActivityController<HomeActivity> c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        HomeActivity h = c.get();
        idle(1500);
        View root = h.getWindow().getDecorView();
        float d = h.getResources().getDisplayMetrics().density;
        float unit = android.view.ViewConfiguration.get(h).getScaledTouchSlop() / 8f;
        List<String> stuck = new ArrayList<>();
        int tried = 0, sideways = 0;
        int[] tools = {R.string.tools_hidden_short, R.string.debloat_title, R.string.tools_adb_short, R.string.flags_title,
            R.string.tools_sec_check, R.string.overlay_title_short};
        for (int tab = 0; tab < 4 + tools.length; tab++) {
            h.showTab(Math.min(tab, 3));
            if (tab >= 4) { h.showTab(HomeActivity.TAB_FEATURES); idle(800); ScreensTest.tap(h, tools[tab - 4]); }
            idle(1500);
            int depth = h.subpageHost().isEmpty() ? 0 : 1;
            ScrollView page = page(root);
            if (page == null) continue;
            int max = page.getChildAt(0).getHeight() + page.getPaddingTop() + page.getPaddingBottom() - page.getHeight();
            if (max < 60 * d) continue;
            for (int top = 0; top < max - 60 * d; top += Math.round(250 * d)) {
                page.scrollTo(0, top);
                idle(300);
                List<View> all = new ArrayList<>();
                controls(page, all);
                for (View v : all) {
                    page.scrollTo(0, top);
                    int[] at = new int[2];
                    v.getLocationInWindow(at);
                    float x = at[0] + v.getWidth() / 2f, y = at[1] + v.getHeight() / 2f;
                    if (y < 60 * d || y > 520 * d || x < 0 || x > root.getWidth()) continue;   // under a bar
                    if (v instanceof GlassSegment || v instanceof GlassSlider) {   // a sideways drag, wobble included, stays with the control
                        page.scrollTo(0, top);
                        sideways++;
                        int off = drag(root, page, x, y, SIDEWAYS, unit, 0);
                        if (off != 0) stuck.add("page moved " + off + " from " + top + "/" + max + " under a sideways drag: " + name(v));
                    }
                    for (int p = 0; p < PATHS.length; p++) for (int hold = 0; hold <= 700; hold += 700) {
                        page.scrollTo(0, top);
                        int moved = drag(root, page, x, y, PATHS[p], unit, hold);
                        tried++;
                        if (moved < 20 * unit) stuck.add("tab " + tab + " path " + p + " hold " + hold + ": " + name(v));
                        if (depth == 0 && !h.subpageHost().isEmpty()) { stuck.add("opened by a scroll: " + name(v)); h.subpageHost().clear(); idle(800); }
                    }
                }
            }
        }
        c.pause().stop().destroy();
        System.out.println("scroll starts tried: " + tried + ", stuck: " + stuck.size());
        for (String s : stuck) System.out.println("  " + s);
        assertTrue("no slider seen", sideways > 1);
        assertTrue("too few controls found: " + tried, tried > 100);
        assertTrue(stuck.toString(), stuck.isEmpty());
    }

    /** A page whose only extra height is the room kept for the floating bar: a drag on a button moves it from the very top too. */
    @Test public void shortPageScrollsFromAButtonAtTheTop() {
        android.app.Activity a = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        PageScroll page = new PageScroll(a);
        page.setClipToPadding(false);
        page.setPadding(0, 40, 0, 300);
        TextView button = new TextView(a);
        button.setOnClickListener(v -> {});
        button.setHeight(700);   // a ScrollView ignores the height in the layout params
        page.addView(button);
        page.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY));
        page.layout(0, 0, 600, 800);
        assertTrue("setup", button.getHeight() == 700);   // content 40 + 700 + 300 = 1040, so it can move 240
        float unit = android.view.ViewConfiguration.get(a).getScaledTouchSlop() / 8f;
        assertTrue("stuck at the top", drag(page, page, 300, 500, PATHS[0], unit, 0) > 0);
        page.scrollTo(0, 240);
        assertTrue("nothing left to scroll at the end", !page.canScrollVertically(1));
        button.setHeight(400);
        page.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY));
        page.layout(0, 0, 600, 800);
        page.scrollTo(0, 0);
        assertTrue("a page that fits doesn't claim to scroll", !page.canScrollVertically(1));
    }

    private static int drag(View root, ScrollView page, float x, float y, float[][] path, float d, int hold) {
        int from = page.getScrollY();
        long down = SystemClock.uptimeMillis();
        send(root, down, MotionEvent.ACTION_DOWN, x, y);
        idle(hold + 16);
        for (float[] p : path) { send(root, down, MotionEvent.ACTION_MOVE, x + p[0] * d, y + p[1] * d); idle(16); }
        int moved = page.getScrollY() - from;
        send(root, down, MotionEvent.ACTION_CANCEL, x, y);
        idle(500);
        return moved;
    }

    private static void send(View root, long down, int action, float x, float y) {
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        root.dispatchTouchEvent(e);
        e.recycle();
    }

    private static void idle(int ms) { ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS); }

    private static ScrollView page(View v) {
        if (v instanceof ScrollView && v.isShown()) return (ScrollView) v;
        if (v instanceof ViewGroup) for (int i = ((ViewGroup) v).getChildCount() - 1; i >= 0; i--) {   // the top one
            ScrollView s = page(((ViewGroup) v).getChildAt(i));
            if (s != null) return s;
        }
        return null;
    }

    private static void controls(View v, List<View> out) {
        if (!v.isShown() || v.getWidth() == 0) return;
        if (!(v instanceof ScrollView) && (v.isClickable() || v instanceof GlassSegment || v instanceof GlassSlider)) out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) controls(((ViewGroup) v).getChildAt(i), out);
    }

    private static String name(View v) {
        CharSequence t = v instanceof TextView ? ((TextView) v).getText() : v.getContentDescription();
        return v.getClass().getSimpleName() + " " + t;
    }
}
