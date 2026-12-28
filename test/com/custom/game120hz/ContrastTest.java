package com.custom.game120hz;

import static org.junit.Assert.*;

import android.content.Context;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** WCAG AA (4.5:1) for every text colour on every surface, in both themes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ContrastTest {
    private static final double MIN = 4.5;

    @After public void restore() {
        Theme.setLight(RuntimeEnvironment.getApplication(), false);
        Theme.setMaterial(RuntimeEnvironment.getApplication(), false);
        Theme.apply(RuntimeEnvironment.getApplication());
    }

    private static double lin(int c) {
        double v = c / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static double lum(int rgb) {
        return 0.2126 * lin((rgb >> 16) & 0xFF) + 0.7152 * lin((rgb >> 8) & 0xFF) + 0.0722 * lin(rgb & 0xFF);
    }

    static double ratio(int a, int b) {
        double x = lum(a), y = lum(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private void check(boolean light) {
        Context c = RuntimeEnvironment.getApplication();
        Theme.setLight(c, light);
        Theme.apply(c);
        String theme = light ? "light" : "dark";
        int[] bgs = {UiHelper.COL_BG, UiHelper.COL_SURFACE, UiHelper.COL_SURFACE_2};
        String[] bgNames = {"BG", "SURFACE", "SURFACE_2"};
        int[] fgs = {UiHelper.COL_TEXT, UiHelper.COL_MUTED, UiHelper.COL_DIM, UiHelper.COL_PRIMARY,
            UiHelper.COL_ACCENT_2, UiHelper.COL_TEAL, UiHelper.COL_WARN, UiHelper.COL_ERROR};
        String[] fgNames = {"TEXT", "MUTED", "DIM", "PRIMARY", "ACCENT_2", "TEAL", "WARN", "ERROR"};
        for (int i = 0; i < fgs.length; i++) {
            for (int j = 0; j < bgs.length; j++) {
                double r = ratio(fgs[i], bgs[j]);
                assertTrue(theme + " " + fgNames[i] + " on " + bgNames[j] + " = " + r, r >= MIN);
            }
        }
        // Label on filled buttons (gradient from primary to accent 2).
        assertTrue(theme + " label on FILL", ratio(UiHelper.COL_ON_PRIMARY, UiHelper.COL_FILL) >= MIN);
        assertTrue(theme + " label on FILL_2", ratio(UiHelper.COL_ON_PRIMARY, UiHelper.COL_FILL_2) >= MIN);
        assertTrue(theme + " label on FILL_TEAL", ratio(UiHelper.COL_ON_PRIMARY, UiHelper.COL_FILL_TEAL) >= MIN);
    }

    private void material(boolean light) {
        Theme.setMaterial(RuntimeEnvironment.getApplication(), true);
        check(light);
        assertTrue(UiHelper.MATERIAL);
        assertTrue("on container", ratio(UiHelper.COL_ON_CONTAINER, UiHelper.COL_CONTAINER) >= MIN);
        assertTrue("label on FILL", ratio(UiHelper.COL_ON_PRIMARY, UiHelper.COL_PRIMARY) >= MIN);
        assertNotEquals("cards stand out from the page", UiHelper.COL_BG, UiHelper.COL_SURFACE);
    }

    @Test public void materialLight() { material(true); }
    @Test public void materialDark() { material(false); }
    @Test @Config(sdk = 27) public void materialLightWithoutWallpaperColours() { material(true); }
    @Test @Config(sdk = 27) public void materialDarkWithoutWallpaperColours() { material(false); }

    @Test public void glassComesBackUnchanged() {
        Context c = RuntimeEnvironment.getApplication();
        Theme.apply(c);
        int bg = UiHelper.COL_BG, on = UiHelper.COL_ON_PRIMARY, fill = UiHelper.COL_FILL_2;
        Theme.setMaterial(c, true);
        Theme.apply(c);
        assertNotEquals(bg, UiHelper.COL_BG);
        Theme.setMaterial(c, false);
        Theme.apply(c);
        assertFalse(UiHelper.MATERIAL);
        assertArrayEquals(new int[]{bg, on, fill}, new int[]{UiHelper.COL_BG, UiHelper.COL_ON_PRIMARY, UiHelper.COL_FILL_2});
    }

    @Test public void lightTheme() { check(true); }

    @Test public void darkTheme() { check(false); }
}
