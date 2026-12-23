package com.custom.game120hz;

import static org.junit.Assert.*;

import android.content.Intent;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDisplayManager;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

/** A phone with a 185 Hz screen (POCO F9 Pro / Ultra) gets 185 on the slider and it fits. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-xxhdpi")
public class Rate185Test {
    private HomeActivity h;
    private org.robolectric.android.controller.ActivityController<HomeActivity> c;

    @org.junit.After public void close() {
        if (c != null) {
            if (h.subpageHost() != null) h.subpageHost().clear();   // stops the Check page's frame loop
            for (int i = 0; i < 40; i++) org.robolectric.shadows.ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS);
            c.pause().stop().destroy();
        }
        org.robolectric.shadows.ShadowChoreographer.setPaused(false);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(1));
    }

    static void screen(float... rates) {
        Display.Mode[] m = new Display.Mode[rates.length];
        for (int i = 0; i < m.length; i++) m[i] = ReflectionHelpers.callConstructor(Display.Mode.class,
            ClassParameter.from(int.class, i + 1), ClassParameter.from(int.class, 1080), ClassParameter.from(int.class, 2400), ClassParameter.from(float.class, rates[i]));
        ShadowDisplayManager.setSupportedModes(Display.DEFAULT_DISPLAY, m);
    }

    @Before public void onboarded() { FpsApplier.setOnboarded(RuntimeEnvironment.getApplication()); }

    private void open() {
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        h = c.get();
        ScreensTest.settle();
    }

    private static void segments(View v, List<GlassSegment> out) {
        if (v instanceof GlassSegment && v.isShown()) out.add((GlassSegment) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) segments(((ViewGroup) v).getChildAt(i), out);
    }

    private GlassSegment slider() {
        List<GlassSegment> all = new ArrayList<>();
        segments(h.getWindow().getDecorView(), all);
        assertFalse(all.isEmpty());
        return all.get(0);
    }

    @Test public void slider185OnA185Screen() throws Exception {
        screen(60, 90, 120, 144, 165, 185.00002f);
        open();
        GlassSegment s = slider();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < s.getChildCount(); i++) {
            TextView t = (TextView) s.getChildAt(i);
            names.add(t.getText().toString());
            assertEquals(1, t.getLineCount());
            // the droplet magnifies the picked one by up to 1.28
            assertTrue(names + " is cut off", t.getPaint().measureText(names.get(i)) * 1.28f <= t.getWidth());
        }
        assertEquals("[60, 90, 120, 144, 165, 185]", names.toString());
        s.getChildAt(5).performClick();
        assertEquals(185, FpsApplier.getTargetFps(h));
        assertEquals(5, s.selectedIndex());
        ScreensTest.shoot(h, "home-185");
    }

    @Test(timeout = 40_000) public void checkPageFits185() throws Exception {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);   // the page draws forever: one frame at a time
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
        screen(60, 90, 120, 144, 165, 185);
        open();
        CheckPage.open(h);
        for (int i = 0; i < 40; i++) org.robolectric.shadows.ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS);
        List<GlassSegment> all = new ArrayList<>();
        segments(h.getWindow().getDecorView(), all);
        GlassSegment s = all.get(all.size() - 1);
        assertEquals(6, s.getChildCount());
        for (int i = 0; i < 6; i++) {
            TextView t = (TextView) s.getChildAt(i);
            assertTrue(t.getText() + " is cut off on Check", t.getPaint().measureText(t.getText().toString()) * 1.28f <= t.getWidth());
        }
        ScreensTest.snap(h, "check-185");
    }

    @Test public void perGameRateHas185AndFits() throws Exception {
        screen(60, 90, 120, 144, 165, 185);
        android.content.pm.PackageInfo i = new android.content.pm.PackageInfo();
        i.packageName = "com.example.game";
        i.applicationInfo = new android.content.pm.ApplicationInfo();
        i.applicationInfo.packageName = i.packageName;
        i.applicationInfo.nonLocalizedLabel = "Example Game";
        org.robolectric.shadows.ShadowPackageManager pm = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        pm.installPackage(i);
        android.content.ComponentName main = new android.content.ComponentName(i.packageName, "Main");
        pm.addActivityIfNotPresent(main);
        android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(Intent.CATEGORY_LAUNCHER);
        pm.addIntentFilterForActivity(main, f);
        open();
        View row = null;
        for (int t = 0; t < 40 && row == null; t++) {   // the list loads on a background thread
            h.openApps();
            ScreensTest.settle();
            row = ScreensTest.find(h.getWindow().getDecorView(), "Example Game");
            Thread.sleep(50);
        }
        assertNotNull(row);
        while (!row.hasOnClickListeners()) row = (View) row.getParent();
        row.performLongClick();
        ScreensTest.settle();
        View root = org.robolectric.shadows.ShadowDialog.getLatestDialog() != null
            ? org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView() : h.getWindow().getDecorView();
        for (String n : new String[]{h.getString(R.string.dlg_rate_default, FpsApplier.getTargetFps(h)), "144", "165", "185"}) {
            TextView o = ScreensTest.find(root, n);
            assertNotNull(n, o);
            assertTrue(n + " is cut off", o.getPaint().measureText(n) <= o.getWidth());
        }
        ScreensTest.find(root, "185").performClick();
        assertEquals(185, FpsApplier.getGameFps(h, i.packageName));
        ScreensTest.shoot(h, "game-185");
    }

    @Test public void no185WhereTheScreenCannotShowIt() {
        screen(60, 90, 120);
        open();
        assertEquals(3, slider().getChildCount());
        assertEquals(120, FpsApplier.getMaxSupportedFps(h));
    }
}
