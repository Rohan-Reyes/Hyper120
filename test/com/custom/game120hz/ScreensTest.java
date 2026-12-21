package com.custom.game120hz;

import static org.junit.Assert.*;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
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
import org.robolectric.shadows.ShadowLooper;

/** Opens every shared screen in the real activity. Pictures land in build/screens for a look. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class ScreensTest {
    static final String BUILD = Plus.STORE ? "play" : "github";
    private ActivityController<HomeActivity> c;
    private HomeActivity h;

    @Before public void open() {
        FpsApplier.setOnboarded(RuntimeEnvironment.getApplication());
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        h = c.get();
        settle();
    }

    @After public void close() { c.pause().stop().destroy(); }

    static void settle() { ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS); }

    static void shoot(android.app.Activity a, String name) throws Exception {
        settle();
        View v = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, BUILD + "-" + name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    static TextView find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().contains(text) && v.isShown()) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = ((ViewGroup) v).getChildCount() - 1; i >= 0; i--) {
            TextView t = find(((ViewGroup) v).getChildAt(i), text);
            if (t != null) return t;
        }
        return null;
    }

    /** Clicks the nearest clickable ancestor of the text, the way a finger would hit it. */
    static void tap(android.app.Activity a, int text) {
        View v = find(a.getWindow().getDecorView(), a.getString(text));
        assertNotNull("not on screen: " + a.getString(text), v);
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        settle();
    }

    @Test public void tabs() throws Exception {
        String[] names = {"home", "apps", "device", "tools", "about"};
        for (int i = 0; i < names.length; i++) {
            h.showTab(i);
            shoot(h, names[i]);
        }
    }

    @Test public void toolPages() throws Exception {
        int[] pages = {R.string.tools_hidden_short, R.string.debloat_title, R.string.tools_adb_short, R.string.flags_title, R.string.explorer_title_short};
        for (int p : pages) {
            h.showTab(HomeActivity.TAB_TOOLS);
            tap(h, p);
            assertFalse(h.subpageHost().isEmpty());
            shoot(h, "tools-" + h.getResources().getResourceEntryName(p));
            assertTrue(h.subpageHost().back());
            settle();
            assertTrue(h.subpageHost().isEmpty());
        }
    }

    @Test public void overlayPage() throws Exception {
        h.showOverlaySheet();
        shoot(h, "overlay");
        assertNotNull(find(h.getWindow().getDecorView(), h.getString(R.string.overlay_style_compact)));
        tap(h, R.string.overlay_style_compact);
        assertEquals(OverlaySkin.COMPACT, OverlayService.style(h));
    }

    @Test public void lightTheme() throws Exception {
        Theme.setLight(h, true);
        c.recreate();
        h = c.get();
        shoot(h, "home-light");
    }

    @Test public void automationIsOffUntilAllowed() {
        android.content.Context x = RuntimeEnvironment.getApplication();
        FpsApplier.setTargetFps(x, 60);
        Intent set = new Intent(AutomationReceiver.ACTION).putExtra("background", "false").putExtra("game", "a.b").putExtra("rate", "60");
        new AutomationReceiver().onReceive(x, set);
        assertEquals(0, FpsApplier.getGameFps(x, "a.b"));
        AutomationReceiver.setEnabled(x, true);
        new AutomationReceiver().onReceive(x, set);
        assertEquals(60, FpsApplier.getGameFps(x, "a.b"));   // strings work, that's what Tasker sends
        assertFalse(FpsApplier.isAutoEnabled(x));
        new AutomationReceiver().onReceive(x, new Intent(AutomationReceiver.ACTION).putExtra("rate", 9999));
        assertEquals(60, FpsApplier.getTargetFps(x));        // rates the phone doesn't offer are ignored
    }

    @Test public void communityDataLoads() {
        Community.init(h);
        assertNotNull(Community.card(h, "com.dts.freefireth"));
        assertNull(Community.card(h, "no.such.game"));
        assertTrue(Community.reportBlock(h, "a.b", true).contains("\"result\":\"works\""));
    }
}
