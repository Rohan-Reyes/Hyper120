package com.custom.game120hz;

import static org.junit.Assert.*;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.RuntimeShader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

/** The glass bar's gestures and compacting, and pages that grow out of tiles. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class GlassTest {
    private ActivityController<HomeActivity> c;
    private HomeActivity h;
    private GlassNavBar bar;
    private float d;

    @Before public void open() {
        animations(1f);
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
        FpsApplier.setOnboarded(RuntimeEnvironment.getApplication());
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        h = c.get();
        d = h.getResources().getDisplayMetrics().density;
        settle();
        bar = findBar(h.getWindow().getDecorView());
    }

    @After public void close() {
        c.pause().stop().destroy();
        animations(1f);
    }

    private static void animations(float scale) {
        ReflectionHelpers.callStaticMethod(ValueAnimator.class, "setDurationScale",
            ReflectionHelpers.ClassParameter.from(float.class, scale));
    }

    private static void settle() { idle(1500); }

    /** Steps the clock a frame at a time, as animations only advance on frames. */
    private static void idle(int ms) {
        for (int t = 0; t < ms; t += 16) ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
    }

    private static GlassNavBar findBar(View v) {
        if (v instanceof GlassNavBar) return (GlassNavBar) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            GlassNavBar b = findBar(((ViewGroup) v).getChildAt(i));
            if (b != null) return b;
        }
        return null;
    }

    private View tab(int i) { return ((LinearLayout) bar.getChildAt(0)).getChildAt(i); }

    private float drawnCentre(int i) {
        View t = tab(i);
        return t.getLeft() + t.getWidth() / 2f + t.getTranslationX();
    }

    private static boolean touch(View v, int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, x, y, 0);
        boolean handled = v.dispatchTouchEvent(e);
        e.recycle();
        return handled;
    }

    @Test public void compactsAndExpandsWithHysteresis() {
        for (int i = 0; i < 40; i++) bar.onScroll(i % 2 == 0 ? 3 : -3);
        assertFalse(bar.isCompact());
        bar.onScroll((int) (30 * d));
        assertFalse(bar.isCompact());
        bar.onScroll((int) (30 * d));
        assertTrue(bar.isCompact());
        settle();
        assertEquals(1f, bar.compactAmount(), 0.001f);
        bar.onScroll((int) (-10 * d));   // a small bounce back doesn't undo it
        assertTrue(bar.isCompact());

        View t = tab(1);
        assertTrue(t.getWidth() * t.getScaleX() >= 48 * d);
        assertTrue(t.getHeight() >= 48 * d);
        assertFalse("the freed strip belongs to the page", touch(bar, MotionEvent.ACTION_DOWN, drawnCentre(1), 2 * d));

        bar.onScroll((int) (-30 * d));
        assertFalse(bar.isCompact());
        settle();
        assertEquals(0f, bar.compactAmount(), 0.001f);
        assertEquals(1f, tab(1).getScaleX(), 0.001f);
        assertEquals(0f, tab(1).getTranslationX(), 0.5f);

        bar.onScroll((int) (80 * d));
        bar.expand();
        assertFalse(bar.isCompact());
    }

    @Test public void compactTapsLandOnTheDrawnTab() {
        bar.onScroll((int) (80 * d));
        settle();
        float x = drawnCentre(2), y = bar.getHeight() - 20 * d;
        assertTrue(touch(bar, MotionEvent.ACTION_DOWN, x, y));
        touch(bar, MotionEvent.ACTION_UP, x, y);
        settle();
        assertEquals(2, bar.selectedIndex());
        assertFalse(bar.isCompact());
    }

    @Test public void draggingSelectsTheTabUnderTheFinger() {
        float y = bar.getHeight() / 2f;
        int last = ((ViewGroup) bar.getChildAt(0)).getChildCount() - 1;
        for (int target : new int[]{2, last, 0, 1}) {
            float from = drawnCentre(bar.selectedIndex()), to = drawnCentre(target);
            touch(bar, MotionEvent.ACTION_DOWN, from, y);
            for (int i = 1; i <= 6; i++) {
                touch(bar, MotionEvent.ACTION_MOVE, from + (to - from) * i / 6f, y);
                ShadowLooper.idleMainLooper(8, TimeUnit.MILLISECONDS);
            }
            touch(bar, MotionEvent.ACTION_UP, to, y);
            settle();
            assertEquals(target, bar.selectedIndex());
            assertTrue(tab(target).isSelected());
        }
    }

    @Test public void animationsOffJumpsToTheEnd() {
        animations(0f);
        bar.onScroll((int) (80 * d));
        assertEquals(1f, bar.compactAmount(), 0f);
        bar.expand();
        assertEquals(0f, bar.compactAmount(), 0f);

        View tile = toolTile();
        tap(tile);
        View page = topPage();
        assertEquals(0f, page.getTranslationX(), 0f);
        assertEquals(1f, page.getScaleX(), 0f);
        assertFalse(page.getClipToOutline());
        assertEquals(0f, tile.getRotationX(), 0f);
    }

    @Test public void pageGrowsOutOfItsTileAndBackRestoresTheOneBelow() {
        View tile = toolTile();
        View base = pageOf(tile);
        tap(tile);
        View page = topPage();
        assertTrue("grows from the tile", page.getClipToOutline());
        assertTrue(page.getScaleX() < 1f);
        settle();
        assertFalse(page.getClipToOutline());
        assertEquals(1f, page.getScaleX(), 0f);
        assertEquals(View.INVISIBLE, base.getVisibility());

        assertTrue(h.subpageHost().back());
        assertTrue(h.subpageHost().back());   // a second press in the same frame is harmless
        idle(120);
        assertTrue("shrinks back into the tile", page.getClipToOutline() && page.getScaleX() < 1f);
        settle();
        assertTrue(h.subpageHost().isEmpty());
        assertNull(page.getParent());
        assertEquals(View.VISIBLE, base.getVisibility());
        assertEquals(1f, base.getAlpha(), 0f);
        assertEquals(0f, base.getTranslationX(), 0f);
    }

    @Test public void heldDropletLiftsAndEverythingComesToRest() {
        float x = drawnCentre(bar.selectedIndex()), y = bar.getHeight() / 2f;
        View icon = ((ViewGroup) tab(bar.selectedIndex())).getChildAt(0);
        float rest = icon.getScaleY();
        touch(bar, MotionEvent.ACTION_DOWN, x, y);
        idle(400);
        assertTrue(icon.getScaleY() > rest + 0.1f);
        touch(bar, MotionEvent.ACTION_UP, x, y);
        settle();
        assertEquals(rest, icon.getScaleY(), 0.001f);
        h.showTab(HomeActivity.TAB_FEATURES);
        h.showTab(HomeActivity.TAB_HOME);   // rapid taps: the pill still ends where it should
        bar.setSelected(2, true);
        bar.setSelected(0, true);
        settle();
        assertEquals(rest, icon.getScaleY(), 0.001f);
    }

    @Test public void rightToLeftKeepsTheDropletOnTheSelectedTab() {
        h.getApplicationInfo().flags |= android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL;   // not opted in today
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ((View) bar.getChildAt(0)).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.requestLayout();
        settle();
        float y = bar.getHeight() / 2f, x = drawnCentre(1);
        float from = drawnCentre(bar.selectedIndex());
        assertTrue(from > x);
        touch(bar, MotionEvent.ACTION_DOWN, from, y);
        touch(bar, MotionEvent.ACTION_MOVE, x, y);
        touch(bar, MotionEvent.ACTION_UP, x, y);
        settle();
        assertEquals(1, bar.selectedIndex());
    }

    /** The shared shader has to compile and accept exactly the uniforms the bar and tiles set. */
    @Test public void lensShaderCompiles() {
        RuntimeShader s = shader(Glass.BAR_AGSL);
        s.setFloatUniform("bar", 0f, 0f, 4f, 4f);
        s.setFloatUniform("pill", 1f, 1f, 3f, 3f);
        s.setFloatUniform("lift", 1f);
        s.setFloatUniform("veilColor", 0f, 0f, 0f);
        s.setFloatUniform("veil", 0.5f, 0.9f);
        s.setFloatUniform("taps", 1f);
        RuntimeShader tile = shader(Glass.LENS_AGSL);
        tile.setFloatUniform("win", 0f, 0f);
        Glass.uniforms(tile, 0, 0, 4, 4, 2, 1, 3, 1, 0x40101010, 0x20FFFFFF);
    }

    private static RuntimeShader shader(String agsl) {
        RuntimeShader s = new RuntimeShader(agsl);
        s.setInputShader("content", new android.graphics.BitmapShader(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888),
            android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
        s.setFloatUniform("light", 0f, -1f);
        s.setFloatUniform("px", 3f);
        s.setFloatUniform("bright", 1f);
        return s;
    }

    @Test public void slowPhonesGetSimplerGlass() {
        assertEquals(Glass.BASIC, Glass.startQuality(8_000_000_000L, true));
        assertEquals(Glass.LITE, Glass.startQuality(3_700_000_000L, false));
        assertEquals(Glass.FULL, Glass.startQuality(7_600_000_000L, false));
        assertEquals("a few late frames are fine", Glass.FULL, Glass.Watch.next(Glass.FULL, 20, 90));
        assertEquals(Glass.LITE, Glass.Watch.next(Glass.FULL, 40, 90));
        assertEquals(Glass.BASIC, Glass.Watch.next(Glass.LITE, 40, 90));
        assertEquals(Glass.BASIC, Glass.Watch.next(Glass.BASIC, 90, 90));
        assertTrue(Glass.Watch.limitNanos(120) > 1e9 / 120 && Glass.Watch.limitNanos(60) > 1e9 / 60);
        int was = Glass.quality;
        Glass.quality = Glass.BASIC;
        assertFalse(Glass.lensSupported());
        Glass.quality = was;
    }

    @Test public void sliderSetsTheGlassAndItSticks() {
        int was = Glass.quality;
        GlassSlider s = new GlassSlider(h);
        ((ViewGroup) h.getWindow().getDecorView()).addView(s, new ViewGroup.LayoutParams((int) (300 * d), (int) (50 * d)));
        settle();
        float y = s.getHeight() / 2f, w = s.getWidth();
        touch(s, MotionEvent.ACTION_DOWN, w * 0.1f, y);
        touch(s, MotionEvent.ACTION_UP, w * 0.1f, y);
        assertEquals(Glass.BASIC, Glass.quality);
        assertFalse(Glass.lensSupported());
        settle();
        touch(s, MotionEvent.ACTION_DOWN, w * 0.1f, y);
        touch(s, MotionEvent.ACTION_MOVE, w * 0.45f, y);
        assertEquals("changes while dragging", Glass.LITE, Glass.quality);
        touch(s, MotionEvent.ACTION_MOVE, w * 0.95f, y);
        touch(s, MotionEvent.ACTION_UP, w * 0.95f, y);
        assertEquals(Glass.FULL, Glass.quality);
        assertTrue(s.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null));
        assertEquals(Glass.LITE, Glass.quality);
        Glass.quality = Glass.FULL;
        Glass.init(h);
        assertEquals("kept for the next start", Glass.LITE, Glass.quality);
        h.getSharedPreferences("hyper120_glass", 0).edit().clear().commit();
        Glass.init(h);
        Glass.quality = was;
    }

    @Test public void backdropCopyIsKeptUntilItChanges() {
        View root = h.getWindow().getDecorView();
        Object one = Glass.Still.shader(root);
        assertSame(one, Glass.Still.shader(root));
        Glass.redrawBackdrops();
        assertNotSame(one, Glass.Still.shader(root));
    }

    @Test(expected = IllegalArgumentException.class)
    public void brokenShaderIsRejected() {   // shows the test above really compiles
        new RuntimeShader("half4 main(float2 p) { return nothing; }");
    }

    private View toolTile() {
        h.showTab(HomeActivity.TAB_FEATURES);
        settle();
        View v = ScreensTest.find(h.getWindow().getDecorView(), h.getString(R.string.tools_hidden_short));
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        return v;
    }

    private void tap(View v) {
        touch(v, MotionEvent.ACTION_DOWN, v.getWidth() * 0.8f, v.getHeight() * 0.2f);
        touch(v, MotionEvent.ACTION_UP, v.getWidth() * 0.8f, v.getHeight() * 0.2f);
        ShadowLooper.idleMainLooper(1, TimeUnit.MILLISECONDS);   // the click is posted
    }

    private static View pageOf(View v) {
        while (!(v instanceof android.widget.ScrollView)) v = (View) v.getParent();
        return v;
    }

    private View topPage() {
        assertFalse(h.subpageHost().isEmpty());
        ViewGroup pages = (ViewGroup) ((ViewGroup) bar.getParent()).getChildAt(0);
        return pages.getChildAt(pages.getChildCount() - 1);
    }
}
